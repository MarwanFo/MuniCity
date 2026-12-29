-- À exécuter par le propriétaire après Flyway, avec un rôle d'exécution non propriétaire.
-- Le rôle NOLOGIN est accordé séparément au compte JDBC par l'administrateur de la base.
DO $$
BEGIN
    IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname='municity_audit_app') THEN
        CREATE ROLE municity_audit_app NOLOGIN;
    END IF;
END $$;
REVOKE ALL ON public.journal_audit FROM municity_audit_app;
GRANT INSERT(acteur_sub,action,type_entite,reference_entite,ip,resultat,correlation_id)
    ON public.journal_audit TO municity_audit_app;
GRANT EXECUTE ON FUNCTION public.page_audit(bigint,text,text,text,date,date,integer)
    TO municity_audit_app;
GRANT EXECUTE ON FUNCTION public.noter_expirations() TO municity_audit_app;
