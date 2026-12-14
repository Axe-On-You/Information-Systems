# Запуск ЛР2 на Helios

На Helios работают WildFly и PostgreSQL. WAR собирается локально на JDK 21, интерфейс запускается локально на Node.js 22.13+ в ветке 22 или Node.js 24 LTS.

## Собрать WAR и открыть туннель

В Git Bash из корня репозитория выполните:

```bash
cd Labwork2
mvn clean package -DskipTests
read -rp 'SSH-адрес Helios (логин@хост): ' HELIOS
read -rp 'SSH-порт Helios: ' SSH_PORT
scp -P "$SSH_PORT" target/labwork2-1.0-SNAPSHOT.war "${HELIOS}:labwork2.war"
ssh -p "$SSH_PORT" -L 127.0.0.1:18082:127.0.0.1:18082 "$HELIOS"
```

Используйте хост и SSH-порт из рабочего подключения к Helios. Держите это окно открытым.

## Подготовить БД и запустить WildFly

На Helios выполните `bash` и проверьте `java -version`. Для этого запуска выберите доступный JDK 21 через `JAVA_HOME` и добавьте `$JAVA_HOME/bin` в начало `PATH`. ЛР2 использует отдельную схему в `studs`. У вашей роли должны быть права создать и использовать эту схему.

```bash
read -rp 'Логин PostgreSQL: ' DB_USER
LAB2_SCHEMA="${DB_USER}_lab2"
psql -h pg -p 5432 -U "$DB_USER" -d studs -v ON_ERROR_STOP=1 -v schema_name="$LAB2_SCHEMA" <<'SQL'
CREATE SCHEMA IF NOT EXISTS :"schema_name";
SQL
read -rsp 'Пароль PostgreSQL: ' DB_PASSWORD; printf '\n'
export DB_USER DB_PASSWORD
export DB_URL="jdbc:postgresql://pg:5432/studs?currentSchema=$LAB2_SCHEMA"
for var in LAB2_USER1_PASSWORD LAB2_USER2_PASSWORD LAB2_ADMIN_PASSWORD LAB2_ADMIN2_PASSWORD; do
  read -rsp "$var: " "$var"; printf '\n'
  export "$var"
done
```

Используйте отдельный WildFly 41.0.1.Final в `~/wildfly-lab2`. Если его ещё нет, скачайте [архив WildFly](https://github.com/wildfly/wildfly/releases/download/41.0.1.Final/wildfly-41.0.1.Final.tar.gz) и распакуйте в эту папку. Из каталога со скачанным архивом выполните:

```bash
mkdir -p ~/wildfly-lab2
tar -xzf wildfly-41.0.1.Final.tar.gz -C ~/wildfly-lab2 --strip-components 1
```

```bash
cp ~/labwork2.war ~/wildfly-lab2/standalone/deployments/ROOT.war
~/wildfly-lab2/bin/standalone.sh -b 127.0.0.1 -Djboss.socket.binding.port-offset=10002
```

Дождитесь `Deployed "ROOT.war"`. Лог сервера — `~/wildfly-lab2/standalone/log/server.log`. При занятом порте измените смещение и обновите адрес в туннеле и прокси.

## Открыть интерфейс

Остановите локальный Vite, если он ещё занимает порт 5174. В другом окне Git Bash на компьютере из корня репозитория выполните:

```bash
curl -fsS http://127.0.0.1:18082/api/session
cd Labwork2/frontend
npm ci && LAB2_API_ORIGIN=http://127.0.0.1:18082 npm run dev -- --host 127.0.0.1 --strictPort
```

Откройте http://127.0.0.1:5174. Войдите под `user1` с паролем, заданным на Helios, и загрузите [пример TOML](frontend/public/study-groups.toml). Для остановки нажмите Ctrl+C в окнах Vite и WildFly.
