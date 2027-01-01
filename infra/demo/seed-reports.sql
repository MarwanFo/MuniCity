INSERT INTO report(id,citizen_id,category,description,latitude,longitude,priority,status,assigned_to,created_at,updated_at)
SELECT ('a1800006-0000-4000-8000-' || lpad(i::text,12,'0'))::uuid,
       ('a1800004-0000-4000-8000-' || lpad(((i-1)%300+1)::text,12,'0'))::uuid::text,
       (ARRAY['VOIRIE','ECLAIRAGE','PROPRETE'])[((i-1)%3+1)],
       'Signalement de démonstration ' || i, 33.893000 + i::numeric/100000,
       -5.547000 - i::numeric/100000,
       CASE WHEN i%10=0 THEN 'URGENTE' ELSE 'NORMALE' END,
       (ARRAY['SIGNALE','QUALIFIE','AFFECTE','RESOLU','CLOTURE'])[((i-1)%5+1)],
       CASE WHEN i%5>=2 THEN 'voirie-demo' END,
       timestamptz '2026-04-01 10:00:00+01' + i*interval '1 hour',
       timestamptz '2026-04-01 10:00:00+01' + i*interval '1 hour'
FROM generate_series(1,50) i ON CONFLICT (id) DO NOTHING;
