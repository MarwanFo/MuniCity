-- Flyway exécute les migrations répétables par description, après R__demandes.
INSERT INTO demarche(service_id,code,revision,libelle,delai_jours,frais_mad,active)
SELECT service_id,'PERMIS',1,'Permis de construire',5,0,true FROM demarche WHERE code='ACTE';

-- En octobre 2025, 23 h 30 UTC correspond au lendemain au Maroc.
UPDATE demande SET depose_le='2025-10-01 23:30:00Z'
WHERE numero IN ('MC-1001','MC-1002');
UPDATE demande SET demarche_id=(SELECT id FROM demarche WHERE code='PERMIS')
WHERE numero='MC-1002';
