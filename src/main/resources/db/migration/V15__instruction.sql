CREATE TABLE avis_service (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    demande_id uuid NOT NULL REFERENCES demande(id),
    service_id uuid NOT NULL REFERENCES service(id),
    saisi_par uuid NOT NULL REFERENCES agent(id),
    contenu varchar(2000) NOT NULL CHECK (btrim(contenu) <> ''),
    saisi_le timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX avis_par_dossier ON avis_service(demande_id, saisi_le);

CREATE TABLE proposition (
    demande_id uuid PRIMARY KEY REFERENCES demande(id),
    auteur_id uuid NOT NULL REFERENCES agent(id),
    choix varchar(12) NOT NULL CHECK (choix IN ('ACCORD','REFUS','COMPLEMENT')),
    motif varchar(2000) NOT NULL CHECK (btrim(motif) <> ''),
    propose_le timestamptz NOT NULL DEFAULT clock_timestamp()
);

CREATE FUNCTION en_instruction(etat text) RETURNS boolean LANGUAGE sql IMMUTABLE AS $$
    SELECT etat IN ('DEPOSEE','EN_COURS','EN_INSTRUCTION','SOUS_RESERVE','EN_ATTENTE_COMPLEMENT')
$$;
CREATE INDEX charge_agent ON affectation(instructeur_id) WHERE fin IS NULL;

-- Une ligne stable par titulaire sérialise les prises de dossiers distincts.
CREATE FUNCTION verifier_charge(agent_cible uuid) RETURNS void LANGUAGE plpgsql AS $$
BEGIN
    PERFORM 1 FROM agent WHERE id = agent_cible FOR UPDATE;
    IF (SELECT count(*) FROM affectation a JOIN demande d ON d.id=a.demande_id
        WHERE a.instructeur_id=agent_cible AND a.fin IS NULL AND en_instruction(d.statut)) > 40 THEN
        RAISE EXCEPTION 'Limite de 40 dossiers par instructeur' USING ERRCODE='23514';
    END IF;
END $$;

CREATE FUNCTION quota_affectation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    PERFORM 1 FROM demande WHERE id=NEW.demande_id FOR UPDATE;
    PERFORM verifier_charge(NEW.instructeur_id);
    RETURN NEW;
END $$;
CREATE TRIGGER charge_apres_affectation AFTER INSERT OR UPDATE ON affectation
    FOR EACH ROW WHEN (NEW.fin IS NULL) EXECUTE FUNCTION quota_affectation();

CREATE FUNCTION quota_demande() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP='UPDATE' AND en_instruction(OLD.statut) AND OLD.citoyen_id=NEW.citoyen_id THEN
        RETURN NEW;
    END IF;
    PERFORM 1 FROM citoyen WHERE id=NEW.citoyen_id FOR UPDATE;
    IF (SELECT count(*) FROM demande WHERE citoyen_id=NEW.citoyen_id AND en_instruction(statut)) > 5 THEN
        RAISE EXCEPTION 'Limite de 5 demandes en cours' USING ERRCODE='23514';
    END IF;
    -- Une réouverture peut aussi réactiver une affectation existante.
    PERFORM verifier_charge(instructeur_id) FROM affectation WHERE demande_id=NEW.id AND fin IS NULL;
    RETURN NEW;
END $$;
CREATE TRIGGER demandes_actives AFTER INSERT OR UPDATE OF citoyen_id,statut ON demande
    FOR EACH ROW WHEN (en_instruction(NEW.statut)) EXECUTE FUNCTION quota_demande();

-- Une absence est constatée explicitement au guichet, jamais déduite d'une annulation.
ALTER TABLE rendez_vous ADD COLUMN absence_par uuid REFERENCES agent(id),
    ADD CONSTRAINT absence_confirmee CHECK (absence_par IS NULL OR statut='CONFIRME');
CREATE INDEX absences_citoyen ON rendez_vous(citoyen_id) WHERE absence_par IS NOT NULL;

CREATE FUNCTION suspension_en_ligne(titulaire uuid, instant_controle timestamptz)
RETURNS boolean LANGUAGE sql STABLE SET timezone='Africa/Casablanca' AS $$
    WITH absences AS (
        SELECT c.fin, lag(c.fin,3) OVER (ORDER BY c.fin,r.id) AS premiere
        FROM rendez_vous r JOIN creneau c ON c.id=r.creneau_id
        WHERE r.citoyen_id=titulaire AND r.absence_par IS NOT NULL
          AND c.fin <= instant_controle
    )
    SELECT EXISTS (SELECT FROM absences WHERE premiere >= fin - interval '6 months'
        AND instant_controle < fin + interval '3 months')
$$;

CREATE FUNCTION quota_reservation() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE instant_controle timestamptz;
BEGIN
    IF TG_OP='UPDATE' AND OLD.statut <> 'ANNULE' AND OLD.creneau_id=NEW.creneau_id
        AND OLD.citoyen_id=NEW.citoyen_id THEN RETURN NEW; END IF;
    PERFORM 1 FROM citoyen WHERE id=NEW.citoyen_id FOR UPDATE;
    instant_controle := clock_timestamp();
    IF EXISTS (SELECT FROM creneau WHERE id=NEW.creneau_id AND debut>instant_controle) THEN
        IF (SELECT count(*) FROM rendez_vous r JOIN creneau c ON c.id=r.creneau_id
            WHERE r.citoyen_id=NEW.citoyen_id AND r.statut <> 'ANNULE' AND c.debut>instant_controle)>2 THEN
            RAISE EXCEPTION 'Limite de 2 rendez-vous futurs' USING ERRCODE='23514';
        END IF;
        IF suspension_en_ligne(NEW.citoyen_id,instant_controle) THEN
            RAISE EXCEPTION 'Réservation en ligne suspendue' USING ERRCODE='23514';
        END IF;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER reservations_actives AFTER INSERT OR UPDATE OF statut,creneau_id,citoyen_id ON rendez_vous
    FOR EACH ROW WHEN (NEW.statut <> 'ANNULE') EXECUTE FUNCTION quota_reservation();
