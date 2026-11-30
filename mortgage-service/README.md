# mortgage-service — сервис ипотеки

Спецификация: `INSTRUCTION.md` (§5 расчётное ядро, §9 API калькулятора/сценариев), `MICROLOANS.md` не применим.

- Порт 8095, context path `/mortgage`, снаружи — только через nginx.
- Хранилища: MongoDB (расчёты, сценарии) + Redis (кэш, rate limit, идемпотентность).
- RabbitMQ — потребление/публикация доменных событий (смена ставки и т. п.).
- Swagger UI: http://localhost:8080/mortgage/swagger-ui.html

Статус: каркас. Логика переносится из модулей `backend/calculator`, `backend/calc`, `backend/scenario`, `backend/offer`.