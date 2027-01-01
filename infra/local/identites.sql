-- Les deux exemples B18 doivent utiliser les UUID du cœur transmis par JMS et OIDC.
WITH comptes(reference, ancien, citoyen) AS (
    VALUES ('ASS-DEMO-01', 'cit-42', 'a1800004-0000-4000-8000-000000000001'),
           ('ASS-DEMO-02', 'cit-99', 'a1800004-0000-4000-8000-000000000002')
), actifs AS (
    UPDATE tax_asset a SET citizen_id = c.citoyen
    FROM comptes c WHERE a.reference = c.reference AND a.citizen_id = c.ancien
    RETURNING a.id, c.ancien, c.citoyen
)
UPDATE tax_notice n SET citizen_id = a.citoyen
FROM actifs a WHERE n.asset_id = a.id AND n.citizen_id = a.ancien;
