-- NULL = révision non classée. Aucun accord sans classification explicite côté catalogue.
ALTER TABLE demarche ADD COLUMN commerciale boolean;
ALTER TABLE demande ADD COLUMN attente_fiscale_depuis timestamptz;

CREATE TABLE decision (
    id uuid PRIMARY KEY,
    demande_id uuid NOT NULL REFERENCES demande(id),
    signataire_id uuid NOT NULL REFERENCES agent(id),
    delegation_id uuid REFERENCES delegation(id),
    nature varchar(12) NOT NULL CHECK (nature IN ('ACCORD','REFUS','COMPLEMENT')),
    motif varchar(2000),
    signee_le timestamptz NOT NULL,
    CHECK (nature='ACCORD' OR (motif IS NOT NULL AND btrim(motif)<>''))
);
CREATE UNIQUE INDEX decision_finale ON decision(demande_id) WHERE nature<>'COMPLEMENT';
CREATE INDEX historique_decision ON decision(demande_id,signee_le);

-- Le destinataire prouve son rôle au moment de l'acceptation. Aucune permission avant cela.
CREATE TABLE offre_delegation (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    responsable_id uuid NOT NULL REFERENCES agent(id),
    instructeur_id uuid NOT NULL REFERENCES agent(id),
    service_id uuid NOT NULL REFERENCES service(id),
    jours int NOT NULL CHECK (jours BETWEEN 1 AND 30),
    cree_le timestamptz NOT NULL DEFAULT clock_timestamp(),
    CHECK (responsable_id <> instructeur_id),
    UNIQUE(responsable_id,instructeur_id)
);

CREATE TABLE journal_audit (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    acteur_sub varchar(255) NOT NULL,
    action varchar(48) NOT NULL,
    type_entite varchar(32) NOT NULL,
    reference_entite varchar(128) NOT NULL,
    horodatage timestamptz NOT NULL DEFAULT clock_timestamp(),
    ip varchar(64),
    resultat varchar(48) NOT NULL,
    correlation_id varchar(128) NOT NULL
);
CREATE UNIQUE INDEX expiration_unique ON journal_audit(reference_entite)
    WHERE action='EXPIRATION_DELEGATION';

-- Le contrôle du droit ne dépend pas de la fréquence du minuteur.
CREATE VIEW delegation_valide AS
SELECT g.* FROM delegation g
JOIN agent r ON r.id=g.responsable_id AND r.actif AND r.service_id=g.service_id
JOIN agent i ON i.id=g.instructeur_id AND i.actif AND i.service_id=g.service_id AND i.annexe_id=r.annexe_id
JOIN service s ON s.id=g.service_id AND s.actif
WHERE g.revoquee_le IS NULL AND g.debut<=clock_timestamp() AND clock_timestamp()<g.fin_exclusive;
