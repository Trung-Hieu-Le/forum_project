# Configuration Guide

`docker/.env` is the **single source of truth** for configuration: the operator edits only this file; `compose.yaml` and Kubernetes read from it and repeat none of its values (compose has no defaults, a missing required variable stops `docker compose`). Kubernetes: `kubectl -n forum create secret generic forum-env --from-env-file=docker/.env`.

`docker/.env` is the **single env file** for the Docker stack. **Edit `.env` and recreate containers** (`docker compose up -d`) — no code changes needed.

> `docker compose restart` does **not** re-read `.env`. After editing it, run `docker compose up -d` (or `docker compose up -d <service>`) so the affected containers are recreated.

---

## Quick Start

```bash
cd docker
cp .env.example .env          # Create config (required: provides JWT_SECRET)
# Edit .env if you want custom values
docker compose up -d --build
```

Access: **http://localhost:8888** (or your custom `NGINX_HTTP_PORT`)

---

## How `.env` is used

`compose.yaml` reads `docker/.env` in two ways:

1. **`${VAR}` interpolation** in the compose file — host ports, MySQL credentials, `JWT_SECRET`, `SPRING_PROFILES_ACTIVE`.
2. **`env_file`** for the `backend` container (`env_file: {path: .env, required: false}`) — **every uncommented line** in `.env` becomes an environment variable of the backend and reaches Spring through relaxed binding (e.g. `SPRING_MAIL_HOST` → `spring.mail.host`, `LOGGING_LEVEL_COM_FORUM` → `logging.level.com.forum`).

Commented-out lines stay absent, so the Spring default applies. Do **not** leave an optional var uncommented with an empty value (e.g. `SPRING_MAIL_HOST=`): an empty `spring.mail.host` would still enable the mail notifiers.

The backend's `environment:` block holds only what compose must decide itself (it overrides `.env`):

| Backend env | Value |
|-------------|-------|
| `MYSQL_HOST` | `mysql` (compose service name) |
| `APP_FRONTEND_URL` | `.env` value, else `http://localhost:$NGINX_HTTP_PORT` |
| `CORS_ALLOWED_ORIGINS` | `.env` value, else localhost / 127.0.0.1 on `$NGINX_HTTP_PORT` |

Everything else (Elasticsearch/Kafka/Redis hostnames, upload dir) comes from Spring profile `docker`; `REDIS_PASSWORD` is read by `spring.data.redis.password`.

### Spring config layers

| File | When | Content |
|------|------|---------|
| `backend/src/main/resources/application.yml` | Always | Every setting, each overridable by env (`JWT_*`, `MYSQL_*`, `APP_*`, `GOOGLE_CLIENT_ID`, `SPRING_*`) |
| profile `dev` (same file) | Local run, not Docker | `createDatabaseIfNotExist`, SQL logging, demo seed accounts |
| profile `docker` (same file) | Compose default | `elasticsearch`/`kafka`/`redis` hostnames, logs to `/app/logs` |
| `db/migration/V*.sql` | Startup (Flyway) | Schema; Hibernate only validates (`ddl-auto=validate`) |

The frontend has **no env vars**: it calls relative `/api` and `/ws`, which Nginx proxies to the backend.

---

## Configuration Variables

### Ports

| Variable | Default | Purpose |
|----------|---------|---------|
| `NGINX_HTTP_PORT` | `8888` | **Main entry point** — browser URL |
| `MYSQL_PORT_HOST` | `3316` | MySQL client access (DBeaver, CLI) |
| `ELASTICSEARCH_PORT_HOST` | `9200` | Elasticsearch from host (optional) |
| `REDIS_PORT_HOST` | `6379` | Redis from host (optional) |

**Example:** Change to port 9000:
```env
NGINX_HTTP_PORT=9000
```
Then: `docker compose up -d` (nginx **and** backend are recreated, because the backend's `APP_FRONTEND_URL` / `CORS_ALLOWED_ORIGINS` are derived from this port).

### Database

| Variable | Default (compose) |
|----------|-------------------|
| `MYSQL_ROOT_PASSWORD` | `root_secret` |
| `MYSQL_DATABASE` | `forum_db` |
| `MYSQL_USER` | `forum_user` |
| `MYSQL_PASSWORD` | `forum_pass` |

⚠️ **Production:** Change these to strong secrets!

### Security

| Variable | Default | Notes |
|----------|---------|-------|
| `JWT_SECRET` | — (**required**) | Compose uses `${JWT_SECRET:?...}`: `docker compose` fails if `.env` / `JWT_SECRET` is missing. Min 32 chars. The backend also refuses to start in non-dev profiles with an empty secret or the built-in dev default |
| `JWT_EXPIRATION_MS` | `900000` (15 min) | Access token lifetime (kept in browser memory) |
| `JWT_REFRESH_EXPIRATION_MS` | `604800000` (7 days) | Refresh token lifetime. The token is opaque, rotated on every use, stored hashed, and sent only in an HttpOnly cookie |
| `APP_AUTH_REFRESH_COOKIE_SECURE` | `false` in `docker`, `true` otherwise | Set `true` when served over HTTPS |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:$NGINX_HTTP_PORT,http://127.0.0.1:$NGINX_HTTP_PORT` | Comma-separated. Used by CORS, WebSocket and the refresh/logout origin check, so it must contain the browser's origin. Follows `NGINX_HTTP_PORT` automatically; set it only for another host (e.g. HTTPS domain) |

⚠️ **Production:** Use strong, unique secret!

### Runtime

| Variable | Default | Notes |
|----------|---------|-------|
| `SPRING_PROFILES_ACTIVE` | `docker` | Keep `docker` in the list (it holds the container hostnames). Adding profile `production` (e.g. `docker,production`) makes password reset refuse to run without SMTP. Note: seed users are created whenever `docker` is active |
| `APP_VIEWS_FLUSH_INTERVAL_MS` | `5000` | How often buffered thread view counts are written to the DB |
| `LOGGING_LEVEL_COM_FORUM` | `INFO` (docker profile) | Set `DEBUG` to see reset/verification links when SMTP is not configured |

### Links in emails

| Variable | Default | Purpose |
|----------|---------|---------|
| `APP_FRONTEND_URL` | `http://localhost:$NGINX_HTTP_PORT` | Public base URL: email links, Google redirect, origin check. Follows `NGINX_HTTP_PORT`; set it for a public domain |
| `APP_MAIL_FROM` | `noreply@forum.local` | Sender address |

### Mail (optional)

| Variable | Example |
|----------|---------|
| `SPRING_MAIL_HOST` | `smtp.gmail.com` |
| `SPRING_MAIL_PORT` | `587` |
| `SPRING_MAIL_USERNAME` | `you@gmail.com` |
| `SPRING_MAIL_PASSWORD` | `app-password` |
| `SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH` | `true` |
| `SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE` | `true` |
| `SPRING_MAIL_PROPERTIES_MAIL_SMTP_CONNECTIONTIMEOUT` / `_TIMEOUT` / `_WRITETIMEOUT` | `5000` (ms; recommended) |

Gmail setup (App Password) is in [README.md](README.md#enable-email-sending-gmail-smtp); set `APP_MAIL_FROM` to the same Gmail address.

- **`SPRING_MAIL_HOST` set** → `MailPasswordResetNotifier` and `MailEmailVerificationNotifier` send real email.
- **Not set** → the `Logging*Notifier` beans write the links to the backend log at **DEBUG** level. The docker profile logs `com.forum` at `INFO`, so also set `LOGGING_LEVEL_COM_FORUM=DEBUG` to see them.
- **Profile `production` without mail** → `UnconfiguredPasswordResetNotifier` refuses password reset.

### Email verification

| Variable | Default | Purpose |
|----------|---------|---------|
| `APP_REQUIRE_EMAIL_VERIFICATION` | `true` | New local sign-ups must verify their email (24h link → `/verify-email`) before logging in. Existing users are grandfathered (treated as verified). Set `false` for local dev without SMTP |

### Google sign-in

| Variable | Default | Purpose |
|----------|---------|---------|
| `GOOGLE_CLIENT_ID` | empty | OAuth client ID (type "Web application") |
| `GOOGLE_CLIENT_SECRET` | empty | OAuth client secret. Both must be set, otherwise the "Continue with Google" button is hidden |

Flow: authorization code + PKCE. The button is a plain link to `/oauth2/authorization/google`; Spring Security handles `state`, `nonce`, PKCE and ID-token validation, then the backend sets the refresh cookie and redirects to `/auth/callback`. In Google Cloud Console register this **Authorized redirect URI** for every origin you serve: `http://localhost:8888/login/oauth2/code/google`. The temporary OAuth state is held in an HTTP session, so with several backend replicas the ingress needs session affinity.

---

## Common Changes

### Change Main Port (8888 → 9000)

**File:** `docker/.env`
```env
NGINX_HTTP_PORT=9000
```

**Then:**
```bash
docker compose up -d
```

Access: **http://localhost:9000**. Origins used by CORS and by the refresh/logout check follow automatically. Remember to register the new Google redirect URI if you use Google sign-in.

---

### Change MySQL Port (3316 → 3307)

**File:** `docker/.env`
```env
MYSQL_PORT_HOST=3307
```

**Then:**
```bash
docker compose up -d mysql
```

Connect: `mysql -h 127.0.0.1 -P 3307 -u forum_user -p forum_db`

---

### Change Database Password

**File:** `docker/.env`
```env
MYSQL_PASSWORD=your_new_strong_password
```

⚠️ **⚠️ WARNING:** If MySQL already running with old password:
```bash
# Option 1: Fresh start (lose data)
docker compose down -v
docker compose up -d --build

# Option 2: Keep data, change password manually
docker exec forum-mysql mysql -u root -p<OLD_PASSWORD> -e "ALTER USER 'forum_user'@'%' IDENTIFIED BY 'new_password';"
```

---

### Change JWT Secret

**File:** `docker/.env`
```env
JWT_SECRET=your_new_256bit_secret_key_at_least_32_chars_long
```

**Then:**
```bash
docker compose up -d backend
```

⚠️ Existing tokens become invalid.

---

### Enable real email (password reset + verification)

**File:** `docker/.env` — uncomment the `SPRING_MAIL_*` lines (and `APP_FRONTEND_URL` if the public URL is not `http://localhost:8888`), then:
```bash
docker compose up -d backend
```

Without SMTP, for local dev either set `APP_REQUIRE_EMAIL_VERIFICATION=false`, or set `LOGGING_LEVEL_COM_FORUM=DEBUG` and copy the verification link from `docker compose logs backend`.

---

## Verify Configuration

**Check what's loaded:**
```bash
docker compose config                    # Show resolved compose.yaml
docker compose config --services         # List services
```

**Check environment in container:**
```bash
docker exec forum-backend env | grep -E 'JWT|SPRING_|APP_|GOOGLE'   # What reached the backend
docker exec forum-mysql env | grep MYSQL   # Show MySQL env vars
```

---

## Files to Know

```
docker/
├── .env                    # ← EDIT THIS (never commit to git)
├── .env.example            # Template
├── compose.yaml      # Service definitions (references .env)
├── CONFIG.md              # This file
├── README.md              # Docker operations guide
├── backend/
│   ├── Dockerfile
│   └── docker-entrypoint.sh  # chown uploads volume, drop to user forum
├── frontend/
│   ├── Dockerfile
│   └── nginx-spa.conf      # SPA fallback inside the frontend container
├── k8s/                    # Kubernetes manifests (see k8s/README.md)
└── nginx/
    ├── Dockerfile
    └── nginx.conf         # Reverse proxy config
```

---

## .gitignore

Keep `.env` out of git:
```gitignore
docker/.env
logs/
node_modules/
```

(`.env.example` should be committed as reference)

---

## Production Checklist

Full guide: **[documentations/deployment.md](../documentations/deployment.md)**

- [ ] Change all passwords to strong, random values
- [ ] Use 256-bit JWT secret (min 32 random chars)
- [ ] Set `NGINX_HTTP_PORT` to `80` or `443` (behind load balancer)
- [ ] Update `JWT_EXPIRATION_MS` based on security policy
- [ ] Test backup/restore (see README.md)
- [ ] Enable HTTPS (nginx + TLS)
- [ ] Configure SMTP (`SPRING_MAIL_*`) and `APP_FRONTEND_URL` (public URL); consider `SPRING_PROFILES_ACTIVE=docker,production`
- [ ] If using Google sign-in: set `GOOGLE_CLIENT_ID`/`GOOGLE_CLIENT_SECRET` and register the redirect URI `<origin>/login/oauth2/code/google`
- [ ] Log rotation is already configured in `backend/src/main/resources/logback-spring.xml` (backend only)
