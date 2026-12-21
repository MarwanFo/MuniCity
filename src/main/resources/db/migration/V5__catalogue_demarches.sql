-- V3 et V4 sont réservées à A06 et F-01. Aucun tarif de démonstration dans le référentiel.
CREATE TABLE service (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code varchar(32) NOT NULL UNIQUE CHECK (code ~ '^[A-Z0-9][A-Z0-9_-]*$'),
    nom varchar(160) NOT NULL CHECK (btrim(nom) <> ''),
    actif boolean NOT NULL DEFAULT true,
    version bigint NOT NULL DEFAULT 0
);

CREATE TABLE demarche (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    service_id uuid NOT NULL REFERENCES service(id),
    code varchar(32) NOT NULL CHECK (code ~ '^[A-Z0-9][A-Z0-9_-]*$'),
    revision integer NOT NULL CHECK (revision > 0),
    libelle varchar(160) NOT NULL CHECK (btrim(libelle) <> ''),
    delai_jours integer NOT NULL CHECK (delai_jours >= 0),
    frais_mad numeric(12,2) NOT NULL CHECK (frais_mad >= 0 AND frais_mad <> 'NaN'),
    active boolean NOT NULL DEFAULT false,
    version bigint NOT NULL DEFAULT 0,
    UNIQUE (code, revision)
);

-- L'URL publique reste stable même lorsque le service publie une nouvelle révision.
CREATE UNIQUE INDEX uq_demarche_active ON demarche (code) WHERE active;
CREATE INDEX ix_demarche_service ON demarche (service_id);

CREATE TABLE type_piece (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code varchar(32) NOT NULL UNIQUE,
    libelle varchar(160) NOT NULL CHECK (btrim(libelle) <> ''),
    version bigint NOT NULL DEFAULT 0
);

CREATE TABLE exigence_piece (
    demarche_id uuid NOT NULL REFERENCES demarche(id),
    type_piece_id uuid NOT NULL REFERENCES type_piece(id),
    obligatoire boolean NOT NULL,
    PRIMARY KEY (demarche_id, type_piece_id)
);
