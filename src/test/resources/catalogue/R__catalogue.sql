-- Données fictives de démonstration. Les délais, frais et pièces ne sont pas officiels.
INSERT INTO service (code, nom, actif) VALUES
    ('ETAT-CIVIL', 'État civil', true),
    ('URBANISME', 'Urbanisme', true),
    ('VOIRIE', 'Voirie', true),
    ('ANCIEN', 'Ancien service', false);

INSERT INTO demarche (service_id, code, revision, libelle, delai_jours, frais_mad, active)
SELECT s.id, d.code, d.revision, d.libelle, d.delai, d.frais, d.active
FROM (VALUES
    ('ETAT-CIVIL', 'NAISSANCE', 1, 'Ancienne fiche de naissance', 12, 15.00, false),
    ('ETAT-CIVIL', 'NAISSANCE', 2, 'Extrait d’acte de naissance', 1, 0.00, true),
    ('ETAT-CIVIL', 'LIVRET', 1, 'Duplicata du livret de famille', 7, 20.00, true),
    ('URBANISME', 'PLAN', 1, 'Consultation du plan d’aménagement', 0, 0.00, true),
    ('URBANISME', 'TRAVAUX', 1, 'Autorisation de travaux', 15, 150.50, true),
    ('VOIRIE', 'OCCUPATION', 1, 'Occupation temporaire du domaine public', 10, 80.00, true),
    ('VOIRIE', 'BROUILLON', 1, 'Démarche en préparation', 2, 0.00, false),
    ('ANCIEN', 'RETRAIT', 1, 'Fiche du service fermé', 1, 10.00, true)
) AS d(service, code, revision, libelle, delai, frais, active)
JOIN service s ON s.code = d.service;

INSERT INTO type_piece (code, libelle) VALUES
    ('CIN', 'Copie de la carte nationale d’identité'),
    ('ACTE', 'Copie de l’acte de naissance'),
    ('PERTE', 'Déclaration de perte'),
    ('PLAN', 'Plan de situation'),
    ('PHOTO', 'Photographie du site'),
    ('NOTE', 'Note descriptive du projet');

INSERT INTO exigence_piece (demarche_id, type_piece_id, obligatoire)
SELECT d.id, p.id, e.obligatoire FROM (VALUES
    ('NAISSANCE', 1, 'PERTE', true),
    ('NAISSANCE', 2, 'CIN', true),
    ('LIVRET', 1, 'CIN', true),
    ('LIVRET', 1, 'PERTE', true),
    ('LIVRET', 1, 'ACTE', false),
    ('TRAVAUX', 1, 'NOTE', true),
    ('TRAVAUX', 1, 'PLAN', true),
    ('TRAVAUX', 1, 'PHOTO', false),
    ('OCCUPATION', 1, 'CIN', true),
    ('OCCUPATION', 1, 'PLAN', true)
) AS e(code, revision, piece, obligatoire)
JOIN demarche d ON d.code = e.code AND d.revision = e.revision
JOIN type_piece p ON p.code = e.piece;
