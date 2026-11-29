# Алгоритм запуска

**Язык:** Русский · [English](../en/RUN_GUIDE.en.md)

Пошаговая инструкция, как запустить проект с нуля и что делать, если что-то не работает. Все команды выполняются в PowerShell.
Описание, как всё устроено, — в [HOW_IT_WORKS.ru.md](HOW_IT_WORKS.ru.md); цепочки вызовов в коде — в [CALL_CHAINS.ru.md](CALL_CHAINS.ru.md).

## Что должно быть установлено (один раз)

| Что | Проверка |
|---|---|
| JDK 17 или новее | `java -version` |
| Maven 3.6.3+ | `mvn -version` |
| Docker (Rancher Desktop с движком `dockerd`, Docker Desktop или Docker Engine) | `docker --version` |
| Ключ к модели (Gemini или другого провайдера) | см. шаг 2 |

Rancher Desktop (или Docker Desktop) должен быть **запущен** до шага 3.

---

## Шаг 1. Перейти в папку модуля

Все команды выполняются из папки `module3` (из корня репозитория): пути к данным и файл `.env` ищутся относительно текущей папки.

```powershell
cd module3
```

## Шаг 2. Настроить ключ и модели (один раз)

1. Создать локальный файл `.env` из шаблона (файл исключён из git, секреты в репозиторий не попадут):

```powershell
Copy-Item .env.example .env
```

2. Открыть `.env` и вписать ключ Google Gemini (создаётся на https://aistudio.google.com/apikey):

```
GEMINI_API_KEY=<ключ>
```

Адрес и модели по умолчанию уже указывают на Gemini (`gemini-3.1-flash-lite` для чата и `gemini-embedding-001` с 256 измерениями
для эмбеддингов), поэтому остальные строки нужны только для другого провайдера. Если ключи для чата и эмбеддингов должны быть
разными, задайте `RAG_CHAT_API_KEY` и `RAG_EMBEDDING_API_KEY` вместо `GEMINI_API_KEY`.

Правила для `.env`: без пробелов вокруг `=`, без кавычек, ключ никуда больше не копировать (не в чат, не в README, не в `.env.example`).

## Шаг 3. Запустить базу данных

```powershell
docker compose up -d db
```

Проверить, что она готова (в колонке Status должно быть `healthy`):

```powershell
docker compose ps
```

Первый запуск скачивает образ `pgvector/pgvector:pg17` и занимает минуту-две. База доступна только с локального компьютера на порту **5433**.

## Шаг 4. Запустить приложение

```powershell
mvn spring-boot:run
```

Признак успешного старта: в консоли есть `Started Module3Application` и нет ошибок. При первом запуске Flyway сам создаёт таблицы.
Консоль занята приложением, поэтому остальные команды выполняйте в другом окне PowerShell.

Настройки из `.env` читаются **только при старте**: после любой правки `.env` приложение нужно остановить (`Ctrl+C`) и запустить заново.

## Шаг 5. Проиндексировать данные

Открыть http://127.0.0.1:8080 и нажать **Re-index dataset**. Или из консоли:

```powershell
curl.exe -X POST http://127.0.0.1:8080/api/admin/ingest
```

Ожидаемый результат: 12 документов, 69 фрагментов, столько же получили эмбеддинги. Повторный запуск безопасен: неизменённые фрагменты
пропускаются.

## Шаг 6. Задать вопрос

В интерфейсе http://127.0.0.1:8080 или из консоли (тело через файл, чтобы не мучиться с кавычками):

```powershell
'{"question":"How quickly must a SEV1 page be acknowledged?","compare":true}' | Set-Content -Encoding utf8 -NoNewline "$env:TEMP\q.json"
```

```powershell
curl.exe -X POST http://127.0.0.1:8080/api/chat -H "Content-Type: application/json" -d "@$env:TEMP\q.json"
```

Хорошие вопросы для демонстрации:
- _How quickly must a SEV1 page be acknowledged?_
- _What error rate triggers an automatic rollback?_
- _I accidentally committed a password to git, what should I do?_
- _Сколько дней отпуска у сотрудника?_ (вопрос на русском)
- _What is the capital of France?_ (ответа в справочнике нет, система должна честно сказать об этом)

Флаг `compare` добавляет ответ модели без найденных документов: так видно разницу с RAG.

## Шаг 7. Оценить качество поиска (для README и видео)

```powershell
curl.exe -X POST "http://127.0.0.1:8080/api/admin/evaluate?k=5"
```

В ответе `hitRate` (доля вопросов, для которых нужный документ найден в топ-5) и `mrr`. Эти числа нужно внести в таблицу
в README (раздел про оценку).

## Шаг 8. Остановить

1. Приложение: `Ctrl+C` в его окне.
2. База (данные сохраняются):

```powershell
docker compose down
```

3. Полная очистка вместе с данными (потребуется новая индексация):

```powershell
docker compose down -v
```

---

## Тесты (без ключей и без интернета)

```powershell
mvn test
```

Ожидается 90 тестов без ошибок. Интеграционный тест с настоящей базой использует Docker; если Docker не запущен, он пропускается.

## Быстрая диагностика

| Симптом | Причина | Что делать |
|---|---|---|
| `Connection to localhost:5433 refused` | база не запущена (контейнер остановился, Rancher Desktop перезапускался) | `docker compose up -d db`, затем `docker compose ps` |
| Контейнер сразу выходит (`Exited`) | порт занят, нет места, Docker не готов | `docker compose logs --tail 30 db` |
| `Dataset folder not found: …\data\handbook` | приложение запущено не из `module3` | `cd` в `module3` и запустить снова |
| `API key … is not configured` | `.env` не найден или пустые ключи | проверить, что `.env` лежит в `module3`, и перезапустить |
| `Model API is unreachable …` (с причиной в скобках) | нет сети до провайдера, прокси, неверный адрес в `.env` | сверить `RAG_*_BASE_URL` и проверить адрес командой `curl.exe -v` |
| `Model API returned a response that is not JSON … : OK` | провайдер вернул не ответ модели (например, шлюз или фильтр отдал заглушку `OK`) | проверить адрес запросом `curl.exe -i`; при необходимости сменить провайдера |
| `404 … model … no longer available` | устаревшее имя модели | взять актуальное имя из списка моделей провайдера |
| `429` | превышен лимит бесплатного тарифа | подождать; приложение само повторяет запрос 4 раза |
| Ошибка про размер вектора | сменили модель эмбеддингов на другую размерность | `RAG_EMBEDDING_DIMENSIONS` и `docker compose down -v` + `up -d db` |
| `docker` не найден или демон не отвечает | Rancher Desktop не запущен | запустить Rancher Desktop и повторить |

Если ошибка не из таблицы: последние строки консоли приложения (блок `Caused by:`) и `docker compose logs --tail 30 db` обычно
показывают причину. Ключи в этих логах не печатаются.

## Краткая шпаргалка

```powershell
cd module3
docker compose up -d db
mvn spring-boot:run
# в другом окне: открыть http://127.0.0.1:8080 → Re-index dataset → задать вопрос
```
