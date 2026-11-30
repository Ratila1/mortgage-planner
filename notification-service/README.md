# notification-service — сервис уведомлений

Спецификация выносится из монолита: `INSTRUCTION.md` (§8 RabbitMQ, §9 API) и `MICROLOANS.md` (§3.9, §4.5).

- Порт 8093, context path `/notification`, снаружи — только через nginx.
- Своя БД `nosurprise_notifications` (Postgres), создаётся `db-init`.
- Redis — идемпотентность consumer-ов, кэш шаблонов.
- RabbitMQ — потребление доменных событий, публикация `mail.requested`.
- Swagger UI: http://localhost:8080/notification/swagger-ui.html

Статус: каркас. Логика переносится из модуля `backend/notification`.