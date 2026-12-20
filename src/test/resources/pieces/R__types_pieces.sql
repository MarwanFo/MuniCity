INSERT INTO type_piece(id,code,libelle) VALUES
 ('30000000-0000-0000-0000-000000000009','ATTESTATION','Attestation de résidence'),
 ('30000000-0000-0000-0000-000000000010','LETTRE','Lettre de demande');
INSERT INTO exigence_piece(demarche_id,type_piece_id,obligatoire)
SELECT '12000000-0000-0000-0000-000000000008',id,code='ATTESTATION'
FROM type_piece WHERE code IN ('ATTESTATION','LETTRE');
