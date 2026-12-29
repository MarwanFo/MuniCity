-- Seules les données nécessaires à l'autorisation et à la consultation sont introduites ici.
CREATE TABLE agent (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    sub_keycloak varchar(255) NOT NULL UNIQUE,
    service_id uuid NOT NULL REFERENCES service(id),
    annexe_id uuid NOT NULL REFERENCES annexe(id),
    nom varchar(160) NOT NULL,
    actif boolean NOT NULL DEFAULT true,
    version bigint NOT NULL DEFAULT 0
);

CREATE TABLE demande (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    numero varchar(64) NOT NULL UNIQUE CHECK (numero ~ '^[A-Za-z0-9_-]+$'),
    citoyen_id uuid NOT NULL REFERENCES citoyen(id),
    annexe_id uuid NOT NULL REFERENCES annexe(id),
    demarche_id uuid NOT NULL REFERENCES demarche(id),
    responsable_id uuid REFERENCES agent(id),
    statut varchar(40) NOT NULL,
    frais_mad numeric(12,2) NOT NULL CHECK (frais_mad >= 0 AND frais_mad <> 'NaN'),
    cree_le timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version bigint NOT NULL DEFAULT 0
);
CREATE INDEX ix_demande_citoyen ON demande(citoyen_id);
CREATE INDEX ix_demande_annexe ON demande(annexe_id);

CREATE TABLE affectation (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    demande_id uuid NOT NULL REFERENCES demande(id),
    instructeur_id uuid NOT NULL REFERENCES agent(id),
    debut timestamptz NOT NULL,
    fin timestamptz CHECK (fin > debut)
);
CREATE UNIQUE INDEX uq_affectation_ouverte ON affectation(demande_id) WHERE fin IS NULL;

CREATE TABLE delegation (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    responsable_id uuid NOT NULL REFERENCES agent(id),
    instructeur_id uuid NOT NULL REFERENCES agent(id),
    service_id uuid NOT NULL REFERENCES service(id),
    debut timestamptz NOT NULL,
    fin_exclusive timestamptz NOT NULL,
    revoquee_le timestamptz,
    CHECK (responsable_id <> instructeur_id),
    CHECK (fin_exclusive BETWEEN debut + interval '1 day' AND debut + interval '30 days')
);
CREATE INDEX ix_delegation_agent ON delegation(instructeur_id, service_id);
