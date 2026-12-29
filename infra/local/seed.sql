BEGIN;
INSERT INTO agent (sub_keycloak,service_id,annexe_id,nom)
SELECT u,s.id,a.id,u FROM unnest(ARRAY['instructeur-demo','responsable-demo','guichet-demo']) u
CROSS JOIN service s CROSS JOIN annexe a WHERE a.code='DEMO-A1' AND s.code='DEMO-S1'
ON CONFLICT (sub_keycloak) DO NOTHING;
UPDATE demarche SET commerciale=false WHERE code='DEMO-D1' AND commerciale IS NULL;
UPDATE demande SET responsable_id=(SELECT id FROM agent WHERE sub_keycloak='responsable-demo')
WHERE numero='DEMO-1' AND responsable_id IS NULL AND statut='DEPOSEE';
-- L'instructeur prend le dossier dans le portail pour ouvrir l'instruction.
INSERT INTO creneau(id,annexe_id,debut,fin,capacite)
SELECT gen_random_uuid(),a.id,t,t+interval '30 minutes',1 FROM annexe a
CROSS JOIN generate_series(date_trunc('day',now())+interval '1 day 9 hours',date_trunc('day',now())+interval '1 day 11 hours',interval '1 hour') t
WHERE a.code='DEMO-A1' AND NOT EXISTS(SELECT FROM creneau WHERE annexe_id=a.id AND debut=t);
COMMIT;
