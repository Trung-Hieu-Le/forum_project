# Configuration Guide

All configuration is managed via `.env` file. **Edit `.env` and restart containers** — no code changes needed.

---

## Quick Start

```bash
cd docker
cp .env.example .env          # Create config
# Edit .env if you want custom values
docker compose up -d --build
```

Access: **http://localhost:8888** (or your custom `NGINX_HTTP_PORT`)

---

## Configuration Variables

### Ports

| Variable | Default | Purpose |
|----------|---------|---------|
| `NGINX_HTTP_PORT` | `8888` | **Main entry point** — browser URL |
| `MYSQL_PORT_HOST` | `3316` | MySQL client access (DBeaver, CLI) |

**Example:** Change to port 9000:
```env
NGINX_HTTP_PORT=9000
```
Then restart: `docker compose restart nginx`

### Database

| Variable | Example |
|----------|---------|
| `MYSQL_ROOT_PASSWORD` | `root_secret` |
| `MYSQL_DATABASE` | `forum_db` |
| `MYSQL_USER` | `forum_user` |
| `MYSQL_PASSWORD` | `forum_pass` |

⚠️ **Production:** Change these to strong secrets!

### Security

| Variable | Example |
|----------|---------|
| `JWT_SECRET` | 256-bit key (min 32 chars) |
| `JWT_EXPIRATION_MS` | `86400000` (24 hours) |

⚠️ **Production:** Use strong, unique secret!

### Runtime

| Variable | Value |
|----------|-------|
| `SPRING_PROFILES_ACTIVE` | Always `docker` in docker-compose |

---

## Common Changes

### Change Main Port (8888 → 9000)

**File:** `docker/.env`
```env
NGINX_HTTP_PORT=9000
```

**Then:**
```bash
docker compose restart nginx
```

Access: **http://localhost:9000**

---

### Change MySQL Port (3316 → 3307)

**File:** `docker/.env`
```env
MYSQL_PORT_HOST=3307
```

**Then:**
```bash
docker compose restart mysql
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
docker compose restart backend
```

⚠️ Existing tokens become invalid.

---

## Verify Configuration

**Check what's loaded:**
```bash
docker compose config                    # Show resolved docker-compose.yml
docker compose config --services         # List services
```

**Check environment in container:**
```bash
docker exec forum-backend env | grep JWT    # Show JWT_SECRET, etc.
docker exec forum-mysql env | grep MYSQL   # Show MySQL env vars
```

---

## Files to Know

```
docker/
├── .env                    # ← EDIT THIS (never commit to git)
├── .env.example            # Template
├── docker-compose.yml      # Service definitions (references .env)
├── CONFIG.md              # This file
├── README.md              # Docker operations guide
├── backend/Dockerfile
├── frontend/Dockerfile
├── nginx/
│   ├── Dockerfile
│   └── nginx.conf         # Reverse proxy config
└── mysql/
    └── init/              # Database initialization scripts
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

- [ ] Change all passwords to strong, random values
- [ ] Use 256-bit JWT secret (min 32 random chars)
- [ ] Set `NGINX_HTTP_PORT` to `80` or `443` (behind load balancer)
- [ ] Update `JWT_EXPIRATION_MS` based on security policy
- [ ] Test backup/restore (see README.md)
- [ ] Enable HTTPS (nginx + TLS)
- [ ] Set up log rotation (already configured, see `../logs/README.md`)
