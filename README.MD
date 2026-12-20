# 🚀 Friend Service

> Приглашения и дружба в сервисе «Круг»

---

## 📌 Описание

Сервис хранит пользователей, реферальные связи, заявки в друзья и взаимную дружбу. В каркасе реализовано чтение собственного реферального кода из PostgreSQL тестового контура.

---

## 🛠️ Стек технологий

- ☕ Java 21, Jakarta REST 3.1 и Jersey (основа приложения)
- 🐘 PostgreSQL, HikariCP и Hibernate ORM (доступ к базе данных)
- 🔐 Nimbus JOSE + JWT (проверка токенов внешнего издателя)
- ✅ Jakarta Validation и Lombok (валидация и генерация кода)
- 📄 Swagger Core и Swagger UI (документация API)
- ⚙️ Gradle 9.5.1 с Kotlin DSL (сборка)
- 🧪 JUnit Jupiter и Mockito (тесты)

---

## 🚀 Локальный запуск

1. Установить JDK 21 и получить доступ к PostgreSQL тестового контура.
2. Если `config/application-local.properties` ещё отсутствует, скопировать шаблон из корня проекта.

   ```powershell
   Copy-Item config/application-local.example.properties config/application-local.properties
   ```

   Заполнить `config/application-local.properties` данными своего подключения.

   | Параметр | Где взять |
   |----------|-----------|
   | `datasources.default.url` | JDBC-адрес готовой базы тестового контура |
   | `datasources.default.username` | Имя пользователя PostgreSQL, выданное для сервиса |
   | `datasources.default.password` | Пароль этого пользователя |

   Приложение подхватывает этот файл при запуске. Файл включён в `.gitignore` и хранится вне ресурсов приложения. [Основной конфиг](src/main/resources/application.properties) содержит общие настройки. Если заданы `JDBC_URL`, `JDBC_USER` и `JDBC_PASSWORD`, их значения имеют приоритет над локальными свойствами.

3. Для доступа к защищённым операциям сначала настройте [проверку JWT](#-безопасность). Для запуска с доступом только к документации выполните в PowerShell из корня проекта.

   ```powershell
   .\gradlew.bat run
   ```

---

## 🔐 Безопасность

Сервис проверяет Bearer JWT внешнего издателя. Собственного входа по логину и выдачи токенов нет. Реквизиты PostgreSQL используются только для подключения к БД. Заголовок `X-User-Id` не даёт доступа. Для Swagger UI и спецификации OpenAPI токен не нужен.

Для проверки `Authorization: Bearer <token>` задайте `JWT_ENABLED=true` и параметры издателя токенов до запуска. Сервис проверяет подпись RS256 по публичным ключам JWKS, издателя, аудиторию и срок действия. При выключенной проверке JWT защищённая ручка возвращает `401`, даже если передать токен.

```powershell
$env:JWT_ENABLED = "true"
$env:JWT_JWKS_URL = "<адрес публичного JWKS>"
$env:JWT_ISSUER = "<значение iss>"
$env:JWT_AUDIENCE = "<значение aud для Friend Service>"
.\gradlew.bat run
```

После запуска откройте [Swagger UI](http://127.0.0.1:8080/swagger), нажмите **Authorize** и вставьте JWT без префикса `Bearer`. В `sub` токена должен быть строковый ID уже существующего пользователя.

---

## 🐘 База данных

Схема поддерживается на тестовом контуре. Hibernate отображает `public.users`, `public.friend_requests` и `public.friendships` через JPA-сущности. Автоматическое изменение схемы отключено. Дружба хранится одной строкой на пару (`user_low_id < user_high_id`), поэтому она двусторонняя и без дублей.

---

## 📬 Эндпоинты

Регистрация открыта. Для остальных операций нужен Bearer JWT.
На странице каждой операции приведены примеры запросов из PowerShell, ответы и ошибки.

| Операция | Назначение |
| --- | --- |
| [`POST /users`](docs/endpoints/post-users.md) | Регистрация с кодом приглашения или без него |
| [`GET /me/referrals`](docs/endpoints/get-me-referrals.md) | Список и количество приглашённых |
| [`GET /me/referral-code`](docs/endpoints/get-me-referral-code.md) | Реферальный код текущего пользователя |
| [`POST /friend-requests/{id}/accept`](docs/endpoints/post-friend-requests-id-accept.md) | Принять входящую заявку и создать взаимную дружбу |
| [`POST /friend-requests/{id}/reject`](docs/endpoints/post-friend-requests-id-reject.md) | Отклонить входящую заявку |
| [`GET /me/friends`](docs/endpoints/get-me-friends.md) | Список своих друзей |
| [`DELETE /me/friends/{friendId}`](docs/endpoints/delete-me-friends-friendid.md) | Удалить пользователя из друзей у обоих участников |
| [`POST /friend-requests`](docs/endpoints/post-friend-requests.md) | Отправить заявку в друзья |
| [`GET /friend-requests/incoming`](docs/endpoints/get-friend-requests-incoming.md) | Входящие открытые заявки текущего пользователя |
| [`GET /friend-requests/outgoing`](docs/endpoints/get-friend-requests-outgoing.md) | Исходящие открытые заявки текущего пользователя (дополнительная операция P1) |
| [`DELETE /friend-requests/{id}`](docs/endpoints/delete-friend-requests-id.md) | Отменить свою открытую заявку (дополнительная операция P1) |

---

## 📄 OpenAPI и Swagger UI

Swagger Core формирует спецификацию из аннотаций Jakarta REST и OpenAPI при запросе к запущенному сервису.

| Служебный маршрут | Назначение |
| --- | --- |
| [`GET /openapi`](docs/endpoints/get-openapi.md) | [Спецификация в JSON](http://127.0.0.1:8080/openapi) |
| [`GET /swagger`](docs/endpoints/get-swagger.md) | [Интерфейс Swagger UI](http://127.0.0.1:8080/swagger) |
| [`GET /swagger/assets/{name}`](docs/endpoints/get-swagger-assets-name.md) | Локальные CSS и JavaScript для Swagger UI |

---

## 🧪 Тестирование сервиса

Для запуска тестов достаточно JDK 21 и зависимостей Gradle. Доступ к PostgreSQL, внешний JWT и локальный конфиг не требуются.

- Юнит-тесты
- проверяют смену статуса, повторы без дублей, запрет смены решения, права получателя, отсутствующую заявку и неизвестного пользователя:
- [принятия](src/test/java/com/krug/friendservice/service/AcceptFriendRequestServiceTest.java),
- [отклонения](src/test/java/com/krug/friendservice/service/RejectFriendRequestServiceTest.java),
- [списка друзей](src/test/java/com/krug/friendservice/service/GetFriendsServiceTest.java)
- [удаления из друзей](src/test/java/com/krug/friendservice/service/DeleteFriendServiceTest.java)
- [HTTP-тесты друзей](src/test/java/com/krug/friendservice/FriendsHttpTest.java) запускают Jersey с тестовым JWT и проверяют для принятия, отклонения, списка и удаления друзей ответы `200`, `204`, `401`, `403`, `404` и `409`, JSON ошибок, повторы и описание операций в OpenAPI. Данные подменяются в памяти.


```powershell
.\gradlew.bat test
```

- [Юнит-тесты](src/test/java/com/krug/friendservice/service/GetReferralCodeServiceTest.java) проверяют выбор кода по ID, повторное чтение, неизвестного пользователя и сбой репозитория.
- [HTTP-тесты](src/test/java/com/krug/friendservice/FriendServiceHttpTest.java) запускают Jersey и тестовый JWKS на свободных портах `127.0.0.1`. Они проверяют подпись и поля JWT, ответы `200`, `401` и `500`, спецификацию и ресурсы Swagger UI. Репозиторий подменяется в памяти. Временный ключ действует только в тесте.

Отчёт Gradle доступен в `build/reports/tests/test/index.html`. Для проверки с реальной PostgreSQL запустите приложение с параметрами издателя и выполните [запрос от имени тестового пользователя](docs/endpoints/get-me-referral-code.md).
