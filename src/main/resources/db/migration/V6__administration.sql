-- Les anciennes réservations restent liées à l'annexe après son archivage.
ALTER TABLE annexe
    ADD COLUMN active boolean NOT NULL DEFAULT true,
    ADD COLUMN version bigint NOT NULL DEFAULT 0;

-- Un même justificatif peut être demandé par plusieurs démarches.
CREATE UNIQUE INDEX uq_type_piece_libelle ON type_piece (lower(libelle));
