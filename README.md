# Task Manager

Итоговый проект модуля Spring курса JavaRush. REST API для управления задачами: регистрация, вход, CRUD задач, фильтры, статистика, метрики и контейнерный запуск.

Сейчас доступны регистрация, вход по JWT, полный CRUD своих задач, фильтрация, сортировка, недельная статистика, логи HTTP-запросов и защищённые метрики Actuator. Администратор может прочитать чужую задачу по ID.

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

## Требования

- JDK 21
- PostgreSQL для запуска приложения
- Для `./mvnw -B verify` база PostgreSQL не нужна: тесты используют H2

## Запуск

1. Поднимите PostgreSQL и создайте базу `taskmanager`.
2. Скопируйте пример окружения и задайте реквизиты PostgreSQL:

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

3. Загрузите `.env` в окружение процесса и запустите приложение:

```bash
set -a
source .env
set +a
./mvnw spring-boot:run
```

Приложение слушает `http://127.0.0.1:8080`. При первом запуске на пустой базе создаётся схема из `schema.sql`. Повторный запуск сохраняет уже записанные данные.

Логи запросов всегда пишутся в stdout. Файл для будущего Logstash включается отдельно и базовому запуску не нужен:

```bash
export LOG_FILE_PATH=logs/task-manager.log
```

Для будущего Compose-профиля `observability` понадобятся путь `logs/task-manager.log`, открытый `/actuator/health` и JWT для `/actuator/prometheus`.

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
