-- V2: добавить due_date в loan_applications (вынесено из монолита)
ALTER TABLE loan_applications ADD COLUMN IF NOT EXISTS due_date date;
