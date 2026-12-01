# mortgage-service — расчёты, сценарии, офферы

Микросервис ипотечных расчётов: калькулятор (библиотека), сохранение расчётов, сценариев, банковских офферов.
MongoDB + Redis + RabbitMQ. Outbox pattern для надежной публикации событий.

## Порт / Контекст
- Port: **8095**
- Context-path: **/mortgage**
- Swagger UI: `http://localhost:8095/mortgage/swagger-ui.html`
- Health: `http://localhost:8095/mortgage/actuator/health`

## Зависимости
- MongoDB (коллекции: `calculations`, `scenarios`, `offers`, `outbox_events`)
- Redis (кэш расчётов, rate limit, идемпотентность)
- RabbitMQ
- common-lib (mavenLocal)

## Конфигурация (env)
| Переменная | Описание | По умолчанию |
|---|---|---|
| `MONGODB_URI` | URI MongoDB | `mongodb://localhost:27017/nosurprise` |
| `REDIS_HOST` | Хост Redis | `localhost` |
| `REDIS_PORT` | Порт Redis | `6379` |
| `REDIS_PASSWORD` | Пароль Redis | — |
| `RABBITMQ_HOST` | Хост RabbitMQ | `localhost` |
| `RABBITMQ_PORT` | Порт RabbitMQ | `5672` |
| `RABBITMQ_USER` | Пользователь | `guest` |
| `RABBITMQ_PASSWORD` | Пароль | `guest` |
| `AUTH_JWKS_URI` | JWKS URI auth-сервиса | — |
| `AUTH_ISSUER` | Issuer JWT | — |
| `AUTH_AUDIENCE` | Audience JWT | `mortgage-planner` |
| `MORTGAGE_SERVICE_TOKEN` | Сервис-ту-сервис токен | — |

## Калькулятор (библиотека `calculator/`)
Pure Java, без Spring. Основные классы:
- `MortgageCalculator` — статический `calculate(LoanParams)`, `stressTest()`
- `LoanParams` — amount, annualRate, years, paymentType, earlyRepayments
- `CalculationResult` — monthlyPayment, totalPayment, totalInterest, schedule, summary
- `PaymentType` — ANNUITY / DIFFERENTIATED
- `EarlyRepayment` — month, amount, type (REDUCE_TERM/REDUCE_PAYMENT), mode (ONE_TIME/RECURRING)
- Деньги: `BigDecimal`, SCALE=2, HALF_UP (§5 INSTRUCTION.md)

## MongoDB (БД `nosurprise`)
| Коллекция | Описание | Ключевые индексы |
|---|---|---|
| `calculations` | Расчёты ипотеки | `calcId` unique, `userId` |
| `scenarios` | Сценарии пользователей | `scenarioId` unique, `calcId`, `userId` |
| `offers` | Банковские офферы | `offerId` unique, `active` |
| `outbox_events` | Outbox события | `eventId` unique, `status+createdAt` |

## Outbox Pattern
- События сохраняются в `outbox_events` в той же транзакции, что и бизнес-данные.
- `OutboxRelay` (@Scheduled каждые 5с) публикует в RabbitMQ exchange `domain.events`.
- Статусы: `NEW` → `PUBLISHED` / `FAILED` (retry до 5 раз, затем DLQ).

## События (RabbitMQ, exchange `domain.events`)

### Входящие
| Routing key | Очередь | DTO | Описание |
|---|---|---|---|
| `offer.rate.changed` | `offer.rate.changed.q` | `OfferRateChanged` | Админ изменил ставку оффера → пересчёт сценариев |

### Исходящие
| Routing key | DTO | Описание |
|---|---|---|
| `scenario.recalculated` | `ScenarioRecalculated` | Сценарий пересчитан → notification-service |

**Идемпотентность consumer:** Redis `offer:rate:changed:{eventId}` TTL 7 дней.

## REST API

### Пользовательские (JWT, `sub` = userId)
| Метод | Путь | Описание |
|---|---|---|
| `POST` | `/mortgage/api/calc` | Создать расчёт (body: CalcRequest) |
| `GET` | `/mortgage/api/calc/{calcId}` | Получить расчёт |
| `POST` | `/mortgage/api/calc/{calcId}/stress` | Стресс-тест (rateDelta) |
| `GET` | `/mortgage/api/calc` | Список расчётов пользователя |
| `POST` | `/mortgage/api/scenarios/{calcId}` | Создать сценарий для расчёта |
| `GET` | `/mortgage/api/scenarios` | Список сценариев пользователя |
| `GET` | `/mortgage/api/scenarios/{scenarioId}` | Получить сценарий |
| `PUT` | `/mortgage/api/scenarios/{scenarioId}` | Обновить сценарий |
| `DELETE` | `/mortgage/api/scenarios/{scenarioId}` | Удалить сценарий |
| `GET` | `/mortgage/api/scenarios/compare?scenarioIds=` | Сравнение сценариев |

### Публичные
| Метод | Путь | Описание |
|---|---|---|
| `GET` | `/mortgage/api/offers` | Активные банковские офферы |

### Админские (JWT, role ADMIN)
| Метод | Путь | Описание |
|---|---|---|
| `GET` | `/mortgage/api/admin/offers` | Все офферы (пагинация) |
| `POST` | `/mortgage/api/admin/offers` | Создать оффер |
| `PUT` | `/mortgage/api/admin/offers/{offerId}` | Обновить оффер (публикует `offer.rate.changed` при смене ставки) |
| `DELETE` | `/mortgage/api/admin/offers/{offerId}` | Удалить оффер |

## Локальный запуск

```bash
# 1. Инфраструктура
docker run -d --name mongo -p 27017:27017 mongo:7
docker run -d --name redis -p 6379:6379 redis:7
docker run -d --name rabbitmq -p 5672:5672 -p 15672:15672 rabbitmq:3-management

# 2. common-lib
cd common-lib && ./gradlew publishToMavenLocal

# 3. Запуск
cd mortgage-service && ./gradlew bootRun
```

## Кэширование (Redis)
- `calc:{ownerScope}:{paramsHash}` — результат расчёта
- `offers:all` — список активных офферов
- Rate limit: `ratelimit:{userId}:{endpoint}`

## Ownership
- `userId` берётся из JWT `sub`. Чужие сценарии/расчёты → 404.
- `calcId` — ссылка внутри той же БД (MongoDB).

## Деньги
Только `BigDecimal`, в JSON — строки. Округление через `Money` (SCALE=2, HALF_UP).