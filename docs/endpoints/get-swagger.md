# GET /swagger

Открывает страницу Swagger UI в браузере. Токен, параметры и тело запроса для загрузки страницы не требуются.

```powershell
curl.exe -i http://127.0.0.1:8080/swagger
```

Успех — `200 OK` и `Content-Type: text/html`. Страница загружает [спецификацию](get-openapi.md) и [локальные ресурсы](get-swagger-assets-name.md).

После [запуска сервиса](../../README.MD) откройте [Swagger UI](http://127.0.0.1:8080/swagger). Для выполнения [`GET /me/referral-code`](get-me-referral-code.md) нажмите **Authorize**, вставьте токен без префикса `Bearer` и выберите **Try it out** → **Execute**. Без токена сама страница доступна, а защищённая операция вернёт `401`.
