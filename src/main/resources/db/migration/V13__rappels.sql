-- Les autres événements A06 conservent une clé NULL.
ALTER TABLE evenement_sortant ADD COLUMN cle_rappel text UNIQUE;

CREATE INDEX ix_rdv_confirme ON rendez_vous (creneau_id) WHERE statut = 'CONFIRME';
CREATE INDEX ix_demande_echeance ON demande (echeance)
    WHERE statut IN ('DEPOSEE', 'EN_COURS', 'EN_INSTRUCTION', 'SOUS_RESERVE');

-- La même sélection sert au minuteur et au contrôle juste avant publication.
CREATE VIEW rappel_actif AS
SELECT 'AppointmentReminder' AS type, r.id AS objet, r.citoyen_id,
       c.debut AS limite, c.annexe_id, NULL::date AS echeance,
       'rdv/' || r.id || '/' || extract(epoch FROM c.debut) AS cle
FROM rendez_vous r JOIN creneau c ON c.id = r.creneau_id
WHERE r.statut = 'CONFIRME'
UNION ALL
SELECT 'ApplicationDeadlineReminder', d.id, d.citoyen_id,
       NULL::timestamptz, NULL::uuid, d.echeance,
       'demande/' || d.id || '/' || to_char(d.echeance, 'YYYY-MM-DD')
FROM demande d
WHERE d.statut IN ('DEPOSEE', 'EN_COURS', 'EN_INSTRUCTION', 'SOUS_RESERVE')
  AND d.echeance IS NOT NULL AND d.depose_le IS NOT NULL;
