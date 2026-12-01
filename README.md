<div align="center">

<img src="frontend/public/favicon.svg" width="88" alt="Логотип — домик на зелёном фоне с золотой дверью" />

# ООО «Тмыв денег» — ипотека без сюрпризов

**Честная цена ипотеки на 25 лет — за один экран, без логина и мелкого шрифта.**

Ежемесячный платёж · реальная переплата · полный график · досрочные погашения · стресс-тест ставки

[![CI](https://github.com/Ratila1/mortgage-planner/actions/workflows/ci.yml/badge.svg)](https://github.com/Ratila1/mortgage-planner/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-25-13603f?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.0.9-6DB33F?logo=springboot&logoColor=white)
![React](https://img.shields.io/badge/React-19-61DAFB?logo=react&logoColor=black)
![TypeScript](https://img.shields.io/badge/TypeScript-5.6-3178C6?logo=typescript&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)

</div>

---

Люди берут ипотеку на 25 лет и не понимают, сколько переплатят и что будет, если ставка вырастет.
Сервис быстро и честно показывает цифры: расчёт на `BigDecimal`, график с точностью до копейки,
тест «а если ставка +3 п.п.?». Ядро — модульный монолит; отправка SMS и Telegram-уведомления
вынесены в два небольших сервиса, которые наружу не публикуются.

## ✨ Возможности

| | Фича | Что умеет |
|---|---|---|
| 🧮 | **Калькулятор без логина** | Аннуитетный и дифференцированный платёж, график (таблица + диаграмма), разовые и регулярные досрочные погашения (уменьшить срок / платёж), «сколько сэкономите» |
| 📈 | **Стресс-тест** | Что будет с платежом и переплатой, если ставка вырастет на 1–5 п.п. |
| 👤 | **Аккаунты** | Email + пароль с подтверждением почты, вход по одноразовому коду (OTP), вход через Google/GitHub, JWT (access + refresh в httpOnly-cookie) |
| 🗂 | **Личный кабинет** | Сохранение сценариев, сравнение 2–3 сценариев бок о бок, история расчётов, уведомления |
| 📄 | **PDF-график** | Экспорт графика сценария в PDF — генерация через очередь, файл хранится в GridFS |
| 🛠 | **Админка** | CRUD банковских предложений; смена ставки запускает пересчёт затронутых сценариев и уведомление пользователей («было → стало») через RabbitMQ |

## 🖥 Экраны

| Путь | Что там |
|---|---|
| `/` | калькулятор (без входа) |
| `/login`, `/register`, `/verify-email` | вход, регистрация, подтверждение почты |
| `/scenarios` | сохранённые сценарии + экспорт PDF |
| `/compare` | сравнение 2–3 сценариев |
| `/notifications` | уведомления |
| `/admin/offers` | админка банковских предложений |

## 🚀 Быстрый старт

> Нужны Docker и Docker Compose. Всё поднимается одной командой.

```bash
cp .env.example .env
# SERVICE_TOKEN обязателен: без него compose не поднимется (внутренний контур).
# JWT_SECRET остаётся только как legacy-секрет service-JWT для sms-verification-service:
# access-токены выпускает auth-service (RS256), ключи генерируются в volume jwtkeys.
# openssl rand -base64 48
docker compose up --build
```

| Что | Адрес |
|---|---|
| 💚 Приложение (фронт + API) | [http://localhost:8080](http://localhost:8080) |
| 🐰 RabbitMQ UI | [http://localhost:15672](http://localhost:15672) — `nosurprise` / пароль из `.env` (`RABBITMQ_PASSWORD`) |
| 📬 Письма (Mailpit) | [http://localhost:8025](http://localhost:8025) |
| 📊 Метрики (Prometheus) | [http://localhost:9090](http://localhost:9090) — basic auth `METRICS_USER` / `METRICS_PASSWORD` |
| 📈 Дашборды (Grafana) | [http://localhost:3000](http://localhost:3000) — `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD` |

<details>
<summary><b>🔑 Демо-доступ и детали запуска</b></summary>

- `.env` необязателен: у всех переменных в `docker-compose.yml` есть значения по умолчанию,
  кроме `POSTGRES_PASSWORD`, `RABBITMQ_PASSWORD`, `SERVICE_TOKEN` и legacy `JWT_SECRET`.
- Старт упорядочен healthcheck-ами: nginx открывает порт только когда Spring Boot полностью поднялся.
- **Схема запуска:** nginx → `api-gateway` → `auth-service` / `user-service` / `loan-service` / `mortgage-service` / `notification-service`;
  порты сервисов наружу не публикуются, `/internal/**` и `/api/internal/**` закрыты в nginx и gateway.
- **Демо-админ** создаётся user-service при старте: `admin@nosurprise.local` / `admin12345`
  (меняется через `APP_ADMIN_EMAIL` / `APP_ADMIN_PASSWORD`).
- Обычный пользователь — регистрация на сайте; письмо с подтверждением приходит в Mailpit.
- Ключи подписи access-токенов лежат в volume `jwtkeys` (`/data/jwt`). Удаление volume инвалидирует
  все сессии; в проде задаются PEM-файлы и `JWT_ALLOW_GENERATED_KEYS=false`.
- Чистый старт с пустыми базами: `docker compose down -v` (demo-данные пересоздаются сидами).
- Кнопки «Войти через Google / GitHub» появляются сами, когда auth-service запущен с профилем `oauth`:
  фронт спрашивает список провайдеров у `GET /api/auth/oauth/providers`.

</details>

<details>
<summary><b>📨 SMS и уведомления</b></summary>

- `sms-verification-service` (порт `8091` внутри docker-сети) — единственный, кто отправляет SMS.
  nginx не проксирует `/api/v1/sms`: снаружи доступен только loan service, сервис вызывается по HTTP
  с service-to-service JWT.
- Повторный запрос кода — не чаще одного раза в 60 секунд, иначе `429 RATE_LIMITED`.
  Это касается и подтверждения телефона, и подписи договора.
- Провайдер задаётся `SMS_VERIFY_PROVIDER`: `sim` (по умолчанию), `vonage` или `twilio`.
- В профиле `sim` SMS реально не уходят. Код лежит в `sms.sms_request.message` — по спеке он хранится
  открытым текстом, чтобы переживать ретраи отправки. Посмотреть последний код:

  ```bash
  docker compose exec postgres psql -U nosurprise -d nosurprise \
    -c "select message from sms.sms_request order by created_at desc limit 1"
  ```

- Telegram 2FA и привязка аккаунта теперь работают внутри `sms-verification-service` (порт `8091`).
  Контракт и переменные окружения — в [sms-verification-service/TELEGRAM.md](sms-verification-service/TELEGRAM.md).

</details>

<details>
<summary><b>🌍 Публичная ссылка через Cloudflare Tunnel</b></summary>

```bash
docker compose --profile tunnel up --build
docker compose logs cloudflared     # найди https://<...>.trycloudflare.com
```

Вход через Google/GitHub работает только на `localhost:8080` или на именованном туннеле:
redirect URI нужно регистрировать заранее.

</details>

### 🔧 Локальная разработка

```bash
# Полный стек с Vite: публикуем gateway на 8080 и останавливаем frontend-контейнер (порт 8080 занят)
docker compose stop frontend
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d
cd frontend && npm install && npm run dev     # Node 22 → http://localhost:5173 (proxy на :8080)
```

Vite-proxy остаётся на `http://localhost:8080`, поэтому страница работает как обычно;
`auth-service` и `user-service` наружу не публикуются.

### 🧪 Тесты

```bash
cd loan-service            && gradle test            # юнит-тесты; integrationTest — Testcontainers
cd mortgage-service        && gradle test            # юнит-тесты; integrationTest — Testcontainers
cd notification-service    && gradle test            # юнит-тесты; integrationTest — Testcontainers
cd pdf-service             && gradle test            # юнит-тесты; integrationTest — Testcontainers
cd api-gateway             && gradle test            # маршруты, JWT-фильтры, ProblemDetail
cd auth-service            && gradle test integrationTest  # RS256/JWKS, refresh, rate limit, OAuth
cd user-service            && gradle test integrationTest  # internal API, профиль, KYC, админка
cd sms-verification-service && gradle test integrationTest  # Testcontainers
cd frontend                && npm test && npm run build
```

E2E-смоук через gateway (нужен Docker): `bash scripts/e2e-smoke.sh`.

Нагрузочное тестирование: [k6/README.md](k6/README.md) — смешанный сценарий, запуск через winget или Docker без установки k6.

<details>
<summary><b>🔐 OAuth: вход через Google и GitHub (необязательно)</b></summary>

1. **Google:** [console.cloud.google.com](https://console.cloud.google.com) → APIs & Services → Credentials →
   Create credentials → OAuth client ID → Web application.
   Authorized redirect URI: `http://localhost:8080/login/oauth2/code/google`.
2. **GitHub:** Settings → Developer settings → OAuth Apps → New OAuth App.
   Homepage URL: `http://localhost:8080`, Authorization callback URL: `http://localhost:8080/login/oauth2/code/github`.
3. В `.env`: `GOOGLE_CLIENT_ID/SECRET`, `GITHUB_CLIENT_ID/SECRET`, `SPRING_PROFILES_ACTIVE=oauth`.
   Нужны ключи **обоих** провайдеров, иначе бэкенд не стартует.
4. `docker compose up --build` и открыть именно `http://localhost:8080` (не `:5173`).

Для другого адреса (туннель, домен) поменяй `APP_BASE_URL` и redirect URI в обеих консолях.

**Как это работает:** кнопка ведёт на `/oauth2/authorization/{google|github}`, после входа бэкенд ставит
refresh-cookie и возвращает на `/`, фронт сам получает access-токен. Если GitHub скрывает почту,
бэкенд берёт основной подтверждённый адрес из `/user/emails`. Ошибки возвращают на `/login?oauthError=…`.

</details>

## 🏗 Архитектура

```mermaid
flowchart LR
  U[Браузер] -->|:8080| N[nginx + React]
  N -->|/api /oauth2 /login/oauth2| G[api-gateway :8080]
  G -->|/api/auth /oauth2| A[auth-service :8081]
  G -->|/api/me, /api/admin/users| US[user-service :8082]
  G -->|/api/loans/**| LS[loan-service :8096]
  G -->|/api/calc/**, /api/scenarios/**, /api/offers| MS[mortgage-service :8095]
  G -->|/api/notifications/**| NS[notification-service :8093]
  A -->|internal REST| US
  LS -->|internal REST| US
  US --> PGU[(PostgreSQL<br/>nosurprise_user)]
  LS --> PGL[(PostgreSQL<br/>nosurprise_loan)]
  LS --> MG[(MongoDB)]
  MS --> PGM[(PostgreSQL<br/>nosurprise_mortgage)]
  MS --> MG
  NS --> PGN[(PostgreSQL<br/>nosurprise_notifications)]
  A --> RD[(Redis)]
  US --> RD
  LS --> RD
  MS --> RD
  NS --> RD
  A -->|mail.requested, user.*| MQ{{RabbitMQ}}
  US -->|user.*| MQ
  LS -->|loan.*| MQ
  MS -->|scenario.*| MQ
  MQ -->|consumers| LS
  MQ -->|consumers| MS
  MQ -->|consumers| NS
  C --> SMTP[SMTP / Mailpit]
  US -->|HTTP + service JWT| SMS[sms-verification-service<br/>:8091]
  LS -->|HTTP + service JWT| SMS
  SMS -->|by-phone| US
  SMS -->|verification complete| LS
  SMS -->|Bot API| TG[Telegram]
  SMS -->|vonage / twilio| GW[SMS-шлюз]
  PROM[Prometheus] -.->|/actuator/prometheus| G
  PROM -.->|/actuator/prometheus| A
  PROM -.->|/actuator/prometheus| US
  PROM -.->|/actuator/prometheus| LS
  PROM -.->|/actuator/prometheus| MS
  PROM -.->|/actuator/prometheus| NS
  GR[Grafana] --> PROM
```

**Один хост.** Фронт и все API доступны по одному адресу, сервисы наружу порты не публикуют — весь
трафик идёт через nginx и gateway. Поэтому нет CORS, а refresh-токен лежит в httpOnly-cookie.
**Gateway — единственная edge-точка:** маршрутизация `/api`, проверка access-токена по JWKS,
`X-User-Id`/`X-User-Roles`, единый ProblemDetail. Бизнес-логики в нём нет.
**Auth и User — отдельные релизы.** Auth владеет входом, OAuth2, refresh и RS256-ключами;
User — учётными записями, профилем, телефоном, KYC и админкой пользователей. Пароли хэширует только User.
**Loan service** обслуживает займы и подпись договоров; **mortgage service** — ипотечные сценарии,
расчёт и офферы; **notification service** — уведомления и рассылки; **pdf service** — генерация PDF.
**SMS-сервис** получает коды телефона/подписи, ходит в User за телефоном и в loan service для завершения подписи.

> 📚 Подробно (модули, схемы данных, ключи Redis, топология RabbitMQ, API-контракт):
> **[INSTRUCTION.md](INSTRUCTION.md)** · журнал прогресса и решений — **[HANDOFF.md](HANDOFF.md)**

## 🧱 Стек

| Слой | Технологии |
|---|---|
| Бэкенд | Java 25 (виртуальные потоки), Spring Boot 4.0.9, Spring Security (RS256/JWKS + OAuth2 client), Spring Cloud Gateway 5.0.5, OpenPDF |
| Данные | PostgreSQL + Flyway (БД на сервис), MongoDB + GridFS, Redis |
| Очереди | RabbitMQ (mail.requested, user.*, loan.*, scenario.*, verification.*) |
| Сервисы | `api-gateway`, `auth-service`, `user-service`, `loan-service`, `mortgage-service`, `notification-service`, `pdf-service`, `sms-verification-service` |
| Фронтенд | React 19, Vite, TypeScript, Tailwind CSS 4, React Router 7, Recharts |
| Мониторинг | Prometheus (basic auth на actuator), Grafana с провижинингом датасорса и дашборда |
| Инфраструктура | Docker Compose, nginx как единая точка входа, Cloudflare Tunnel (опционально) |
| CI | GitHub Actions: api-gateway, loan-service, mortgage-service, notification-service, pdf-service, auth, user, sms, frontend, Testcontainers, e2e-smoke, Docker build, branch policy |

## 📁 Структура

```
api-gateway/      Spring Cloud Gateway: маршруты, JWT/JWKS, X-User-Id, ProblemDetail
auth-service/     регистрация, вход, magic link, refresh, OAuth2, RS256/JWKS; Redis без SQL-БД
user-service/     users/user_roles, профиль, телефон, KYC, админка пользователей, /api/me; nosurprise_user
loan-service/     Spring Boot, заявки, договоры, подпись, журнал событий; nosurprise_loan
mortgage-service/ Spring Boot, ипотечные сценарии, расчёт, офферы; nosurprise_mortgage
notification-service/ Spring Boot, уведомления + consumer-ы очередей; nosurprise_notifications
pdf-service/      Spring Boot, генерация PDF-графика через очередь; Mongo GridFS
sms-verification-service/  SMS/OTP: создание, отправка, проверка кода; Telegram 2FA
frontend/         React + Vite + Tailwind, отдаётся через nginx
monitoring/       Prometheus-шаблон и Grafana provisioning (датасорс + дашборд)
scripts/          e2e-smoke.sh — смоук через gateway на поднятом compose
postman/          коллекция и окружение для newman
INSTRUCTION.md    архитектура и правила для разработчиков и агентов
HANDOFF.md        журнал прогресса и принятых решений
.github/          CI, CODEOWNERS, шаблон PR
```

## 🤝 Разработка

- Ветка `dev` — основная рабочая, фичи идут через `feature/*` → `dev`.
- PR в `main` принимаются **только из `dev`** (проверяет CI job `branch-policy`).
- На каждый PR гоняются: loan-service, mortgage-service, notification-service, pdf-service и sms-verification-service (юнит-тесты), frontend (vitest + сборка),
  сборка Docker-образов. Testcontainers-тесты loan-service, mortgage-service, notification-service, pdf-service и sms-verification-service
  запускаются на push в `main`/`dev` и вручную (`workflow_dispatch`).

---

<div align="center">

Сделано с 💚 командой «Тмыв денег» · [Ratila1/mortgage-planner](https://github.com/Ratila1/mortgage-planner)

</div>
