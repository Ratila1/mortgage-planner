# BLACKLIST.md — сервис чёрного списка (blacklist-service)

Чёрный список раньше был частью `credit-policy` (CREDIT_POLICY.md §7.4). Его вынесли в отдельный сервис
`blacklist-service/`, чтобы у каждого сервиса была одна задача: credit-policy считает скоринг,
blacklist-service хранит записи чёрного списка и отвечает на вопрос «есть ли человек в списке».
Правила самого списка не изменились.

## 1. Что такое чёрный список

| | Блокировка (в монолите) | Чёрный список (blacklist-service) |
|---|---|---|
| Что запрещает | вход в аккаунт | только новые займы (стоп-фактор скоринга `BLACKLISTED`, класс F) |
| По каким данным | `user_id` | телефон **или** фамилия + имя (+ отчество, если указано) + дата рождения |
| Может ли должник войти и погасить займ | нет | да |
| Кто ставит | админ | админ: с причиной и необязательным сроком. Снимает тоже админ, запись при этом не удаляется |

Автоматически в чёрный список никто не попадает.

## 2. Устройство

```
админ (JWT монолита, роль ADMIN) ──► nginx /blacklist/api/admin/** ──► blacklist-service ──► БД nosurprise_blacklist
credit-policy (X-Service-Key) ─────► blacklist-service:8093/blacklist/internal/v1/checks   (только docker-сеть)
```

- Spring Boot 4.0.9, Java 25, порт 8093, context path `/blacklist`.
- Своя БД `nosurprise_blacklist` (Flyway). В базы других сервисов не ходит.
- RabbitMQ не использует: проверка идёт синхронным HTTP-вызовом (§7).

## 3. Данные (`V1__blacklist.sql`)

Таблица `blacklist_entries` устроена так же, как раньше в credit-policy:

- колонки: `id`, `phone`, `last_name_norm`, `first_name_norm`, `middle_name_norm`, `birth_date`, `reason`,
  `added_by`, `created_at`, `expires_at`, `removed_at`, `removed_by`;
- ограничение CHECK: обязателен телефон **или** фамилия + имя + дата рождения;
- имена хранятся нормализованными: нижний регистр, ё → е;
- запись активна, пока `removed_at IS NULL` и срок не истёк (`expires_at` пуст или ещё в будущем);
- частичные индексы по телефону и по ФИО + дате рождения построены только по неснятым записям.

## 4. API

### 4.1 Админский API (роль ADMIN, снаружи через nginx)

| Метод | Путь | Что делает |
|---|---|---|
| GET | `/blacklist/api/admin/blacklist?query=&activeOnly=&page=&size=` | Список с поиском |
| POST | `/blacklist/api/admin/blacklist` | Добавить запись: `{phone?, lastName?, firstName?, middleName?, birthDate?, reason, expiresAt?}` |
| DELETE | `/blacklist/api/admin/blacklist/{id}` | Снять запись (мягко: запись остаётся, заполняется `removed_at`) |

Пути и тела запросов те же, что были в credit-policy, поменялся только префикс:
`/credit-policy/api/admin/blacklist` → `/blacklist/api/admin/blacklist`.

### 4.2 Внутренний API (только для сервисов)

```
POST /blacklist/internal/v1/checks
X-Service-Key: <BLACKLIST_SERVICE_KEY>
{"phone":"+375291234567","lastName":"Иванова","firstName":"Анна","middleName":null,"birthDate":"1981-05-02"}

200 {"blacklisted": true, "entryIds": ["uuid"]}
```

- Совпадение засчитывается, если у активной записи совпадает телефон **или** совпадают фамилия, имя и дата
  рождения. Отчество сравнивается, только если оно указано в записи.
- Метод POST, а не GET: ФИО и телефон не должны попадать в URL и access-логи.
- Причину внесения ответ не содержит: потребителю нужен только сам факт, причину видит админ.
  `entryIds` нужны для аудита у вызывающего сервиса.

## 5. Доступ

В сервисе две цепочки Spring Security.

| Пути | Чем проходят | Чем не пройти |
|---|---|---|
| `/internal/**` | заголовок `X-Service-Key` (сравнение за постоянное время) | JWT, даже админский |
| `/api/admin/**` | access-токен монолита (HS256, общий `JWT_SECRET`, claim `roles`), нужна роль `ADMIN` | служебный ключ |
| Swagger, `/actuator/health` | открыты | — |

- Если `BLACKLIST_SERVICE_KEY` не задан, внутренний API отвечает 401 на любой запрос.
- nginx отдаёт на `/blacklist/internal/` ответ 404, поэтому снаружи внутренний API недоступен даже с ключом.
- Ошибки возвращаются в формате `application/problem+json` с полем `code`, как в монолите:
  - `UNAUTHORIZED` — нет access-токена;
  - `INVALID_SERVICE_KEY` — нет служебного ключа или он неверный;
  - `FORBIDDEN` — у токена нет роли ADMIN;
  - `BLACKLIST_ENTRY_NOT_FOUND`;
  - `BLACKLIST_KEY_REQUIRED` — в записи нет ни телефона, ни ФИО + даты рождения.

## 6. Настройка

| Переменная | Сервис | Зачем |
|---|---|---|
| `JWT_SECRET` | blacklist-service | тот же секрет, что у монолита |
| `BLACKLIST_SERVICE_KEY` | blacklist-service и credit-policy | общий ключ внутреннего API. Без него credit-policy не стартует |
| `BLACKLIST_DB_URL` / `_USER` / `_PASSWORD` | blacklist-service | своя БД (в compose её создаёт `db-init`) |
| `BLACKLIST_URL` | credit-policy | адрес сервиса, по умолчанию `http://blacklist-service:8093/blacklist` |

## 7. Как скоринг проверяет чёрный список

`ScoringService` в credit-policy вызывает `BlacklistClient.isBlacklisted(...)` синхронно, перед расчётом
(таймаут 2 с). При повторной доставке уже посчитанного запроса вызова нет: возвращается сохранённый результат.

Если проверка не удалась (сервис недоступен, таймаут, 401, 5xx), credit-policy работает по принципу fail closed:

1. Скоринг без проверки чёрного списка не считается. Решение «не в списке» по умолчанию было бы дырой:
   должник из чёрного списка получил бы займ, пока сервис лежит.
2. Исключение запускает повтор доставки из RabbitMQ: 3 попытки (1 с, 2 с), затем сообщение уходит в DLQ.
3. Заявка в монолите остаётся в «скоринг в процессе». Когда сервис поднимется, админ запрашивает скоринг повторно
   (CREDIT_POLICY.md §6.3).

Компромисс: появилась синхронная зависимость. Пока blacklist-service лежит, новые заявки не скорятся.
Альтернатива — держать копию списка в credit-policy и обновлять её событиями. Это надёжнее при сбоях, но
сложнее и даёт задержку между внесением в список и его применением; решили, что это пока не нужно.

## 8. Тесты

```bash
cd blacklist-service
gradle test              # unit: служебный ключ (без Docker)
gradle integrationTest   # Testcontainers Postgres: админ добавляет/снимает, сервис проверяет; чужие ключи не работают
```

В credit-policy `ScoringFlowIntegrationTest` подменяет `BlacklistClient` моком: проверяет стоп-фактор
`BLACKLISTED` и то, что при повторной доставке чёрный список повторно не запрашивается.

## 9. Перенос записей из credit-policy

Миграция credit-policy `V3__blacklist_moved_out.sql` удаляет таблицу `blacklist_entries` из `nosurprise_scoring`.
Если в старой таблице есть записи, которые нужно сохранить, выгрузите их **до** первого запуска новой credit-policy.
Структура таблицы та же, поэтому хватает `\copy`:

```bash
# 1) до обновления: выгрузить
docker compose exec -T postgres psql -U nosurprise -d nosurprise_scoring -c "\copy blacklist_entries to stdout" > blacklist.tsv
# 2) поднять новую версию; blacklist-service создаст таблицу; затем загрузить
docker compose exec -T postgres psql -U nosurprise -d nosurprise_blacklist -c "\copy blacklist_entries from stdin" < blacklist.tsv
```

Если записей нет (обычная ситуация для локальной разработки), ничего делать не нужно.
