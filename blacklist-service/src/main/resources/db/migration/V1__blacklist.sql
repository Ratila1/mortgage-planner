-- V1: чёрный список (BLACKLIST.md §3). Перенесён из credit-policy (там удалён миграцией V3) без изменений схемы.
-- Запрещает только новые займы, не вход в аккаунт. Записи не удаляются, а снимаются (removed_at).
CREATE TABLE blacklist_entries (
    id               uuid         PRIMARY KEY,
    phone            varchar(20),
    last_name_norm   varchar(100),
    first_name_norm  varchar(100),
    middle_name_norm varchar(100),
    birth_date       date,
    reason           varchar(500) NOT NULL,
    added_by         uuid         NOT NULL,
    created_at       timestamptz  NOT NULL DEFAULT now(),
    expires_at       timestamptz,
    removed_at       timestamptz,
    removed_by       uuid,
    -- ключ поиска: телефон или фамилия + имя + дата рождения
    CHECK (phone IS NOT NULL
        OR (last_name_norm IS NOT NULL AND first_name_norm IS NOT NULL AND birth_date IS NOT NULL))
);

CREATE INDEX idx_blacklist_phone ON blacklist_entries (phone) WHERE removed_at IS NULL;
CREATE INDEX idx_blacklist_names ON blacklist_entries (last_name_norm, first_name_norm, birth_date)
    WHERE removed_at IS NULL;
