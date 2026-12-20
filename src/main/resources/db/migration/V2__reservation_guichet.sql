CREATE TABLE citoyen (
    id UUID PRIMARY KEY,
    sub_keycloak VARCHAR(255) NOT NULL UNIQUE,
    nom VARCHAR(100) NOT NULL,
    prenom VARCHAR(100) NOT NULL,
    email VARCHAR(254) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE creneau (
    id UUID PRIMARY KEY,
    annexe_id UUID NOT NULL REFERENCES annexe(id),
    debut TIMESTAMPTZ NOT NULL,
    fin TIMESTAMPTZ NOT NULL,
    capacite INTEGER NOT NULL CHECK (capacite > 0),
    version BIGINT NOT NULL DEFAULT 0,
    CHECK (fin > debut),
    UNIQUE (id, capacite)
);

CREATE INDEX creneau_par_annexe ON creneau (annexe_id, debut);

CREATE TABLE rendez_vous (
    id UUID PRIMARY KEY,
    citoyen_id UUID NOT NULL REFERENCES citoyen(id),
    creneau_id UUID NOT NULL,
    numero_place INTEGER NOT NULL CHECK (numero_place > 0),
    capacite_creneau INTEGER NOT NULL,
    statut VARCHAR(20) NOT NULL CHECK (statut IN ('RESERVE', 'CONFIRME', 'ANNULE')),
    reserve_le TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    -- Le plafond du CHECK est celui du créneau, même en cas d'écriture hors EJB.
    CONSTRAINT fk_capacite_creneau FOREIGN KEY (creneau_id, capacite_creneau)
        REFERENCES creneau (id, capacite) ON UPDATE CASCADE,
    CONSTRAINT place_dans_capacite CHECK (statut = 'ANNULE' OR numero_place <= capacite_creneau)
);

-- L'historique des annulations ne bloque ni la place ni le citoyen.
CREATE UNIQUE INDEX uq_place_active ON rendez_vous (creneau_id, numero_place)
    WHERE statut IN ('RESERVE', 'CONFIRME');
CREATE UNIQUE INDEX uq_citoyen_actif ON rendez_vous (citoyen_id, creneau_id)
    WHERE statut IN ('RESERVE', 'CONFIRME');
