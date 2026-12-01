# pdf-service — генерация и хранение PDF

Микросервис для асинхронной генерации PDF-документов (договоры, расчёты, справки).
Хранит файлы в MongoDB GridFS (бакет `pdfs`), метаданные — в коллекции `pdf_documents`.

## Порт / Контекст
- Port: **8094**
- Context-path: **/pdf**
- Swagger UI: `http://localhost:8094/pdf/swagger-ui.html`
- Health: `http://localhost:8094/pdf/actuator/health`

## Зависимости
- MongoDB (uri: `MONGODB_URI`, по умолчанию `mongodb://localhost:27017/nosurprise_pdf`)
- RabbitMQ (host/port/user/password через env)
- common-lib (mavenLocal)

## Конфигурация (env)
| Переменная | Описание | По умолчанию |
|---|---|---|
| `MONGODB_URI` | URI MongoDB | `mongodb://localhost:27017/nosurprise_pdf` |
| `RABBITMQ_HOST` | Хост RabbitMQ | `localhost` |
| `RABBITMQ_PORT` | Порт RabbitMQ | `5672` |
| `RABBITMQ_USER` | Пользователь | `guest` |
| `RABBITMQ_PASSWORD` | Пароль | `guest` |
| `AUTH_JWKS_URI` | JWKS URI auth-сервиса | — |
| `AUTH_ISSUER` | Issuer JWT | — |
| `AUTH_AUDIENCE` | Audience JWT | `mortgage-planner` |
| `PDF_SERVICE_TOKEN` | Сервис-ту-сервис токен | — |

## События (RabbitMQ, exchange `domain.events`)

### Входящие
| Routing key | Очередь | DTO (common-lib) | Описание |
|---|---|---|---|
| `export.pdf.requested` | `export.pdf.q` | `ExportPdfRequested` | Запрос генерации PDF |

### Исходящие
| Routing key | DTO | Описание |
|---|---|---|
| `pdf.ready` | `PdfReady` | PDF сгенерирован и сохранён |

**Идемпотентность:** уникальный индекс по `eventId` в коллекции `pdf_documents`. Повторная доставка не создаёт дубль.

## REST API (внутренние, `X-Service-Token`)

| Метод | Путь | Описание |
|---|---|---|
| `GET` | `/pdf/api/internal/documents/{pdfId}` | Скачать файл (Content-Type: application/pdf) |
| `GET` | `/pdf/api/internal/documents?ownerType=&ownerId=` | Список метаданных владельца |

## Локальный запуск

```bash
# 1. Поднять инфраструктуру
docker run -d --name mongo -p 27017:27017 mongo:7
docker run -d --name rabbitmq -p 5672:5672 -p 15672:15672 rabbitmq:3-management

# 2. Собрать и опубликовать common-lib
cd common-lib && ./gradlew publishToMavenLocal

# 3. Запустить сервис
cd pdf-service && ./gradlew bootRun
```

## Структура БД (MongoDB)
- **БД:** `nosurprise_pdf`
- **Коллекция метаданных:** `pdf_documents` (индексы: `eventId` unique, `ownerType+ownerId+createdAt`)
- **GridFS бакет:** `pdfs` (файлы в `fs.files`/`fs.chunks` с `metadata.bucket=pdfs`)

## Шаблоны PDF
Шаблоны хранятся в `src/main/resources/templates/` (OpenPDF/iText API). Шрифт: `fonts/DejaVuSans.ttf`.