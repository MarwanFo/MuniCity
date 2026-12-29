INSERT INTO service(code,nom) VALUES ('EC','État civil'),('URB','Urbanisme');
INSERT INTO demarche(service_id,code,revision,libelle,delai_jours,frais_mad,active)
SELECT id,'ACTE',1,'Acte',10,0,true FROM service WHERE code='EC';
INSERT INTO agent(sub_keycloak,service_id,annexe_id,nom)
SELECT u,s.id,a.id,u FROM service s CROSS JOIN annexe a CROSS JOIN unnest(ARRAY['sara','yassine','guichet']) u
WHERE s.code='EC' AND a.code='TEST';
INSERT INTO demande(numero,citoyen_id,annexe_id,demarche_id,statut,frais_mad,depose_le)
SELECT 'MC-1',u.id,a.id,d.id,'DEPOSEE',0,now() FROM citoyen u CROSS JOIN annexe a CROSS JOIN demarche d
WHERE u.sub_keycloak='test-a' AND a.code='TEST' AND d.code='ACTE';
