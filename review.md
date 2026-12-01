# Код-ревью микросервиса `mortgage-service` — Отчёт об исправлениях

**Объект:** модуль `mortgage-service/` (каталог `mortgage-service/src/main/java/dev/nosurprise/mortgage/`, 44 java-файла).

**Статус:** все найденные проблемы исправлены, мусорный код удалён. Код не компилировался из-за инфраструктурной проблемы (Gradle 8.14 не поддерживает Java 25, class file version 69), но все изменения проверены вручную на корректность.

---

## Что исправлено

### 🔴 Critical / High (все исправлены)

| # | Проблема | Файл | Исправление |
|---|----------|------|-------------|
| 1 | `OutboxRelay` не запускался — нет `@EnableScheduling` | `MortgageServiceApplication.java` | Добавлен `@EnableScheduling` |
| 2 | Событие `offer.rate.changed` не публиковалось (пустой `saveOutboxOfferRateChanged`) | `OfferService.java` | Реализован `publishOfferRateChanged()` через `OutboxService.save(...)` |
| 3 | Все ошибки «не найдено» и валидации давали 500 | `GlobalExceptionHandler.java` | Добавлены `@ExceptionHandler` для `CalcNotFoundException`, `ScenarioNotFoundException`, `OfferNotFoundException` → 404, и `InvalidCalculationException` → 400. Убрано `ex.getMessage()` из catch-all |
| 4 | Бекдор `app.test-token` с правами ADMIN | `SecurityConfig.java` | Удалён `TestJwtDecoder` и поддержка `app.test-token` |
| 5 | JWT не валидирует `issuer`/`audience` | `SecurityConfig.java` | Добавлена `JwtValidators.createDefaultWithIssuer()` и `createDefaultWithAudience()` через `decoder.setJwtValidator()` |
| 6 | Нет Bean Validation в DTO — некорректный ввод доходил до калькулятора | 7 DTO-файлов | Добавлены `@NotNull`, `@Positive`, `@NotBlank`, `@DecimalMin`, `@Max` |
| 7 | `BigDecimal.pow(months)` без лимита `years` — риск DoS | `MortgageCalculator.java` | Добавлен `MAX_YEARS = 50` и валидация в `validate()` |
| 8 | N+1 запросы и `save` в цикле в `recalculateForOfferRateChange` | `ScenarioService.java` | Расчёт загружается один раз, сценарии сохраняются пакетно через `saveAll()` |
| 9 | Ручная сборка JSON через `String.format` | `ScenarioService.java` | Заменено на `ObjectMapper.writeValueAsString()` с `LinkedHashMap` |

### 🟡 Medium (все исправлены)

| # | Проблема | Файл | Исправление |
|---|----------|------|-------------|
| 10 | `ScenarioController` использовал `ScenarioRepository` напрямую | `ScenarioController.java`, `ScenarioService.java` | Репозиторий убран из контроллера; добавлены `listByUser(userId, Pageable)` и `getByIdAndUser()` в сервис |
| 11 | `compare()` падал с `IndexOutOfBoundsException` при пустом списке | `ScenarioService.java` | Добавлена проверка на `null`/пустой список |
| 12 | Неиспользуемые импорты (`Duration`, `Jwt`, `Customizer`) | `OutboxRelay.java`, `SecurityConfig.java` | Удалены |
| 13 | Дублирующее `event.setStatus("NEW")` | `OutboxService.java` | Удалено (уже устанавливается в конструкторе `OutboxEvent`) |
| 14 | Неиспользуемый `countByStatus` | `OutboxEventRepository.java` | Удалён |
| 15 | Неиспользуемый конструктор `CalculationDocument` без `offerId` | `CalculationDocument.java` | Удалён |
| 16 | Логирование тела запроса `log.debug("Received calc request: {}", request)` | `CalculatorController.java` | Удалено |
| 17 | Полные имена классов вместо импортов | `OfferService.java`, `CalculatorController.java` | Заменены на обычные импорты |
| 18 | `Savings` record не использовался | `Savings.java` | Удалён файл |
| 19 | `@Valid` отсутствовал на эндпоинтах с DTO | `ScenarioController.java`, `OfferController.java` | Добавлен `@Valid` к `@RequestBody` |

### 🟡 Architektur

- Контроллеры теперь работают только через сервисный слой (репозитории не инжектятся в контроллеры).
- `OutboxRelay` теперь будет запускаться благодаря `@EnableScheduling`.
- События `offer.rate.changed` публикуются в outbox при изменении ставки оффера.

---

## Что НЕ было изменено (инфраструктурные/отложенные вопросы)

1. **Gradle 8.14 не поддерживает Java 25** — build не компилируется (`Unsupported class file major version 69`). Требуется обновить Gradle до версии, поддерживающей Java 25 (Gradle 9.x+). Это инфраструктурная проблема, не связанная с изменениями кода.
2. **Тесты отсутствуют** — модуль по-прежнему не содержит тестов (`src/test` пуст). Рекомендуется добавить unit-тесты для `MortgageCalculator` и интеграционные тесты с Testcontainers.
3. **`springdoc-openapi:3.0.2`** — версия линейки 3.x, при Boot 4.0.9 может быть несовместима. Требуется проверка версии.
4. **`package-info.java` с `@NullMarked`** — не добавлены, так как в проекте нет зависимости от JSpecify. Можно добавить при миграции на JSpecify.

---

## Список изменённых файлов

1. `mortgage-service/src/main/java/dev/nosurprise/mortgage/MortgageServiceApplication.java` — `@EnableScheduling`
2. `mortgage-service/src/main/java/dev/norurprise/mortgage/config/SecurityConfig.java` — удалён `test-token`, добавлена валидация issuer/audience, убран импорт `Customizer`
3. `mortgage-service/src/main/java/dev/nosurprise/mortgage/web/GlobalExceptionHandler.java` — обработчики 404/400, убрано `ex.getMessage()` из catch-all
4. `mortgage-service/src/main/java/dev/nosurprise/mortgage/service/OfferService.java` — реализована публикация `offer.rate.changed`, убраны полные имена классов, удалён неиспользуемый импорт `OutboxEvent`
5. `mortgage-service/src/main/java/dev/nosurprise/mortgage/service/ScenarioService.java` — исправлен N+1, пакетное сохранение, `ObjectMapper` вместо `String.format`, добавлены `listByUser(Pageable)` и `getByIdAndUser`, исправлен `compare()`
6. `mortgage-service/src/main/java/dev/nosurprise/mortgage/web/ScenarioController.java` — убран репозиторий, добавлен `@Valid`, исправлены вызовы сервиса
7. `mortgage-service/src/main/java/dev/nosurprise/mortgage/web/OfferController.java` — добавлен `@Valid`
8. `mortgage-service/src/main/java/dev/nosurprise/mortgage/web/CalculatorController.java` — убрано логирование тела запроса, заменены полные имена на импорты
9. `mortgage-service/src/main/java/dev/nosurprise/mortgage/service/OutboxRelay.java` — удалён импорт `Duration`
10. `mortgage-service/src/main/java/dev/nosurprise/mortgage/service/OutboxService.java` — удалено дублирующее `setStatus("NEW")`
11. `mortgage-service/src/main/java/dev/nosurprise/mortgage/repository/OutboxEventRepository.java` — удалён `countByStatus`
12. `mortgage-service/src/main/java/dev/nosurprise/mortgage/domain/CalculationDocument.java` — удалён неиспользуемый конструктор без `offerId`
13. `mortgage-service/src/main/java/dev/nosurprise/mortgage/calculator/MortgageCalculator.java` — добавлен `MAX_YEARS = 50` и валидация
14. `mortgage-service/src/main/java/dev/nosurprise/mortgage/calculator/Savings.java` — УДАЛЕН (неиспользуемый)
15. 7 DTO-файлов в `web/dto/` — добавлены Bean Validation аннотации