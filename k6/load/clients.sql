INSERT INTO users (id, email, password_hash, email_verified, provider)
SELECT md5('load-user-' || n)::uuid,
    'load' || lpad(n::text, 4, '0') || '@load.local',
       '{bcrypt}$2a$10$7WGfNsuR2/FUWbldHoNnkOMzB30eR67B334oouDRupcq4SBRwef3C',
       true, 'LOCAL'
FROM generate_series(1, 1000) AS n
    ON CONFLICT DO NOTHING;

INSERT INTO user_roles (user_id, role)
SELECT md5('load-user-' || n)::uuid, 'USER' FROM generate_series(1, 1000) AS n
    ON CONFLICT DO NOTHING;

INSERT INTO kyc_documents (id, user_id, type, content, content_type, size_bytes, sha256)
SELECT md5('load-kyc-' || n)::uuid, md5('load-user-' || n)::uuid, 'PASSPORT',
       convert_to('fake-passport', 'UTF8'), 'image/png', 13, repeat('0', 64)
FROM generate_series(1, 1000) AS n
    ON CONFLICT DO NOTHING;

-- Close open applications from the previous run, otherwise submit returns 409.
UPDATE loan_applications
SET status = 'CANCELLED', closed_at = now()
WHERE user_id IN (SELECT md5('load-user-' || n)::uuid FROM generate_series(1, 1000) AS n)
  AND status IN ('SUBMITTED', 'APPROVED');