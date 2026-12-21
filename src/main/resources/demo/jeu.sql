-- Une transaction JTA par lancement. Les identifiants sont réservés au profil de démo.
SELECT pg_advisory_xact_lock(180018);
INSERT INTO annexe(id,code,nom,rue,ville,code_postal)
SELECT ('a1800001-0000-4000-8000-' || lpad(i::text,12,'0'))::uuid,
       'DEMO-A'||i, 'Annexe '||(ARRAY['Centre','Nord','Sud'])[i],
       i||' rue des Jardins','Casablanca','20000'
FROM generate_series(1,3) i ON CONFLICT(id) DO NOTHING;

INSERT INTO service(id,code,nom)
SELECT ('a1800002-0000-4000-8000-' || lpad(i::text,12,'0'))::uuid,
       'DEMO-S'||i,(ARRAY['État civil','Urbanisme','Commerce','Domaine public'])[i]
FROM generate_series(1,4) i ON CONFLICT(id) DO NOTHING;

INSERT INTO demarche(id,service_id,code,revision,libelle,delai_jours,frais_mad,active)
SELECT ('a1800003-0000-4000-8000-' || lpad(i::text,12,'0'))::uuid,
       ('a1800002-0000-4000-8000-' || lpad(((i-1)/5+1)::text,12,'0'))::uuid,
       'DEMO-D'||i,1,libelle,5+i,CASE WHEN i<=5 THEN 0 ELSE i*10 END,true
FROM unnest(ARRAY[
 'Extrait de naissance','Copie intégrale','Certificat de vie','Livret de famille','Acte de décès',
 'Permis de construire','Permis de démolir','Permis d’habiter','Note de renseignements','Certificat de conformité',
 'Ouverture de commerce','Enseigne commerciale','Terrasse','Marché temporaire','Vente ambulante',
 'Occupation temporaire','Travaux de voirie','Stationnement exceptionnel','Manifestation culturelle','Tournage'
]) WITH ORDINALITY AS catalogue(libelle,i) ON CONFLICT(id) DO NOTHING;

INSERT INTO citoyen(id,sub_keycloak,nom,prenom,email)
SELECT ('a1800004-0000-4000-8000-' || lpad(i::text,12,'0'))::uuid,
       'demo-a18-'||i,'Citoyen '||i,'Démo','demo-'||i||'@example.invalid'
FROM generate_series(1,300) i ON CONFLICT(id) DO NOTHING;

INSERT INTO demande(id,numero,citoyen_id,annexe_id,demarche_id,statut,frais_mad,cree_le,depose_le,echeance)
SELECT ('a1800005-0000-4000-8000-' || lpad(i::text,12,'0'))::uuid, 'DEMO-'||i,
       ('a1800004-0000-4000-8000-' || lpad(i::text,12,'0'))::uuid,
       ('a1800001-0000-4000-8000-' || lpad(((i-1)%3+1)::text,12,'0'))::uuid,
       d.id,'DEPOSEE',d.frais_mad,jour,jour,(jour AT TIME ZONE 'Africa/Casablanca')::date+d.delai_jours
FROM generate_series(1,150) i
JOIN demarche d ON d.id=('a1800003-0000-4000-8000-' || lpad(((i-1)%20+1)::text,12,'0'))::uuid
CROSS JOIN LATERAL (SELECT timestamptz '2026-04-01 10:00:00+01' + i*interval '1 hour' AS jour) dates
ON CONFLICT(id) DO NOTHING;
