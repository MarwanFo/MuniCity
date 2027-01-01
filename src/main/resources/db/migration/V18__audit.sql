-- Défense supplémentaire, y compris quand Flyway et le serveur local partagent le même compte.
REVOKE ALL ON journal_audit FROM PUBLIC;
CREATE FUNCTION refuser_alteration_audit() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Journal en ajout seul' USING ERRCODE='42501';
END $$;

CREATE TRIGGER journal_immuable BEFORE UPDATE OR DELETE OR TRUNCATE ON journal_audit
FOR EACH STATEMENT EXECUTE FUNCTION refuser_alteration_audit();
ALTER TABLE journal_audit ENABLE ALWAYS TRIGGER journal_immuable;
CREATE INDEX ix_audit_acteur ON journal_audit(acteur_sub,id DESC);
CREATE INDEX ix_audit_entite ON journal_audit(type_entite,reference_entite,id DESC);
CREATE INDEX ix_audit_instant ON journal_audit(horodatage);

-- Les changements sont atomiques avec la transaction métier, même pour les écritures natives.
CREATE FUNCTION tracer_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    ref text;
BEGIN
    IF TG_TABLE_NAME='demande' THEN
        ref := CASE WHEN TG_OP='DELETE' THEN OLD.numero ELSE NEW.numero END;
    ELSE
        ref := CASE WHEN TG_OP='DELETE' THEN OLD.id::text ELSE NEW.id::text END;
    END IF;
    INSERT INTO public.journal_audit(acteur_sub,action,type_entite,reference_entite,ip,resultat,correlation_id)
    VALUES (coalesce(nullif(current_setting('municity.acteur',true),''),session_user),
            TG_OP,TG_ARGV[0],ref,
            coalesce(nullif(current_setting('municity.ip',true),''),host(inet_client_addr()),'local'),
            'OK',coalesce(nullif(current_setting('municity.correlation',true),''),gen_random_uuid()::text));
    RETURN NULL;
END $$;
CREATE TRIGGER dossier_audit AFTER INSERT OR UPDATE OR DELETE ON demande
    FOR EACH ROW EXECUTE FUNCTION tracer_mutation('demande');
CREATE TRIGGER piece_audit AFTER INSERT OR UPDATE OR DELETE ON piece_justificative
    FOR EACH ROW EXECUTE FUNCTION tracer_mutation('piece');
CREATE TRIGGER document_audit AFTER INSERT OR UPDATE OR DELETE ON document_delivre
    FOR EACH ROW EXECUTE FUNCTION tracer_mutation('document');

-- Lecture bornée pour l'EJB d'administration. Aucun droit SELECT direct pour le compte applicatif.
CREATE FUNCTION page_audit(avant bigint, acteur text, entite text, reference_cible text,
                           depuis date, jusqua date, limite integer)
RETURNS SETOF journal_audit LANGUAGE sql STABLE SECURITY DEFINER
SET search_path = pg_catalog, public AS $$
    SELECT j.* FROM public.journal_audit j
    WHERE (avant=0 OR j.id<avant)
      AND (acteur='' OR j.acteur_sub=acteur)
      AND (entite='' OR j.type_entite=entite)
      AND (reference_cible='' OR j.reference_entite=reference_cible)
      AND (depuis IS NULL OR j.horodatage >= (depuis::timestamp AT TIME ZONE 'Africa/Casablanca'))
      AND (jusqua IS NULL OR j.horodatage < ((jusqua+1)::timestamp AT TIME ZONE 'Africa/Casablanca'))
    ORDER BY j.id DESC LIMIT least(greatest(limite,1),501)
$$;
REVOKE ALL ON FUNCTION page_audit(bigint,text,text,text,date,date,integer) FROM PUBLIC;

-- Le minuteur n'a pas besoin de lire le journal sous le compte JDBC.
CREATE FUNCTION noter_expirations() RETURNS bigint LANGUAGE sql SECURITY DEFINER
SET search_path = pg_catalog, public AS $$
    WITH ajouts AS (
        INSERT INTO public.journal_audit(acteur_sub,action,type_entite,reference_entite,ip,resultat,correlation_id)
        SELECT 'SYSTEME','EXPIRATION_DELEGATION','delegation',g.id::text,'local','EXPIREE',gen_random_uuid()::text
        FROM public.delegation g
        WHERE g.fin_exclusive<=clock_timestamp() AND g.revoquee_le IS NULL
          AND NOT EXISTS (SELECT 1 FROM public.journal_audit j
                          WHERE j.action='EXPIRATION_DELEGATION' AND j.reference_entite=g.id::text)
        ON CONFLICT DO NOTHING RETURNING id
    )
    SELECT count(*) FROM ajouts
$$;
REVOKE ALL ON FUNCTION noter_expirations() FROM PUBLIC;
