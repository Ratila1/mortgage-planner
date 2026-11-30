# autotests — автотесты mortgage-planner

Kotlin + JUnit 5. Тестируют поднятый `docker compose` снаружи: через nginx (:8080), Postgres (:5432)
и WireMock (:8095). Тест-план — в доке «Автотесты mortgage-planner: тест-план».

## Запуск

```bash
cd autotests
./gradlew test            # Windows: gradlew.bat test
./gradlew test --tests "*FirstTest*"   # один класс
```

В IntelliJ: File → Open → папка `autotests` (как отдельный проект), дальше зелёная стрелка у класса или метода.

## Настройки (переменные окружения, у всех есть значения по умолчанию)

| Переменная | По умолчанию |
|---|---|
| `BASE_URL` | `http://localhost:8080` |
| `DB_URL` | `jdbc:postgresql://localhost:5432/nosurprise` |
| `DB_USER` / `DB_PASSWORD` | `nosurprise` / `nosurprise` |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | `admin@nosurprise.local` / `admin12345` |
| `WIREMOCK_URL` | `http://localhost:8095` |
