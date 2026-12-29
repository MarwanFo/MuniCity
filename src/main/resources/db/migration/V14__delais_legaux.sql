-- F-07 fournit normalement l'échéance au dépôt. Seule la révision du dossier fait foi.
CREATE VIEW delai_dossier AS
SELECT d.id, d.numero, d.annexe_id, d.responsable_id, m.service_id, m.code, m.libelle,
       CAST(d.depose_le AT TIME ZONE 'Africa/Casablanca' AS date) AS depot,
       COALESCE(d.echeance, CAST(d.depose_le AT TIME ZONE 'Africa/Casablanca' AS date)
                             + m.delai_jours) AS date_limite
FROM demande d JOIN demarche m ON m.id = d.demarche_id
WHERE d.depose_le IS NOT NULL
  AND d.statut IN ('DEPOSEE', 'EN_COURS', 'EN_INSTRUCTION', 'SOUS_RESERVE');

CREATE INDEX ix_depot_sans_echeance ON demande (id)
    WHERE depose_le IS NOT NULL AND echeance IS NULL;
