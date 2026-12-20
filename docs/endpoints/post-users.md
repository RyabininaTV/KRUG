# POST /users

Регистрирует пользователя и при наличии кода сохраняет связь с пригласившим. Дружба при регистрации не создаётся.

## Запрос

Авторизация не требуется. Передайте в JSON обязательное поле `username` — строку длиной до 64 символов включительно. Логин не может быть пустым или состоять только из пробелов. Строковый `referral_code` можно опустить или передать как `null`. Для приглашения используйте существующий код, полученный через [GET /me/referral-code](get-me-referral-code.md).

```powershell
'{"username":"user6","referral_code":"DEMO0001"}' | curl.exe -i -X POST -H "Content-Type: application/json" --data-binary '@-' http://127.0.0.1:8080/users
```

Для регистрации без приглашения отправьте `{"username":"user6"}` с ещё не занятым логином.

## Ответ

При `200 OK` возвращаются ID, логин, собственный постоянный код нового пользователя и ID пригласившего. Без приглашения `inviter_id` равен `null`.

```json
{"id":6,"username":"user6","referral_code":"K7M2Q9AZ","inviter_id":1}
```

ID и код генерируются при регистрации. Повтор с тем же логином возвращает `409`. Связь с пригласившим и пользователь сохраняются в одной транзакции.

## Ошибки

| HTTP | Условие | Пример |
| --- | --- | --- |
| 400 | `username` отсутствует, пуст или состоит только из пробелов | `{"error_code":9001,"message":"Ошибка валидации запроса","field_errors":[{"field":"request.username","message":"must not be blank"}]}` |
| 400 | `username` длиннее 64 символов | `{"error_code":9001,"message":"Ошибка валидации запроса","field_errors":[{"field":"request.username","message":"size must be between 0 and 64"}]}` |
| 400 | Код приглашения не найден | `{"error_code":1201,"message":"Код приглашения не найден"}` |
| 409 | Логин занят | `{"error_code":1202,"message":"Логин уже занят"}` |
| 500 | Внутренняя ошибка | `{"error_code":9999,"message":"Внутренняя ошибка сервера"}` |

Проверка валидации:

```powershell
'{"username":""}' | curl.exe -i -X POST -H "Content-Type: application/json" --data-binary '@-' http://127.0.0.1:8080/users
```

Проверить связь можно через [GET /me/referrals](get-me-referrals.md) от имени пригласившего. [Swagger UI](http://127.0.0.1:8080/swagger) и [OpenAPI](http://127.0.0.1:8080/openapi).
