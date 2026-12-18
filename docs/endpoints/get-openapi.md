# GET /openapi

Возвращает описание бизнес-операций Friend Service в формате OpenAPI. Токен, параметры и тело запроса не требуются.

```powershell
curl.exe -i http://127.0.0.1:8080/openapi
```

Успех — `200 OK` и `Content-Type: application/json`. В `paths` найдите `/me/referral-code` и операцию `get`. В группе `responses` описаны ответы `200`, `401` и `500`. Схема доступа `bearerAuth` объявлена в `components.securitySchemes`.

Для проверки в PowerShell выполните следующий запрос к [запущенному сервису](../../README.md).

```powershell
$spec = Invoke-RestMethod http://127.0.0.1:8080/openapi
$spec.paths.'/me/referral-code'.get.responses.PSObject.Properties.Name
```

Спецификацию можно открыть в [Swagger UI](get-swagger.md). Чтение документа не меняет данные.
