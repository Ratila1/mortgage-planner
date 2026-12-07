-- V21: users, customer_profile, kyc_documents and user_roles moved to the User service
-- (nosurprise_user). Core keeps logical user_id/document_id references without foreign keys,
-- users are validated by the User service at submission time.

ALTER TABLE saved_scenarios       DROP CONSTRAINT IF EXISTS saved_scenarios_user_id_fkey;
ALTER TABLE notifications          DROP CONSTRAINT IF EXISTS notifications_user_id_fkey;
ALTER TABLE loan_applications      DROP CONSTRAINT IF EXISTS loan_applications_user_id_fkey;
ALTER TABLE loan_applications      DROP CONSTRAINT IF EXISTS loan_applications_kyc_document_id_fkey;

DROP TABLE IF EXISTS customer_profile;
DROP TABLE IF EXISTS kyc_documents;
DROP TABLE IF EXISTS user_roles;
DROP TABLE IF EXISTS users CASCADE;          -- removes any remaining FK/dependent objects
