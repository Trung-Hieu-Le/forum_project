# Docker — Forum Project

Full stack: **MySQL + Elasticsearch + Kafka + Redis + Backend + Frontend + Nginx**

---

## ⚡ Quick Start (build + run the full stack)

**Requirements:** Docker 24+ with Compose V2 (`docker compose`, not `docker-compose`), about 4 GB free RAM (Elasticsearch + Kafka + JVM), free ports 8888, 3316, 9200, 6379. No Java/Node needed on the host: both apps are built inside the images.

```bash
cd docker
cp .env.example .env
# edit .env: set JWT_SECRET and REDIS_PASSWORD (each: openssl rand -base64 48)
# optional: APP_SEED_ADMIN_PASSWORD=<min 12 chars> to get an `admin` account on first start
docker compose up -d --build  # builds backend + frontend images, starts 7 services
docker compose ps             # wait until mysql/elasticsearch/kafka/redis/backend are "healthy"
```

The first build takes several minutes (Maven and npm downloads, cached afterwards); the backend needs up to ~90 s after the dependencies are healthy. Follow startup with `docker compose logs -f backend`.

Access: **http://localhost:8888** (or custom `NGINX_HTTP_PORT` in `.env`). Frontend, API (`/api`), WebSocket (`/ws`) and uploads all go through this one port.

What gets built: `docker/backend/Dockerfile` (Maven build → layered JRE image) and `docker/frontend/Dockerfile` (`npm ci && npm run build` → unprivileged nginx). The build context is the repo root, so run compose from `docker/` as shown.

### Run the tests in Docker

```bash
docker compose --profile test run --rm backend-test    # mvn verify (Testcontainers via the host Docker socket)
docker compose --profile test run --rm frontend-test   # npm ci, lint, unit tests, build
```

### Live rebuild while editing

```bash
docker compose -f compose.yaml -f compose.dev.yaml watch   # rebuilds backend/frontend when src or pom/package.json change
```

---

## 📋 Configuration

`docker/.env` is the only env file. Compose uses it for `${VAR}` interpolation **and** loads it into the backend container (`env_file`), so every uncommented line reaches Spring (mail, Google sign-in, email verification, logging…):

```bash
NGINX_HTTP_PORT=8888          # Main entry point (default 8888)
MYSQL_PORT_HOST=3316          # MySQL client (default 3316)
MYSQL_ROOT_PASSWORD=root_secret
JWT_SECRET=...                # Required — compose fails without it
# SPRING_MAIL_HOST=...        # Optional: real SMTP for reset/verification mail
# GOOGLE_CLIENT_ID=...        # Optional: show "Continue with Google"
# APP_REQUIRE_EMAIL_VERIFICATION=false   # Optional: skip verification in dev
```

**To change port:** Edit `NGINX_HTTP_PORT` in `.env`, then `docker compose up -d nginx` (`restart` does not re-read `.env`)

See **CONFIG.md** for detailed options and examples.

---

## 🚀 Common Operations

### View logs

```bash
docker compose logs -f backend              # Backend only
docker compose logs -f nginx                # Nginx only
docker compose logs -f                      # All services

# From file (persistent logs)
tail -f ../logs/backend/application.log
tail -f ../logs/nginx/access.log
```

### Check status

```bash
docker compose ps                           # Container status
docker compose ps --no-trunc                # Full details
```

### Restart service

```bash
docker compose restart backend               # Restart one
docker compose restart                      # Restart all
```

### Stop (keep data)

```bash
docker compose stop                         # Pause all
docker compose start                        # Resume
```

### Stop + remove containers (keep data)

```bash
docker compose down
```

### Full cleanup (lose data!)

```bash
docker compose down -v                      # Remove containers + volumes
docker system prune -a --volumes            # Clean up everything
```

---

## 🔧 Rebuild (after code changes)

```bash
docker compose build --no-cache backend    # Rebuild backend only
docker compose build --no-cache             # Rebuild all
docker compose up -d --build                # Rebuild + start
```

---

## 🔍 Debugging

### Connect to MySQL

```bash
mysql -h 127.0.0.1 -P 3316 -u forum_user -p forum_db
# Password: forum_pass (from .env)
```

### Test backend health

`/actuator/` is blocked by nginx (404) on purpose, so check from inside Docker:

```bash
docker inspect -f '{{.State.Health.Status}}' forum-backend       # healthy
docker exec forum-backend wget -qO- http://localhost:8080/actuator/health
curl -sI http://localhost:8888/ | head -1                          # through nginx: HTTP/1.1 200 OK
```

### Check Redis, Kafka, Elasticsearch, WebSocket

| Part | Used for |
|---|---|
| Redis | caches (`unreadCount`, `topicsList`, thread detail), rate limit, login-attempt counter |
| Kafka | `OutboxRelay` publishes `forum.thread-events` / `forum.comment-events`; consumers: `search-index-group` (→ Elasticsearch), `notification-group` (→ notifications) |
| Elasticsearch | thread/comment search index (DB fallback when it is down) |
| WebSocket (STOMP) | pushes notifications to `/user/queue/...` |

```bash
# Overall: every container should be "healthy"
docker compose ps
docker compose logs backend | grep -iE "error|warn|kafka|reindex"

# Redis: PONG, then cache keys
docker exec forum-redis sh -c 'redis-cli -a "$REDIS_PASSWORD" --no-auth-warning ping'
docker exec forum-redis sh -c 'redis-cli -a "$REDIS_PASSWORD" --no-auth-warning --scan'

# Kafka: topics exist, consumer LAG should be 0 (a growing LAG = stuck consumer)
docker exec forum-kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --list
docker exec forum-kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --all-groups

# Outbox backlog: rows stuck in a non-SENT status mean OutboxRelay cannot reach Kafka
docker exec forum-mysql sh -c 'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" forum_db -e "select status, count(*) from outbox_events group by status"'

# Elasticsearch: green/yellow, and the document count should match the DB
docker exec forum-elasticsearch curl -s localhost:9200/_cluster/health?pretty
docker exec forum-elasticsearch curl -s 'localhost:9200/_cat/indices?v'
```

End-to-end checks (best signal):
1. **Kafka → Elasticsearch**: create a thread with a unique word, then search it.
2. **Kafka → notification → WebSocket**: log in as two users in two browsers; user A comments on user B's thread; B's bell updates without F5. DevTools → Network → WS shows STOMP `CONNECTED` and `MESSAGE` frames.

### Enable "Continue with Google"

The button is hidden until **both** `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` are set (the backend reports `googleEnabled` from `/api/auth/config`).

1. [Google Cloud Console](https://console.cloud.google.com/) → create/select a project → **APIs & Services → OAuth consent screen** (External, add your account as a test user while in Testing).
2. **Credentials → Create credentials → OAuth client ID → Web application**.
3. **Authorized redirect URIs**: `http://localhost:8888/login/oauth2/code/google` (use your real public origin in production; must match exactly, including port).
4. Put the values in `docker/.env` (uncomment the two lines), then recreate the backend (env is read at container creation, `restart` is not enough):
   ```bash
   docker compose up -d --force-recreate backend
   ```
5. Verify: `docker exec forum-backend env | grep GOOGLE` and reload the login page. Errors such as `redirect_uri_mismatch` mean step 3 differs from `APP_FRONTEND_URL`/port.

### Enable email sending (Gmail SMTP)

Registration (email verification) and "Forgot password" send real mail only when `SPRING_MAIL_HOST` is set. Without it the backend just logs a warning and sends nothing. Gmail SMTP uses an **App Password** from your Google Account; the Google Cloud Console is **not** needed for this (it is only for "Continue with Google" above).

1. Open <https://myaccount.google.com/security> and turn on **2-Step Verification** (App Passwords are unavailable without it).
2. Open <https://myaccount.google.com/apppasswords>, enter an app name (e.g. `forum`), click **Create**, and copy the 16-character password (shown once; spaces do not matter).
3. In `docker/.env` uncomment and fill the MAIL block:
   ```
   SPRING_MAIL_HOST=smtp.gmail.com
   SPRING_MAIL_PORT=587
   SPRING_MAIL_USERNAME=you@gmail.com
   SPRING_MAIL_PASSWORD=<the 16-character app password>
   SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH=true
   SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE=true
   APP_MAIL_FROM=you@gmail.com
   ```
   Keep `APP_MAIL_FROM` equal to the username: Gmail rewrites or rejects any other sender. Add the three `..._TIMEOUT=5000` lines from `.env.example` so a hung SMTP connection cannot wait forever. Do not leave a variable uncommented with an empty value.
4. Recreate the backend (env is read at container creation):
   ```bash
   docker compose up -d --force-recreate backend
   ```
5. Verify: register a new account and check the inbox (and Spam). If nothing arrives, run `docker compose logs backend | grep -i "Could not send mail"`: registration does not fail when mail fails, so the log is the only signal. `535 Username and Password not accepted` means the App Password or username is wrong.

Notes: the links in the mail use `APP_FRONTEND_URL` (default `http://localhost:<NGINX_HTTP_PORT>`); set it to the address users really open. Gmail allows roughly 500 messages per day, fine for development only.

### Access container shell

```bash
docker exec -it forum-backend sh           # Backend (alpine: no bash)
docker exec -it forum-mysql bash           # MySQL
```

### View container environment

```bash
docker exec forum-backend env | grep -E 'JWT|SPRING_|APP_|GOOGLE'   # What reached the backend
```

### Check Docker network

```bash
docker network inspect forum-network       # See all containers
```

---

## Architecture

```
Browser → http://localhost:8888
           ↓
        [Nginx]
       /    |    \
   /api  /ws  /uploads  /*      (/actuator → 404)
     ↓                     ↓
  [Backend]                    [Frontend]
  :8080                        :8080 (Vue)
     ↓
  ┌──┴──┬──────────┬───────┐
  ▼     ▼          ▼       ▼
MySQL  ES       Kafka   Redis
```

All traffic goes through Nginx reverse proxy. Backend waits for MySQL, ES, Kafka, Redis healthy before starting.

---

## 📁 Files & Logs

**Persistent logs:**
```
logs/
├── backend/
│   ├── application.log      # All logs
│   └── error.log            # Errors only
└── nginx/
    ├── access.log           # HTTP requests
    └── error.log            # Nginx errors
```

Rotation is configured in `backend/src/main/resources/logback-spring.xml` (backend only).

**Email links without SMTP:** when `SPRING_MAIL_HOST` is not set, password-reset and email-verification links are logged at DEBUG. The docker profile logs `com.forum` at INFO, so set `LOGGING_LEVEL_COM_FORUM=DEBUG` in `.env`, run `docker compose up -d backend`, then `docker compose logs backend | grep -iE 'verification link|reset link'`.

---

## Seed Data

Created by `DataInitializer` if missing. Profile `docker` has **no default credentials**: set `APP_SEED_ADMIN_PASSWORD` (min 12 chars) in `.env` to create the `admin` account. Profiles `dev`/`local` seed demo accounts `admin`, `moderator`, `user` (local development only).

Plus 4 topics: General Discussion, Tech Tips, Questions & Answers, Announcements.

---

## 🚢 Production

### Checklist

- [ ] Update `.env` with strong passwords and secrets
- [ ] Set `NGINX_HTTP_PORT=80` or `443`
- [ ] Configure SMTP (`SPRING_MAIL_*`) and `APP_FRONTEND_URL`; set `GOOGLE_CLIENT_ID` if Google sign-in is wanted
- [ ] Enable HTTPS (add certificate to Nginx)
- [ ] Set up log rotation (already configured)
- [ ] Test backup/restore

### Deployment steps

```bash
git clone <repo> forum
cd forum/docker
cp .env.example .env
nano .env                     # Customize for production
docker compose up -d --build  # Start
docker compose logs -f        # Verify startup
```

See **[documentations/deployment.md](../documentations/deployment.md)** for full production guide and **CONFIG.md** for environment variables.

---

## ⚠️ Troubleshooting

### Port already in use

```bash
# Check what's using the port
lsof -i :8888

# Change port in .env
NGINX_HTTP_PORT=9000
docker compose up -d nginx
```

### `JWT_SECRET is required`

Compose refuses to start without `docker/.env` (or without `JWT_SECRET` in it):
```bash
cp .env.example .env
```

### First start is slow / `backend` stays "starting"

Elasticsearch and Kafka take up to ~60 s to become healthy and the backend waits for all four dependencies. Check `docker compose ps`; if Elasticsearch exits, give Docker more memory (≥ 4 GB) and see `docker compose logs elasticsearch`.

### Backend won't start

```bash
docker compose logs backend   # Check error
docker compose restart backend
```

### MySQL won't connect

```bash
docker compose logs mysql
docker exec forum-mysql mysqladmin ping -u root -p<PASSWORD>
```

### Logs not appearing

```bash
# Ensure logs directory exists
mkdir -p ../logs/backend ../logs/nginx

# Rebuild (to pick up logback config)
docker compose build --no-cache backend
docker compose up -d
```

---

## 📝 Notes

- **Network:** Services use `forum-network` bridge (no port exposure needed internally)
- **Data:** volumes `mysql_data`, `es_data`, `kafka_data`, `redis_data`, `uploads_data` persist between restarts
- **Health checks:** Automatic retry until services healthy
- **Logs:** Rotation policy: max 10MB/file, 10 days history, 100MB total cap for `application.log`
