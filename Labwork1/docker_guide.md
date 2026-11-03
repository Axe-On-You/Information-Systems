# Запуск Labwork1 в Docker на Windows

Нужны Docker Desktop с Linux containers, JDK 17 или новее (для Maven рекомендуется JDK 21), Maven 3.9 и Node.js 22.12 или новее. PostgreSQL и WildFly запускаются в контейнерах; React — отдельным процессом на Windows. Команды ниже предназначены для PowerShell.

## Подготовка

```powershell
Set-Location 'C:\Users\pmih0\OneDrive\Рабочий стол\Information systems\Labwork1'
docker version
docker compose version
java -version
mvn -version
node --version
npm.cmd --version
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
notepad .env
```

В `.env` задайте свои локальные `DB_USER`, `DB_PASSWORD`, `DB_NAME`. Пример настроек подключения:

```dotenv
DB_NAME=studs
DB_USER=lab1
DB_PASSWORD=replace_with_a_local_password
DB_URL=jdbc:postgresql://pg:5432/studs
DB_PORT=15432
APP_PORT=8080
```

Имя БД в `DB_URL` должно совпадать с `DB_NAME`. Хост `pg` доступен внутри сети Compose. С Windows PostgreSQL доступен по `localhost:15432`; внутренний порт БД всегда 5432. Пароли хранятся локально в `.env`, который исключён из Git.

Если Maven отсутствует в PATH, можно использовать Maven из IntelliJ IDEA:

```powershell
$maven = "$env:LOCALAPPDATA\Programs\IntelliJ IDEA Ultimate\plugins\maven-plugin\lib\maven3\bin\mvn.cmd"
& $maven -version
& $maven clean package
```

В дальнейших командах при таком варианте заменяйте `mvn` на `& $maven`. При обычной установке Maven достаточно следующего запуска:

```powershell
mvn clean package
if ($LASTEXITCODE -ne 0) { throw 'Сборка WAR завершилась ошибкой' }
docker compose config --quiet
docker compose up -d
docker compose ps
docker compose logs --tail 100 wildfly
```

WildFly ожидает готовности PostgreSQL. Приложение может развёртываться ещё несколько секунд после запуска контейнера. Файл `target/study-group-service-1.0-SNAPSHOT.war` должен существовать до `up`; вместо отсутствующего WAR Compose не создаёт каталог.

```powershell
Invoke-RestMethod 'http://localhost:8080/api/study-groups'
Invoke-RestMethod 'http://localhost:8080/api/persons'
```

При изменении `APP_PORT` используйте выбранный порт и в URL. Для пустой БД первый запрос возвращает `data = []`, `total = 0`, второй — пустой массив.

## Интерфейс

В отдельном окне PowerShell:

```powershell
Set-Location 'C:\Users\pmih0\OneDrive\Рабочий стол\Information systems\Labwork1\frontend'
$env:VITE_API_BASE_URL = 'http://localhost:8080/api'
npm.cmd ci
npm.cmd run dev -- --host 127.0.0.1
```

Откройте адрес Vite из терминала, обычно [http://localhost:5173](http://localhost:5173). При ином `APP_PORT` измените `VITE_API_BASE_URL` перед запуском Vite. Для проверки синхронизации откройте две вкладки, создайте администратора и группу: изменение должно появиться в обеих вкладках.

## Пересборка и остановка

Перед пересборкой остановите контейнер, который использует WAR:

```powershell
docker compose stop wildfly
mvn clean package
if ($LASTEXITCODE -ne 0) { throw 'Сборка WAR завершилась ошибкой' }
docker compose up -d --force-recreate wildfly
docker compose logs --tail 100 wildfly
```

`docker compose stop` останавливает сервисы, `docker compose start` запускает их снова. `docker compose down` удаляет контейнеры и сеть, сохраняя данные в именованном томе `pg_data`. После `docker compose up -d` данные доступны снова. Команда `down -v` удаляет также данные БД — используйте её только для намеренного сброса ненужной тестовой базы.

## Диагностика

### Maven и JDK

`mvn -version` показывает JDK, на котором работает сам Maven. Параметр compiler release=17 задаёт совместимость байткода, а не версию JDK процесса сборки. В IntelliJ проверьте Settings → Build, Execution, Deployment → Build Tools → Maven → Runner → JRE; для этой работы выберите установленный JDK 21. Project SDK и Maven Importer JDK также можно согласовать с JDK 21; уровень языка исходников остаётся Java 17.

Предупреждение `sun.misc.Unsafe::objectFieldOffset has been called by lombok.permit.Permit` на JDK 24+ относится к внутреннему механизму Lombok. При `BUILD SUCCESS` оно не означает провала компиляции. Не требуется убирать Lombok или скрывать предупреждение JVM-флагом. Для запуска Maven из PowerShell с установленным в IntelliJ Microsoft JDK 21 можно задать JDK только в текущем окне:

```powershell
$env:JAVA_HOME = "$env:USERPROFILE\.jdks\ms-21.0.6"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
mvn -version
mvn clean package
```

Если JDK 21 установлен в другом каталоге, укажите его фактический путь.

### Логи контейнера и npm

Успешный запуск подтверждают `Deployed "ROOT.war"`, `Registered web context: '/'` и ответ API, а не только состояние контейнера. WildFly отмечает строки stderr уровнем ERROR, поэтому сообщение библиотеки `SLF4J(W)` само по себе не означает сбой deployment. В WAR подключён SLF4J-провайдер java.util.logging, чтобы сообщения Spring Data не терялись в NOP logger.

Предупреждения WildFly о стандартном node-identifier относятся к кластерным/JTA-сценариям; это приложение использует RESOURCE_LOCAL и один сервер. Предупреждения application.keystore относятся к самоподписанному сертификату локального HTTPS; интерфейс примера использует HTTP. Предупреждение private module org.jboss.vfs относится к внутренней интеграции сервера. Повторное добавление уже существующих FK при `create-or-extend-tables` может давать предупреждения EclipseLink; не удаляйте из-за этого таблицы с данными. При HTTP 500 или отсутствии успешного deployment необходимо исследовать конкретную ошибку.

`npm fund` — информация о поддержке авторов, а не ошибка. Результаты `npm audit` проверяйте отдельно:

```powershell
Set-Location frontend
npm.cmd audit
npm.cmd run lint
npm.cmd run build
```

Lock-файл фиксирует обновлённые версии зависимостей. Для ESLint и @eslint/config-array задан адресный override minimatch 11.0.4, поскольку исправление уязвимости выпущено в новой major-ветке minimatch. После изменения зависимостей выполняйте `npm ci`; не применяйте `npm audit fix --force` без проверки совместимости.

### Подключение и развёртывание

- **Порт занят:** измените `DB_PORT` или `APP_PORT` в `.env`; не завершайте посторонний PostgreSQL. Для ошибки Windows «access permissions» проверьте `netsh interface ipv4 show excludedportrange protocol=tcp` и выберите порт вне зарезервированных диапазонов.
- **Ошибка входа в PostgreSQL:** `POSTGRES_USER`, `POSTGRES_PASSWORD` и `POSTGRES_DB` применяются при первом создании тома. Изменение `.env` не меняет пользователей уже существующей БД. Верните прежние реквизиты или перенастройте БД с сохранением нужных данных.
- **HTTP 404/500:** проверьте `docker compose logs --tail 150 wildfly` и наличие сообщения `Deployed "ROOT.war"`. Контейнер в состоянии running ещё не гарантирует успешный deployment.
- **OneDrive или блокировка WAR:** остановите WildFly перед сборкой, проверьте доступ Docker Desktop к каталогу проекта и дождитесь завершения синхронизации файлов.
- **Frontend не получает данные:** проверьте API отдельно через `Invoke-RestMethod`, затем `VITE_API_BASE_URL`; после его изменения перезапустите Vite.
- **Старая таблица без генерации ID:** новые схемы получают генератор автоматически. Для существующей схемы сначала сделайте резервную копию и проверьте её; `db/fix-study-group-identity.sql` исправляет отсутствующий генератор, начиная после максимального ID. Скрипт можно передать в `docker compose exec -T pg psql -U <пользователь> -d <база> -v ON_ERROR_STOP=1` через `Get-Content -Raw db/fix-study-group-identity.sql`. Автоматическое расширение таблиц EclipseLink не выполняет полноценные миграции существующих ограничений.

## Интеграционные проверки

`mvn verify` собирает WAR. Тесты `PersistenceIntegrationTest` включаются только переменной `LAB1_INTEGRATION_TESTS=true` и **очищают таблицы указанной БД**. Без этой переменной Maven сообщает `Tests run: 7, Skipped: 7`: тесты обнаружены, но намеренно не запущены. Это не 7 успешных проверок и не ошибка сборки. Для запуска нужна отдельная тестовая база, не база с рабочими данными.

```powershell
$env:LAB1_INTEGRATION_TESTS = 'true'
$env:DB_URL = 'jdbc:postgresql://localhost:15432/lab1_test'
$env:DB_USER = 'your_test_user'
$env:DB_PASSWORD = 'your_test_password'
mvn clean verify
Remove-Item Env:LAB1_INTEGRATION_TESTS
```

База `lab1_test` и её пользователь должны быть созданы заранее. Переменные процесса PowerShell нужны Maven; Compose берёт настройки из `.env`. Не оставляйте тестовые `DB_*` в том же окне перед запуском рабочего Compose: переменные процесса имеют приоритет над `.env`.
