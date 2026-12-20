-- Données fictives réservées à la base de test.
INSERT INTO annexe (id, code, nom, rue, ville, code_postal)
VALUES ('10000000-0000-0000-0000-000000000001', 'TEST', 'Annexe test', 'Rue du Parc', 'Meknès', '50000');

INSERT INTO citoyen (id, sub_keycloak, nom, prenom, email) VALUES
    ('20000000-0000-0000-0000-000000000001', 'test-a', 'Test', 'Amal', 'amal@example.test'),
    ('20000000-0000-0000-0000-000000000002', 'test-b', 'Test', 'Bilal', 'bilal@example.test'),
    ('20000000-0000-0000-0000-000000000003', 'test-c', 'Test', 'Chaima', 'chaima@example.test');

INSERT INTO creneau (id, annexe_id, debut, fin, capacite)
SELECT id_creneau, a.id, debut, debut + interval '30 minutes', capacite
FROM annexe a CROSS JOIN (VALUES
    -- Instants UTC explicites. La conversion en heure locale se fait dans le cœur.
    ('30000000-0000-0000-0000-000000000001'::uuid, (current_date + 7 + time '09:00') AT TIME ZONE 'UTC', 1),
    ('30000000-0000-0000-0000-000000000002'::uuid, (current_date + 8 + time '11:00') AT TIME ZONE 'UTC', 2),
    ('30000000-0000-0000-0000-000000000003'::uuid, now() - interval '1 day', 1)
) AS horaires(id_creneau, debut, capacite)
WHERE a.code = 'TEST';
