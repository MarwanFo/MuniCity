CREATE TABLE liste_attente (
    rang BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    annexe_id UUID NOT NULL REFERENCES annexe(id),
    citoyen_id UUID NOT NULL REFERENCES citoyen(id),
    UNIQUE (annexe_id, citoyen_id)
);
CREATE INDEX attente_fifo ON liste_attente (annexe_id, rang);

-- Une offre occupe une place RESERVE et bénéficie des deux index uniques de V2.
ALTER TABLE rendez_vous ADD COLUMN offre_expire_le TIMESTAMPTZ;
CREATE INDEX rdv_a_controler ON rendez_vous (creneau_id, offre_expire_le)
    WHERE statut = 'RESERVE';
