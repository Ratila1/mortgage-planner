# План выноса `loan` в отдельный сервис

Документ описывает текущие флоу модуля `loan`, его связи с остальной системой и план переноса в отдельный сервис. Остальные модули (`auth`, `user`, `customer`, `notification`, `offer`, `scenario`, `calc`, `pdf`) выносят другие люди — здесь они рассматриваются только как зависимости.

**Отдельное решение:** генерация договоров выносится в `contract-service`. `loan` после одобрения заявки просто отправляет запрос на генерацию; PDF и GridFS живут в `contract-service`.

## 1. Что входит в `loan` сейчас

Код: `loan-service/src/main/java/dev/nosurprise/loan/`.

| Подмодуль | Ответственность |
|---|---|
| `application` | Заявки: статусы, подача, отзыв, решение админа, «Погашен», журнал событий, снимок заявителя |
| `type` | Типы займов, калькулятор займа (`quote`), `purpose_score` для скоринга |
| `calc` | `LoanQuoteCalculator`, `DebtLoad`, `BusinessDays` — чистая расчётная логика |
| `signing` | Подпись договора OTP-кодом, перевод в `ACTIVE`. Работает с `documentId` и `sha256`, полученными от `contract-service` |
| **contract-service** (новый) | PDF-договор (OpenPDF), GridFS, событие `loan.contract.ready`. Выносится из `loan/contract` |
| `history` | Кредитная история в Mongo (`credit_history`), сборка, синхронизация, запросы |
| `scoring` | Запрос скоринга, приём результата, автоотказ |
| `jobs` | `OfferExpiryJob`, `LoanOverdueJob`, `KycRetentionJob`, `CreditHistoryReconcileJob` |
| `web`, `web/admin`, `web/dto` | REST API клиента и админки |

### Владеемые данные (PostgreSQL)

- `loan_types`, `loan_applications`, `loan_events`, `loan_documents` (метаданные: `gridfsId`, `sha256`), `loan_signatures`, `customer_profile` (совместно с `customer`), `kyc_documents` (совместно с `customer`), `outbox_events`, `processed_events`.
- Миграции: `V10`, `V12–V18` (в т.ч. `V15__loan_applications.sql`, `V16__bureau_applicant_lookup.sql`, `V17__credit_policy.sql`, `V18__loan_type_purpose_score.sql`).
- MongoDB: `credit_history` (loan-service). GridFS с договорами уходит в `contract-service`.

## 2. Зависимости `loan`

### 2.1 Исходящие (`loan` → другие модули)

| Модуль | Что используется | Характер |
|---|---|---|
| `common` | `Money`, `outbox`, `otp`, `sms`, `Paging`, `ProcessedEvents` | библиотека/инфраструктура |
| `customer` | `CustomerService`, `ProfileView`, `ProfileData`, `KycService`, `KycMetadata`, `KycContent`, `KycProperties`, `PhoneNotVerifiedException` | прямые вызовы в одной транзакции |
| `user` | `UserService.assertNotBlocked`, `findById` | прямые вызовы |
| `config` | `RabbitLoanConfig` | инфраструктура |
| `credit-policy` | `loan.scoring.requested` → `loan.scoring.completed` | RabbitMQ |
| `credit-bureau` | VIEW `bureau_applicant_lookup`, Mongo `credit_history` (читает бюро) | read-only |
| `contract-service` | `POST /contract/internal/v1/generate` — запрос на генерацию договора после одобрения; ответ: `documentId`, `sha256`. Обратно — событие `loan.contract.ready` | HTTP + RabbitMQ |

### 2.2 Входящие (другие → `loan`)

| Кто | Что | Характер |
|---|---|---|
| `notification` | `LoanNotificationConsumer` вызывает `LoanApplicationService.notificationView` | прямой вызов + слушает `notification.loan.q` |
| `credit-policy` | публикует `loan.scoring.completed` | RabbitMQ |
| `credit-bureau` | читает VIEW и Mongo | read-only |

**Ключевая проблема для выноса:** `notification` напрямую вызывает `LoanApplicationService.notificationView(...)` внутри consumer-а. При выносе `loan` этот вызов надо заменить на данные в самом событии или на HTTP-запрос к loan-service.

## 3. Очереди и routing keys

Exchange: `domain.events`, DLX: `domain.events.dlx`. Все очереди из `RabbitLoanConfig`:

| Очередь | Routing keys | Consumer |
|---|---|---|
| ~~`loan.contract.q`~~ | ~~`loan.application.approved`~~ | уходит вместе с `contract-service` (запрос становится HTTP `POST /contract/internal/v1/generate`) |
| `loan.credit-history.q` | `loan.history.changed` | `CreditHistorySyncService.sync` |
| `notification.loan.q` | `loan.contract.ready`, `loan.application.rejected`, `loan.application.signed`, `loan.application.expired`, `loan.application.repaid`, `loan.application.overdue` | `LoanNotificationConsumer` (в `notification`) |
| `loan.scoring-result.q` | `loan.scoring.completed` | `ScoringResultService.apply` |
| `credit-policy.scoring-request.q` | `loan.scoring.requested` | `credit-policy` (уже отдельный сервис) |

Outbox события публикуются в одной транзакции с изменением заявки (`common/outbox`).

**Новый контракт с contract-service:**
- `loan` после `approve` (в транзакции) пишет outbox-событие `contract.generate.requested` с `{applicationId, userId, eventId}`; outbox-relay делает `POST /contract/internal/v1/generate` (или loan вызывает напрямую AFTER_COMMIT).
- `contract-service` генерирует PDF → кладёт в GridFS → сохраняет метаданные → публикует `loan.contract.ready` с `{applicationId, userId, documentId, sha256}`.
- `loan` сохраняет `documentId` + `sha256` в `loan_documents` — они нужны `SigningService` и ссылке в уведомлении.
- Повтор запроса идемпотентен по `eventId`/`applicationId`: уже сгенерированный договор не перезаписывается.

## 4. Ключевые флоу (проверить до выноса)

### 4.1 Подача заявки
`POST /api/loans/applications` → `LoanApplicationService.submit` (одна транзакция):
1. `users.assertNotBlocked`;
2. проверка типа займа (active);
3. пересчёт суммы на сервере (`LoanTypeService.quote`);
4. проверка «одна активная заявка» (частичный уникальный индекс `uq_loan_applications_one_active`);
5. `customers.saveProfile` + `kyc.requireUsablePassport`;
6. `ScoringRequester.request` — новый `requestId`, `PENDING`, outbox `loan.scoring.requested`;
7. сохранение заявки + `loan_events` + outbox `loan.application.submitted`.

### 4.2 Скоринг
`credit-policy` получает `loan.scoring.requested`, проверяет `blacklist-service`, считает результат, публикует `loan.scoring.completed`. `ScoringResultService.apply`:
- неизвестная заявка → warn;
- устаревший `requestId` / уже применён → ignore;
- записать итог (score, points, class, PD, decision, rulesVersion);
- `AUTO_REJECT` + статус `SUBMITTED` → `REJECTED` системой + outbox `loan.application.rejected`.

`approve` запрещён, если нет `COMPLETED` / `NOT_CALCULATED` (`ScoringRequiredException`).

### 4.3 Решение админа
`approve` / `reject` / `markRepaid` / `requestScoring` с `@Version` (защита от гонки):
- `approve` → `offer_expires_at = now + 5 рабочих дней`, outbox `loan.application.approved`;
- `reject` → outbox `loan.application.rejected`;
- `markRepaid` → outbox `loan.application.repaid`, дни просрочки = `max(0, paid_at − due_date)`.

### 4.4 Договор и подпись
После `approve` loan отправляет запрос в `contract-service` (`POST /contract/internal/v1/generate` через outbox-relay). `contract-service` генерирует PDF → GridFS → публикует `loan.contract.ready` с `documentId` и `sha256`. loan сохраняет метаданные в `loan_documents`; `notification.loan.q` получает `loan.contract.ready` и отправляет ссылку на договор.
Подпись: OTP на телефон (код привязан к `sha256` договора и телефону) → `ACTIVE`, `due_date = дата подписи + term_days`, outbox `loan.application.signed`. Если договор изменился после отправки кода — код недействителен.

### 4.5 Просрочка
`LoanOverdueJob`: `ACTIVE` с `due_date < сегодня` → `OVERDUE`, `loan_events`, outbox `loan.application.overdue` + `loan.history.changed`. Напоминания на 3 и 7 день тем же routing key (`status = OVERDUE_REMINDER`).

### 4.6 Кредитная история
`loan.history.changed` → `CreditHistorySyncService.sync` → пересборка документа в Mongo с `lastEventId` (optimistic concurrency). `CreditHistoryReconcileJob` догоняет пропущенные события.

### 4.7 Бюро
Банк → `POST /bureau/api/v1/credit-reports` → VIEW `bureau_applicant_lookup` + Mongo `credit_history` → ответ. `credit-bureau` уже отдельный сервис.

### 4.8 Уведомления
`LoanNotificationConsumer` → запись в `notifications` + `mail.requested`. Идемпотентность по `processed_events` и детерминированному `eventId` письма.

### 4.9 Очистка KYC
`KycRetentionJob` — удаление фото через 7 дней после `REJECTED/CANCELLED/EXPIRED`, если нет живых заявок.

## 5. План выноса `loan`

### Фаза A — подготовка контрактов (без изменения поведения)

1. **Описать API `loan-service`:**
   - клиентские: подача, отзыв, история, карточка, документы, подпись, `GET /api/loans/types`, `GET /api/loans/types/{id}/quote`;
   - админские: список, карточка, approve/reject/repaid, повторный скоринг, KYC-фото, кредитная история.
2. **Заменить прямой вызов `notification → loan`:**
   - либо включить `LoanNotificationView` (userId, status, decisionComment, contractDocumentId) в событие `LoanApplicationEvent`;
   - либо сделать HTTP-запрос `notification → loan-service` (менее надёжно). Рекомендуется первое.
3. **Вынести в общую библиотеку (jar):** `common.Money`, `common.outbox` (или заменить на локальный outbox в loan-service), `common.otp`, `common.sms`, `BusinessDays`, `LoanQuoteCalculator`.
4. **Зафиксировать контракт с `contract-service`:**
   - запрос: `POST /contract/internal/v1/generate` `{applicationId, userId, eventId}`;
   - ответ/событие: `loan.contract.ready` `{applicationId, userId, documentId, sha256}`;
   - получение PDF: `GET /contract/internal/v1/documents/{documentId}` (для скачивания клиентом через loan-service или nginx).
5. **Зафиксировать контракты событий** (`LoanApplicationEvent`, `ScoringRequested`, `ScoringCompleted`, `LoanHistoryChanged`) в отдельном модуле DTO, доступном и монолиту, и сервису.

### Фаза B — создание `contract-service` (до выноса `loan`)

1. Новый Gradle-проект `contract-service/` (как `credit-policy/`), порт 8094, context `/contract`.
2. Перенести `loan/contract` (`ContractService`, `ContractRenderer`, `PdfContractRenderer`, `LoanDocument`), GridFS договоров.
3. Вместо consumer-а `loan.contract.q` — internal HTTP endpoint `POST /contract/internal/v1/generate`, идемпотентный по `eventId`/`applicationId`.
4. После генерации — `loan.contract.ready` с `documentId` и `sha256`; в монолите пока работает старый `ContractService` (параллельно, по фича-флагу), чтобы не ломать текущий флоу.
5. nginx: `location /contract/` → `contract-service:8094` (внутренний API не публикуется наружу).

### Фаза C — создание `loan-service`

1. Новый Gradle-проект `loan-service/` по образцу `credit-policy/` (Spring Boot 4.0.9, Java 25, Flyway, RabbitMQ).
2. Своя БД `nosurprise_loan`; перенести таблицы и миграции: `V10–V18` в части loan + `V15`, `V16` (VIEW для бюро), `V17`, `V18`, `outbox_events`, `processed_events`.
3. Перенести код подмодулей `application`, `type`, `calc`, `signing`, `history`, `scoring`, `jobs`, `web`. `contract` уже в `contract-service`.
4. Поднять Rabbit-топологию (`RabbitLoanConfig`) в loan-service; убрать её из монолита (кроме `notification.loan.q`, которая остаётся за notification; `loan.contract.q` удаляется).
5. Настроить nginx: `location /api/loans/ → loan-service:8095`, `location /api/admin/loans/ → loan-service:8095`, `location /loan/` при необходимости.
6. Общий `JWT_SECRET` с монолитом (роль ADMIN для админских путей), как уже сделано для credit-policy и blacklist-service.

### Фаза D — замена зависимостей на контракты

| Было | Стало |
|---|---|
| `CustomerService`, `KycService` (прямые вызовы) | HTTP `GET /customer/api/internal/...` или события; профиль и KYC-id приходят в команде подачи |
| `UserService.assertNotBlocked / findById` | HTTP `GET /user/api/internal/users/{id}` или events |
| `LoanNotificationConsumer` → `LoanApplicationService.notificationView` | данные в `LoanApplicationEvent` |
| `ContractService.onApproved` (внутри loan) | `POST /contract/internal/v1/generate` → `loan.contract.ready` |
| `SmsSender` / `OneTimeCodeStore` | вынести в `notification-service` или оставить в loan-service с Redis |
| Прямой доступ бюро к VIEW и Mongo | оставить read-only (как сейчас), но перевести VIEW на БД `nosurprise_loan` |

### Фаза E — синхронизация данных и переключение трафика

1. Миграция данных: `loan_types`, `loan_applications`, `loan_events`, `loan_documents`, `loan_signatures` → `nosurprise_loan`.
2. Переключить nginx на loan-service; монолит удаляет модуль `loan` и его конфигурацию.
3. Обеспечить консистентность:
   - outbox в loan-service (at-least-once);
   - идемпотентность consumer-ов через `processed_events`;
   - `credit-bureau` переключить на `nosurprise_loan` VIEW + Mongo `credit_history`.
4. оставить в монолите только `notification`, который слушает события loan-service.

## 6. Проверки (до и после выноса)

1. `gradlew test` + `gradlew integrationTest` — зелёные до начала.
2. End-to-end сценарий на стенде:
   - подача → скоринг (credit-policy + blacklist) → решение → PDF → подпись → просрочка → бюро → уведомления.
3. Проверить идемпотентность: повтор доставки `loan.scoring.completed`, `loan.history.changed`, `notification.loan.q`; повтор `POST /contract/internal/v1/generate` не создаёт второй договор.
4. Проверить DLQ: сбой consumer → 3 попытки → DLQ; `CreditHistoryReconcileJob` догоняет историю.
5. Проверить подпись: код привязан к `sha256` договора; после перегенерации договора старый код отвергается.
6. Проверить гонки: два админа (`@Version`), «админ гасит — job переводит в OVERDUE», параллельная подача (уникальный индекс).
7. Проверить `approve` без скоринга → `409 SCORING_REQUIRED`.

## 7. Риски

- **Транзакционная целостность:** сейчас подача меняет профиль, KYC, заявку и outbox в одной транзакции. После выноса это станет распределённой транзакцией — нужно либо оставить профиль/KYC в loan-service, либо ввести compensating actions/saga.
- **Зависимость от `customer` и `user`:** пока они не вынесены, loan-service будет ходить в монолит по HTTP. Нужны internal API с версионированием.
- **Общая БД с бюро:** VIEW `bureau_applicant_lookup` сейчас в БД монолита; после выноса нужно перенести её в `nosurprise_loan` и обновить `credit-bureau`.
- **События:** `LoanApplicationEvent` сейчас не содержит данных для уведомления; нужно расширить контракт до выноса.
- **Аутентификация:** общий HS256-секрет — промежуточное решение; в проде — JWKS/OIDC.
- **Двойная запись:** недопустима. Один источник правды — loan-service, остальные читают через API/события.
- **Договор:** GridFS уходит в contract-service; loan хранит только `documentId` + `sha256`. Нужно обеспечить, чтобы ссылка на скачивание (`/api/loans/applications/{id}/documents/{documentId}`) проксировалась в contract-service, а подпись проверяла актуальный `sha256`.
- **Идемпотентность генерации:** повторный запрос после сбоя не должен перезаписывать уже выданный договор (иначе сорвётся подпись из-за смены `sha256`).

## 8. Блокеры выноса (сводка)

1. **Общая транзакция подачи.** `LoanApplicationService.submit` в одной транзакции пишет `customer_profile`, читает `kyc_documents`, проверяет `users` и сохраняет заявку + outbox. В отдельном сервисе это распределённая транзакция — нужна сага или передача уже сохранённого профиля/KYC в команде подачи.
2. **FK на чужие таблицы.** `V15` ссылается на `users(id)` и `kyc_documents(id)`; в БД `nosurprise_loan` этих таблиц нет. FK надо убрать, проверку перенести в приложение/события.
3. **DTO `customer`/`user` в API `loan`.** `SubmitCommand`/`SubmitApplicationRequest` (`ProfileData`, `ProfileRequest`), `LoanApplication`/`ApplicantSnapshot` (`ProfileView`), `CodeRequest`, `KycContent`, `SigningService` (`CustomerService`, `UserService`). Нужны собственные DTO и internal API.
4. **`notification → loan` прямой вызов.** `LoanNotificationConsumer` вызывает `LoanApplicationService.notificationView` ради `decisionComment` и `contractDocumentId`. Нужно расширить `LoanApplicationEvent` или добавить HTTP-вызов.
5. **`contract-service`.** Сейчас `ContractService` — consumer `loan.contract.q`, читающий `loan_applications`/`loan_types` и пишущий `loan_documents` + GridFS. Нужен контракт запроса/ответа, передача данных заявки, идемпотентность и владелец события `loan.contract.ready`.
6. **Outbox/processed_events.** Общая инфраструктура; в loan-service нужен свой экземпляр и relay, иначе два relay читают одну таблицу. Топологию Rabbit тоже надо разделить по владельцам.
7. **`credit-bureau`.** VIEW `bureau_applicant_lookup` создаётся в БД loan-service и читается бюро через `LOOKUP_DB_URL`. VIEW должен жить в `nosurprise_loan`, а `credit-bureau` — переключиться (чужой сервис, нужен владелец).
8. **`KycRetentionJob`.** Правило loan, но удаляет `kyc_documents` (customer). Нужен internal API customer или событие.
9. **Security/nginx.** Свой `SecurityConfig`, `JWT_SECRET`/JWKS, ProblemJson, CORS; gateway уже маршрутизирует `/api/loans/**` в `loan-service:8096`. Префикс `/api/admin/**` общий — нельзя отдавать его целиком loan-service.
10. **Миграции и данные.** `V10–V18` смешаны по владельцам (`V11`/`V12` — customer, `V17` меняет и `customer_profile`, и `loan_applications`). Нужна нарезка миграций, новая нумерация Flyway и отдельный ETL/сверка данных.
11. **Тесты.** `LoanFlowIntegrationTest`, `LoanConsistencyIntegrationTest`, `ScoringAndOverdueIntegrationTest`, `LoanRulesIntegrationTest`, `BureauApplicantLookupIntegrationTest`, `SmokeIntegrationTest`, `RabbitScenarioChainIntegrationTest` — full-context тесты с JDBC к loan-таблицам, Mongo и Rabbit. Их надо разделить между монолитом и loan-service или заменить на e2e.
12. **Скачивание договора.** `contractUrl` в уведомлении — `/api/loans/applications/{id}/documents/{documentId}`. Нужно решить, кто отдаёт PDF: loan проксирует в contract-service или nginx роутит напрямую.

## 9. Порядок работ (коротко)

1. Расширить `LoanApplicationEvent` данными для notification и контрактом `loan.contract.ready`.
2. Вынести общие DTO/библиотеку в shared-модуль.
3. Создать `contract-service`, перевести генерацию договора на HTTP-запрос из loan (фича-флаг).
4. Создать `loan-service`, перенести код и миграции (без `contract`).
5. Поднять Rabbit-топологию в новом сервисе.
6. Переключить nginx и internal API.
7. Переключить credit-bureau на БД `nosurprise_loan`.
8. Удалить модуль `loan` из монолита.
9. Прогнать полный набор проверок.
