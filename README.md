# Task Manager

Итоговый проект модуля Spring курса JavaRush. REST API для управления задачами: регистрация, вход, CRUD задач, фильтры, статистика, метрики и контейнерный запуск.

Сейчас доступны регистрация, вход по JWT, полный CRUD своих задач, фильтрация, сортировка, недельная статистика, логи HTTP-запросов, защищённые метрики Actuator и запуск через Docker Compose. Администратор может прочитать чужую задачу по ID.

## Стек

- Java 21
- Spring Boot 3.5.16
- Spring Web
- Spring Data JPA
- Spring Security + JWT
- PostgreSQL
- Spring Boot Actuator
- Micrometer Prometheus
- Maven Wrapper
- Docker Compose
- Prometheus, Elasticsearch, Logstash, Kibana — профиль `observability`

## Требования

- JDK 21 для ручного запуска
- PostgreSQL для ручного запуска приложения
- Docker и Docker Compose для контейнерного запуска
- Для `./mvnw -B verify` база PostgreSQL не нужна: тесты используют H2

## Подготовка окружения

Скопируйте пример окружения и задайте реквизиты PostgreSQL и `JWT_SECRET`:

```bash
cp .env.example .env
chmod 600 .env
python3 - <<'PY'
from pathlib import Path
import base64
import os

path = Path(".env")
secret = base64.b64encode(os.urandom(32)).decode()
lines = []
replaced = False
for line in path.read_text().splitlines():
    if line.startswith("JWT_SECRET="):
        lines.append("JWT_SECRET=" + secret)
        replaced = True
    else:
        lines.append(line)
if not replaced:
    lines.append("JWT_SECRET=" + secret)
path.write_text("\n".join(lines) + "\n")
print("JWT_SECRET записан в .env")
PY
```

`JWT_SECRET` должен быть Base64-ключом не короче 32 байт после декодирования. Заполнитель из `.env.example` приложение отклоняет при старте. Ключ пишется сразу в `.env` и в терминал не выводится.

## Запуск через Docker Compose

Базовый запуск поднимает только приложение и PostgreSQL. Данные БД хранятся в томе `postgres-data`.

```bash
docker compose up --build
```

Приложение доступно на `http://127.0.0.1:8080`. Остановка:

```bash
docker compose down
```

`docker compose down` сохраняет том PostgreSQL. Чтобы удалить данные, нужен `docker compose down -v`.

## Ручной запуск через Maven

1. Поднимите PostgreSQL и создайте базу `taskmanager`.
2. Подготовьте `.env`, как описано выше.
3. Загрузите `.env` в окружение процесса и запустите приложение:

```bash
set -a
source .env
set +a
./mvnw spring-boot:run
```

Приложение слушает `http://127.0.0.1:8080`. При первом запуске на пустой базе создаётся схема из `schema.sql`. Повторный запуск сохраняет уже записанные данные.

Логи запросов всегда пишутся в stdout. Файл для Logstash включается отдельно:

```bash
export LOG_FILE_PATH=logs/task-manager.log
```

В Compose файл всегда пишется в том `app-logs`.

## Профиль observability

Профиль поднимает Prometheus, Elasticsearch, Logstash и Kibana вместе с приложением и PostgreSQL. Kibana и Prometheus публикуются только на `127.0.0.1`. Elasticsearch доступен сервисам Compose во внутренней сети и на хост не публикуется.

1. Запустите базовый Compose и получите JWT:

```bash
docker compose up --build -d
curl -sS -X POST http://127.0.0.1:8080/api/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"username":"metrics","email":"metrics@example.com","password":"password1"}'
TOKEN=$(curl -sS -X POST http://127.0.0.1:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"metrics","password":"password1"}' | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')
mkdir -p observability/prometheus
printf '%s' "$TOKEN" > observability/prometheus/token
chmod 600 observability/prometheus/token
```

Файл `observability/prometheus/token` в Git не попадает. Prometheus читает его как Bearer-токен для `/actuator/prometheus`.

2. Запустите профиль:

```bash
docker compose --profile observability up --build -d
```

3. Проверьте Prometheus: откройте `http://127.0.0.1:9090/targets`. Цель `task-manager` должна быть `UP`. Метрики приложения видны в запросе `http_server_requests_seconds_count`.

4. Проверьте Kibana: откройте `http://127.0.0.1:5601`, создайте data view `task-manager-*` с полем времени `@timestamp`. После HTTP-запроса к API в Discover должна появиться запись с `logger_name=http.access`.

Токен живёт `JWT_EXPIRATION_MS` миллисекунд, по умолчанию один час. Когда Prometheus начнёт получать `401`, выполните вход ещё раз, перезапишите `observability/prometheus/token` и перезапустите Prometheus:

```bash
TOKEN=$(curl -sS -X POST http://127.0.0.1:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"metrics","password":"password1"}' | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')
printf '%s' "$TOKEN" > observability/prometheus/token
docker compose --profile observability restart prometheus
```

Остановка профиля:

```bash
docker compose --profile observability down
```

## Сборка

```bash
./mvnw -B verify
```

## API списка задач

`GET /api/tasks` поддерживает параметры:

- `status` — `PENDING`, `IN_PROGRESS` или `DONE`
- `deadlineFrom`, `deadlineTo` — даты ISO `YYYY-MM-DD`, границы включительны
- `sort` — `deadline,asc`, `deadline,desc`, `status,asc` или `status,desc`
- `page` — номер страницы с нуля
- `size` — размер страницы

Порядок по умолчанию — `id` по возрастанию. При сортировке по `deadline` или `status` равенство дополнительно упорядочивается по `id`. Размер страницы по умолчанию `20`, сервер ограничивает его значением `100`.

`GET /api/tasks/stats?period=week` возвращает число своих задач в `DONE` с `completed_at` за последние семь суток в UTC.

## Проверка

Health без токена:

```bash
curl -fsS http://127.0.0.1:8080/actuator/health
```

Ожидаемый ответ содержит `"status":"UP"`.

Метрики без токена недоступны. С JWT:

```bash
printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS http://127.0.0.1:8080/actuator/metrics -H @-
printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS http://127.0.0.1:8080/actuator/prometheus -H @-
```

После запроса в stdout появляется строка вида:

```text
{"@timestamp":"...","message":"http_request","logger_name":"http.access","method":"GET","path":"/api/tasks","status":200,"durationMs":12,"user":"alice"}
```

Регистрация, вход, CRUD и статистика:

```bash
curl -sS -X POST http://127.0.0.1:8080/api/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"username":"alice","email":"alice@example.com","password":"password1"}'

TOKEN=$(curl -sS -X POST http://127.0.0.1:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"alice","password":"password1"}' | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')

printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS http://127.0.0.1:8080/api/users/me -H @-

printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS -X POST http://127.0.0.1:8080/api/tasks \
  -H @- \
  -H 'Content-Type: application/json' \
  -d '{"title":"Write report","description":"Stage 3","deadline":"2026-12-25"}'

printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS \
  'http://127.0.0.1:8080/api/tasks?status=PENDING&sort=deadline,asc' -H @-

printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS http://127.0.0.1:8080/api/tasks/1 -H @-

printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS -X PUT http://127.0.0.1:8080/api/tasks/1 \
  -H @- \
  -H 'Content-Type: application/json' \
  -d '{"title":"Write report","status":"DONE"}'

printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS \
  'http://127.0.0.1:8080/api/tasks/stats?period=week' -H @-

printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS -X DELETE http://127.0.0.1:8080/api/tasks/1 -H @-
```

Без токена или с чужим токеном защищённые запросы задачу не отдают.
