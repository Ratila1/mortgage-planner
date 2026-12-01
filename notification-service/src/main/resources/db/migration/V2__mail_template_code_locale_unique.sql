-- V2__mail_template_code_locale_unique.sql
-- Составная уникальность шаблона по (code, locale) вместо только code.

ALTER TABLE mail_templates DROP CONSTRAINT IF EXISTS mail_templates_code_key;
ALTER TABLE mail_templates DROP CONSTRAINT IF EXISTS idx_mail_templates_code;
DROP INDEX IF EXISTS idx_mail_templates_code;

ALTER TABLE mail_templates
    ADD CONSTRAINT mail_templates_code_locale_key UNIQUE (code, locale);

CREATE INDEX IF NOT EXISTS idx_mail_templates_code ON mail_templates (code);