# common-lib — общие классы для сервисов

Библиотека без Spring Boot: деньги, коды ошибок, часы, общие DTO событий и утилиты RFC 7807.

- Сборка/публикация: `gradle publishToMavenLocal`.
- Подключение в сервисе:

```groovy
repositories {
    mavenLocal()
    mavenCentral()
}

dependencies {
    implementation 'dev.nosurprise:common-lib:0.0.1-SNAPSHOT'
}
```

Содержимое:

- `dev.nosurprise.common.Money` — единая политика денег (BigDecimal, SCALE=2, HALF_UP, MC).
- `dev.nosurprise.common.problem.ErrorCode` — стабильные коды ошибок HTTP API (поле `code` в ProblemDetail).
- `dev.nosurprise.common.clock.ClockUtils` — утилита времени UTC (Instant.now(), ZoneId UTC) без Spring.
- `dev.nosurprise.common.event.DomainEvent` — маркер доменного события: `eventId`, `occurredAt`, `schemaVersion`.
- `dev.nosurprise.common.event.ExportPdfRequested` — запрос генерации PDF (routing key `export.pdf.requested`).
- `dev.nosurprise.common.event.PdfReady` — PDF сгенерирован и сохранён (routing key `pdf.ready`).
- `dev.nosurprise.common.event.MailRequested` — запрос отправки письма (routing key `mail.requested`).
- `dev.nosurprise.common.event.OfferRateChanged` — изменение ставки банковского предложения (routing key `offer.rate.changed`).
- `dev.nosurprise.common.event.ScenarioRecalculated` — пересчёт сценария ипотеки (routing key `scenario.recalculated`).
- `dev.nosurprise.common.problem.ProblemJson` — сборка тела ProblemDetail (RFC 7807) без Spring.

Все DTO событий — `record` с полями `eventId`, `occurredAt`, `schemaVersion` и версией схемы `SCHEMA_VERSION = 1`.
