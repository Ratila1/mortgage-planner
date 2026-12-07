<div align="center">

<img src="frontend/public/favicon.svg" width="88" alt="Логотип — домик на зелёном фоне с золотой дверью" />

# ООО «Тмыв денег» — ипотека и микрозаймы без сюрпризов

**Честная цена ипотеки и понятный микрозайм — за один экран, без мелкого шрифта.**

Ипотечный калькулятор · стресс-тест ставки · сценарии и сравнение · микрозаймы · SMS/Telegram-подтверждение · PDF-документы

[![CI](https://github.com/Ratila1/mortgage-planner/actions/workflows/ci.yml/badge.svg)](https://github.com/Ratila1/mortgage-planner/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-25-13603f?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.0.9-6DB33F?logo=springboot&logoColor=white)
![React](https://img.shields.io/badge/React-19-61DAFB?logo=react&logoColor=black)
![TypeScript](https://img.shields.io/badge/TypeScript-5.6-3178C6?logo=typescript&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)

</div>

---

Проект вырос из ипотечного калькулятора в учебную финтех-платформу: ипотека, микрозаймы, личный кабинет, админка, события, уведомления и отдельные сервисы для auth/users/SMS/PDF/скоринга. Деньги считаются через `BigDecimal`, контракт API синхронизирован между backend и frontend, а межсервисные действия идут через HTTP + RabbitMQ.

## ✨ Возможности

| | Фича | Что умеет |
|---|---|---|
| 🧮 | **Ипотечный калькулятор** | Аннуитетный/дифференцированный платёж, график (таблица + диаграмма), досрочные погашения, «сколько сэкономите» |
| 📈 | **Стресс-тест** | Пересчёт платежа и переплаты при росте ставки на 1–5 п.п. |
| 🗂 | **Сценарии ипотеки** | Сохранение, сравнение 2–3 сценариев, история расчётов, экспорт PDF |
| 💳 | **Микрозаймы** | Каталог типов займов, расчёт условий, заявка, статусная модель, договор/подписание, кабинет заявок |
| 👤 | **Аккаунты** | Email+пароль с подтверждением, magic link/OTP, Google/GitHub OAuth2, JWT (access + refresh cookie) |
| 📱 | **SMS/Telegram** | Отдельный `sms-verification-service`: OTP, подтверждение телефона, подпись/верификации, Telegram 2FA/привязка |
| 🛠 | **Админка** | Банковские предложения, пользователи, типы микрозаймов, заявки по микрозаймам, админ-панель |
| 🔔 | **Уведомления и события** | RabbitMQ-события, уведомления пользователю, пересчёт/реакции на изменения предложений |

## 🖥 Экраны

| Путь | Что там |
|---|---|
| `/` | ипотечный калькулятор (без входа) |
| `/microloan` | калькулятор микрозайма |
| `/microloan/application` | оформление заявки на микрозайм (авторизованный пользователь) |
| `/scenarios`, `/compare`, `/cabinet/applications` | кабинет: сценарии, сравнение, заявки |
| `/notifications` | уведомления |
| `/login`, `/register`, `/verify-email` | вход/регистрация/подтверждение почты |
| `/admin` | админ-панель (предложения, пользователи, микрозаймы, заявки) |

## 🚀 Быстрый старт

> Нужны Docker и Docker Compose.

```bash
cp .env.example .env
# Обязательно задайте: POSTGRES_PASSWORD, RABBITMQ_PASSWORD, SERVICE_TOKEN.
# JWT_SECRET нужен как legacy-секрет для sms-verification-service (service JWT).
# Access-токены пользователей выпускает auth-service (RS256, ключи в volume jwtkeys).
docker compose up --build
```

| Что | Адрес |
|---|---|
| 💚 Приложение (фронт + API) | [http://localhost:8080](http://localhost:8080) |
| 🐰 RabbitMQ UI | [http://localhost:15672](http://localhost:15672) — `nosurprise` / пароль из `.env` |
| 📬 Письма (Mailpit) | [http://localhost:8025](http://localhost:8025) |
| 📊 Prometheus | [http://localhost:9090](http://localhost:9090) — basic auth `METRICS_USER` / `METRICS_PASSWORD` |
| 📈 Grafana | [http://localhost:3000](http://localhost:3000) — `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD` |

<details>
<summary><b>🔑 Демо-доступ и детали запуска</b></summary>

- `.env` обязателен для секретов: минимум `POSTGRES_PASSWORD`, `RABBITMQ_PASSWORD`, `SERVICE_TOKEN` (и `JWT_SECRET` для legacy SMS service-JWT).
- Наружу опубликован только frontend/nginx на `:8080` (плюс dev/infra порты RabbitMQ/Mailpit/Prometheus/Grafana). Сервисы общаются внутри docker-сети.
- Схема входа: nginx → `api-gateway` → нужный сервис; `/internal/**` и `/api/internal/**` снаружи закрыты.
- Демо-админ создаётся user-service при старте: `admin@nosurprise.local` / `admin12345` (меняется через `APP_ADMIN_EMAIL` / `APP_ADMIN_PASSWORD`).
- Письма подтверждения/уведомлений попадают в Mailpit.
- Ключи подписи access-токенов (auth-service, RS256/JWKS) хранятся в volume `jwtkeys`. Удаление volume инвалидирует сессии.
- Чистый старт: `docker compose down -v`.

</details>

<details>
<summary><b>📨 SMS / OTP</b></summary>

- `sms-verification-service` — единственный сервис, который создаёт/отправляет/проверяет SMS-коды.
- Внутренний контракт: HTTP + service JWT (`X-Service-Token`), снаружи `/api/v1/sms` не проксируется.
- Провайдер: `SMS_VERIFY_PROVIDER=sim|vonage|twilio` (по умолчанию `sim`).
- В режиме `sim` SMS не уходят во внешний шлюз; код хранится в `sms.sms_request.message` (по спеке) для отладки/ретраев.

```bash
docker compose exec postgres psql -U nosurprise -d nosurprise \
  -c "select message from sms.sms_request order by created_at desc limit 1"
```

- Telegram 2FA/привязка и детали настройки: [sms-verification-service/TELEGRAM.md](sms-verification-service/TELEGRAM.md).

</details>

<details>
<summary><b>🌍 Публичная ссылка через Cloudflare Tunnel</b></summary>

```bash
docker compose --profile tunnel up --build
docker compose logs cloudflared     # найти https://<...>.trycloudflare.com
```

Для OAuth Google/GitHub нужен заранее зарегистрированный redirect URI (именованный туннель/домен).

</details>

## 🔧 Локальная разработка

```bash
# Поднять инфраструктуру/сервисы, а фронт запускать локально через Vite
docker compose stop frontend
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d
cd frontend && npm install && npm run dev   # http://localhost:5173 (proxy на :8080)
```

Полезные команды:

```bash
# Frontend
cd frontend && npm test && npm run build

# Отдельные сервисы (нужен Docker для Testcontainers integrationTest)
cd sms-verification-service && gradle test integrationTest
cd pdf-service && gradle test integrationTest
cd mortgage-service && gradle test
cd loan-service && gradle test
cd auth-service && gradle test
cd user-service && gradle test
cd api-gateway && gradle test
```

E2E smoke через gateway (поднятый compose): `bash scripts/e2e-smoke.sh`.

## 🏗 Архитектура

```mermaid
flowchart LR
  U[Браузер] -->|:8080| N[nginx + React]
  N -->|/api /oauth2 /login/oauth2| G[api-gateway]

  G --> A[auth-service]
  G --> US[user-service]
  G --> MS[mortgage-service]
  G --> LS[loan-service]
  G --> PS[pdf-service]
  G --> NS[notification-service]

  A -->|internal REST| US
  LS -->|internal REST| US
  MS -->|HTTP + service JWT| PS
  LS -->|HTTP + service JWT| PS
  US -->|HTTP + service JWT| SMS[sms-verification-service]
  LS -->|HTTP + service JWT| SMS

  A --> PG[(PostgreSQL)]
  US --> PG
  LS --> PG
  MS --> MDB[(MongoDB)]
  PS --> MDB
  A --> RD[(Redis)]
  US --> RD
  MS --> RD

  A --> MQ{{RabbitMQ}}
  US --> MQ
  LS --> MQ
  MS --> MQ
  PS --> MQ
  NS --> MQ
  SMS --> MQ
  MQ --> CP[credit-policy]
  CP --> CB[credit-bureau]

  SMS --> TG[Telegram]
  SMS --> SG[SMS provider]
  NS --> MP[Mailpit/SMTP]

  PR[Prometheus] -.-> G
  PR -.-> A
  PR -.-> US
  GF[Grafana] --> PR
```

**Ключевые идеи:**
- Один внешний вход: nginx + API Gateway.
- Auth/User разделены: auth выпускает RS256/JWKS токены, user хранит профиль/роли/телефон/KYC.
- Домены вынесены в отдельные сервисы: ипотека, микрозаймы, PDF, уведомления, SMS, кредитная политика/бюро.
- Внутренние вызовы защищены service token/JWT; внутренние маршруты не публикуются наружу.
- События и асинхронные операции идут через RabbitMQ; документы/PDF — через MongoDB/GridFS.

## 🧱 Стек

| Слой | Технологии |
|---|---|
| Backend | Java 25, Spring Boot 4.0.9, Spring Security, Spring Cloud Gateway, Spring Data/JPA, Flyway, OpenPDF |
| Data/Infra | PostgreSQL, MongoDB + GridFS, Redis, RabbitMQ, Mailpit |
| Frontend | React 19, Vite, TypeScript, Tailwind CSS 4, React Router 7, Recharts |
| Observability | Prometheus, Grafana, Spring Actuator |
| DevOps | Docker Compose, nginx, GitHub Actions, Testcontainers, Cloudflare Tunnel (optional) |

## 📁 Структура (основное)

```
api-gateway/              edge-маршрутизация, JWT/JWKS, security headers
auth-service/             регистрация/логин/OAuth2/refresh/RS256
user-service/             пользователи, профиль, телефон, KYC, админка пользователей
mortgage-service/         ипотечные расчёты/сценарии/предложения
loan-service/             микрозаймы: типы, заявки, статусы, договоры, подпись
pdf-service/              генерация/хранение PDF (MongoDB GridFS) + события
notification-service/     уведомления и потребители событий
sms-verification-service/ SMS/OTP/Telegram verification
credit-policy/            скоринг/решение по заявкам
credit-bureau/            кредитное бюро (интеграция/заглушка контура)
frontend/                 React SPA (nginx в compose)
monitoring/               Prometheus/Grafana provisioning
scripts/                  e2e-smoke и вспомогательные скрипты
postman/                  коллекции/окружения
```

## 🧪 CI

GitHub Actions проверяет сервисы и фронтенд (build/tests), а также интеграционные/Testcontainers сценарии в CI. Перед merge важно прогонять затронутые сервисы точечно.

## 🤝 Разработка

- Рабочая ветка: `dev`; фичи — через `feature/*`.
- PR в `main` — только из `dev` (branch policy).
- Секреты не коммитить (`.env`).
- На Windows не создавать массовые CRLF-диффы — коммитить только осмысленные изменения.

---

<div align="center">

Сделано с 💚 командой «Тмыв денег» · [Ratila1/mortgage-planner](https://github.com/Ratila1/mortgage-planner)

</div>
