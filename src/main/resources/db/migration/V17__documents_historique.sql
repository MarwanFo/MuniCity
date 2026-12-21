CREATE SEQUENCE numero_document;
CREATE TABLE document_delivre (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    decision_id uuid NOT NULL UNIQUE REFERENCES decision(id),
    numero varchar(40) NOT NULL UNIQUE,
    cle_stockage uuid NOT NULL UNIQUE,
    taille integer NOT NULL CHECK (taille BETWEEN 1 AND 10485760),
    reference_qr uuid NOT NULL UNIQUE,
    emis_le timestamptz NOT NULL,
    remis_le timestamptz
);

-- Copie de consultation. Seul payment-service fait foi pour l'encaissement.
CREATE TABLE historique_paiement (
    paiement_id varchar(128) PRIMARY KEY,
    citoyen_id uuid NOT NULL REFERENCES citoyen(id),
    reference_id varchar(128) NOT NULL,
    montant numeric(12,2) NOT NULL CHECK (montant>0),
    statut varchar(40) NOT NULL CHECK (statut IN ('PENDING','EN_ATTENTE_REGISTRE_NATIONAL','PAID','FAILED','REFUNDED')),
    quittance varchar(128),
    paye_le timestamptz,
    recu_le timestamptz NOT NULL DEFAULT clock_timestamp(),
    CHECK ((statut='PAID' AND quittance IS NOT NULL AND paye_le IS NOT NULL)
        OR (statut<>'PAID' AND quittance IS NULL AND paye_le IS NULL))
);
CREATE INDEX paiement_citoyen ON historique_paiement(citoyen_id,recu_le);

-- Les événements de la vie du dossier restent distincts même après une décision finale.
CREATE VIEW parcours_citoyen AS
SELECT d.citoyen_id,coalesce(d.depose_le,d.cree_le) instant,'demande' categorie,d.numero reference,
       m.libelle detail,d.statut etat,d.frais_mad montant,null::text quittance,null::uuid document_id,d.id source_id
FROM demande d JOIN demarche m ON m.id=d.demarche_id
UNION ALL
SELECT d.citoyen_id,x.signee_le,'decision',d.numero,m.libelle,x.nature,null,null,null,x.id
FROM decision x JOIN demande d ON d.id=x.demande_id JOIN demarche m ON m.id=d.demarche_id
UNION ALL
SELECT d.citoyen_id,f.emis_le,'document',f.numero,m.libelle,'DELIVRE',null,null,f.id,f.id
FROM document_delivre f JOIN decision x ON x.id=f.decision_id JOIN demande d ON d.id=x.demande_id
JOIN demarche m ON m.id=d.demarche_id
UNION ALL
SELECT r.citoyen_id,r.reserve_le,'rdv',a.nom,
       to_char(c.debut AT TIME ZONE 'Africa/Casablanca','DD/MM/YYYY HH24:MI'),
       CASE WHEN r.absence_par IS NOT NULL THEN 'ABSENT' ELSE r.statut END,null,null,null,r.id
FROM rendez_vous r JOIN creneau c ON c.id=r.creneau_id JOIN annexe a ON a.id=c.annexe_id
UNION ALL
SELECT p.citoyen_id,coalesce(p.paye_le,p.recu_le),'paiement',p.reference_id,p.paiement_id,
       p.statut,p.montant,p.quittance,null,null
FROM historique_paiement p;
