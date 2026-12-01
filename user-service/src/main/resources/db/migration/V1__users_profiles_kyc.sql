-- V1: user service database (nosurprise_user).
-- Owner of accounts (users, user_roles), customer profiles, phone verification state,
-- KYC documents and the transactional outbox used to publish user.* events.
-- Tables were moved here from the monolith; no data migration is performed.

CREATE TABLE users (
    id             uuid PRIMARY KEY,
    email          varchar(255) NOT NULL UNIQUE,
    password_hash  varchar(255),                    -- null for OAuth accounts
    email_verified boolean NOT NULL DEFAULT false,
    provider       varchar(16)  NOT NULL CHECK (provider IN ('LOCAL', 'GOOGLE', 'GITHUB')),
    provider_id    varchar(255),
    created_at     timestamptz  NOT NULL DEFAULT now(),
    blocked        boolean      NOT NULL DEFAULT false
);

CREATE TABLE user_roles (
    user_id uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role    varchar(16) NOT NULL CHECK (role IN ('USER', 'ADMIN')),
    PRIMARY KEY (user_id, role)
);

CREATE TABLE customer_profile (
    user_id           uuid PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    last_name         varchar(100)  NOT NULL,
    first_name        varchar(100)  NOT NULL,
    middle_name       varchar(100),
    phone             varchar(20)   NOT NULL,
    phone_verified_at timestamptz,
    monthly_income    numeric(12,2) NOT NULL CHECK (monthly_income > 0),
    birth_date        date,
    sex               varchar(8) CHECK (sex IN ('MALE', 'FEMALE')),
    country           varchar(2) CHECK (country ~ '^[A-Z]{2}$'),
    city              varchar(100),
    created_at        timestamptz   NOT NULL DEFAULT now(),
    updated_at        timestamptz   NOT NULL DEFAULT now(),
    version           bigint        NOT NULL DEFAULT 0
);

CREATE INDEX idx_customer_profile_names ON customer_profile (lower(last_name), lower(first_name));

CREATE TABLE kyc_documents (
    id           uuid PRIMARY KEY,
    user_id      uuid         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type         varchar(16)  NOT NULL CHECK (type IN ('PASSPORT')),
    content      bytea,
    content_type varchar(32)  NOT NULL CHECK (content_type IN ('image/jpeg', 'image/png')),
    size_bytes   integer      NOT NULL CHECK (size_bytes > 0),
    sha256       varchar(64)  NOT NULL,
    uploaded_at  timestamptz  NOT NULL DEFAULT now(),
    deleted_at   timestamptz
);

CREATE INDEX idx_kyc_documents_user_uploaded ON kyc_documents (user_id, uploaded_at DESC);

-- Transactional outbox: user.* events are written in the same transaction as the data change
-- and relayed to RabbitMQ afterwards (at-least-once delivery).
CREATE TABLE outbox_events (
    id             bigserial PRIMARY KEY,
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

CREATE INDEX idx_outbox_unpublished ON outbox_events (id) WHERE published_at IS NULL;
CREATE INDEX idx_outbox_published_at ON outbox_events (published_at) WHERE published_at IS NOT NULL;
