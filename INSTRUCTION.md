# INSTRUCTION.md — архитектура и правила разработки

Документ для разработчиков и ИИ-агентов. **Прочитай целиком перед любым изменением.**
Если решение меняется, обнови этот файл в том же PR.

## 1. Продукт

**ООО «Тмыв денег»** — внешнее название сервиса. Репозиторий: `Ratila1/mortgage-planner`.
Код живёт в пакете `dev.nosurprise` (историческое имя; переименование — отдельная задача, не делать попутно).

Люди берут ипотеку на 25 лет и не понимают, сколько переплатят и что будет при росте ставки.
Сервис честно и быстро показывает: платёж, переплату, полный график, эффект досрочных погашений.

Принципы:
1. **Честность цифр.** Деньги только `BigDecimal`, округление всегда явное. Результат сверяется с банковским калькулятором.
2. **Скорость.** Расчёт на 30 лет — миллисекунды, без обращений к БД внутри расчётного ядра.
3. **Простота и явные границы.** Целевая карта — 6 сервисов: `api-gateway`, `auth`, `user`, `loan`, `mortgage`, `notification`.
   Сейчас реализованы gateway/auth/user, а `loan`/`mortgage`/`notification` живут в контейнере `core` (бывший `backend`).
   Каждый сервис владеет своими данными; общение — internal REST или события. Без K8s, mesh и общих таблиц.

## 2. Стек

| Что | Версия / выбор |
|---|---|
| Язык | Java 25, виртуальные потоки (`spring.threads.virtual.enabled=true`) |
| Фреймворк | Spring Boot 4.0.9 (Spring Framework 7, Jackson 3), Gradle Groovy DSL |
| Безопасность | Spring Security, RS256/JWKS (Nimbus), Spring Cloud Gateway (edge), OAuth2 client в auth-service |
| Данные | PostgreSQL (+Flyway, отдельная БД на сервис), MongoDB, Redis |
| Очередь | RabbitMQ (Spring AMQP) |
| Почта | JavaMailSender; локально Mailpit |
| Фронт | React 19 + Vite + TypeScript, Tailwind CSS 4, React Router 7, Recharts; тесты vitest |
| Инфра | Docker Compose, nginx как единая точка входа, Cloudflare Tunnel (опционально) |
| CI | GitHub Actions: core, api-gateway, auth, user, sms, frontend, Testcontainers, e2e-smoke, Docker build, branch policy |

## 3. Архитектура

```mermaid
flowchart LR
  U[Браузер] -->|:8080| N[nginx + статика React]
  N -->|/api /oauth2 /login/oauth2| G[api-gateway :8080]
  G -->|/api/auth /oauth2| A[auth-service :8081]
  G -->|/api/me, /api/admin/users| US[user-service :8082]
  G -->|остальные /api| C[core :8080]
  A -->|internal REST| US
  C -->|internal REST| US
  A --> RD[(Redis)]
  US --> PGu[(PostgreSQL nosurprise_user)]
  C --> PGc[(PostgreSQL nosurprise_core)]
  C --> MG[(MongoDB)]
  A -->|mail.requested| MQ{{RabbitMQ}}
  US -->|user.*| MQ
  C -->|события| MQ
  MQ -->|consume| A
  MQ -->|consume| C
  C --> SMTP[SMTP / Mailpit]
```

**Один хост.** Фронт и все API доступны по одному адресу (`http://localhost:8080` или туннель Cloudflare).
Сервисы наружу порты не публикуют, весь трафик идёт через nginx и gateway. Поэтому нет CORS, а refresh-токен
лежит в httpOnly-cookie. **Правило маршрутов:** публичный путь объявляется в `spring.cloud.gateway.server.webflux.routes`
(api-gateway); nginx проксирует `/api`, `/oauth2`, `/login/oauth2` целиком в gateway. Отдельно добавлять путь
в nginx больше не нужно; `/internal/**` и `/api/internal/**` закрыты и в nginx (`deny all`), и в gateway (404).

**Границы.** `gateway` не знает бизнес-логики; `auth → user` только через internal REST;
`core → user` только через internal REST; `user` не зависит от `auth` и `core`; `auth` не зависит от `core`.
Доступ к данным — только через публичный service-API своего сервиса, не через чужие репозитории/БД.

**Внутренний контур.** `/internal/v1/**` (User) и `/api/internal/**` (core) доступны только из docker-сети,
аутентификация — `X-Service-Token` (constant-time compare) + `X-Caller-Service` для аудита.

## 4. Структура

```
api-gateway/src/main/java/dev/nosurprise/gateway/
  config/   SecurityConfig (JWT/JWKS), маршруты — в application.yml
  filter/   InternalPathBlockFilter (404 для /internal), IdentityHeadersFilter (X-User-Id и др.)
  error/    GatewayErrorHandler (502/503/504 ProblemDetail), ProblemJson
auth-service/src/main/java/dev/nosurprise/auth/
  service/  TokenService (RS256), JwtKeyProvider, RefreshToken*, AuthService, RegisterService, VerificationService, LoginLinkService
  client/   UserClient (WebClient, X-Service-Token, retry + circuit breaker)
  web/      AuthController, JwksController, OAuthProvidersController, OAuth2 success handler
  event/    UserEventConsumer (auth.user-events.q), UserEventMessage
  ratelimit/ RateLimiter, RateLimitFilter (fail-closed)
user-service/src/main/java/dev/nosurprise/
  identity/  users/user_roles, credentials (bcrypt), bootstrap ADMIN, /api/me
  profile/   customer_profile, телефон, подтверждение SMS, события user.phone.changed
  kyc/       kyc_documents (bytea), retention purge
  admin/     /api/admin/users: список/карточка/block/unblock
  internal/  /internal/v1/** для auth/core/sms
  common/    ProblemDetail, outbox, smsclient, Clock
backend/src/main/java/dev/nosurprise/          # core
  calculator/     чистое расчётное ядро (без Spring, БД и IO)
  calc/           расчёт + кэш + rate limit
  offer/          банковские предложения + кэш
  scenario/       сохранённые сценарии, сравнение, пересчёт
  notification/   уведомления + consumer-ы очередей
  pdf/            генерация PDF-графика
  loan/           микрозаймы: типы, заявки, договоры, подпись, кредитная история (Mongo)
  userclient/     WebClient к internal API User (профиль, KYC, статус, email)
  smsclient/      HTTP-клиент sms-verification-service + service JWT
  internal/       POST /api/internal/verifications/{id}/complete (для SMS)
backend/src/main/resources/db/migration/       Flyway core: V{N}__описание.sql
user-service/src/main/resources/db/migration/  Flyway User: V1 (users/профиль/KYC/outbox)
```

Правила зависимостей (нарушать нельзя):
- `calculator` не зависит ни от чего, кроме `common.Money`. Никаких аннотаций Spring.
- Слои внутри модуля: `web (controller, dto)` → `service` → `repository`. Контроллер не ходит в репозиторий.
- JPA-сущности и Mongo-документы не возвращаются из контроллеров, только DTO (`record`).
- Микрозаймы: `loan` использует `userclient` (никогда не читает БД User), `notification` читает заявку через `LoanApplicationService`.
  Правила модулей микрозаймов (outbox вместо `AFTER_COMMIT`, кредитная история) — в `MICROLOANS.md`.

## 5. Расчётное ядро (`calculator`)

### Входные данные
`price`, `downPayment`, `termMonths` (1..360), `annualRate` (проценты годовых, 0..100),
`type` = `ANNUITY | DIFFERENTIATED`, список досрочных погашений.
`loanAmount = price − downPayment` (должно быть > 0, `downPayment ≥ 0`, `downPayment < price`).

### Формулы
- Месячная ставка `r = annualRate / 100 / 12`.
- **Аннуитет:** `payment = S·r / (1 − (1+r)^(−n))`; при `r = 0` → `S / n`.
- **Дифференцированный:** основной долг в месяц `S / n`, проценты `остаток · r`, платёж = долг + проценты.
- Проценты каждого месяца округляются до копеек (`HALF_UP`) и входят в график уже округлёнными.
- Последний платёж корректируется так, чтобы остаток стал ровно `0.00`.
- Промежуточные вычисления идут в `Money.MC`, наружу отдаётся `Money.round` (scale 2, `HALF_UP`).
- **Переплата = сумма начисленных процентов** (не «сумма платежей минус цена жилья»).

### Досрочные погашения
- Разовое: `{type: ONE_TIME, month, amount}`.
- Регулярное: `{type: REGULAR, startMonth, everyMonths, amount, untilMonth?}`.
- Режим (на каждое погашение): `REDUCE_TERM` (платёж остаётся, срок сокращается) или `REDUCE_PAYMENT` (срок остаётся, платёж пересчитывается).
- Погашение применяется **после** очередного планового платежа того же месяца. Сумма ограничивается текущим остатком.
- Аннуитет + `REDUCE_PAYMENT`: платёж пересчитывается на оставшийся срок. Дифференцированный + `REDUCE_PAYMENT`: пересчитывается основной долг `остаток / оставшиеся_месяцы`.
- Результат считает «сэкономили»: сравнение с расчётом без досрочных (на сколько меньше переплата и месяцев).

### Строка графика
`month, date?, payment, principal, interest, earlyRepayment, balance`. Все суммы в JSON — **строки** (`"88848.79"`), чтобы не терять точность на фронте.

### Эталоны для тестов
Кредит 1 000 000, 12 % годовых, 12 месяцев:
- аннуитет: платёж `88848.79`;
- дифференцированный: первый платёж `93333.33` (83333.33 долг + 10000.00 проценты).
  Остальные эталоны сверять с любым банковским калькулятором с допуском ±0.01 на платёж. Обязательно покрыть: ставка 0, срок 1 месяц, погашение больше остатка, регулярные погашения до конца срока, оба режима для обоих типов.

## 6. Данные

### 6.1 PostgreSQL (Flyway, `ddl-auto: validate`)
Миграции только вперёд, применённые миграции не править. Имя: `V{N}__snake_case.sql`.
**У каждого сервиса своя БД на общем инстансе PostgreSQL; FK между БД нет.**

`nosurprise_user` (user-service, V1):

| Таблица | Ключевые поля |
|---|---|
| `users` | id, email (unique), password_hash (null для OAuth), email_verified, provider, provider_id, created_at, blocked |
| `user_roles` | user_id (FK), role (`USER`, `ADMIN`) |
| `customer_profile` | user_id (PK/FK), ФИО, phone, phone_verified_at, monthly_income, birth_date, sex, country, city, version |
| `kyc_documents` | id, user_id (FK), type, content bytea, content_type, size_bytes, sha256, uploaded_at, deleted_at |
| `outbox_events` | user.blocked/unblocked/roles.changed/phone.changed |

`nosurprise_core` (core):

| Таблица | Ключевые поля |
|---|---|
| `bank_offers` | id, bank_name, rate numeric(5,2), min_down_payment_percent, max_term_months, active, updated_at, version |
| `saved_scenarios` | id, user_id (логическая ссылка, без FK), name, params jsonb, summary jsonb, calc_id, offer_id, created_at, updated_at |
| `notifications` | id, user_id (логическая ссылка), type, payload jsonb, read, created_at |
| `loan_*` | типы, заявки (со снимком заявителя и логическим kyc_document_id), журнал, документы, подписи |
| `outbox_events`, `processed_events` | transactional outbox и идемпотентность consumer-ов |

`users`, `user_roles`, `customer_profile`, `kyc_documents` удалены из core миграцией `V21__drop_user_tables.sql`;
`user_id` и `kyc_document_id` остаются логическими ссылками, валидность проверяет User при подаче заявки.

Демо-данные банков (вымышленные) кладутся в отдельную миграцию `V{N}__seed_offers.sql`.
Первый ADMIN создаётся user-service при старте из `APP_ADMIN_EMAIL` / `APP_ADMIN_PASSWORD` (пароли в миграциях не хранить).
Демо-сид разбит: `user-service` — 50 пользователей/роли/профили/KYC, core — офферы, сценарии, заявки, уведомления;
UUID детерминированные (`md5('seed-user-N')`, `md5('seed-kyc-N')`).

### 6.2 MongoDB
Коллекция `calculations`: один документ на расчёт.
```
_id, paramsHash, userId?, params{...}, summary{monthlyPayment, overpayment, totalPaid, termMonths, saved?},
schedule[{month, payment, principal, interest, earlyRepayment, balance}], createdAt, expireAt?
```
- Индексы: `paramsHash`; `(userId, createdAt desc)` — это и есть «история расчётов».
- Анонимные расчёты получают `expireAt = now + 7 дней` (TTL-индекс), расчёты пользователя живут бессрочно.
- Деньги хранить как `Decimal128`: `spring.data.mongodb.representation.big-decimal=decimal128` (по умолчанию BigDecimal уходит строкой).

### 6.3 Redis
Redis — общий инстанс; ключи разделены по префиксам сервисов (`auth:`, `loginlink:`, `phone-`, `sign-`, `calc:`, `offers:`, `ratelimit:`).

| Ключ | Кто | Значение | TTL |
|---|---|---|---|
| `refresh:{userId}:{sha256(token)}` | auth | JSON `{createdAt, issuedIp, roles, emailVerified, provider}` | 30 дн |
| `verify:{token}` | auth | userId для подтверждения почты | 24 ч |
| `loginlink:{sha256(token)}` | auth | userId magic link | 10 мин |
| `loginlink:rate:{email}` | auth | счётчик magic link на email (3/10 мин) | 10 мин |
| `auth:blocked:{userId}` | auth | флаг блокировки, ставится событием `user.blocked` | 30 дн |
| `auth:processed:{eventId}` | auth | идемпотентность consumer-а user.* | 7 дн |
| `auth:session:*` | auth | Spring Session для OAuth2-сессии | 30 мин |
| `ratelimit:auth-*:{ip}` | auth | счётчики auth-эндпоинтов (fail-closed) | 60 с |
| `phone-sms-id:`, `phone-code-phone:`, `phone-otp-cooldown:`, `phone-verification:` | user | привязка SMS-кода к телефону | 5 мин / 60 с |
| `sign-sms-id:`, `sign-sms-sha:`, `sign-otp:cooldown:` | core | привязка кода к подписи договора | 5 мин / 60 с |
| `calc:{ownerScope}:{paramsHash}` | core | calcId | 1 ч |
| `offers:all` | core | активные предложения (JSON) | 5 мин, сбрасывается при изменении |
| `ratelimit:calc:{ip или userId}` | core | счётчик окна (fail-open) | 60 с |

Хэш параметров считается от канонического вида: `BigDecimal` в `stripTrailingZeros().toPlainString()`, досрочные погашения в отсортированном порядке.
Rate limit `/api/calc`: аноним 30 запросов/мин на IP, пользователь 120/мин, ответ `429` + `Retry-After`.
Auth rate limit — **fail-closed**: при недоступном Redis `503 RATE_LIMIT_UNAVAILABLE`.

## 7. Безопасность

- **Edge.** Gateway проверяет access-токен (подпись RS256, `exp`, `iss=nosurprise-auth`, `aud=nosurprise-api`,
  clock skew 60 с), удаляет входящие `X-User-Id`/`X-User-Roles`/`X-Service-Token`/`X-Request-Id` и ставит
  свои `X-User-Id`/`X-User-Roles`/`X-Request-Id`. Публичные пути: `/api/auth/**`, `/api/calc/**`, `/api/offers`,
  `GET /api/loan-types`, `POST /api/loans/quote`, `/oauth2/**`, `/login/oauth2/**`, `/actuator/health/**`.
  `/api/admin/**` — `ROLE_ADMIN`, остальное — аутентификация. Невалидный Bearer на публичном пути → 401.
  Если JWKS недоступен и ключи не закэшированы → 503 `DEPENDENCY_UNAVAILABLE` (не 401).
- **JWT access:** RS256 с `kid`, `iss`, `aud`, `jti`, `roles`, TTL 15 мин; выпускает только auth-service.
  Приватный ключ не покидает auth-service; JWKS — `GET /api/auth/.well-known/jwks.json`. Сервисы проверяют
  токен повторно (defense in depth); authorization всегда по `sub`, `X-User-Id` только сверяется.
- **Ключи:** `JWT_KEY_DIR` (docker volume `jwtkeys`), PEM `JWT_PRIVATE_KEY_FILE`/`JWT_PUBLIC_KEY_FILE` для прода;
  в dev генерируются RSA-2048 при старте (`JWT_ALLOW_GENERATED_KEYS`). `kid` = первые 16 символов base64url(SHA-256(DER)).
  Потеря volume инвалидирует все сессии.
- **Refresh:** случайный opaque-токен (не JWT), в Redis только его SHA-256. Cookie `refresh_token`:
  httpOnly, `SameSite=Lax`, `Path=/api/auth`, `Secure` при https; ротация через GETDEL при каждом `/refresh`.
  `Secure` появляется за прокси: nginx пробрасывает `X-Forwarded-Proto`, gateway доверяет X-Forwarded-* только
  от nginx (`spring.cloud.gateway.server.webflux.trusted-proxies`, env `TRUSTED_PROXIES`, по умолчанию docker-подсеть).
  `/refresh` не ходит в User: роли/emailVerified/provider — снимок в метаданных; блокировка приходит событием
  `user.blocked` (удаление refresh + флаг `auth:blocked`), смена ролей удаляет refresh (повторный вход).
- **Пароли:** bcrypt (`DelegatingPasswordEncoder`) только в user-service; Auth передаёт пароль только по
  internal-контуру. Вход до подтверждения почты → 403 `EMAIL_NOT_VERIFIED`; блокировка → 403 `USER_BLOCKED`.
- **OAuth2:** Google и GitHub в auth-service, профиль `oauth`, redirect URI `{APP_BASE_URL}/login/oauth2/code/{google|github}`.
  Сессии — Spring Session Redis (`auth:session`), чтобы реплики были взаимозаменяемы. Успешный вход выдаёт refresh-cookie.
- **Внутренний контур:** `/internal/v1/**` (User) и `/api/internal/**` (core) — только docker-сеть, `X-Service-Token`
  (constant-time compare) + `X-Caller-Service`; nginx и gateway их не маршрутизируют. Тела internal-запросов
  (пароль, профиль, KYC) не логируются.
- Секреты только через переменные окружения. В репозиторий не коммитить `.env`, ключи, токены.
- Cloudflare/nginx ставят `X-Forwarded-*`; Spring настроен `forward-headers-strategy: framework`. IP клиента для rate limit — из `getRemoteAddr()`.
- `JWT_SECRET` больше не используется для access-токенов: это legacy-секрет service-JWT для sms-verification-service
  (core/user используют `SMS_CLIENT_SERVICE_JWT_SECRET` с fallback на `JWT_SECRET`). Отдельная задача — перевести SMS на `X-Service-Token`.

## 8. RabbitMQ

Один topic-exchange `domain.events`; все сообщения — JSON-`record` с `eventId` (UUID) и `occurredAt`.

| Routing key | Producer | Consumer (очередь) |
|---|---|---|
| `user.blocked` | user | auth (`auth.user-events.q`), sms (`telegram.user-sync.q`) |
| `user.unblocked` | user | auth (`auth.user-events.q`) |
| `user.roles.changed` | user | auth (`auth.user-events.q`) |
| `user.phone.changed` | user | sms (`telegram.user-sync.q`) |
| `mail.requested` | auth | core (`mail.send.q` → JavaMailSender) |
| `offer.rate.changed` | core | `scenario.recalc.q` → пересчёт затронутых сценариев |
| `scenario.recalculated` | core | `notification.q` → запись в `notifications` + письмо |
| `export.pdf.requested` | core | `export.pdf.q` |
| `verification.requested` | core | `telegram.verification.q` в sms |
| `loan.*` | core | `loan.notifications.q`, scoring, signing |
| `verification.sent/completed`, `telegram.linked/unlinked` | sms | core (аудит/журнал) |

Правила:
- **User публикует только через outbox** (`user.*`): событие пишется в той же транзакции, что и данные,
  relay отправляет с publisher confirm (at-least-once). Auth не имеет БД и публикует `mail.requested` с confirm;
  если публикация письма не удалась, регистрация всё равно возвращает 202 (письмо можно запросить повторно).
- Остальные события core публикуются **после коммита** (`@TransactionalEventListener(AFTER_COMMIT)`).
- Consumer-ы **идемпотентны**: auth — `auth:processed:{eventId}` (7 дней), sms — свой guard, core — `processed_events`
  или Redis-guard; повторная доставка не создаёт дубль.
- Каждая очередь имеет DLQ: `x-dead-letter-exchange = domain.events.dlx`, очередь `<имя>.dlq`. Ретраи: 3 попытки
  с паузой 1с/2с/4с через `spring.rabbitmq.listener.simple.retry`, затем сообщение уходит в DLQ.
- **Затронутые сценарии** = `saved_scenarios.offer_id = offerId` события. Пересчёт идёт с новой ставкой,
  в уведомлении показываем «было → стало» (платёж и переплата).

## 9. HTTP API (контракт, первая версия)

Ошибки — RFC 7807 (`ProblemDetail`) с полем `code`. Время — UTC, `Instant`. Деньги — строки.
Публичные пути объявляются в gateway (§3); фронтенд не меняется, контракт 1:1.

```
POST /api/auth/register                202; email + пароль → письмо с подтверждением
POST /api/auth/verify-email/resend     202; повторное письмо существующему неподтверждённому
POST /api/auth/verify-email            {token} → 200 + accessToken + refresh-cookie
POST /api/auth/login-link              202; magic link на email
POST /api/auth/login-link/consume      {token} → 200 + сессия
POST /api/auth/login                   → access в теле, refresh в cookie
POST /api/auth/refresh                 ротация refresh
POST /api/auth/logout                  204, идемпотентно
GET  /api/auth/oauth/providers         список google/github по активному профилю
GET  /api/auth/.well-known/jwks.json   публичный JWKS (RS256)
GET  /oauth2/authorization/{google|github}, GET /login/oauth2/code/{provider}

GET  /api/me                           {id, email, emailVerified, roles}
GET/PUT /api/me/profile                профиль клиента (204, если не заполнен)
POST /api/me/phone/verification[/confirm]  SMS-код телефона
POST/GET /api/me/kyc/passport          загрузка/статус фото паспорта (multipart 5 МБ)
GET/POST /api/admin/users[/{id}], /{id}/block|unblock   ADMIN; кредитная история — в core/loan

Внутренний контур (не через gateway, только X-Service-Token):
  auth → user:  POST /internal/v1/users/local, /credentials/verify, /users/oauth,
                GET /internal/v1/users/{id}, /status, /by-email, /email,
                POST /internal/v1/users/{id}/email-verified
  core → user:  GET/PUT /internal/v1/users/{id}/profile, GET /kyc/latest, /kyc/{documentId},
                POST /internal/v1/kyc/purge
  sms → user:   GET /internal/v1/users/by-phone (409 AMBIGUOUS_PHONE)
  sms → core:   POST /api/internal/verifications/{id}/complete
```

`POST /api/calc`, `GET /api/calc/{calcId}`, `POST /api/calc/stress`, сценарии, офферы и уведомления
обслуживает core (маршруты gateway: `/api/calc/**`, `/api/scenarios/**`, `/api/offers`, `/api/notifications/**`).
GET    /api/scenarios                 свои сценарии
POST   /api/scenarios                 {name, params, offerId?} — считает и сохраняет
DELETE /api/scenarios/{id}
GET    /api/scenarios/compare?ids=1,2,3   2–3 сценария рядом (проверка владельца)
GET    /api/notifications, POST /api/notifications/{id}/read

GET    /api/offers                    публично, из кэша
POST/PUT/DELETE /api/admin/offers[/{id}]   ADMIN; PUT со сменой ставки → событие
POST   /api/scenarios/{id}/export/pdf (★) → 202 +