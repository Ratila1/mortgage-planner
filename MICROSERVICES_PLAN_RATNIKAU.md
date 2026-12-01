# План миграции монолита на микросервисы (ветка microsevices-ratnikau)

Автор плана: Ratnikau. Дата: 2026-11-30.
Статус: обсуждение, не финал. Критика и открытые вопросы — в конце.

## 0. Что уже вынесено (не трогаем)

| Сервис | Директория | БД | Порт | Статус |
|---|---|---|---|---|
| credit-bureau | `credit-bureau/` | Postgres (своя) + Mongo read + Redis | 8091 | готов |
| credit-policy | `credit-policy/` | Postgres (своя) | 8092 | готов |
| sms-verification-service | `sms-verification-service/` | Postgres (schema sms) + Redis | 8091 | готов |

Эти три — образец для новых: отдельный `build.gradle`, `Dockerfile`, `settings.gradle`, свой пакет `dev.nosurprise.*`, порт, context-path, Swagger, Testcontainers.

## 1. Что выносим сейчас (зона ответственности Ratnikau)

| Сервис | Директория (создана) | Порт | Context path | БД по дизайну |
|---|---|---|---|---|
| notification-service | `notification-service/` | 8093 | `/notification` | Postgres |
| pdf-service | `pdf-service/` | 8094 | `/pdf` | Mongo (GridFS) |
| mortgage-service | `mortgage-service/` | 8095 | `/mortgage` | Mongo + Redis |

Остальные (auth, user-service, loan) — чужая зона, но их контракты влияют на наши.

## 2. Соответствие модулей монолита → сервисы

Источник: модули бывшего монолита, перенесённые в `loan-service/`, `mortgage-service/`, `notification-service/`, `pdf-service/`.

| Модуль монолита | Куда уходит | Комментарий |
|---|---|---|
| `calculator/` (чистое ядро) | `mortgage-service` (как библиотека/модуль) | см. §3 |
| `calc/` (REST + Mongo + Redis-кэш) | `mortgage-service` | расчёт ипотеки |
| `scenario/` | `mortgage-service` | сохранённые сценарии, сравнение, пересчёт |
| `offer/` | `mortgage-service` (или отдельно?) | банковские предложения; нужны для пересчёта сценариев |
| `notification/` (БД + consumer-ы) | `notification-service` | уведомления, mail consumer, loan notifications |
| `pdf/` (генерация) | `pdf-service` | генерация и хранение PDF |
| `auth/` | auth-service (чужая зона) | JWT, refresh, OAuth, OTP |
| `user/` | user-service (чужая зона) | пользователи, роли, `/api/me` |
| `customer/`, `loan/` | loan-service (чужая зона) | микрозаймы |
| `common/` (Money, ошибки, Clock) | общая библиотека `common-lib` | шарится между всеми сервисами |
| `common/outbox/` | в каждый сервис, где нужна outbox-гарантия | сейчас только loan |

## 3. Вопрос про калькулятор и loan (главный открытый вопрос)

**Факты по коду:**

- `loan/` (микрозаймы) использует свой `LoanQuoteCalculator` (простые проценты + модификатор), а не `MortgageCalculator`. См. `MICROLOANS.md §3.2, §7.5`.
- `MortgageCalculator` (аннуитет/дифференцированный, досрочные) используется только в `calc/` и `scenario/` (ипотека).
- Зависимости по `INSTRUCTION.md §4`: `scenario → calculator, offer`; `calc → calculator`. `loan` от `calculator` не зависит.

**Вывод:**

1. **loan не зависит от калькулятора ипотеки.** Выносить калькулятор отдельным сервисом не нужно.
2. **Калькулятор ипотеки — чистая функция, без IO и БД.** Делать из неё микросервис — оверхед (сетевой вызов на каждый расчёт, потеря миллисекундной скорости, которую требует INSTRUCTION §1). Правильнее: оставить как библиотеку `calculator` (pure Java, без Spring) и подключать её как зависимость в `mortgage-service`. При необходимости — опубликовать как внутренний jar `dev.nosurprise:calculator`.
3. Если позже понадобится «калькулятор как сервис» (например, для фронта без бэкенда) — можно обернуть библиотеку в тонкий HTTP-адаптер внутри `mortgage-service`, не вынося ядро.

**Рекомендация:** не создавать сервис `calculator`. Держать в `mortgage-service` модулем `calculator/`.

## 4. Целевая архитектура (после миграции)

```
Browser -> nginx (8080)
  /api/*            -> api-gateway? (см. §9)
  /mortgage/*       -> mortgage-service (8095)
  /notification/*   -> notification-service (8093)
  /pdf/*            -> pdf-service (8094)
  /credit-bureau/*  -> credit-bureau (8091)
  /credit-policy/*  -> credit-policy (8092)
  /api/v1/sms/*     -> sms-verification-service (8091)
```

Общие инфраструктурные зависимости: Postgres (несколько БД в одном кластере), Mongo, Redis, RabbitMQ.

Аутентификация: все сервисы валидируют один и тот же access JWT (HS256, секрет `JWT_SECRET`), как сейчас монолит. Service-to-service — отдельный токен/секрет (образец: `SERVICE_TOKEN`, `SMS_CLIENT_SERVICE_JWT_SECRET`).

## 5. Порядок выделения (фазы)

Рекомендуемый порядок (от простого к сложному):

### Фаза A. pdf-service (первым)
Причины: чёткая граница (GridFS + метаданные), асинхронный потребитель, минимальные зависимости (только Mongo). Вызовы из loan/mortgage — по `pdfId`/`applicationId`.
Шаги:
1. Перенести модуль pdf в `pdf-service`, сохранить генерацию (OpenPDF) и GridFS.
2. Определить контракт: `POST /pdf/api/v1/documents` (metadata + файл/генерация), `GET /pdf/api/v1/documents/{id}` (stream), `GET /pdf/api/v1/documents?ownerType=&ownerId=`.
3. В монолите/loan-service заменить прямой GridFS на HTTP-вызов; оставить fallback-чтение старых файлов (миграция данных).
4. Миграция данных: скопировать GridFS-бакет монолита в Mongo pdf-service (тот же кластер — можно просто переключить коллекцию).

### Фаза B. notification-service
Причины: зависит от событий и mail-пайплайна; нужен после того, как события стабилизированы.
Шаги:
1. Перенести модуль notification (таблица `notifications`, consumer-ы `mail.send.q`, `notification.offer-rate-changed.q`, `notification.q`).
2. Вынести отправку писем (JavaMailSender + Mailpit) сюда.
3. Контракт: `GET /notification/api/notifications` (свои), `POST .../read`; внутренний `POST /notification/api/internal/mail` (или через RabbitMQ `mail.requested`).
4. Идемпотентность consumer-ов — в Redis (или Postgres, см. критика).
5. Монолит перестаёт иметь таблицу `notifications` и mail-consumer; события уходят в RabbitMQ как раньше.

### Фаза C. mortgage-service (последним из наших)
Причины: самый связанный: calc + scenario + offer + пересчёт + события + ownership через JWT.
Шаги:
1. Перенести `calculator/` (pure lib), `calc/`, `scenario/`, `offer/`.
2. Mongo-коллекции: `calculations`, `scenarios` (если переезжаем), `credit_history`? Нет, credit_history — loan.
3. Redis: кэш `calc:*`, `offers:all`, rate limit.
4. RabbitMQ: потребление `offer.rate.changed` (пересчёт сценариев), публикация `scenario.recalculated`.
5. Контракт: `/mortgage/api/calc`, `/mortgage/api/scenarios`, `/mortgage/api/offers`, `/mortgage/api/admin/offers`.
6. Миграция данных: calculations, saved_scenarios, bank_offers.

## 6. Контракты между сервисами

### 6.1 Синхронные (HTTP + JWT пользователя)
- Frontend/monolith → mortgage-service: расчёт, сценарии, офферы.
- loan-service → pdf-service: получить/сохранить PDF договора.
- admin UI → notification-service: список уведомлений (через frontend).

### 6.2 Асинхронные (RabbitMQ, topic-exchange `domain.events`)
Сохраняем существующие routing keys:
- `offer.rate.changed` (mortgage-service публикует → mortgage-service же потребляет для пересчёта; notification-service потребляет для писем)
- `scenario.recalculated` (mortgage-service публикует → notification-service потребляет)
- `mail.requested` (любой сервис публикует → notification-service потребляет)
- `export.pdf.requested` (mortgage/loan публикует → pdf-service потребляет)
- `loan.*` (loan-service публикует → notification-service потребляет)

Правило: публикация только после коммита (outbox там, где критично; `AFTER_COMMIT` для остальных — как сейчас).

### 6.3 Service-to-service
Образец: `sms-verification-service` + `SERVICE_TOKEN`. Новые сервисы принимают `X-Service-Token` или service JWT для внутренних эндпоинтов (`/internal/*`), закрытых снаружи nginx.

## 7. Данные и миграции

### 7.1 Базы
- `db-init` в docker-compose нужно расширить: добавить `nosurprise_notifications` (и при необходимости `nosurprise_mortgage`? mortgage на Mongo — нет PG). Сейчас создаёт `nosurprise_bureau`, `nosurprise_scoring`.
- Mortgage: коллекции `calculations`, `scenarios` (если переезжаем), `offers` (если переезжаем) в существующей Mongo БД `nosurprise` (или отдельная БД `nosurprise_mortgage` — лучше отдельная, чтобы не путать ownership).
- PDF: GridFS-бакет `pdfs` в Mongo.
- Notification: таблицы `notifications` (перенос из монолита), плюс `mail_templates` (новое).

### 7.2 Миграция данных (порядок)
1. Поднять новый сервис параллельно, он читает старые данные (read-only) или пустой.
2. Backfill: скрипт копирует данные из монолита в новый сервис.
3. Переключить запись (монолит перестаёт писать в старую таблицу/коллекцию).
4. Монолит читает через HTTP нового сервиса.
5. Удалить старый код и таблицы (в отдельном PR, после стабилизации).

### 7.3 Версионирование схем
Flyway для Postgres-сервисов (notification). Mongo — без миграций, версионирование через `schemaVersion` в документах (как `credit_history`).

## 8. Общая библиотека

Сейчас `common/` (Money, ErrorCode, Clock, ProblemDetail) живёт в монолите. Варианты:
- **A.** Вынести в отдельный модуль `common-lib` (Gradle multi-project или отдельный репозиторий) и подключать как зависимость.
- **B.** Дублировать минимально (Money, ErrorCode) в каждом сервисе.

Рекомендация: A, иначе расхождение форматов денег/ошибок между сервисами сломает контракт. Но multi-project Gradle усложняет Docker-сборку. Альтернатива: держать `common-lib` как отдельный gradle-проект с публикацией в локальный maven (`publishToMavenLocal`), сервисы зависят через `implementation 'dev.nosurprise:common-lib:...'`.

## 9. API gateway / маршрутизация

Варианты:
- **A.** Nginx как gateway: каждый сервис свой path-prefix (`/mortgage`, `/notification`, `/pdf`), frontend ходит напрямую.
- **B.** Монолит остаётся gateway и проксирует на сервисы (strangler fig).

Рекомендация для переходного периода: B (монолит как facade), чтобы frontend не менялся. Финально: A (nginx). Это снижает риск, но монолит становится bottleneck. Зафиксировать в плане миграции фронтенда.

## 10. Критика дизайна (что стоит пересмотреть)

1. **Mortgage service = только Mongo + Redis.** Но `scenarios` и `offers` сейчас реляционные: ownership (`user_id`), `@Version` (optimistic locking), уникальные индексы, FK на offer. В Mongo придётся переизобретать транзакции и версионирование. **Рекомендация:** mortgage-service = Postgres (scenarios, offers) + Mongo (calculations, кэш) + Redis. Либо осознанно принимаем Mongo-only и проектируем версионирование в документах (как `credit_history` с `lastEventId`). Решение за владельцем.

2. **Notification service = только Postgres.** Но идемпотентность consumer-ов сейчас в Redis (SET NX с TTL). Если убрать Redis, идемпотентность придётся делать в Postgres (`processed_events`), что надёжнее (переживает рестарт), но меняет семантику TTL. **Рекомендация:** Postgres + Redis, как у sms/credit-bureau.

3. **PDF service = только Mongo.** Ок для GridFS. Но метаданные (кто создал, когда, к чему привязан, sha256) и поиск «последний PDF сценария» лучше держать с индексом. Mongo с индексами справляется. Оставляем Mongo-only, но проектируем индексы `ownerType+ownerId+createdAt`.

4. **Auth и user-service разделены.** Логину нужен пользователь; каждая операция тянет межсервисный вызов. Возможно, лучше один `identity-service`. Но если политика компании — раздельно, то нужен чёткий контракт и кэш. Зафиксировать.

5. **Shared `common` без версионирования.** Если каждый сервис дублирует Money/ErrorCode, форматы разъедутся. Обязательно вынести в библиотеку (§8) до начала миграции.

6. **События `AFTER_COMMIT` vs outbox.** Сейчас только loan использует outbox. При выносе notification/pdf/mortgage, если сервис упадёт между коммитом и публикацией, потеряются уведомления/PDF. **Рекомендация:** для всех новых сервисов сразу использовать outbox (таблица + relay), а не `AFTER_COMMIT`. Это больше кода, но согласованность.

7. **Фронтенд.** Сейчас один nginx и один API base URL. При выносе сервисов фронт должен либо ходить в разные base URL, либо gateway. Решать до начала, иначе фронт сломается.

8. **Тесты.** Каждый новый сервис должен иметь unit + integration (Testcontainers) по образцу credit-policy/sms. Иначе регрессии при миграции не поймаем. Заложить время.

9. **Монолит как facade.** Если монолит проксирует запросы на сервисы, он остаётся SPOF и сложным. Финальная цель — nginx напрямую. Но переходный период неизбежен.

10. **Именование сервисов.** `notification` vs `notification-service`, `pdf` vs `pdf-service`, `mortgage` vs `mortgage-service`. Директории созданы как `*-service` для notification/pdf/mortgage, чтобы отличать от модулей монолита. Если команда предпочитает без суффикса — переименовать сейчас, пока нет кода.

## 11. Ответы владельца (зафиксированы) + оставшиеся вопросы

### Зафиксировано (ответы владельца)
1. **Mortgage service: только Mongo + Redis** (решение владельца). Обоснование «за Postgres» — см. §10.1. Если оставляем Mongo-only, обязательно реализуем версионирование документов и outbox в Mongo.
2. **Notification service: Postgres + Redis** — утверждено.
3. **PDF service: хранение + генерация** — утверждено. Переносим OpenPDF и шаблоны.
4. **Калькулятор ипотеки: библиотека внутри mortgage-service** — утверждено. Проверка по коду: `MortgageCalculator` используется только в `calc/` и `scenario/`; `loan/` использует свой `LoanQuoteCalculator`. Отдельный сервис не нужен.
5. **common-lib: пока не решено** — вопрос остаётся открытым (§8).

### Оставшиеся открытые вопросы
6. Порядок выделения: pdf → notification → mortgage (рекомендация) или другой?
7. Auth и user-service: оставляем раздельными или объединяем в identity-service?
8. Фронтенд: gateway через монолит (переход) или сразу nginx paths?
9. Нужно ли добавлять новые сервисы в docker-compose и db-init сейчас (каркас) или после реализации?
10. Какие сервисы из зоны Ratnikau реально пойдут в работу первыми и в каком спринте?
11. API Gateway: вариант A/B/C (§14)?

## 12. Чек-лист следующих шагов

- [x] Ветка `microsevices-ratnikau` от `dev`
- [x] Созданы каркасы `notification-service/`, `pdf-service/`, `mortgage-service/` (build.gradle, Dockerfile, settings.gradle, application.yml, Application class, README)
- [ ] Утвердить ответы на вопросы §11
- [ ] Создать `common-lib` (Money, ErrorCode, Clock, ProblemDetail) — до миграции
- [ ] Обновить `db-init` (добавить `nosurprise_notifications`)
- [ ] Добавить сервисы в `docker-compose.yml` (после готовности контрактов)
- [ ] Добавить nginx paths и vite proxy (после готовности)
- [ ] Фаза A: pdf-service
- [ ] Фаза B: notification-service
- [ ] Фаза C: mortgage-service
- [ ] Удалить перенесённый код из монолита (отдельным PR после стабилизации)

## 13. Критика плана (самокритика)

- План предполагает, что монолит останется координатором. Это замедляет финальную цель (полный микросервис), но снижает риск.
- Не учтена стоимость переноса тестов (237+ юнит + интеграционные). На каждый сервис нужен аналогичный набор.
- Не учтена наблюдаемость: распределённый трейсинг (OpenTelemetry) не упомянут; без него дебаг межсервисных вызовов болезнен. Рекомендую добавить.
- Не учтён versioning API (v1/v2) для межсервисных контрактов. Рекомендую фиксировать `/api/v1/...` сразу.
- План не описывает, как фронтенд узнаёт, какой сервис отвечает за какой path. Нужен gateway-контракт.

---
Конец плана. Обсуждаем.

## 14. API Gateway (ответ на вопрос владельца)

Варианты:

- **A. Nginx как gateway (финальный вариант).** Каждый сервис свой path-prefix (`/mortgage`, `/notification`, `/pdf`). Frontend ходит напрямую. Плюсы: нет SPOF-монолита, простой. Минусы: frontend должен знать base URL каждого сервиса; CORS/авторизация на каждом сервисе.
- **B. Монолит как facade (переходный).** Монолит проксирует запросы на сервисы. Плюсы: frontend не меняется, один base URL. Минусы: монолит остаётся SPOF и сложным, добавляется латентность.
- **C. Отдельный gateway-сервис (Spring Cloud Gateway / Kong).** Плюсы: централизованная авторизация, rate limit, трассировка. Минусы: ещё один сервис и инфраструктура.

Рекомендация: переходный период — **B** (монолит как facade), финал — **A** (nginx). Вариант C оправдан только при >10 сервисов и сложной маршрутизации. Сейчас сервисов 7–9, nginx справляется.

## 10.1. Обоснование «за Postgres» в mortgage-service (ответ на вопрос владельца)

Аргументы за Mongo-only (решение владельца):
- Расчёты уже в Mongo, сценарии по сути документы (params/summary как JSON), единый стек, меньше сервисов инфраструктуры.

Аргументы за добавление Postgres:
- `saved_scenarios`: ownership (`user_id`), `@Version` (optimistic locking при параллельных правках), FK на `offer_id`, уникальность, транзакции outbox в той же БД.
- `bank_offers`: версионирование, активность, транзакции при смене ставки.
- В Mongo версионирование и транзакции возможны, но потребуют ручной реализации (conditional update по `version`, Mongo-транзакции), что дублирует уже написанный код монолита.

Вывод: Mongo-only **возможен**, но цена — переизобретение реляционных гарантий. Если выбран Mongo-only, в плане фазы C нужно явно заложить: версионирование документов, outbox-коллекцию в Mongo, индексы для ownership. Иначе рекомендуется Postgres для scenarios/offers + Mongo для calculations.


## 15. Проверка access-токена после разделения (новое условие)

**Решение: вариант 1 — defense in depth.**

- Auth-service выпускает access-токен, подписанный асимметричным ключом (RS256/ES256). Приватный ключ только у auth-service.
- Auth-service публикует JWKS (`/.well-known/jwks.json`). Все сервисы и API Gateway получают публичные ключи оттуда и кэшируют их.
- API Gateway валидирует JWT, отсекает мусор и передаёт downstream `X-User-Id` (и, при необходимости, `X-User-Roles`).
- Сервисы **не доверяют только заголовку**: каждый сервис повторно валидирует JWT (подпись, exp, issuer, audience) и берёт `userId` из `sub` токена. `X-User-Id` используется только для сверки/логов, не как источник аутентификации.
- Gateway обязан **вырезать** входящий `X-User-Id`/`X-User-Roles` от клиента, чтобы их нельзя было подделать.
- Роли (`ROLE_USER`, `ROLE_ADMIN`) — в claim `roles`; сервисы проверяют их после валидации токена. Админские эндпоинты остаются в самих сервисах.

**Что это меняет в плане:**
- Вместо общего `JWT_SECRET` (HS256) для пользовательских токенов переходим на RS256/ES256 + JWKS.
- В `application.yml` каждого сервиса: `spring.security.oauth2.resourceserver.jwt.jwk-set-uri` (или issuer-uri).
- Нужен JWKS-контракт от auth-service: URL, формат, ротация ключей, `kid`.
- Локальная разработка: auth-service должен быть поднят, либо тестовый JWKS/публичный ключ в профиле `test`.
- Service-to-service вызовы — отдельная схема (client credentials или service token), не путать с пользовательским JWT.


### 15.1. Уточнения (зафиксировано)

- **Алгоритм:** RS256.
- **userId:** сервисы берут только из проверенного JWT (`sub`). `X-User-Id` от шлюза не используется как источник аутентификации, максимум для логов/сверки.
- **Отзыв:** короткий TTL access-токена (15 мин) + проверка статуса пользователя (`blocked`) через user-service/кэш для критичных действий. Denylist/token version не вводим на первом этапе.
- **Gateway:** вырезает клиентские `X-User-Id`/`X-User-Roles`, сам валидирует JWT и добавляет заголовки downstream.
- **Auth↔User:** auth-service при логине запрашивает пользователя/роли/blocked у user-service; user-service не зависит от auth.


## 16. Оставшиеся вопросы (подготовлены для обсуждения)

### Блокирующие (без ответов нельзя проектировать контракты)

1. **Service-to-service auth.** Ранее зафиксировали общий `JWT_SECRET`, но пользовательские токены теперь RS256/JWKS. Как аутентифицируются сервисы между собой: отдельный service-token, client credentials (OAuth2), mTLS? Нужен отдельный `audience`, чтобы service-token нельзя было использовать как пользовательский.
2. **Контракт auth ↔ user-service.** Какие эндпоинты нужны auth: поиск по email, по id, роли, `blocked`, `password_hash`? Кто хранит `password_hash` (предположительно user-service)? Формат ответа.
3. **JWKS-контракт от auth.** URL, `issuer`, `audience`, `kid`, ротация ключей, поведение при недоступности JWKS (fail closed?), тестовый JWKS для локальной разработки.
4. **Контракт API Gateway.** Точные path-prefix (`/mortgage`, `/notification`, `/pdf`), какие заголовки добавляет/вырезает, таймауты, retry, лимиты тела, как передаёт `Authorization`.
5. **Схема событий.** Точные payload-ы и владельцы схем для `offer.rate.changed`, `scenario.recalculated`, `loan.*`, `mail.requested`, `export.pdf.requested`. Нужен ли `schemaVersion`?
6. **PDF-контракт.** Формат `export.pdf.requested` (ownerType/ownerId, шаблон, данные или ссылка), ответ `pdf.ready` (`pdfId`, метаданные), идемпотентность, что делать при ошибке (DLQ, как узнаёт инициатор).
7. **Шаблоны PDF.** Где хранятся (classpath/Mongo), как версионируются, кто обновляет, отдельные шаблоны для микрозаймов и ипотеки, локализация.
8. **Notification-контракт получателей.** Точный endpoint user-service (пагинация, фильтры `active`/`emailVerified`), что делать при недоступности user-service (retry/DLQ), лимит на размер рассылки.
9. **Шаблоны писем.** Где хранятся (Postgres/Mongo/classpath), HTML или plain text, локализация, `From`, тема, вложения (PDF?).
10. **Имена БД и коллекций.** `nosurprise_mortgage` или общая `nosurprise`? Коллекции: `calculations`, `scenarios`, `offers`, `outbox_events`. Для notification — `nosurprise_notifications`. Подтвердить.

### Важные, но можно решить в ходе реализации

11. **Миграция данных mortgage.** `bank_offers` и `saved_scenarios` из Postgres в Mongo: сохранять ли исходные UUID? Нужен ли период dual-write или достаточно остановки записи на время backfill?
12. **Согласованность scenario ↔ offer.** Сценарий хранит `offer_id` и `calc_id`; что делать, если оффер деактивирован/удалён? Хранить снимок ставки в сценарии?
13. **Outbox в Mongo.** Интервал polling, размер батча, защита от параллельной обработки (`findOneAndUpdate`), max attempts, очистка старых записей, метрики.
14. **Redis в mortgage.** Ключи и TTL: `calc:{ownerScope}:{paramsHash}`, `offers:all`, rate limit. Подтвердить ownerScope (userId/anon).
15. **Blocked/роли.** 15-минутное окно устаревания роли/блокировки приемлемо? Для критичных действий — свежая проверка через user-service/кэш?
16. **Порядок реализации.** pdf → notification → mortgage? Или начать с mortgage, так как он самый связанный?
17. **common-lib.** Что ещё туда кладём (Clock, ProblemDetail-утилиты, события, DTO)? Политика версионирования и публикации в CI.
18. **CI/Docker.** Как собирать common-lib перед сервисами: `publishToMavenLocal` в CI, multi-stage Docker с копированием common-lib, или отдельный registry.
19. **Frontend.** Меняются ли пути/ cookies после появления gateway? Нужен ли переходный период с монолитом-facade?
20. **Тесты.** Нужны ли contract-тесты между сервисами (Pact/Spring Cloud Contract) или достаточно интеграционных Testcontainers?


## 17. Ответы на блокирующие вопросы (зафиксировано)

1. **Service-to-service auth:** отдельный service-token, один общий `SERVICE_TOKEN` на все сервисы. Заголовок `X-Service-Token`, внутренние эндпоинты `/api/internal/**` снаружи закрыты.
2. **JWKS:** стандартный URL `/.well-known/jwks.json`; фиксированные `issuer`/`audience`; ротация через `kid`.
3. **Схемы событий:** общие DTO в `common-lib` + `schemaVersion` в payload; владелец схемы — сервис-издатель.
4. **PDF:** асинхронно через RabbitMQ. Инициатор публикует `export.pdf.requested` (ownerType/ownerId, template, data); pdf-service генерирует, сохраняет в Mongo, публикует `pdf.ready` с `pdfId`; инициатор забирает файл по `pdfId`.
5. **Notification recipients:** пагинированный endpoint user-service `GET /api/internal/users?status=active&emailVerified=true&page=&size=`.

