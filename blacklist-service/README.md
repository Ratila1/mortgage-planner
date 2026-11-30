# blacklist-service — сервис чёрного списка

Спецификация и решения — в [BLACKLIST.md](../BLACKLIST.md).

Хранит записи чёрного списка (ведёт админ) и отвечает другим сервисам, есть ли человек в списке.
Сейчас его спрашивает скоринг `credit-policy`: попадание в список — стоп-фактор `BLACKLISTED`, класс F.

- Порт 8093, context path `/blacklist`. Снаружи через nginx доступен только админский API и Swagger:
  http://localhost:8080/blacklist/swagger-ui.html. Путь `/blacklist/internal/` nginx не отдаёт (404).
- Своя БД `nosurprise_blacklist` (её создаёт `db-init` в docker-compose).
- Админский API — access-токен админа монолита; внутренний API — заголовок `X-Service-Key`
  (`BLACKLIST_SERVICE_KEY`, общий с credit-policy).

## Админский API

```bash
TOKEN=$(curl -s -H 'Content-Type: application/json' -d '{"email":"admin@nosurprise.local","password":"admin12345"}' \
  http://localhost:8080/api/auth/login | jq -r .accessToken)
B=http://localhost:8080/blacklist
curl -s -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"phone":"+375291234567","reason":"Не выходит на связь, просрочка 45 дней"}' $B/api/admin/blacklist
curl -s -G -H "Authorization: Bearer $TOKEN" --data-urlencode 'query=375291234567' $B/api/admin/blacklist
curl -s -X DELETE -H "Authorization: Bearer $TOKEN" $B/api/admin/blacklist/<id>
```

## Внутренний API (из docker-сети)

```bash
docker compose exec credit-policy curl -s -H "X-Service-Key: $BLACKLIST_SERVICE_KEY" -H 'Content-Type: application/json' \
  -d '{"phone":"+375291234567"}' http://blacklist-service:8093/blacklist/internal/v1/checks
# {"blacklisted":true,"entryIds":["…"]}
```

## Тесты

```bash
cd blacklist-service
gradle test              # unit (без Docker)
gradle integrationTest   # Testcontainers Postgres: API целиком и разграничение доступа
```
