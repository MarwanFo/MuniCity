-- V3 est réservée à la publication JMS (A06).
CREATE TABLE foyer (
    id uuid PRIMARY KEY,
    reference uuid NOT NULL UNIQUE,
    adultes integer NOT NULL CHECK (adultes >= 0),
    mineurs integer NOT NULL CHECK (mineurs >= 0),
    CHECK (adultes > 0 OR mineurs > 0)
);

-- Conserver les profils créés avant F-01 sans inventer de CIN ou de composition.
ALTER TABLE citoyen
    ADD COLUMN cin varchar(32) UNIQUE,
    ADD COLUMN rue varchar(255),
    ADD COLUMN ville varchar(100),
    ADD COLUMN code_postal varchar(10),
    ADD COLUMN foyer_id uuid UNIQUE REFERENCES foyer(id),
    ADD COLUMN modifie_le timestamptz,
    ADD COLUMN archive_le timestamptz,
    ADD CONSTRAINT profil_complet CHECK (
        num_nonnulls(cin, rue, ville, code_postal, foyer_id) IN (0, 5)
    ),
    ADD CONSTRAINT cin_normalisee CHECK (cin ~ '^[A-Z0-9]+$');
