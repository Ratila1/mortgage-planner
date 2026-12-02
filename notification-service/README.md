# notification-service — уведомления и email

Микросервис для хранения уведомлений пользователей и отправки email-писем.
PostgreSQL для хранения, Redis для идемпотентности, RabbitMQ для событий.

## Порт / Контекст
- Port: **8093**
- Context-path: **/notification**
- Swagger UI: `http://localhost:8093/notification/swagger-ui.html`
- Health: `http://localhost:8093/notification/actuator/health`

## Зависимости
- PostgreSQL (Flyway миграции)
- Redis (идемпотентность consumer-ов)
- RabbitMQ
- JavaMailSender (Mailpit для локала)
- common-lib (mavenLocal)

## Конфигурация (env)
| Переменная | Описание | По умолчанию |
|---|---|---|
| `NOTIFICATION_DB_URL` | JDBC URL PostgreSQL | `jdbc:postgresql://localhost:5432/nosurprise_notifications` |
| `NOTIFICATION_DB_USER` | Пользователь БД | `nosurprise` |
| `NOTIFICATION_DB_PASSWORD` | Пароль БД | `nosurprise` |
| `REDIS_HOST` | Хост Redis | `localhost` |
| `REDIS_PORT` | Порт Redis | `6379` |
| `REDIS_PASSWORD` | Пароль Redis | — |
| `RABBITMQ_HOST` | Хост RabbitMQ | `localhost` |
| `RABBITMQ_PORT` | Порт RabbitMQ | `5672` |
| `RABBITMQ_USER` | Пользователь | `guest` |
| `RABBITMQ_PASSWORD` | Пароль | `guest` |
| `MAIL_HOST` | SMTP хост | `localhost` |
| `MAIL_PORT` | SMTP порт | `1025` (Mailpit) |
| `MAIL_USER` | SMTP пользователь | — |
| `MAIL_PASSWORD` | SMTP пароль | — |
| `AUTH_JWKS_URI` | JWKS URI auth-сервиса | — |
| `AUTH_ISSUER` | Issuer JWT | — |
| `AUTH_AUDIENCE` | Audience JWT | `mortgage-planner` |
| `NOTIFICATION_SERVICE_TOKEN` | Сервис-ту-сервис токен | — |
| `USER_SERVICE_URL` | Base URL user-service | `http://localhost:8081` |

## События (RabbitMQ, exchange `domain.events`)

### Входящие
| Routing key | Очередь | DTO (common-lib) | Описание |
|---|---|---|---|
| `mail.requested` | `mail.requested.q` | `MailRequested` | Отправить email |
| `scenario.recalculated` | `scenario.recalculated.q` | `ScenarioRecalculated` | Пересчёт сценария → уведомление в ленте + email |
| `pdf.ready` | `pdf.ready.q` | `PdfReady` | PDF готов → уведомление в ленте + email |
| `loan.application.approved`, `loan.application.rejected`, `loan.application.signed`, `loan.application.expired`, `loan.application.repaid`, `loan.application.overdue` | `notification.loan.q` | Loan application event | Статус микрозайма → уведомление в ленте |

### Исходящие
| Routing key | DTO | Описание |
|---|---|---|
| `mail.requested` | `MailRequested` | Публикуется другими сервисами для отправки писем |

**Идемпотентность:** Redis ключи `mail:requested:{eventId}`, `scenario:recalculated:{eventId}`, `pdf:ready:{eventId}`, `loan:notification:{eventId}` с TTL 7 дней.

## REST API

### Пользовательские (JWT, `sub` = userId)
| Метод | Путь | Описание |
|---|---|---|
| `GET` | `/notification/api/notifications` | Лента уведомлений (пагинация) |
| `GET` | `/notification/api/notifications/unread-count` | Кол-во непрочитанных |
| `POST` | `/notification/api/notifications/{id}/read` | Пометить как прочитанное |

### Внутренние (X-Service-Token)
| Метод | Путь | Описание |
|---|---|---|
| `GET` | `/notification/api/internal/users?status=active&emailVerified=true&page=&size=` | Пагинированный список получателей для рассылок |

## Локальный запуск

```bash
# 1. Инфраструктура
docker run -d --name postgres -e POSTGRES_DB=nosurprise_notifications -e POSTGRES_USER=nosurprise -e POSTGRES_PASSWORD=nosurprise -p 5432:5432 postgres:16
docker run -d --name redis -p 6379:6379 redis:7
docker run -d --name rabbitmq -p 5672:5672 -p 15672:15672 rabbitmq:3-management
docker run -d --name mailpit -p 1025:1025 -p 8025:8025 axllent/mailpit

# 2. common-lib
cd common-lib && ./gradlew publishToMavenLocal

# 3. Запуск
cd notification-service && ./gradlew bootRun
```

## База данных (PostgreSQL, Flyway)
- Таблицы: `notifications` (индексы: `user_id+created_at DESC`, `event_id` unique), `mail_templates`
- Сид-шаблоны: `scenario.recalculated`, `offer.rate.changed`, `pdf.ready`, `loan.status.changed`

## Шаблоны email
Хранятся в таблице `mail_templates` (code, subject, body_template, locale). Плейсхолдеры `{{key}}` заменяются на значения из события.