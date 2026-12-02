-- V2: скоринг, просрочка и подпись при подаче (CREDIT_POLICY.md §4–§6, MICROLOANS.md §3.8).
-- В монолите это V17__credit_policy и V20__signed_at_submit; здесь V1 — снимок схемы до них,
-- поэтому догоняем отдельной миграцией.

-- Статус OVERDUE: дата возврата прошла, а погашения нет (§5).
ALTER TABLE loan_applications DROP CONSTRAINT loan_applications_status_check;
ALTER TABLE loan_applications ADD CONSTRAINT loan_applications_status_check CHECK (status IN
    ('SUBMITTED', 'APPROVED', 'REJECTED', 'CANCELLED', 'ACTIVE', 'OVERDUE', 'EXPIRED', 'REPAID'));

ALTER TABLE loan_applications
    ADD COLUMN due_date date,
    ADD COLUMN paid_at  date;

-- Итог скоринга (§6). Расшифровка по факторам и вход расчёта — в credit-policy.
ALTER TABLE loan_applications
    ADD COLUMN scoring_request_id   uuid,
    ADD COLUMN scoring_status       varchar(16) CHECK (scoring_status IN ('PENDING', 'COMPLETED', 'NOT_CALCULATED')),
    ADD COLUMN scoring_requested_at timestamptz,
    ADD COLUMN scoring_completed_at timestamptz,
    ADD COLUMN score                numeric(5,4),
    ADD COLUMN score_points         integer,
    ADD COLUMN rating_class         varchar(2),
    ADD COLUMN pd                   numeric(7,6),
    ADD COLUMN scoring_decision     varchar(16) CHECK (scoring_decision IN ('RECOMMEND', 'REVIEW', 'AUTO_REJECT')),
    ADD COLUMN rules_version        integer;

-- Заявка подписана в момент подачи: телефон подтверждён SMS до создания заявки (V20).
ALTER TABLE loan_applications
    ADD COLUMN signed_at_submit boolean NOT NULL DEFAULT false;

-- Одна незакрытая заявка на клиента: должник (OVERDUE) новую не подаст.
DROP INDEX IF EXISTS uq_loan_applications_one_active;
CREATE UNIQUE INDEX uq_loan_applications_one_active
    ON loan_applications (user_id) WHERE status IN ('SUBMITTED', 'APPROVED', 'ACTIVE', 'OVERDUE');

-- Ночная задача просрочки ищет ACTIVE с прошедшей датой возврата.
CREATE INDEX idx_loan_applications_due ON loan_applications (due_date) WHERE status = 'ACTIVE';

-- Напоминания о просрочке на 3 и 7 день пишутся в журнал: по ним задача не шлёт напоминание дважды.
ALTER TABLE loan_events DROP CONSTRAINT loan_events_type_check;
ALTER TABLE loan_events ADD CONSTRAINT loan_events_type_check CHECK (type IN
    ('STATUS_CHANGED', 'OFFER_NOT_SIGNED', 'SIGN_CODE_SENT', 'SIGN_CODE_FAILED', 'SIGN_CODE_BURNED',
     'SIGN_BLOCKED_PHONE_NOT_VERIFIED', 'OVERDUE_REMINDER_SENT'));
