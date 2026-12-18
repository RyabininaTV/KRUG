# GET /swagger/assets/{name}

Возвращает один из двух файлов [Swagger UI](get-swagger.md) из ресурсов приложения. Обязательный параметр пути `name` — точное имя файла. Токен и тело запроса не нужны.

| `name` | HTTP | Content-Type |
| --- | --- | --- |
| `swagger-ui.css` | 200 | `text/css` |
| `swagger-ui-bundle.js` | 200 | `application/javascript` |

Для проверки заголовков в PowerShell отбросьте содержимое файла.

```powershell
curl.exe -sS -D - -o NUL http://127.0.0.1:8080/swagger/assets/swagger-ui.css
curl.exe -sS -D - -o NUL http://127.0.0.1:8080/swagger/assets/swagger-ui-bundle.js
```

Неизвестное имя или отсутствие файла в сборке даёт `404 Not Found`.

```powershell
curl.exe -i http://127.0.0.1:8080/swagger/assets/unknown.js
```
