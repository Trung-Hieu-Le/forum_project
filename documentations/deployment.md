# Production Deployment Guide

Hướng dẫn triển khai forum_project lên môi trường production bằng Docker Compose (và gợi ý Kubernetes). Chạy thử trên máy dev: [`docker/README.md`](../docker/README.md). Danh sách biến môi trường: [`docker/CONFIG.md`](../docker/CONFIG.md).

---

## Prerequisites

- Docker 24+ và Docker Compose V2 (cần `docker compose`, không dùng `docker-compose` v1)
- Domain + TLS certificate (Let's Encrypt hoặc cert có sẵn)
- Tối thiểu 4 GB RAM (Elasticsearch + Kafka cần ~1–2 GB)
- Không cần JDK/Node trên server: image được build bằng Docker

---

## Architecture (production)

```
Internet → nginx (TLS)
              ├── /                           → frontend (static SPA)
              ├── /api                        → backend (Spring Boot)
              ├── /oauth2, /login/oauth2      → backend (Google sign-in)
              ├── /ws                         → backend (WebSocket STOMP)
              ├── /uploads                    → backend (avatar files)
              └── /actuator/                  → 404 (chặn ở nginx; healthcheck chạy trong mạng nội bộ)

Backend → MySQL, Redis, Elasticsearch, Kafka (mạng nội bộ forum-network)
```

Trong `compose.yaml`: nginx lắng nghe `8080` trong container và publish ra host qua `NGINX_HTTP_PORT` (mặc định `8888`). Backend, frontend và Kafka không publish cổng. MySQL, Elasticsearch, Redis chỉ bind `127.0.0.1` trên host. Vì mọi thứ đi qua nginx nên frontend và API cùng origin (không cần CORS).

---

## Step 1: Configure environment

```bash
cd docker
cp .env.example .env
```

`docker/.env` là file env duy nhất của stack: compose dùng nó cho interpolation `${VAR}` **và** nạp vào container backend qua `env_file` — mọi dòng không comment đều tới Spring (relaxed binding). Thiếu `.env`, `JWT_SECRET` hoặc `REDIS_PASSWORD` thì `docker compose` dừng ngay (`${VAR:?...}`). Sau khi sửa `.env`, chạy `docker compose up -d` (lệnh `restart` không đọc lại `.env`).

**Bắt buộc đặt/đổi trong production:**

| Variable | Notes |
|----------|-------|
| `JWT_SECRET` | Chuỗi ngẫu nhiên: `openssl rand -base64 48`. Backend từ chối khởi động (profile khác `dev/local/test`) nếu < 32 byte, giống placeholder hoặc ít ký tự khác nhau |
| `REDIS_PASSWORD` | Không có giá trị mặc định: `openssl rand -base64 48` |
| `MYSQL_ROOT_PASSWORD`, `MYSQL_PASSWORD` | Mật khẩu mạnh (mặc định trong compose chỉ để chạy thử) |
| `NGINX_HTTP_PORT` | `80` (hoặc `443` nếu nginx kết thúc TLS, xem Step 2) |
| `APP_FRONTEND_URL` | `https://your-domain.com` — base URL của link reset password / verify email và đích redirect sau khi đăng nhập Google |
| `APP_AUTH_REFRESH_COOKIE_SECURE` | `true` khi phục vụ qua HTTPS (mặc định ở profile `docker` là `false` vì compose chạy HTTP trên localhost) |

**Nên cấu hình:**

| Variable | Notes |
|----------|-------|
| `APP_SEED_ADMIN_PASSWORD` | Tối thiểu 12 ký tự: tạo tài khoản `admin` ở lần chạy đầu. Để trống thì không tạo tài khoản nào (profile `docker` không có tài khoản mặc định) |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, `SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH`, `SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE` | SMTP thật cho reset password + email verification. Không set → link chỉ ghi log ở mức DEBUG |
| `APP_AUTH_MAX_FAILED_LOGINS`, `APP_AUTH_LOCKOUT_MINUTES` | Khoá đăng nhập một tài khoản sau N lần sai mật khẩu (mặc định 10) trong M phút (mặc định 15). Dùng Redis |
| `SPRINGDOC_ENABLED` | `true` để bật Swagger UI và `/v3/api-docs`. Mặc định `false` (production không nên bật công khai) |
| `APP_MAIL_FROM` | Địa chỉ người gửi (mặc định `noreply@forum.local`) |
| `APP_REQUIRE_EMAIL_VERIFICATION` | Mặc định `true` — user đăng ký mới phải verify email; cần SMTP để dùng được |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Bật "Continue with Google" (cần **cả hai**). Trong Google Cloud Console thêm **Authorized redirect URI** `https://your-domain.com/login/oauth2/code/google` |
| `CORS_ALLOWED_ORIGINS` | Chỉ cần khi frontend phục vụ từ origin khác API. Danh sách origin phân tách bằng dấu phẩy |
| `SPRING_PROFILES_ACTIVE` | `docker,production` — giữ `docker` (hostname container); `production` khiến reset password bị từ chối nếu chưa cấu hình mail |

---

## Step 2: TLS / HTTPS

Container nginx chạy non-root (`nginx-unprivileged`) và lắng nghe `8080` bằng HTTP. Có hai cách:

**Cách 1 — TLS ở load balancer / reverse proxy phía trước.** Proxy đó phải chuyển tiếp tới nginx của compose và truyền đúng `Host`, `X-Forwarded-For`. Lưu ý `docker/nginx/nginx.conf` đặt `X-Forwarded-Proto $scheme` (sẽ là `http` cho kết nối nội bộ) nên với cách này cần sửa nginx.conf để giữ scheme gốc (vd. `map $http_x_forwarded_proto $fwd_proto { default $scheme; https https; }`), nếu không URL mà Spring dựng (vd. redirect URI của Google) sẽ có scheme `http`.

**Cách 2 — nginx của compose kết thúc TLS.** Sửa server block trong `docker/nginx/nginx.conf`:

```nginx
server {
    listen 8443 ssl;
    ssl_certificate     /etc/nginx/certs/fullchain.pem;
    ssl_certificate_key /etc/nginx/certs/privkey.pem;
    # ... giữ nguyên các location hiện có
}
```

và trong `docker/compose.yaml`, service `nginx`:

```yaml
nginx:
  ports:
    - "${NGINX_HTTP_PORT:-8888}:8443"
  volumes:
    - ./certs:/etc/nginx/certs:ro
```

Thêm một server block `listen 8080;` trả `return 301 https://$host$request_uri;` nếu muốn chuyển hướng HTTP sang HTTPS. Sau khi bật TLS nhớ đặt `APP_AUTH_REFRESH_COOKIE_SECURE=true`.

---

## Step 3: Start stack

```bash
docker compose up -d --build
docker compose ps                    # tất cả healthy
docker compose logs -f backend       # theo dõi startup (Flyway migrate, kết nối ES/Kafka/Redis)
curl -I https://your-domain.com/     # nginx + frontend
```

**Startup order:** MySQL, Elasticsearch, Kafka, Redis → healthy → Backend → Frontend → nginx (nginx chờ backend healthy). Schema do Flyway tạo ở lần chạy đầu; Hibernate chỉ validate.

`/actuator/health` bị nginx chặn (404) nên healthcheck của backend chạy bên trong container (`wget http://localhost:8080/actuator/health`). Kiểm tra từ host: `docker inspect -f '{{.State.Health.Status}}' forum-backend`.

---

## Step 4: Backup & restore

### MySQL

```bash
# Backup
docker exec forum-mysql mysqldump -u root -p"$MYSQL_ROOT_PASSWORD" forum_db \
  > backup_$(date +%Y%m%d).sql

# Restore
docker exec -i forum-mysql mysql -u root -p"$MYSQL_ROOT_PASSWORD" forum_db < backup.sql
```

### Volumes

| Volume | Data |
|--------|------|
| `mysql_data` | Database |
| `es_data` | Search index |
| `kafka_data` | Kafka log và offset |
| `redis_data` | Cache (AOF) |
| `uploads_data` | Avatar uploads (`/app/uploads`) |
| `backend_logs` | Log backend (`/app/logs`) |

Compose đặt tên project theo tên thư mục (`docker`), nên tên thật là `docker_mysql_data`, v.v. Backup volume: `docker run --rm -v docker_mysql_data:/data -v $(pwd):/backup alpine tar czf /backup/mysql_data.tar.gz /data`.

### Elasticsearch reindex

Backend **không** reindex khi khởi động. Nếu mất dữ liệu Elasticsearch (hoặc dựng ES mới), dựng lại index từ MySQL bằng API (cần access token của ADMIN):

```bash
TOKEN=$(curl -s -X POST https://your-domain.com/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"<mật khẩu>"}' | jq -r .data.token)
curl -X POST https://your-domain.com/api/admin/search/reindex -H "Authorization: Bearer $TOKEN"
```

Trả `202` và chạy nền; `409` nếu một lần reindex đang chạy. Tiến độ nằm trong log backend (`Starting full reindex...`, `Reindex completed`). Hiện chưa có nút reindex trên UI.

### Kafka outbox

Event được ghi vào bảng `outbox_events` cùng transaction rồi `OutboxRelay` gửi lên Kafka. Relay gửi Kafka ngoài transaction DB: dòng đến hạn được thuê (lease, `next_attempt_at` đẩy ra ~9 phút) rồi mới gửi, nên Kafka chậm không giữ khoá DB; relay chết giữa chừng thì sự kiện được gửi lại sau khi lease hết (at-least-once). Nếu Kafka tạm ngừng, event vẫn nằm ở trạng thái `PENDING` và được thử lại với backoff; sau 10 lần lỗi chuyển `FAILED` (kiểm tra bằng `SELECT status, COUNT(*) FROM outbox_events GROUP BY status`). Record consumer lỗi nằm ở topic `<topic>.DLT`.

---

## Step 5: Monitoring & logs

```bash
docker compose logs -f --tail=100              # mọi service
docker compose logs -f backend                 # backend
docker compose logs -f nginx                   # nginx (access + error ra stdout/stderr)

# Log file backend (named volume backend_logs)
docker compose exec backend tail -f /app/logs/application.log
docker compose exec backend tail -f /app/logs/error.log
```

Health endpoints:
- `GET /actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness` — chỉ trong mạng nội bộ (nginx chặn). Profile `docker`: `show-details: never`.
- `GET /` — nginx + frontend.

---

## Step 6: Resource sizing (guideline)

| Service | Min RAM | Notes |
|---------|---------|-------|
| Elasticsearch | 512 MB–1 GB | `ES_JAVA_OPTS=-Xms512m -Xmx512m` |
| Kafka | 512 MB | Single-node KRaft |
| MySQL | 256 MB+ | Depends on data size |
| Redis | 128 MB+ | Cache only |
| Backend | 512 MB+ | `JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=75.0` (đã đặt trong Dockerfile) |

---

## Kubernetes (sample manifests)

Manifest mẫu trong [`docker/k8s/`](../docker/k8s/README.md) (namespace, backend, frontend, ingress). Đây là điểm xuất phát, không phải cấu hình HA.

```bash
kubectl apply -f docker/k8s/namespace.yaml
kubectl -n forum create secret generic forum-env --from-env-file=docker/.env   # cấu hình lấy từ docker/.env, không commit
kubectl apply -f docker/k8s/backend-deployment.yaml
kubectl apply -f docker/k8s/frontend-deployment.yaml
kubectl apply -f docker/k8s/ingress.yaml
```

**Notes for K8s:**
- Dùng managed MySQL/Redis/ES/Kafka trong production (RDS, ElastiCache, OpenSearch, MSK...); manifest không có workload cho các dịch vụ này.
- Backend chạy `runAsNonRoot` (uid `10001`), root filesystem read-only, có `startupProbe`/`livenessProbe`/`readinessProbe` trỏ `/actuator/health/liveness|readiness`, PVC `forum-uploads` cho `/app/uploads`.
- Cấu hình backend: toàn bộ giá trị do người vận hành đặt (`MYSQL_*`, `JWT_SECRET`, `REDIS_PASSWORD`, `APP_FRONTEND_URL`, `CORS_ALLOWED_ORIGINS`, `GOOGLE_*`...) nằm trong `docker/.env` và được nạp vào Secret `forum-env` qua `envFrom`. Deployment chỉ khai báo địa chỉ dịch vụ trong cluster (`MYSQL_HOST`, `SPRING_DATA_REDIS_HOST`, `SPRING_ELASTICSEARCH_URIS`, `SPRING_KAFKA_BOOTSTRAP_SERVERS`) và `APP_AUTH_REFRESH_COOKIE_SECURE=true`. Khi triển khai công khai phải đặt `APP_FRONTEND_URL` và `CORS_ALLOWED_ORIGINS` thành origin HTTPS trong `.env`.
- `Ingress` có TLS, định tuyến `/api`, `/oauth2`, `/login/oauth2`, `/ws`, `/uploads` tới backend và `/` tới frontend; timeout WebSocket đặt 3600 giây.
- Luồng đăng nhập Google giữ state trong HTTP session của backend: nhiều replica cần session affinity.
- Ghi chú: đặt image tag cố định (không `:latest`) trước khi apply.

---

## Security checklist

- [ ] Secrets mạnh trong `.env` / K8s Secrets (không commit): `JWT_SECRET`, `REDIS_PASSWORD`, mật khẩu MySQL
- [ ] HTTPS bật và `APP_AUTH_REFRESH_COOKIE_SECURE=true`
- [ ] Không publish cổng MySQL/Elasticsearch/Redis ra ngoài (compose chỉ bind `127.0.0.1`; trên server thật nên bỏ publish)
- [ ] `/actuator/*` không lộ ra Internet (nginx trả 404)
- [ ] `APP_SEED_ADMIN_PASSWORD` đổi/xoá sau khi tạo admin, không dùng tài khoản demo
- [ ] Elasticsearch bật security (production cluster; compose đặt `xpack.security.enabled=false` chỉ cho local)
- [ ] Kafka có authentication (production cluster)
- [ ] Backup MySQL định kỳ và đã thử restore
- [ ] SMTP đã cấu hình (reset password + email verification)
- [ ] Log rotation: backend `backend/src/main/resources/logback-spring.xml`; log nginx qua `docker compose logs` (cấu hình logging driver của Docker nếu cần giới hạn)
- [ ] Image tag cố định, quét image trước khi deploy

---

## Swagger API docs

Swagger tắt mặc định (404). Bật bằng profile `dev` hoặc `SPRINGDOC_ENABLED=true`. Khi bật:

- Swagger UI: `http://localhost:8080/swagger-ui` (trực tiếp vào backend). nginx chỉ proxy `/api`, `/oauth2`, `/login/oauth2`, `/ws`, `/uploads` và chặn `/actuator/`, compose không publish cổng 8080 của backend — thêm `location` trong `nginx.conf` hoặc chạy backend native để truy cập
- OpenAPI JSON: `/v3/api-docs`

Markdown API reference: [`documentations/api/`](./api/README.md)


## Header bảo mật và nén

nginx (`docker/nginx/nginx.conf`) chỉ gửi `Strict-Transport-Security` khi request tới qua HTTPS (proxy TLS phía trước phải đặt `X-Forwarded-Proto: https`); gzip bật cho JSON/text của API. `app.websocket.expiry-check-ms` (mặc định 15000) là chu kỳ job đóng WebSocket có JWT hết hạn.
