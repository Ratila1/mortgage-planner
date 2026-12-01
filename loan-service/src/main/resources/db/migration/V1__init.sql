-- V1: схема модуля микрозаймов (loan-service). Вынесено из монолита (V13–V18).
CREATE TABLE loan_types (
    id            uuid PRIMARY KEY,
    name          varchar(100)  NOT NULL,
    description   varchar(1000) NOT NULL,
    min_amount    numeric(12,2) NOT NULL,
    max_amount    numeric(12,2) NOT NULL,
    min_term_days integer       NOT NULL,
    max_term_days integer       NOT NULL,
    daily_rate    numeric(6,3)  NOT NULL,
    modifier      numeric(12,2) NOT NULL DEFAULT 0,
    active        boolean       NOT NULL DEFAULT true,
    purpose_score numeric(3,2)  NOT NULL DEFAULT 0.50 CHECK (purpose_score >= 0 AND purpose_score <= 1),
    created_at    timestamptz   NOT NULL DEFAULT now(),
    updated_at    timestamptz   NOT NULL DEFAULT now(),
    version       bigint        NOT NULL DEFAULT 0,
    CHECK (min_amount > 0 AND min_amount <= max_amount),
    CHECK (min_term_days >= 7 AND min_term_days <= max_term_days AND max_term_days <= 30),
    CHECK (daily_rate >= 0),
    CHECK (modifier >= 0)
);

INSERT INTO loan_types (id, name, description, min_amount, max_amount, min_term_days, max_term_days, daily_rate, modifier, purpose_score)
VALUES
    ('a1111111-1111-1111-1111-111111111111', 'На iPhone', 'Покупка смартфона iPhone',
     1000.00, 5000.00, 14, 30, 0.500, 150.00, 0.60),
    ('a2222222-2222-2222-2222-222222222222', 'Последний шанс', 'Небольшая сумма на короткий срок',
     100.00, 1000.00, 7, 14, 1.000, 20.00, 0.30);

CREATE TABLE loan_applications (
    id                             uuid PRIMARY KEY,
    user_id                        uuid          NOT NULL,
    loan_type_id                   uuid          NOT NULL REFERENCES loan_types (id),
    amount                         numeric(12,2) NOT NULL CHECK (amount > 0),
    term_days                      integer       NOT NULL CHECK (term_days BETWEEN 7 AND 30),
    daily_rate                     numeric(6,3)  NOT NULL,
    modifier                       numeric(12,2) NOT NULL,
    interest                       numeric(12,2) NOT NULL,
    total                          numeric(12,2) NOT NULL,
    applicant_last_name            varchar(100)  NOT NULL,
    applicant_first_name           varchar(100)  NOT NULL,
    applicant_middle_name          varchar(100),
    applicant_phone                varchar(20)   NOT NULL,
    applicant_monthly_income       numeric(12,2) NOT NULL CHECK (applicant_monthly_income > 0),
    due_date                       date,
    kyc_document_id                uuid          NOT NULL,
    status                         varchar(16)   NOT NULL CHECK (status IN
                                       ('SUBMITTED', 'APPROVED', 'REJECTED', 'CANCELLED', 'ACTIVE', 'EXPIRED', 'REPAID')),
    decided_by                     uuid,
    decided_at                     timestamptz,
    decision_comment               varchar(1000),
    offer_expires_at               timestamptz,
    closed_at                      timestamptz,
    signed_at_submit               boolean       NOT NULL DEFAULT false,
    scoring_request_id             uuid,
    scoring_status                 varchar(32),
    scoring_requested_at           timestamptz,
    scoring_completed_at           timestamptz,
    score                          numeric(5,4),
    score_points                   integer,
    rating_class                   varchar(32),
    pd                             numeric(7,6),
    scoring_decision               varchar(32),
    rules_version                  integer       NOT NULL DEFAULT 0,
    paid_at                        date,
    credit_history_synced_event_id bigint,
    created_at                     timestamptz   NOT NULL DEFAULT now(),
    updated_at                     timestamptz   NOT NULL DEFAULT now(),
    version                        bigint        NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uq_loan_applications_one_active
    ON loan_applications (user_id) WHERE status IN ('SUBMITTED', 'APPROVED', 'ACTIVE');

CREATE INDEX idx_loan_applications_status_created ON loan_applications (status, created_at DESC);
CREATE INDEX idx_loan_applications_user_created ON loan_applications (user_id, created_at DESC);
CREATE INDEX idx_loan_applications_status_expires ON loan_applications (status, offer_expires_at);
CREATE INDEX idx_loan_applications_closed
    ON loan_applications (closed_at) WHERE status IN ('REJECTED', 'CANCELLED', 'EXPIRED');
CREATE INDEX idx_loan_applications_type ON loan_applications (loan_type_id);
CREATE INDEX idx_loan_applications_kyc ON loan_applications (kyc_document_id);

CREATE TABLE loan_events (
    id             bigserial PRIMARY KEY,
    application_id uuid        NOT NULL REFERENCES loan_applications (id),
    type           varchar(48) NOT NULL CHECK (type IN
                                       ('STATUS_CHANGED', 'OFFER_NOT_SIGNED', 'SIGN_CODE_SENT', 'SIGN_CODE_FAILED',
                                        'SIGN_CODE_BURNED', 'SIGN_BLOCKED_PHONE_NOT_VERIFIED')),
    from_status    varchar(16),
    to_status      varchar(16),
    actor_id       uuid,
    details        jsonb,
    occurred_at    timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_loan_events_application ON loan_events (application_id, id);

CREATE TABLE loan_documents (
    id             uuid PRIMARY KEY,
    application_id uuid        NOT NULL REFERENCES loan_applications (id),
    type           varchar(16) NOT NULL CHECK (type IN ('CONTRACT')),
    gridfs_id      varchar(24) NOT NULL,
    sha256         varchar(64) NOT NULL,
    created_at     timestamptz NOT NULL DEFAULT now(),
    UNIQUE (application_id, type)
);

CREATE TABLE loan_signatures (
    id              uuid PRIMARY KEY,
    application_id  uuid         NOT NULL UNIQUE REFERENCES loan_applications (id),
    document_id     uuid         NOT NULL REFERENCES loan_documents (id),
    document_sha256 varchar(64)  NOT NULL,
    phone           varchar(20)  NOT NULL,
    ip              varchar(64),
    user_agent      varchar(512),
    signed_at       timestamptz  NOT NULL
);

CREATE TABLE outbox_events (
    id             uuid PRIMARY KEY,
    event_id       uuid        NOT NULL UNIQUE,
    aggregate_type varchar(64) NOT NULL,
    aggregate_id   varchar(64) NOT NULL,
    event_type     varchar(128) NOT NULL,
    payload        jsonb       NOT NULL,
    created_at     timestamptz NOT NULL DEFAULT now(),
    published_at   timestamptz,
    attempts       integer     NOT NULL DEFAULT 0,
    last_error     text
);

CREATE TABLE processed_events (
    consumer varchar(64) NOT NULL,
    event_id uuid        NOT NULL,
    processed_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (consumer, event_id)
);
