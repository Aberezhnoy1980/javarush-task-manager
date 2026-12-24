# Task Manager

Итоговый проект модуля Spring курса JavaRush. REST API для управления задачами: регистрация, вход, CRUD задач, фильтры, метрики и контейнерный запуск.

Сейчас доступны регистрация, вход по JWT, текущий пользователь и создание/чтение своей задачи. Список, остальные CRUD-операции, фильтры и статистика появятся на следующем этапе.

## Стек

- Java 21
- Spring Boot 3.5.16
- Spring Web
- Spring Data JPA
- Spring Security + JWT
- PostgreSQL
- Spring Boot Actuator
- Maven Wrapper

## Требования

- JDK 21
- PostgreSQL для запуска приложения
- Для `./mvnw -B verify` база PostgreSQL не нужна: тесты используют H2

## Запуск

1. Поднимите PostgreSQL и создайте базу `taskmanager`.
2. Скопируйте пример окружения, задайте реквизиты PostgreSQL и замените `JWT_SECRET` на случайный ключ:

```bash
cp .env.example .env
openssl rand -base64 32
```

`JWT_SECRET` должен быть Base64-ключом не короче 32 байт после декодирования. Заполнитель из `.env.example` приложение отклоняет при старте.

3. Загрузите `.env` в окружение процесса и запустите приложение:

```bash
set -a
source .env
set +a
./mvnw spring-boot:run
```

Приложение слушает `http://127.0.0.1:8080`. При первом запуске на пустой базе создаётся схема из `schema.sql`. Повторный запуск сохраняет уже записанные данные.

## Сборка

```bash
./mvnw -B verify
```

## Проверка

Health без токена:

```bash
curl -fsS http://127.0.0.1:8080/actuator/health
```

Ожидаемый ответ содержит `"status":"UP"`.

Регистрация, вход и своя задача:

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
  -d '{"title":"Write report","description":"Stage 2","deadline":"2026-12-25"}'
```

Дальше задачу можно прочитать по `id` из ответа создания:

```bash
printf 'Authorization: Bearer %s\n' "$TOKEN" | curl -sS http://127.0.0.1:8080/api/tasks/1 -H @-
```

Без токена или с чужим токеном этот запрос задачу не отдаёт.
