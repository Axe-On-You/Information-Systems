# Запуск ЛР2 в Docker

Нужны JDK 21, Maven, Docker Desktop с Compose и Node.js 22.13+ в ветке 22 или Node.js 24 LTS. Все команды для Git Bash. Начните в корне репозитория.

## Backend и PostgreSQL

```bash
cd Labwork2
mvn -version
node -v
[ -f .env ] || cp .env.example .env
```

В `.env` задайте пароль БД и четыре пароля приложения. Аккаунты `user1` и `user2` имеют роль USER, `admin` и `admin2` — ADMIN. Файл `.env` игнорируется Git.

```bash
mvn clean package -DskipTests &&
docker compose -p information-lab2 config --quiet &&
docker compose -p information-lab2 up -d
docker compose -p information-lab2 logs --tail 60 wildfly
curl -fsS http://127.0.0.1:8082/api/session
```

Дождитесь `Deployed "ROOT.war"` в логе. По умолчанию WildFly доступен на порту 8082, PostgreSQL — на 15434. При изменении `APP_PORT` подставьте его в адрес проверки и настройте прокси Vite по [шаблону](frontend/.env.example).

## Интерфейс

В отдельном окне Git Bash из корня репозитория выполните:

```bash
cd Labwork2/frontend
npm ci && npm run dev -- --host 127.0.0.1 --strictPort
```

Откройте http://127.0.0.1:5174, войдите под `user1` и загрузите [пример TOML](frontend/public/study-groups.toml). В приватном окне войдите под `admin` и проверьте историю.

## Пересборка и остановка

Из `Labwork2` выполните:

```bash
docker compose -p information-lab2 stop wildfly
mvn clean package -DskipTests && docker compose -p information-lab2 up -d --force-recreate wildfly
```

Для остановки стенда выполните `docker compose -p information-lab2 down`. Данные остаются в томе PostgreSQL.
