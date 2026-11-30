# pdf-service — сервис хранения и генерации PDF

Спецификация: `INSTRUCTION.md` (§8, PDF-экспорт сценариев), `MICROLOANS.md` (§3.10, §4.8 GridFS).

- Порт 8094, context path `/pdf`, снаружи — только через nginx.
- Хранилище — MongoDB GridFS (коллекция/бакет `pdfs`), документы по микрозаймам и ипотекам.
- RabbitMQ — потребление событий генерации PDF.
- Swagger UI: http://localhost:8080/pdf/swagger-ui.html

Статус: каркас. Логика переносится из модуля `backend/pdf`.