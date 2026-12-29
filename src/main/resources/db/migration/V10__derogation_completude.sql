-- La dérogation et son alerte forment une seule écriture transactionnelle.
CREATE TABLE derogation_completude (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    demande_id uuid NOT NULL UNIQUE REFERENCES demande(id),
    responsable_id uuid NOT NULL REFERENCES agent(id),
    instructeur_id uuid NOT NULL REFERENCES agent(id),
    justification varchar(1000) NOT NULL CHECK (justification ~ '[^[:space:]]'),
    accordee_le timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    correlation_id varchar(128) NOT NULL,
    publiee_le timestamptz,
    recue_le timestamptz,
    prochaine_tentative timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    tentatives integer NOT NULL DEFAULT 0 CHECK (tentatives >= 0),
    CHECK (responsable_id <> instructeur_id)
);
CREATE INDEX ix_derogation_a_publier ON derogation_completude(prochaine_tentative, id)
    WHERE publiee_le IS NULL;
