-- V1__create_notifications.sql
-- Создание таблиц notification-service (§MICROLOANS.md)

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

CREATE TABLE notifications (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id UUID NOT NULL,
    event_id VARCHAR(36) NOT NULL UNIQUE,
    type VARCHAR(50) NOT NULL,
    title VARCHAR(255) NOT NULL,
    body TEXT,
    link VARCHAR(500),
    read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_notifications_user_created ON notifications (user_id, created_at DESC);
CREATE INDEX idx_notifications_event ON notifications (event_id);

CREATE TABLE mail_templates (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    code VARCHAR(100) NOT NULL UNIQUE,
    subject VARCHAR(255) NOT NULL,
    body_template TEXT NOT NULL,
    locale VARCHAR(10) NOT NULL DEFAULT 'ru',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_mail_templates_code ON mail_templates (code);

-- Базовые шаблоны
INSERT INTO mail_templates (code, subject, body_template, locale) VALUES
('scenario.recalculated', 'Ваш сценарий ипотеки пересчитан',
    'Уважаемый пользователь,\n\nВаш сценарий ипотеки (ID: {{scenarioId}}) был пересчитан из-за изменения ставки по банковскому предложению.\n\nСтарое значение:\n- Ставка: {{oldRate}}%\n- Ежемесячный платёж: {{oldMonthlyPayment}} руб.\n- Переплата: {{oldOverpayment}} руб.\n\nНовое значение:\n- Ставка: {{newRate}}%\n- Ежемесячный платёж: {{newMonthlyPayment}} руб.\n- Переплата: {{newOverpayment}} руб.\n\nПодробности: {{link}}\n\nС уважением,\nКоманда Mortgage Planner', 'ru'),

('offer.rate.changed', 'Изменение ставки по банковскому предложению',
    'Уважаемый пользователь,\n\nСтавка по банковскому предложению (ID: {{offerId}}) была изменена.\n\nСтарая ставка: {{oldRate}}%\nНовая ставка: {{newRate}}%\n\nЭто может повлиять на ваши сценарии ипотеки.\n\nПодробности: {{link}}\n\nС уважением,\nКоманда Mortgage Planner', 'ru'),

('pdf.ready', 'Ваш PDF-документ готов',
    'Уважаемый пользователь,\n\nPDF-документ ({{fileName}}) успешно сгенерирован и готов к скачиванию.\n\nСкачать: {{link}}\n\nС уважением,\nКоманда Mortgage Planner', 'ru'),

('loan.status.changed', 'Изменение статуса заявки на кредит',
    'Уважаемый пользователь,\n\nСтатус вашей заявки на кредит (ID: {{applicationId}}) изменился на: {{status}}.\n\nПодробности: {{link}}\n\nС уважением,\nКоманда Mortgage Planner', 'ru');