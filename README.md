# Task Manager

Итоговый проект модуля Spring курса JavaRush. REST API для управления задачами: регистрация, вход, CRUD задач, фильтры, метрики и контейнерный запуск.

Сейчас в репозитории каркас приложения. Прикладной API, база данных и JWT появятся на следующих этапах.

## Стек

- Java 21
- Spring Boot 3.5.16
- Spring Web
- Spring Boot Actuator
- Maven Wrapper

## Требования

- JDK 21
- Для проверки каркаса база данных не нужна

## Сборка

```bash
./mvnw -B verify
```

## Запуск

```bash
./mvnw spring-boot:run
```

Приложение слушает `http://127.0.0.1:8080`.

## Проверка

```bash
curl -fsS http://127.0.0.1:8080/actuator/health
```

Ожидаемый ответ содержит `"status":"UP"`.
