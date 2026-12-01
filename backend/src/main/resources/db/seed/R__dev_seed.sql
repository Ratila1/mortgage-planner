-- Demo seed for core (applied only with the `seed` profile: application-seed.yml adds classpath:db/seed).
-- Users, roles, profiles and KYC documents are seeded by the user service with the SAME deterministic
-- UUIDs (md5('seed-user-N') / md5('seed-kyc-N')); the databases are linked logically, not by FK.
-- Here: 10–20 applications per client (~750), the status journal, due/paid dates and four overdue loans.
-- Repeatable migration: idempotent inserts with ON CONFLICT DO NOTHING / NOT EXISTS.

-- 1. Client data needed for applicant snapshots: same names/phones/incomes as the user seed.
CREATE TEMP TABLE IF NOT EXISTS seed_client ON COMMIT DROP AS
WITH names AS (
    SELECT n,
           md5('seed-user-' || n)::uuid AS user_id,
           md5('seed-kyc-' || n)::uuid AS kyc_id,
           (ARRAY['Иванов','Петров','Сидоров','Королёв','Соловьёв','Кузнецов','Смирнов','Попов','Васильев',
                  'Новиков','Фёдоров','Морозов','Волков','Алексеев','Лебедев','Семёнов','Егоров','Павлов',
                  'Козлов','Степанов','Николаев','Орлов','Андреев','Макаров','Захаров'])[((n - 1) % 25) + 1] AS base_last,
           (ARRAY['Иван','Сергей','Андрей','Дмитрий','Павел','Алексей','Николай','Виктор','Максим','Егор'])[((n - 1) / 2 % 10) + 1] AS male_first,
           (ARRAY['Анна','Мария','Елена','Ольга','Наталья','Татьяна','Ирина','Светлана','Дарья','Алёна'])[((n - 1) / 2 % 10) + 1] AS female_first,
           (ARRAY['Иванович','Сергеевич','Андреевич','Петрович','Николаевич','Викторович','Алексеевич'])[(n % 7) + 1] AS male_middle,
           (ARRAY['Ивановна','Сергеевна','Андреевна','Петровна','Николаевна','Викторовна','Алексеевна'])[(n % 7) + 1] AS female_middle
    FROM generate_series(1, 50) AS n
)
SELECT n, user_id, kyc_id,
       CASE WHEN n = 50 THEN 'Иванов' WHEN n % 2 = 1 THEN base_last ELSE base_last || 'а' END AS last_name,
       CASE WHEN n = 50 THEN 'Иван' WHEN n % 2 = 1 THEN male_first ELSE female_first END AS first_name,
       CASE WHEN n = 50 THEN 'Петрович' WHEN n % 2 = 1 THEN male_middle ELSE female_middle END AS middle_name,
       '+375441' || lpad(n::text, 6, '0') AS phone,
       (800 + (n * 137) % 3200)::numeric(12, 2) AS monthly_income
FROM names;

-- 2. Applications: 10–20 per client, every 35 days, the last one fresh.
WITH plan AS (
    SELECT n, k, cnt,
           CASE
               WHEN k = cnt THEN (ARRAY['ACTIVE','SUBMITTED','APPROVED','ACTIVE','REPAID','REJECTED'])[(n % 6) + 1]
               ELSE (ARRAY['REPAID','REPAID','REPAID','REPAID','REJECTED','CANCELLED','EXPIRED'])[((n + k) % 7) + 1]
           END AS status,
           CASE WHEN (n + k) % 3 = 0 THEN 'a1111111-1111-1111-1111-111111111111'::uuid
                ELSE 'a2222222-2222-2222-2222-222222222222'::uuid END AS type_id
    FROM seed_client
    CROSS JOIN LATERAL (SELECT 10 + (n * 7) % 11 AS cnt) c
    CROSS JOIN LATERAL generate_series(1, c.cnt) AS k
), terms AS (
    SELECT p.*, t.daily_rate, t.modifier,
           round(t.min_amount + (t.max_amount - t.min_amount) * ((p.n * 31 + p.k * 17) % 21) / 20.0, 0) AS amount,
           t.min_term_days + (p.n + p.k) % (t.max_term_days - t.min_term_days + 1) AS term_days,
           -- The last REPAID application is 40 days old (already closed), the others 3 days old.
           now() - make_interval(days => (p.cnt - p.k) * 35
                 + CASE WHEN p.k = p.cnt AND p.status = 'REPAID' THEN 40 ELSE 3 END) AS created_at
    FROM plan p JOIN loan_types t ON t.id = p.type_id
), calc AS (
    SELECT *, round(amount * daily_rate / 100 * term_days, 2) AS interest FROM terms
)
INSERT INTO loan_applications (id, user_id, loan_type_id, amount, term_days, daily_rate, modifier, interest, total,
                               applicant_last_name, applicant_first_name, applicant_middle_name, applicant_phone,
                               applicant_monthly_income, kyc_document_id, status, decided_by, decided_at,
                               decision_comment, offer_expires_at, closed_at, created_at, updated_at)
SELECT md5('seed-app-' || c.n || '-' || c.k)::uuid, sc.user_id, c.type_id, c.amount, c.term_days, c.daily_rate,
       c.modifier, c.interest, c.amount + c.interest + c.modifier,
       sc.last_name, sc.first_name, sc.middle_name, sc.phone, sc.monthly_income,
       sc.kyc_id, c.status,
       NULL,
       CASE WHEN c.status IN ('SUBMITTED', 'CANCELLED') THEN NULL ELSE c.created_at + interval '1 day' END,
       CASE c.status
           WHEN 'REJECTED' THEN (ARRAY['Высокая долговая нагрузка','Доход не подтверждён',
                                       'Неполные данные паспорта'])[(c.n + c.k) % 3 + 1]
           WHEN 'SUBMITTED' THEN NULL
           WHEN 'CANCELLED' THEN NULL
           ELSE 'Тестовые данные (seed)' END,
       CASE WHEN c.status = 'APPROVED' THEN now() + interval '5 days'
            WHEN c.status IN ('ACTIVE', 'REPAID', 'EXPIRED') THEN c.created_at + interval '6 days' END,
       CASE c.status
           WHEN 'REPAID'    THEN c.created_at + make_interval(days => c.term_days + 2)
           WHEN 'REJECTED'  THEN c.created_at + interval '1 day'
           WHEN 'CANCELLED' THEN c.created_at + interval '2 hours'
           WHEN 'EXPIRED'   THEN c.created_at + interval '6 days' END,
       c.created_at,
       c.created_at + interval '1 day'
FROM calc c
JOIN seed_client sc ON sc.n = c.n
ON CONFLICT DO NOTHING;

-- 3. Status journal: the timeline in Mongo and the CreditHistoryReconcileJob are built from it.
WITH paths(status, steps) AS (
    VALUES ('SUBMITTED', ARRAY[NULL, 'SUBMITTED']),
           ('APPROVED',  ARRAY[NULL, 'SUBMITTED', 'APPROVED']),
           ('ACTIVE',    ARRAY[NULL, 'SUBMITTED', 'APPROVED', 'ACTIVE']),
           ('REPAID',    ARRAY[NULL, 'SUBMITTED', 'APPROVED', 'ACTIVE', 'REPAID']),
           ('REJECTED',  ARRAY[NULL, 'SUBMITTED', 'REJECTED']),
           ('CANCELLED', ARRAY[NULL, 'SUBMITTED', 'CANCELLED']),
           ('EXPIRED',   ARRAY[NULL, 'SUBMITTED', 'APPROVED', 'EXPIRED'])
), seed_apps AS (
    SELECT a.* FROM loan_applications a
    JOIN seed_client sc ON sc.user_id = a.user_id
    WHERE NOT EXISTS (SELECT 1 FROM loan_events e WHERE e.application_id = a.id)
)
INSERT INTO loan_events (application_id, type, from_status, to_status, actor_id, occurred_at)
SELECT a.id, 'STATUS_CHANGED', p.steps[i - 1], p.steps[i],
       CASE WHEN p.steps[i] IN ('SUBMITTED', 'CANCELLED', 'ACTIVE') THEN a.user_id END,
       CASE p.steps[i]
           WHEN 'SUBMITTED' THEN a.created_at
           WHEN 'APPROVED'  THEN a.decided_at
           WHEN 'REJECTED'  THEN a.decided_at
           WHEN 'ACTIVE'    THEN a.decided_at + interval '2 hours'
           ELSE a.closed_at END
FROM seed_apps a
JOIN paths p ON p.status = a.status
CROSS JOIN LATERAL generate_series(2, array_length(p.steps, 1)) AS i
ORDER BY a.created_at, i;

-- 4. Due and paid dates (CREDIT_POLICY.md §5): only where they are missing, so a rerun changes nothing.
UPDATE loan_applications a
SET due_date = (a.decided_at + interval '2 hours')::date + a.term_days
WHERE a.user_id IN (SELECT user_id FROM seed_client)
  AND a.status IN ('ACTIVE', 'REPAID') AND a.due_date IS NULL;

UPDATE loan_applications a
SET paid_at = a.due_date + CASE WHEN abs(hashtext(a.id::text)) % 5 = 0 THEN 2 + abs(hashtext(a.id::text)) % 10
                                ELSE -1 END
WHERE a.user_id IN (SELECT user_id FROM seed_client)
  AND a.status = 'REPAID' AND a.paid_at IS NULL;

-- 5. Overdue loans for the demo: the current ACTIVE loan of four clients becomes OVERDUE with a past due date.
WITH overdue AS (
    UPDATE loan_applications a
    SET status = 'OVERDUE',
        due_date = current_date - (3 + abs(hashtext(a.id::text)) % 40),
        updated_at = now()
    WHERE a.user_id IN (md5('seed-user-6')::uuid, md5('seed-user-18')::uuid,
                        md5('seed-user-30')::uuid, md5('seed-user-42')::uuid)
      AND a.status = 'ACTIVE'
    RETURNING a.id, a.due_date
)
INSERT INTO loan_events (application_id, type, from_status, to_status, occurred_at)
SELECT id, 'STATUS_CHANGED', 'ACTIVE', 'OVERDUE', (due_date + 1)::timestamptz + interval '10 minutes'
FROM overdue;
