-- Les dossiers antérieurs au parcours restent consultables sans inventer leur date de dépôt.
ALTER TABLE demande
    ADD COLUMN informations varchar(2000),
    ADD COLUMN depose_le timestamptz,
    ADD COLUMN echeance date,
    ADD CONSTRAINT echeance_apres_depot CHECK (echeance >= (depose_le AT TIME ZONE 'Africa/Casablanca')::date);

CREATE INDEX ix_demande_depot ON demande (citoyen_id, statut, depose_le);
