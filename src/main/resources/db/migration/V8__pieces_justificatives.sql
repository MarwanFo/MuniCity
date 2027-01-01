-- Le contenu reste dans le stockage privé du cœur. La clé n'est jamais exposée par l'interface.
CREATE TABLE piece_justificative (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    demande_id uuid NOT NULL REFERENCES demande(id),
    type_piece_id uuid NOT NULL REFERENCES type_piece(id),
    cle_stockage uuid NOT NULL UNIQUE,
    mime varchar(32) NOT NULL CHECK (mime IN ('application/pdf', 'image/jpeg', 'image/png')),
    taille_octets integer NOT NULL CHECK (taille_octets BETWEEN 1 AND 10485760),
    expire_le date,
    depose_le timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX ix_piece_demande_type ON piece_justificative(demande_id, type_piece_id, depose_le DESC);
