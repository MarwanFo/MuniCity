-- Jeu de données de démonstration idempotent pour payment-service (B18)
INSERT INTO household_exemption_quota (household_id, fiscal_year, annual_cap_mad, used_exemption_mad, version)
VALUES
  ('foy-42', 2026, 1000.00, 0.00, 0),
  ('foy-10', 2026, 1000.00, 0.00, 0)
ON CONFLICT (household_id, fiscal_year) DO NOTHING;
