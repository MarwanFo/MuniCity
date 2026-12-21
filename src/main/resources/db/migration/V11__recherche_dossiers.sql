-- Une ligne par dossier, sans les pièces, le foyer ni les coordonnées.
CREATE VIEW dossier_recherche AS
SELECT d.id, d.numero, d.statut, d.frais_mad, d.cree_le, d.responsable_id,
       d.annexe_id, a.nom AS annexe, a.code AS code_annexe,
       m.service_id, m.libelle AS demarche, m.code AS code_demarche,
       c.sub_keycloak AS proprietaire, c.nom, c.prenom
FROM demande d
JOIN citoyen c ON c.id=d.citoyen_id
JOIN annexe a ON a.id=d.annexe_id
JOIN demarche m ON m.id=d.demarche_id;

-- L'appartenance est testée par sous-requête. Un cumul affectation/délégation
-- ne doit ni répéter la demande ni augmenter le total.
CREATE VIEW instruction_autorisee AS
SELECT f.demande_id, f.instructeur_id
FROM affectation f
WHERE f.debut<=CURRENT_TIMESTAMP AND (f.fin IS NULL OR CURRENT_TIMESTAMP<f.fin)
UNION ALL
SELECT d.id, g.instructeur_id
FROM demande d
JOIN demarche m ON m.id=d.demarche_id
JOIN agent r ON r.id=d.responsable_id AND r.actif
            AND r.annexe_id=d.annexe_id AND r.service_id=m.service_id
JOIN delegation g ON g.responsable_id=r.id AND g.service_id=m.service_id
WHERE g.revoquee_le IS NULL AND g.debut<=CURRENT_TIMESTAMP AND CURRENT_TIMESTAMP<g.fin_exclusive;

CREATE INDEX ix_demande_recherche ON demande (cree_le DESC, numero);
CREATE INDEX ix_affectation_instructeur ON affectation (instructeur_id, demande_id);
