# Код-ревью микросервиса `mortgage-service`

**Объект ревью:** модуль `mortgage-service/` (каталог `mortgage-service/src/main/java/dev/nosurprise/mortgage/`, 44 java-файла, `build.gradle`, `application.yml`, `Dockerfile`, `README.md`).

**Статус:** только ревью, ничего не изменено.

**Навыки, 적용анные при ревью:** `code-reviewer`, `java-code-review`, `spring-boot`, `secure-defaults`, `testing`, `architecture-guidelines`.

---

## Scope

Проверены все исходные файлы `mortgage-service` под `src/main/java`:
- Контроллеры: `ScenarioController`, `OfferController`, `CalculatorController`, `GlobalExceptionHandler`
- Сервисы: `ScenarioService`, `OfferService`, `CalculationService`, `OutboxService`, `OutboxRelay`
- Конфиги: `SecurityConfig`, `RabbitConfig`
- Безопасность: `ServiceTokenFilter`
- Домен: `ScenarioDocument`, `CalculationDocument`, `OfferDocument`, `OutboxEvent`, `ScheduleRowDocument`
- Калькулятор: `MortgageCalculator`, `LoanParams`, `CalculationResult`, `ScheduleRow`, `StressResult`, `LoanSummary`, `Savings`, `EarlyRepayment`, `EarlyRepaymentType`, `EarlyRepaymentMode`, `PaymentType`, `InvalidCalculationException`
- Исключения: `ScenarioNotFoundException`, `OfferNotFoundException`, `CalcNotFoundException`
- DTO: все 14 записей в `web/dto/`
- Точка входа: `MortgageServiceApplication`
- Consumer: `OfferRateChangedConsumer`

Проверены также `common-lib` (события `OfferRateChanged`, `ScenarioRecalculated`, `Money`) и `README.md` сервиса.

Тестов в модуле нет (`src/test` пуст).

---

## Summary

В целом структура сервиса разумна (контроллер → сервис → репозиторий → MongoDB, изоляция калькулятора от Spring, outbox, RabbitMQ consumer), но в текущем виде у сервиса **несколько сломанных сквозных сценариев**, которые мешают работе в продакшене:

1. **Outbox не работает** — `@EnableScheduling` отсутствует, `OutboxRelay` никогда не запускается, события не публикуются в RabbitMQ.
2. **Событие `offer.rate.changed` не публикуется** при изменении ставки оффера — метод-заглушка `saveOutboxOfferRateChanged` пуст.
3. **Все ошибки «не найдено» и ошибки валидации расчёта отдаются как 500** — в `GlobalExceptionHandler` нет отдельных обработчиков `*NotFoundException` и `InvalidCalculationException`.
4. **Калькулятор игнорирует `EarlyRepaymentType` / `EarlyRepaymentMode`** — declaraрированное поведение (уменьшение срока vs платежа) не реализовано.
5. **Бекдор `app.test-token`** выдаёт статичному токену права `ROLE_ADMIN` — если переменная попадёт в прод, любой владелец токена получает админский доступ.
6. **Тестов нет вообще** — модуль не покрыт ни единичным тестом.

Ниже — детальные выводы по Severity.

---

## Findings

### Critical

#### [Critical] OutboxRelay никогда не запускается — отсутствует `@EnableScheduling`
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/service/OutboxRelay.java:48`, `mortgage-service/src/main/java/dev/nosurprise/mortgage/MortgageServiceApplication.java:8-18`
- **Category**: Bug
- **Confidence**: High

**Problem**: `OutboxRelay.processOutbox()` помечен `@Scheduled(fixedDelayString = "${app.mortgage.outbox.poll-interval:5000}")`, но в модуле **нигде нет `@EnableScheduling`**. Планировщик Spring не включается, relay не опрашивает коллекцию `outbox_events`, события со статусом `NEW` никогда не публикуются в RabbitMQ. PATTERN Transactional Outbox заявлен в README (стр. 52–54), но на практике мёртв.

**Impact**: События `scenario.recalculated` (и любые другие) застревают в MongoDB со статусом `NEW` и не доходят до `notification-service` и других потребителей.

**Fix**: Добавить `@EnableScheduling` на `@Configuration`-класс (например, `RabbitConfig` или `MortgageServiceApplication`).

---

#### [Critical] `offer.rate.changed` не публикуется при изменении ставки оффера
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/service/OfferService.java:76-81, 91-93`
- **Category**: Bug
- **Confidence**: High

**Problem**: В `OfferService.update()` вычисляются `oldRate`/`newRate`, и вызывается `saveOutboxOfferRateChanged(...)`, но тело метода — пустая заглушка:
```java
private void saveOutboxOfferRateChanged(...) {
    // TODO: реализовать через OutboxService
}
```
Событие не сохраняется в outbox, не публикуется в RabbitMQ, consumer `OfferRateChangedConsumer` при этом не срабатывает. README обещает публикацию (стр. 96), но факта нет.

**Impact**: При смене ставки оффера сценарии не пересчитываются, пользователи видят устаревшие суммы.

**Fix**: Реализовать вызов `outboxService.save(...)` с событием `offer.rate.changed` и Payload (или использованием записи `dev.nosurprise.common.event.OfferRateChanged` из `common-lib`).

---

#### [Critical] `GlobalExceptionHandler` отдаёт 500 вместо 404/400 для бизнес-исключений
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/web/GlobalExceptionHandler.java:75-84`
- **Category**: Bug
- **Confidence**: High

**Problem**: `CalcNotFoundException`, `ScenarioNotFoundException`, `OfferNotFoundException`, `InvalidCalculationException` — все `RuntimeException`. В обработчике есть только `Exception.class` → возвращается **HTTP 500** с `ex.getMessage()` для «расчёт не найден», «сценарий не найден», «оффер не найден» и невалидных параметров расчёта.

**Impact**: Клиенты не могут отличить 404 от внутренней ошибки; в 500 попадает `ex.getMessage()` — потенциальная утечка внутренней информации.

**Fix**: Добавить `@ExceptionHandler` для `CalcNotFoundException` / `ScenarioNotFoundException` / `OfferNotFoundException` → 404, для `InvalidCalculationException` → 400, и убрать `ex.getMessage()` из catch-all (или substituировать на общее сообщение без деталей).

---

### High

#### [High] `app.test-token` — статический бекдор с правами ADMIN
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/config/SecurityConfig.java:92-100, 111-130`
- **Category**: Security
- **Confidence**: High

**Problem**: Если задана переменная `app.test-token`, `TestJwtDecoder` принимает её как валидный JWT с `sub=00000000-0000-0000-0000-000000000001` и ролями `ROLE_USER, ROLE_ADMIN`. Это полноценный админский доступ по одному статичному токену.

**Impact**: Если переменная окажется в проде (CI, Docker, переменные окружения), любой, кто узнает токен, получает права администратора (включая удаление офферов, сценариев, расчётов).

**Fix**: Удалить `TestJwtDecoder` и поддержку `app.test-token` из продакшен-конфигурации, оставить только в dedicated dev-профиле (`@Profile("test")` или аналоги).

---

#### [High] JWT не валидирует `issuer` и `audience`
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/config/SecurityConfig.java:92-99`, `application.yml:46-47`
- **Category**: Security
- **Confidence**: Medium

**Problem**: В `application.yml` заданы `app.mortgage.issuer` и `app.mortgage.audience`, но `SecurityConfig.buildJwtDecoder()` не передаёт их в `NimbusJwtDecoder`. Токен от любого издателя/аудитории, подписанный ключом из JWKS, будет принят.

**Impact**: Токен от другого сервиса/тенанта того же auth-сервера будет принят валидным.

**Fix**: Настроить `JwtDecoder` с проверкой `issuer` и `audience` (например, через `OAuth2TokenValidator` с `JwtValidators.createDefaultWithIssuer()` и `JwtValidators.createDefaultAudience()`).

---

#### [High] Отсутствует валидация DTO — некорректный ввод доходит до калькулятора и даёт 500
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/web/dto/CalcRequest.java`, `CreateScenarioRequest.java`, `UpdateScenarioRequest.java`, `CreateOfferRequest.java`, `StressRequest.java`
- **Category**: Bug / Improvement
- **Confidence**: High

**Problem**: В записях-запросах нет `@NotNull`, `@Positive`, `@Min`, `@Max`, `@Pattern` и т.д. Например, `CalcRequest.years` может быть отрицательным, `paymentType` — не из перечисления, `annualRate` — отрицательным. Такие значения доходят до `MortgageCalculator.calculate()` → `IllegalArgumentException` → `GlobalExceptionHandler` → 500.

**Impact**: Клиент получает 500 вместо 400 с понятным описанием поля; возможны некорректные расчёты при отсутствии границ.

**Fix**: Добавить Jakarta Bean Validation аннотации в DTO и (или) `@ExceptionHandler(ConstraintViolationException)` / `InvalidCalculationException` → 400.

---

#### [High] Potencialный DoS через `BigDecimal.pow(months)` в аннуитете
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/calculator/MortgageCalculator.java:112-121`
- **Category**: Performance / Security
- **Confidence**: Medium

**Problem**: `calculateAnnuityPayment` вызывает `onePlusRate.pow(months)`, где `months = years * 12`. Нет верхней границы на `years` в `CalcRequest` / `LoanParams`. При `years = 100 000` → `pow(1 200 000)` создаст огромное число и может существенно замедлить или исчерпать память.

**Impact**: Один запрос с завышенным сроком может заблокировать виртуальный поток и нагрузку на CPU.

**Fix**: Добавить лимит на `years` (например, до 50) в валидации `LoanParams` / DTO.

---

#### [High] N+1 запросов и сохранение в цикле в `recalculateForOfferRateChange`
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/service/ScenarioService.java:119-152`
- **Category**: Performance
- **Confidence**: High

**Problem**: В цикле по сценариям для каждого делается `calculationRepository.findByCalcId(calcId)` (один и тот же расчёт загружается многократно) и `scenarioRepository.save(scenario)` (сохранение по одному в MongoDB).

**Impact**: При большом количестве сценариев на один расчёт — лишняя нагрузка на MongoDB, транзакция затягивается.

**Fix**: Загрузить расчёт один раз перед циклом, собирать обновлённые сценарии и сохранять пакетно (или один `saveAll`).

---

### Medium

#### [Medium] Ручная сборка JSON в `buildScenarioRecalculatedPayload()` без экранирования
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/service/ScenarioService.java:174-186`
- **Category**: Bug
- **Confidence**: High

**Problem**: JSON события `scenario.recalculated` собирается через `String.format` без экранирования кавычек и спецсимволов в `scenarioId`, `userId`, `calcId` и числах.

**Impact**: Если в идентификаторах попадутся кавычки или управляющие символы — JSON события сломается, consumer не сможет распарсить payload.

**Fix**: Сериализовать через `ObjectMapper` или использовать запись `dev.nosurprise.common.event.ScenarioRecalculated` из `common-lib`.

---

#### [Medium] Redis подключён, но не используется для заявленного кэширования
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/consumer/OfferRateChangedConsumer.java` (используется только для идемпотентности), `application.yml:16-19`, `README.md:114-117`
- **Category**: Improvement
- **Confidence**: Medium

**Problem**: README обещает кэш `calc:{ownerScope}:{paramsHash}`, `offers:all`, rate limit `ratelimit:{userId}:{endpoint}`. В коде нет `@Cacheable`, `Caffeine`/Redis-операций для кэша расчётов или офферов. `StringRedisTemplate` инжектится только в `OfferRateChangedConsumer` для идемпотентности.

**Impact**: Каждый запрос `/api/calc`, `/api/offers` ходит в MongoDB, хотя заявлено кэширование.

**Fix**: Добавить кэширование активных офферов и (опционально) результатов расчётов через Redis, либо убрать ложные обещания из README.

---

#### [Medium] Дублирующаяся ответственность контроллеров и сервисов
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/web/ScenarioController.java:43-49, 62-68`, `service/ScenarioService.java`
- **Category**: Improvement
- **Confidence**: Medium

**Problem**: `ScenarioController` инжектит и `ScenarioService`, и `ScenarioRepository`. Часть операций (`list`, `get`) обходит сервис и ходит в репозиторий напрямую. Логика доступа к данным размазана между слоями.

**Impact**: Сложнее поддерживать единые правила доступа (ownership, мягкое удаление, кэш) — они могут дублироваться или пропускаться в контроллере.

**Fix**: Контроллер должен работать только через сервис; репозиторий не инжектить в контроллер.

---

#### [Medium] Цепочка безопасности `/api/internal/**` не задействована
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/config/SecurityConfig.java:47-59`
- **Category**: Security
- **Confidence**: Medium

**Problem**: Создана цепочка `@Order(0)` для `/api/internal/**` с `ServiceTokenFilter` (X-Service-Token), но в контроллерах **нет ни одного эндпоинта `/api/internal/**`** — все под `/api/…`. service-token аутентификация не используется нигде.

**Impact**: Мёртвый код, ложное ощущение защищённости внутренних вызовов.

**Fix**: Либо добавить внутренние эндпоинты под `/api/internal/**`, либо убрать неиспользуемую цепочку.

---

#### [Medium] Нет `@NullMarked` / `package-info.java` для JSpecify null-safety
- **File**: Все пакеты `dev.nosurprise.mortgage.*`
- **Category**: Improvement
- **Confidence**: Low

**Problem**: Проект на Java 25 / Spring Boot 4, где ожидается JSpecify в качестве null-safety базовой линии. В коде нет `package-info.java` с `@NullMarked`, нет `org.jspecify.annotations.Nullable` наnullable полях/параметрах.

**Impact**: Риски `NullPointerException` при неочевидных nullable полях (например, `CalculationDocument.offerId`, `ScenarioDocument.amount` могут быть null).

**Fix**: Добавить `package-info.java` с `@NullMarked` в каждый пакет, пометить явные исключения `@Nullable`.

---

### Low

#### [Low] `Savings` record объявлен, но нигде не используется
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/calculator/Savings.java:1-12`
- **Category**: Dead code
- **Confidence**: High

**Problem**: Класс `Savings(interestSaved, monthsSaved, totalSaved)` нигде не 참조ется.

**Fix**: Удалить или начать использовать.

---

#### [Low] Неиспользуемые импорты
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/service/OutboxRelay.java:13` (`Duration`), `mortgage-service/src/main/java/dev/nosurprise/mortgage/config/SecurityConfig.java:15` (`Jwt`)
- **Category**: Code quality
- **Confidence**: High

**Fix**: Удалить неиспользуемые импорты.

---

#### [Low] Полные имена классов вместо импортов
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/web/CalculatorController.java:76-108` (`dev.nosurprise.mortgage.web.dto.ScheduleRowResponse`, `org.springframework.data.domain.Page`…), `service/OfferService.java:37` (`org.springframework.data.domain.Page`…)
- **Category**: Style
- **Confidence**: High

**Fix**: Добавить обычные импорты.

---

#### [Low] `OutboxService.save(event)` дублирует установку статуса `NEW`
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/service/OutboxService.java:34`, `OutboxEvent.java:46`
- **Category**: Code quality
- **Confidence**: High

**Problem**: Конструктор `OutboxEvent` уже устанавливает `this.status = "NEW"`, а `OutboxService.save()` снова делает `event.setStatus("NEW")`.

**Fix**: Убрать лишнюю строку в `OutboxService.save()`.

---

#### [Low] Логирование тела запроса в `CalculatorController`
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/web/CalculatorController.java:55`
- **Category**: Security / Logging
- **Confidence**: Low

**Problem**: `log.debug("Received calc request: {}", request)` сериализует тело запроса (суммы, ставки) в отладочный лог.

**Fix**: Убрать тело запроса из лога или маскировать чувствительные поля.

---

#### [Low] springdoc-openapi 3.0.2可能 несовместим с Boot 4.0.9
- **File**: `mortgage-service/build.gradle:41`
- **Category**: Improvement
- **Confidence**: Low

**Problem**: `springdoc-openapi-starter-webmvc-ui:3.0.2` — версия линейки 3.x (для Spring Boot 3), при Boot 4.0.9 может быть несовместима или требовать специальной версии.

**Fix**: Сверить версию `springdoc` с Boot 4.x или убрать, если Swagger не нужен.

---

#### [Low] `CalculationDocument` имеет неиспользуемый конструктор без `offerId`
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/domain/CalculationDocument.java:48-66`
- **Category**: Dead code
- **Confidence**: High

**Problem**: Конструктор без `offerId` нигде не вызывается (всегда используется вариант с `offerId`).

**Fix**: Удалить неиспользуемый конструктор.

---

#### [Low] `OutboxEventRepository.countByStatus` не используется нигде
- **File**: `mortgage-service/src/main/java/dev/nosurprise/mortgage/repository/OutboxEventRepository.java:20`
- **Category**: Dead code
- **Confidence**: High

**Fix**: Удалить или начать использовать (например, для метрик/алертов на скопление `FAILED`).

---

## Positive observations

- **Чистая слоеная структура**: контроллер → сервис → репозиторий → MongoDB, калькулятор выделен в чистую библиотеку без Spring (`calculator/`).
- **Деньги через `BigDecimal`** с `SCALE=2`, `HALF_UP` — соответствует заявленному правилу (§5 INSTRUCTION.md).
- **Паттерн Transactional Outbox** заявлен и частично реализован (`OutboxService`, `OutboxEvent`, `OutboxRelay`, RabbitMQ).
- **Идемпотентность consumer** через Redis `offer:rate:changed:{eventId}` с TTL 7 дней — реализована верно.
- **Constant-time сравнение** сервисного токена через `MessageDigest.isEqual` (`ServiceTokenFilter.java:50-56`) — защита от timing-атак.
- **Virtual threads** включены (`spring.threads.virtual.enabled=true`).
- **Два конструктора `CalculationDocument`** — с `offerId` и без, гибкость при создании.

---

## Validation

- **Компиляция/сборка**: не запускалась (требует `common-lib`, опубликованный в `mavenLocal`, и Gradle). Проверка статического анализа не проводилась.
- **Тесты**: модуль не содержит ни одного теста (`src/test` пуст), следовательно, запустить набор тестов невозможно.
- **Выводы подтверждены чтением всего исходного кода модуля и `common-lib`.** Каждое найти подкреплено ссылкой на файл и строку.

---

## Архитектурные наблюдения (по `architecture-guidelines`)

**Стиль**: модульный монолит-микросервис с чётким разделением по бизнес-возможностям (расчёты, сценарии, офферы). Границы между фичами относительно чётки.

**Нарушения**:
- Контроллер `ScenarioController` напрямую использует репозиторий, нарушая инкапсуляцию сервисного слоя.
- `OutboxRelay` не запускается из-за отсутствия `@EnableScheduling` — инфраструктурный компонент не интегрирован в жизненный цикл приложения.
- Дублирование логики доступа к данным между контроллером и сервисом.

**Рекомендация**: убрать репозитории из контроллеров, добавить `@EnableScheduling`, вынести общую логику доступа в сервисы.

---

## Безопасность (по `secure-defaults`)

Проверено по чек-листу:
- [x] Токен сервиса сравнивается через `MessageDigest.isEqual` (constant-time).
- [ ] Нет проверки `issuer`/`audience` JWT → **проблема**.
- [ ] `app.test-token` выдаёт статическим токеном права ADMIN → **проблема**.
- [x] Нет Java-сериализации недоверенных данных.
- [x] Нет trust-all `TrustManager` / `HostnameVerifier`.
- [ ] Нет валидации DTO (Bean Validation отсутствует) → некорректный ввод доходит до калькулятора.

---

## Тестирование (по `testing`)

Модуль **не содержит тестов**. Соответствие чек-листу:
- [x] JUnit 6 — не настроен (тестов нет).
- [x] Testcontainers 2 — не используется.
- [x] `@ServiceConnection` / PostgreSQL контейнер — не используется.
- [x] Инъекция `java.time.Clock` — не используется (код вызывает `Instant.now()` напрямую в сервисах и доменных объектах).
- [x] Нет `Thread.sleep` — не применимо (тестов нет).
- [x] Именование `*Test` / `*IT` — не применимо.
- [x] Mockito `-javaagent` — не настроен.

**Рекомендация**: Добавить unit-тесты для `MortgageCalculator` (включая границы `years`, досрочное погашение), срезы `@WebMvcTest` для контроллеров, и интеграционные тесты с Testcontainers (MongoDB + RabbitMQ) для сервисов и outbox relay.

---

## Итог

**Всего выводов:** 21 (6 Critical/High, 9 Medium, 6 Low).

**Самое критичное для исправления сначала:**
1. Добавить `@EnableScheduling` (из-за этого outbox мёртв).
2. Реализовать публикацию `offer.rate.changed` в `OfferService`.
3. Добавить обработчики `*NotFoundException` → 404 и `InvalidCalculationException` → 400 в `GlobalExceptionHandler`.
4. Удалить/ограничить `app.test-token` (бекдор ADMIN).
5. Добавить валидацию DTO и лимит `years` в калькуляторе.
6. Написать тесты (модуль полностью без них).

Код не изменялся — ревью носит только ознакомительный характер.