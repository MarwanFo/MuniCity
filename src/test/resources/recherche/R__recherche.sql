-- Même instant de création pour éprouver le tri secondaire par numéro.
-- Amal a déjà MC-1001 en cours : quatre dépôts actifs et huit dossiers terminés.
INSERT INTO demande(numero,citoyen_id,annexe_id,demarche_id,responsable_id,statut,frais_mad,cree_le)
SELECT 'MC-2' || lpad(n::text,3,'0'), citoyen_id,annexe_id,demarche_id,responsable_id,
       CASE WHEN n <= 4 THEN 'DEPOSEE' ELSE 'ACCORDEE' END,frais_mad,'2026-06-01 23:00:00+00'
FROM demande CROSS JOIN generate_series(1,12) n WHERE numero='MC-1001';

-- Ce dossier de Bilal doit rester invisible dans les deux pages et le total d'Amal.
INSERT INTO demande(numero,citoyen_id,annexe_id,demarche_id,responsable_id,statut,frais_mad,cree_le)
SELECT 'MC-2000',citoyen_id,annexe_id,demarche_id,responsable_id,'DEPOSEE',frais_mad,'2026-06-01 23:00:00+00'
FROM demande WHERE numero='MC-1002';
