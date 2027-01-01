-- Jeu de données de démonstration idempotent pour les services B (B18, D-11)
-- Aligné sur les identifiants du cœur A (cit-42, cit-99, foy-42, foy-99).
-- Réexécutable sans doublon grâce à ON CONFLICT DO NOTHING.

-- 1. Base tax-service (municity_taxes)
INSERT INTO tax_asset (id, reference, citizen_id, household_id, asset_type, label, tax_base_mad, rate_percent, active, created_at)
VALUES
  ('10000000-0000-4000-8000-000000000001', 'ASS-DEMO-01', 'cit-42', 'foy-42', 'COMMERCIAL_ACTIVITY', 'Café de la Place (Meknès)', 5000.00, 5.00, TRUE, '2026-01-10T09:00:00+01:00'),
  ('10000000-0000-4000-8000-000000000002', 'ASS-DEMO-02', 'cit-99', 'foy-99', 'PROPERTY', 'Local commercial Zitoune', 8000.00, 5.00, TRUE, '2026-01-10T09:05:00+01:00')
ON CONFLICT (reference) DO NOTHING;

INSERT INTO tax_notice (id, reference, asset_id, citizen_id, household_id, fiscal_year, principal_amount_mad, penalty_amount_mad, total_amount_mad, due_date, status, issued_at)
VALUES
  ('20000000-0000-4000-8000-000000000001', 'AVIS-2026-0042', '10000000-0000-4000-8000-000000000001', 'cit-42', 'foy-42', 2026, 250.00, 0.00, 250.00, '2026-06-30', 'TO_PAY', '2026-01-15T10:00:00+01:00'),
  ('20000000-0000-4000-8000-000000000002', 'AVIS-2025-0099', '10000000-0000-4000-8000-000000000002', 'cit-99', 'foy-99', 2025, 400.00, 64.00, 464.00, '2025-06-30', 'OVERDUE', '2025-01-15T10:00:00+01:00')
ON CONFLICT (asset_id, fiscal_year) DO NOTHING;
