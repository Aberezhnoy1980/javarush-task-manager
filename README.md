# Task Manager

Итоговый проект модуля Spring курса JavaRush. REST API для управления задачами: регистрация, вход, CRUD задач, фильтры, метрики и контейнерный запуск.

Сейчас в репозитории каркас приложения, схема PostgreSQL и JPA-сущности. Прикладной API и JWT появятся на следующих этапах.

## Стек

- Java 21
- Spring Boot 3.5.16
- Spring Web
- Spring Data JPA
- PostgreSQL
- Spring Boot Actuator
- Maven Wrapper

## Требования

- JDK 21
- PostgreSQL для запуска приложения
- Для `./mvnw -B verify` база PostgreSQL не нужна: тесты используют H2

## Запуск

1. Поднимите PostgreSQL и создайте базу `taskmanager`.
2. Скопируйте пример окружения и при необходимости поправьте реквизиты:

```bash
cp .env.example .env
```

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

```bash
curl -fsS http://127.0.0.1:8080/actuator/health
```

Ожидаемый ответ содержит `"status":"UP"`.
