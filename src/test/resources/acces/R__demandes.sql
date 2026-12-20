-- Données fictives réservées aux tests de lecture et de filtrage.
INSERT INTO annexe(id, code, nom, rue, ville, code_postal)
VALUES ('10000000-0000-0000-0000-000000000008','SUD','Sud','Rue A','Meknès','50000');
INSERT INTO service(id, code, nom) VALUES ('11000000-0000-0000-0000-000000000008','EC','État civil');
INSERT INTO demarche(id, service_id, code, revision, libelle, delai_jours, frais_mad, active)
VALUES ('12000000-0000-0000-0000-000000000008','11000000-0000-0000-0000-000000000008','ACTE',1,
        'Extrait de naissance',1,12.50,true);
INSERT INTO citoyen(id,sub_keycloak,nom,prenom,email)
SELECT id,id::text,'Test',prenom,prenom || '@example.test' FROM (VALUES
    ('20000000-0000-0000-0000-000000000001'::uuid,'Amal'),
    ('20000000-0000-0000-0000-000000000002'::uuid,'Bilal')) AS c(id,prenom);
INSERT INTO agent(id,sub_keycloak,service_id,annexe_id,nom)
SELECT id,id::text,'11000000-0000-0000-0000-000000000008','10000000-0000-0000-0000-000000000008',nom
FROM (VALUES ('20000000-0000-0000-0000-000000000003'::uuid,'Sara'),
             ('20000000-0000-0000-0000-000000000004'::uuid,'Régie'),
             ('20000000-0000-0000-0000-000000000006'::uuid,'Responsable')) AS a(id,nom);
INSERT INTO demande(numero,citoyen_id,annexe_id,demarche_id,responsable_id,statut,frais_mad)
SELECT numero,id,'10000000-0000-0000-0000-000000000008','12000000-0000-0000-0000-000000000008',
       '20000000-0000-0000-0000-000000000006','EN_COURS',12.50
FROM (VALUES ('MC-1001','20000000-0000-0000-0000-000000000001'::uuid),
             ('MC-1002','20000000-0000-0000-0000-000000000002'::uuid)) AS d(numero,id);
INSERT INTO affectation(demande_id,instructeur_id,debut)
SELECT id,'20000000-0000-0000-0000-000000000003',CURRENT_TIMESTAMP - interval '1 hour'
FROM demande WHERE numero='MC-1001';
