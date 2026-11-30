-- 100k blacklist entries with +37533 phones: random +37529 test phones never match them.
INSERT INTO blacklist_entries (id, phone, reason, added_by, created_at)
SELECT md5('load-bl-' || n)::uuid,
    '+37533' || lpad(n::text, 7, '0'),
       'load test',
       '00000000-0000-0000-0000-000000000001',
       now()
FROM generate_series(1, 100000) AS n
    ON CONFLICT DO NOTHING;