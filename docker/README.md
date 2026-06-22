# Docker — Forum Project

Full stack in one file: **MySQL + Backend (Spring Boot) + Frontend (Vue) + Nginx**

---

## ⚡ Quick Start

```bash
cd docker
cp .env.example .env          # Create config from template
docker compose up -d --build  # Start all services
```

Access: **http://localhost:8888** (or custom `NGINX_HTTP_PORT` in `.env`)

---

## 📋 Configuration

All config via `.env` file:

```bash
NGINX_HTTP_PORT=8888          # Main entry point
MYSQL_PORT_HOST=3316          # MySQL client
MYSQL_ROOT_PASSWORD=root_secret
JWT_SECRET=...
```

**To change port:** Edit `NGINX_HTTP_PORT` in `.env`, then `docker compose restart nginx`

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

```bash
curl http://localhost:8888/actuator/health
```

### Access container shell

```bash
docker exec -it forum-backend bash         # Backend
docker exec -it forum-mysql bash           # MySQL
```

### View container environment

```bash
docker exec forum-backend env | grep JWT   # Check JWT config
```

### Check Docker network

```bash
docker network inspect forum-network       # See all containers
```

---

## 📊 Architecture

```
Browser → http://localhost:8888
           ↓
        [Nginx]
       /        \
   /api/*       /*
     ↓           ↓
  [Backend]   [Frontend]
  :8080       :80 (Vue)
     ↓
  [MySQL]
  :3306
```

All traffic goes through Nginx reverse proxy.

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

See `../logs/README.md` for log rotation details.

---

## 🌱 Seed Data

Two default users after backend startup:

| Username | Password | Role |
|----------|----------|------|
| `admin` | `admin123` | ADMIN |
| `user` | `user123` | USER |

---

## 🚢 Production

### Checklist

- [ ] Update `.env` with strong passwords and secrets
- [ ] Set `NGINX_HTTP_PORT=80` or `443`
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

See **CONFIG.md** for production checklist.

---

## ⚠️ Troubleshooting

### Port already in use

```bash
# Check what's using the port
lsof -i :8888

# Change port in .env
NGINX_HTTP_PORT=9000
docker compose restart nginx
```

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
- **Data:** MySQL volume `mysql_data` persists between restarts
- **Health checks:** Automatic retry until services healthy
- **Logs:** Rotation policy: max 10MB/file, 10 days history, 100MB total cap
