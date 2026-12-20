# Зоомагазин

Учебное HTTP API для учёта покупателей и заказов товаров для животных. Уведомления для службы курьеров имитируются записью в журнал.

Индивидуальный вариант — Магомедова Патимат Магомедовна, группа 3П3.24.
Статус — версия 1.0 готова к защите.

## Состав системы

| Компонент | Назначение |
|---|---|
| `gateway` | Nginx, маршрутизация запросов и лимит на порту 8080 |
| `buyers` | Создание, чтение, изменение и удаление профилей покупателей |
| `pet-product-orders` | Управление заказами, проверка покупателя по HTTP и кэширование списка |
| `notify` | Приём сообщений и журнал уведомлений |
| `db` | PostgreSQL 16, постоянное хранение профилей и заказов |
| `redis` | Redis 7, кэш списка заказов на 30 секунд |

## Запуск

Нужны Docker и Docker Compose. Если файла `.env` ещё нет, скопируйте образец:

```bash
test -f .env || cp .env.example .env
chmod 600 .env
```

Задайте локальный пароль в `DB_PASSWORD`. Для запуска готовых образов укажите `DOCKERHUB_USER=olejekoke` в `.env`.

```bash
docker compose pull buyers pet-product-orders notify
docker compose up -d --no-build
docker compose ps
```

Для сборки из исходников используйте `docker compose up -d --build`. Обычная остановка командой `docker compose down` сохраняет данные PostgreSQL в томе `db_data`.

## Проверка

После запуска Java-сервисов выполните:

```bash
curl -fsS http://localhost:8080/health
curl -fsS http://localhost:8080/api/buyers
curl -fsS http://localhost:8080/api/pet-product-orders
curl -fsS http://localhost:8080/api/notifications
./scripts/check.sh
```

При штатной работе скрипт выводит `OK=3, FAIL=0`.

## Образы Docker Hub

- [`olejekoke/petshop-practice-buyers:1.0`](https://hub.docker.com/r/olejekoke/petshop-practice-buyers/tags)
- [`olejekoke/petshop-practice-pet-product-orders:1.0`](https://hub.docker.com/r/olejekoke/petshop-practice-pet-product-orders/tags)
- [`olejekoke/petshop-practice-notify:1.0`](https://hub.docker.com/r/olejekoke/petshop-practice-notify/tags)

## Документация

- [Схемы C4 и путь запроса](docs/architecture.md)
- [Конфликт слияния в README и его решение](git-conflict.md)
- [Проверки GitHub Actions](https://github.com/patimatoke/petshop-system-practice/actions)

## Портфолио

- [Паспорт проекта](portfolio/Pasport_proekta_Magomedova.pdf)
- [Презентация](portfolio/Prezentatsiya_Magomedova.pdf)
- [Отчёт со скриншотами](portfolio/Otchet_Magomedova.pdf)
