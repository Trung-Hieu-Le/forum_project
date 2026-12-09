# [BD01] Sơ đồ cấu trúc hệ thống

| Mục | Nội dung |
|-----|----------|
| Dự án | Forum Project |
| Phiên bản | 2.0 |
| Ngày tạo | 2026-09-29 |
| Trạng thái | Draft |

## Traceability

- SRS: [SRS.md §2.2](./SRS.md#22-kiến-trúc-tổng-quan)

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới as-built |
| 2.0 | 2026-12-08 | Viết lại theo code hiện tại: Google OAuth2 Authorization Code + PKCE, refresh cookie, outbox, `compose.yaml`, cổng publish |

---

## 1. Sơ đồ cấu hình vật lý / triển khai

```mermaid
graph TB
    subgraph ClientZone["Client"]
        Browser["Web Browser"]
    end

    subgraph DMZ["Reverse Proxy"]
        Nginx["Nginx (container :8080)<br/>host :8888 (NGINX_HTTP_PORT)<br/>TLS termination tùy chọn"]
    end

    subgraph AppZone["Application"]
        FE["Vue 3 static<br/>(nginx-unprivileged :8080)"]
        BE["Spring Boot API :8080<br/>REST + WebSocket STOMP"]
    end

    subgraph DataZone["Data & Messaging (forum-network)"]
        MySQL[("MySQL 8.4 :3306")]
        Redis[("Redis 7 :6379<br/>requirepass")]
        ES[("Elasticsearch 9.4.2 :9200")]
        Kafka["Kafka 4.1 (KRaft) :9092<br/>không publish ra host"]
    end

    Browser -->|"HTTP(S)"| Nginx
    Nginx -->|"/"| FE
    Nginx -->|"/api, /ws, /uploads, /oauth2, /login/oauth2"| BE
    BE --> MySQL
    BE --> Redis
    BE --> ES
    BE -->|"OutboxRelay produce"| Kafka
    Kafka -->|"consumer"| BE

    subgraph External["Bên ngoài (tùy chọn)"]
        Google["Google OAuth2 / OpenID Connect"]
        SMTP["SMTP server"]
    end

    Browser -.->|"redirect Authorization Code + PKCE"| Google
    BE -.->|"đổi code lấy ID token, kiểm tra chữ ký"| Google
    BE -.->|"SMTP reset / verify mail"| SMTP
```

*Chú thích: Một node backend chạy cả REST, outbox relay và Kafka consumer (notification, search index). `/actuator/*` bị Nginx trả 404; chỉ truy cập trong network nội bộ (healthcheck, probe).*

## 2. Thành phần

| Thành phần | Vai trò | Công nghệ |
|------------|---------|-----------|
| Nginx | Reverse proxy: `/` → frontend container; `/api`, `/ws`, `/uploads`, `/oauth2`, `/login/oauth2` → backend; `/actuator/` → 404; thêm security header | `nginxinc/nginx-unprivileged:1.27-alpine` |
| Frontend | SPA (build tĩnh, `nginx-spa.conf` fallback `index.html`) | Vue 3.5, Pinia 3, Vue Router, vue-i18n, Vite |
| Backend | Business logic, security, messaging | Spring Boot 4.1, Java 25, package-by-feature |
| MySQL | OLTP, schema do Flyway quản lý | MySQL 8.4 |
| Redis | Cache (`RedisCacheManager`, JSON có kiểu, prefix `v2::`) | Redis 7 |
| Elasticsearch | Full-text search (index `forum_search`) | Elasticsearch 9.4.2 |
| Kafka | Event bus (thread/comment events + `.DLT`) | `apache/kafka:4.1.0` |

## 3. Kết nối & protocol

| Từ | Tới | Protocol | Port |
|----|-----|----------|------|
| Browser | Nginx | HTTP/HTTPS | host 8888 → container 8080 |
| Nginx | Backend | HTTP | 8080 |
| Nginx | Frontend | HTTP | 8080 |
| Backend | MySQL | TCP/JDBC | 3306 |
| Backend | Redis | RESP (AUTH) | 6379 |
| Backend | Elasticsearch | HTTP | 9200 |
| Backend | Kafka | Kafka | 9092 |
| Browser | Backend (WS) | STOMP over WebSocket native | qua Nginx `/ws` |
| Browser | Google (`accounts.google.com`) | HTTPS redirect | 443 (chỉ khi cấu hình `GOOGLE_CLIENT_ID` + `GOOGLE_CLIENT_SECRET`) |
| Backend | Google (token endpoint, JWK) | HTTPS | 443 |
| Backend | SMTP | SMTP/STARTTLS | theo `SPRING_MAIL_PORT` (vd. 587) |

*Port trong bảng là port nội bộ mạng `forum-network`. Port publish ra host (`docker/compose.yaml`, đổi qua `docker/.env`): Nginx `8888` (mọi interface), MySQL `127.0.0.1:3316`, Elasticsearch `127.0.0.1:9200`, Redis `127.0.0.1:6379`. Kafka và backend `8080` không publish.*

## 4. Môi trường

| ENV | Mục đích | Ghi chú |
|-----|----------|---------|
| DEV | Local / Docker Compose | `docker/compose.yaml`, cấu hình duy nhất `docker/.env` (xem [docker/CONFIG.md](../../docker/CONFIG.md)); `compose.dev.yaml` thêm `develop.watch`; chạy native: profile `dev` (Vite `:5173`) |
| TEST | Build/test chỉ cần Docker | profile `test` của compose (`backend-test`, `frontend-test`), E2E Playwright (`frontend/e2e`) |
| STG | (tùy team) | Cấu hình tương tự PRD, data test |
| PRD | Production | [../deployment.md](../deployment.md), `docker/k8s/` |

## 5. Hệ thống ngoài

Không tích hợp ERP bên thứ ba. Tùy chọn khi cấu hình:

- **Google sign-in** (`GOOGLE_CLIENT_ID` + `GOOGLE_CLIENT_SECRET`): Spring Security `oauth2Login`, Authorization Code + PKCE; redirect URI `{origin}/login/oauth2/code/google`. Thiếu một trong hai biến thì không đăng ký `ClientRegistration` và nút Google bị ẩn.
- **SMTP** (`SPRING_MAIL_*`): email reset password và email verification. Không cấu hình → link ghi log (DEBUG); profile `production` từ chối reset password.
