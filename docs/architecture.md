# Архитектура системы «Зоомагазин»

Покупатель оформляет заказы товаров для животных. Система хранит профили и заказы, а отправку сообщений курьерам имитирует записью в журнал.

## C4 Context

```mermaid
C4Context
    Person(buyer, "Покупатель", "Создаёт профиль и оформляет заказы.")
    System(petshop, "Зоомагазин", "Хранит профили покупателей и заказы товаров.")
    System_Ext(courier, "Служба курьеров", "Внешний участник учебного сценария.")
    Rel(buyer, petshop, "Управляет профилем и заказами", "HTTP")
    Rel(petshop, courier, "Имитирует отправку сообщения записью в журнал")
```

## C4 Container

```mermaid
C4Container
    Person(buyer, "Покупатель")

    System_Boundary(petshop, "Зоомагазин") {
        Container(gateway, "API Gateway", "Nginx", "Маршрутизация и лимит запросов.")
        Container(buyers, "Сервис покупателей", "Spring Boot", "CRUD профилей.")
        Container(orders, "Сервис заказов", "Spring Boot", "CRUD заказов и проверка покупателя.")
        Container(notify, "Сервис уведомлений", "Spring Boot", "Журнал сообщений для курьеров.")
        ContainerDb(db, "PostgreSQL", "PostgreSQL 16", "Профили и заказы.")
        ContainerDb(redis, "Redis", "Redis 7", "Кэш списка заказов на 30 секунд.")
    }

    Rel(buyer, gateway, "Отправляет запросы", "HTTP :8080")
    Rel(gateway, buyers, "Передаёт запросы к профилям", "HTTP")
    Rel(gateway, orders, "Передаёт запросы к заказам", "HTTP")
    Rel(gateway, notify, "Запрашивает журнал", "HTTP")
    Rel(orders, buyers, "Проверяет покупателя", "HTTP")
    Rel(orders, notify, "Передаёт сообщение", "HTTP")
    Rel(buyers, db, "Читает и записывает профили", "JDBC")
    Rel(orders, db, "Читает и записывает заказы", "JDBC")
    Rel(orders, redis, "Читает и сбрасывает кэш", "Redis")
```

## C4 Component сервиса заказов

```mermaid
C4Component
    Container(gateway, "API Gateway", "Nginx")
    Container(buyers, "Сервис покупателей", "Spring Boot")
    Container(notify, "Сервис уведомлений", "Spring Boot")
    ContainerDb(db, "PostgreSQL", "База заказов")
    ContainerDb(redis, "Redis", "Кэш списка")

    Container_Boundary(orders, "Сервис заказов") {
        Component(controller, "PetProductOrderController", "Spring MVC", "Принимает HTTP-запросы.")
        Component(jdbc, "JdbcTemplate", "Spring JDBC", "Выполняет SQL-запросы.")
        Component(cache, "StringRedisTemplate", "Spring Data Redis", "Управляет кэшем списка.")
        Component(buyersClient, "Клиент покупателей", "RestClient", "Проверяет buyerId.")
        Component(notifyClient, "Клиент уведомлений", "RestClient", "Отправляет сообщение.")
    }

    Rel(gateway, controller, "Передаёт запрос")
    Rel(controller, jdbc, "Читает и записывает заказы")
    Rel(controller, cache, "Читает и сбрасывает кэш")
    Rel(controller, buyersClient, "Запрашивает проверку покупателя")
    Rel(controller, notifyClient, "Передаёт текст уведомления")
    Rel(jdbc, db, "SQL")
    Rel(cache, redis, "GET, SET, DEL")
    Rel(buyersClient, buyers, "GET /buyers/{id}")
    Rel(notifyClient, notify, "POST /notify")
```

## Путь запроса на создание заказа

```mermaid
sequenceDiagram
    actor B as Покупатель
    participant G as Nginx
    participant O as Сервис заказов
    participant P as Сервис покупателей
    participant D as PostgreSQL
    participant R as Redis
    participant N as Сервис уведомлений

    B->>G: POST /api/pet-product-orders
    G->>O: POST /pet-product-orders
    O->>P: GET /buyers/{id}
    alt Покупатель найден
        P-->>O: 200
        O->>D: INSERT заказа с параметрами
        D-->>O: Идентификатор заказа
        O->>R: Удалить кэш списка заказов
        O->>N: POST /notify
        N-->>O: 202
        O-->>G: 201 и созданный заказ
        G-->>B: 201
    else Покупатель отсутствует
        P-->>O: 404
        O-->>G: 400 Покупатель не найден
        G-->>B: 400
    end
```

## Кэш и доступ

PostgreSQL хранит исходные данные. Redis ускоряет повторное чтение списка заказов. При создании, изменении или удалении заказа ключ списка удаляется, чтобы следующее чтение получило актуальные данные.

На хост опубликован порт Nginx. Прикладные сервисы, PostgreSQL и Redis подключены к внутренней сети backend. Пароль базы берётся из локального файла .env.
