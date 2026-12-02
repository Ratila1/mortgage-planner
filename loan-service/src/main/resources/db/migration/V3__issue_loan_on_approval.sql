-- Remove the intermediate approval/signature state. Keep historical expired loans readable.
ALTER TABLE loan_applications DROP CONSTRAINT IF EXISTS loan_applications_status_check;

CREATE TEMP TABLE loan_approval_migration ON COMMIT DROP AS
SELECT a.id,
       a.decided_by,
       a.signed_at_submit OR EXISTS (
           SELECT 1 FROM loan_signatures s WHERE s.application_id = a.id
       ) AS has_signature
FROM loan_applications a
WHERE a.status = 'APPROVED';

CREATE TEMP TABLE loan_approval_event_migration ON COMMIT DROP AS
SELECT DISTINCT application_id AS id
FROM loan_events
WHERE from_status = 'APPROVED' OR to_status = 'APPROVED';

UPDATE loan_applications a
SET status = 'ACTIVE',
    due_date = COALESCE(
            a.due_date,
            ((COALESCE((SELECT max(s.signed_at)
                        FROM loan_signatures s
                        WHERE s.application_id = a.id),
                       a.decided_at,
                       a.updated_at) AT TIME ZONE 'Europe/Minsk')::date + a.term_days)
        )
WHERE a.status = 'APPROVED'
  AND EXISTS (SELECT 1 FROM loan_approval_migration m WHERE m.id = a.id AND m.has_signature);

-- An approval without evidence of signature must be reconsidered, not issued.
UPDATE loan_applications
SET status = 'SUBMITTED',
    decided_by = NULL,
    decided_at = NULL,
    decision_comment = NULL
WHERE status = 'APPROVED';

-- Replace legacy intermediate statuses in the event timeline so the new enum can read it.
UPDATE loan_events e
SET to_status = CASE
    WHEN a.status IN ('ACTIVE', 'OVERDUE', 'REPAID') THEN 'ACTIVE'
    WHEN a.status = 'EXPIRED' THEN 'EXPIRED'
    ELSE a.status
END
FROM loan_applications a
WHERE e.application_id = a.id
  AND e.to_status = 'APPROVED';

DELETE FROM loan_events e
WHERE e.from_status = 'APPROVED';

DELETE FROM loan_events e
USING loan_approval_migration m
WHERE e.application_id = m.id
  AND NOT m.has_signature
  AND e.from_status = 'SUBMITTED'
  AND e.to_status = 'SUBMITTED';

INSERT INTO outbox_events (id, event_id, aggregate_type, aggregate_id, event_type, payload, created_at)
SELECT md5('loan-state-v3-' || a.id)::uuid,
       md5('loan-state-v3-' || a.id)::uuid,
       'loan_application',
       a.id::text,
       'loan.history.changed',
       jsonb_build_object(
           'eventId', md5('loan-state-v3-' || a.id)::uuid,
           'occurredAt', to_char(now() AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'),
           'applicationId', a.id
       ),
       now()
FROM (
    SELECT id FROM loan_approval_migration
    UNION
    SELECT id FROM loan_approval_event_migration
) a;

ALTER TABLE loan_applications
    ADD CONSTRAINT loan_applications_status_check
        CHECK (status IN ('SUBMITTED', 'REJECTED', 'CANCELLED', 'ACTIVE', 'OVERDUE', 'EXPIRED', 'REPAID'));

DROP INDEX IF EXISTS uq_loan_applications_one_active;
CREATE UNIQUE INDEX uq_loan_applications_one_active
    ON loan_applications (user_id) WHERE status IN ('SUBMITTED', 'ACTIVE', 'OVERDUE');

DROP INDEX IF EXISTS idx_loan_applications_status_expires;
ALTER TABLE loan_applications DROP COLUMN IF EXISTS offer_expires_at;
