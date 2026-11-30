-- V3: чёрный список вынесен в отдельный сервис blacklist-service со своей базой (BLACKLIST.md).
-- Скоринг проверяет человека синхронным вызовом POST /blacklist/internal/v1/checks.
-- Перенести старые записи до обновления — BLACKLIST.md §9.
DROP TABLE blacklist_entries;
