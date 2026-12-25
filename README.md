# Task Manager

[![CI](https://github.com/Aberezhnoy1980/javarush-task-manager/actions/workflows/ci.yml/badge.svg)](https://github.com/Aberezhnoy1980/javarush-task-manager/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5.16-6DB33F?logo=springboot&logoColor=white)
![Spring Security](https://img.shields.io/badge/Spring%20Security-JWT-6DB33F?logo=springsecurity&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)
![Prometheus](https://img.shields.io/badge/Prometheus-metrics-E6522C?logo=prometheus&logoColor=white)

Итоговый проект модуля Spring курса JavaRush. REST API для управления задачами: регистрация, вход, CRUD, фильтры, статистика, метрики и контейнерный запуск.

Пользователь регистрируется, входит по JWT и работает только со своими задачами. Администратор может прочитать чужую задачу по ID. Каждый HTTP-запрос пишется в JSON-лог. Health открыт, metrics и Prometheus требуют JWT.

## Стек

- Java 21
- Spring Boot 3.5.16
- Spring Web
- Spring Data JPA
- Spring Security + JWT
- PostgreSQL 16
- Spring Boot Actuator
- Micrometer Prometheus
- Maven Wrapper
- Docker Compose
- Prometheus, Elasticsearch, Logstash, Kibana — профиль `observability`

## Требования

- JDK 21 для ручного запуска
- Python 3 для команды подготовки `JWT_SECRET`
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

Образ приложения: [hub.docker.com/r/aberezhnoy1980/task-manager](https://hub.docker.com/r/aberezhnoy1980/task-manager). Тег `dev` указывает на последнюю успешную сборку ветки `dev`.

Демонстрационный стенд: [https://tasks.siteappika.ru](https://tasks.siteappika.ru). Health: [https://tasks.siteappika.ru/actuator/health](https://tasks.siteappika.ru/actuator/health).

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

## Тесты

```bash
./mvnw -B verify
```

## Профиль observability

Профиль поднимает Prometheus, Elasticsearch, Logstash и Kibana вместе с приложением и PostgreSQL. Kibana и Prometheus публикуются только на `127.0.0.1`. Elasticsearch доступен сервисам Compose во внутренней сети и на хост не публикуется.

1. Запустите базовый Compose, дождитесь health и получите JWT:

```bash
docker compose up --build --wait -d
curl -fsS http://127.0.0.1:8080/actuator/health
curl -sS -X POST http://127.0.0.1:8080/api/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"username":"metrics","email":"metrics@example.com","password":"password1"}'
TOKEN=$(curl -sS -X POST http://127.0.0.1:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"metrics","password":"password1"}' | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')
if [ -n "$TOKEN" ]; then
  mkdir -p observability/prometheus
  (umask 077; printf '%s' "$TOKEN" > observability/prometheus/token)
  chmod 600 observability/prometheus/token
else
  printf '%s\n' 'Вход не вернул JWT. Проверьте ответ API перед запуском профиля.' >&2
fi
```

Файл `observability/prometheus/token` в Git не попадает и в Docker-образ не копируется. Prometheus читает его как Bearer-токен для `/actuator/prometheus`.

2. Запустите профиль:

```bash
docker compose --profile observability up --build --wait -d
```

3. Проверьте Prometheus: откройте `http://127.0.0.1:9090/targets`. Цель `task-manager` должна быть `UP`. Метрики приложения видны в запросе `http_server_requests_seconds_count`.

4. Проверьте Kibana: откройте `http://127.0.0.1:5601`, создайте data view `task-manager-*` с полем времени `@timestamp`. После HTTP-запроса к API в Discover должна появиться запись с `logger_name=http.access`.

Токен живёт `JWT_EXPIRATION_MS` миллисекунд, по умолчанию один час. Когда Prometheus начнёт получать `401`, выполните вход ещё раз, перезапишите `observability/prometheus/token` и перезапустите Prometheus:

```bash
TOKEN=$(curl -sS -X POST http://127.0.0.1:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"metrics","password":"password1"}' | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')
if [ -n "$TOKEN" ]; then
  (umask 077; printf '%s' "$TOKEN" > observability/prometheus/token)
  docker compose --profile observability restart prometheus
else
  printf '%s\n' 'Вход не вернул JWT. Файл токена оставлен без изменений.' >&2
fi
```

Остановка профиля:

```bash
docker compose --profile observability down
```

## API

Открытые маршруты: `POST /api/auth/register`, `POST /api/auth/login`, `GET /actuator/health`. Остальные требуют JWT.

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

Регистрация, вход, CRUD, фильтр и статистика. ID задачи берётся из ответа создания:

```bash
curl -sS -X POST http://127.0.0.1:8080/api/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"username":"alice","email":"alice@example.com","password":"password1"}'

TOKEN=$(curl -sS -X POST http://127.0.0.1:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"alice","password":"password1"}' | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')

printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS http://127.0.0.1:8080/api/users/me -H @-

TASK_JSON=$(printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS -X POST http://127.0.0.1:8080/api/tasks \
  -H @- \
  -H 'Content-Type: application/json' \
  -d '{"title":"Write report","description":"Stage 3","deadline":"2026-12-25"}')
TASK_ID=$(printf '%s' "$TASK_JSON" | sed -n 's/.*"id":\([0-9][0-9]*\).*/\1/p')

printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS \
  'http://127.0.0.1:8080/api/tasks?status=PENDING&sort=deadline,asc' -H @-

printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS "http://127.0.0.1:8080/api/tasks/${TASK_ID}" -H @-

printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS -X PUT "http://127.0.0.1:8080/api/tasks/${TASK_ID}" \
  -H @- \
  -H 'Content-Type: application/json' \
  -d '{"title":"Write report","status":"DONE"}'

printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS \
  'http://127.0.0.1:8080/api/tasks/stats?period=week' -H @-

printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS -X DELETE "http://127.0.0.1:8080/api/tasks/${TASK_ID}" -H @-
```

Без токена или с чужим токеном защищённые запросы задачу не отдают.

Метрики без токена недоступны. После входа используйте полученный `$TOKEN`:

```bash
curl -sS -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8080/actuator/metrics
printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS http://127.0.0.1:8080/actuator/metrics -H @-
printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS http://127.0.0.1:8080/actuator/prometheus -H @-
```

После запроса в stdout появляется строка вида:

```text
{"@timestamp":"...","message":"http_request","logger_name":"http.access","method":"GET","path":"/api/tasks","status":200,"durationMs":12,"user":"alice"}
```

## CI/CD

GitHub Actions на ветке `dev` выполняет:

1. `./mvnw -B verify`
2. проверку `docker compose config` и smoke-запуск базового Compose
3. публикацию образа `aberezhnoy1980/task-manager:<sha>` и `aberezhnoy1980/task-manager:dev` в Docker Hub
4. деплой на VPS: обновление `compose.prod.yaml`, `pull` образа и `docker compose up --wait`

На сервере приложение слушает только `127.0.0.1:8080`. Caddy отдаёт HTTPS на `tasks.siteappika.ru`. Секреты стенда лежат в `/opt/task-manager/.env` и в GitHub Secrets, в репозиторий не попадают.

## Диаграммы

### Компоненты

```mermaid
flowchart LR
  Client[HTTP client]
  App[Task Manager]
  Db[(PostgreSQL)]
  Logs[JSON log file]
  Prom[Prometheus]
  Elastic[Elasticsearch]
  Logstash[Logstash]
  Kibana[Kibana]

  Client --> App
  App --> Db
  App --> Logs
  Prom -->|JWT scrape| App
  Logs --> Logstash
  Logstash --> Elastic
  Kibana --> Elastic
```

Базовый Compose поднимает клиентский контур `App + PostgreSQL`. Prometheus, Logstash, Elasticsearch и Kibana входят только в профиль `observability`.

### Архитектура

```mermaid
flowchart TB
  Request[HTTP request]
  subgraph SecurityFilterChain
    AccessLog[RequestLoggingFilter]
    JwtFilter[JwtAuthenticationFilter]
    Authz[Authorization]
  end
  Controllers[REST controllers]
  Services[Services]
  Repos[Spring Data repositories]
  Db[(PostgreSQL)]

  Request --> AccessLog
  AccessLog --> JwtFilter
  JwtFilter --> Authz
  Authz --> Controllers
  Controllers --> Services
  Services --> Repos
  Repos --> Db
```

### Классы

```mermaid
classDiagram
  class User {
    Long id
    String username
    String email
    String password
    Role role
  }
  class Task {
    Long id
    String title
    String description
    LocalDate deadline
    TaskStatus status
    Instant completedAt
  }
  class AuthController
  class UserController
  class TaskController
  class AuthService
  class TaskService
  class CurrentUserService
  class JwtAuthenticationFilter
  class JwtService
  class UserRepository
  class TaskRepository

  User "1" --> "*" Task
  AuthController --> AuthService
  UserController --> CurrentUserService
  TaskController --> TaskService
  AuthService --> UserRepository
  AuthService --> JwtService
  TaskService --> TaskRepository
  TaskService --> CurrentUserService
  CurrentUserService --> UserRepository
  JwtAuthenticationFilter --> JwtService
```

### Зависимости

```mermaid
flowchart TB
  App[task-manager]
  Web[spring-boot-starter-web]
  Security[spring-boot-starter-security]
  Jpa[spring-boot-starter-data-jpa]
  Actuator[spring-boot-starter-actuator]
  Prometheus[micrometer-registry-prometheus]
  Jwt[jjwt]
  Pg[postgresql]
  H2[h2 tests]

  App --> Web
  App --> Security
  App --> Jpa
  App --> Actuator
  App --> Prometheus
  App --> Jwt
  App --> Pg
  App --> H2
```
