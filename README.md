# Forum Project

Full-featured forum with Spring Boot 4 (Java 25) + Vue 3: auth, threads/comments, notifications, search, settings/i18n, admin dashboard.

## Tech Stack

**Backend:**
- Spring Boot 4.1 (Java 25)
- Spring Security + JWT (jjwt 0.13), Google Identity Services sign-in (optional)
- MySQL 8, Redis (cache), Elasticsearch, Kafka, Spring Mail (optional SMTP)
- WebSocket STOMP, springdoc OpenAPI

**Frontend:**
- Vue 3, Vite, Pinia, Vue Router
- vue-i18n (en/vi/ja), TipTap editor, STOMP/SockJS

**Infra:**
- Docker Compose (7 services: MySQL, ES, Kafka, Redis, backend, frontend, nginx)
- K8s sample manifests in `docker/k8s/`

---

## Quick Start

```bash
cd docker
cp .env.example .env          # then fill JWT_SECRET and REDIS_PASSWORD (openssl rand -base64 48)
docker compose up -d --build
```

Access: **http://localhost:8888**

`docker/.env` is the single config file (also loaded into the backend container). Optional: `SPRING_MAIL_*` (real reset/verification email), `GOOGLE_CLIENT_ID` (Google sign-in), `APP_REQUIRE_EMAIL_VERIFICATION=false` (skip email verification in dev) — see [docker/CONFIG.md](docker/CONFIG.md).

**Admin account:** the docker profile has no default credentials. Set `APP_SEED_ADMIN_PASSWORD` (min 12 chars) in `docker/.env` to create `admin` on first start. The demo accounts `admin`/`moderator`/`user` exist only in the `dev`/`local` profiles.

**Documentation:**
- **[documentations/](documentations/)** — Architecture, API, user guide, deployment
- **[docker/README.md](docker/README.md)** — Docker commands
- **[docker/CONFIG.md](docker/CONFIG.md)** — Environment variables
- **Swagger UI:** `http://localhost:8080/swagger-ui` when running the backend natively (nginx on 8888 only proxies `/api`, `/ws`, `/uploads`, `/actuator`; the Docker backend port is not published)

---

## Features

### Core
- Auth: register with email verification, login, Google sign-in (optional), password reset, JWT refresh
- Threads & comments: CRUD, visibility, nested replies, topics
- Notifications: inbox + WebSocket realtime (Kafka)
- Search: Elasticsearch full-text (`/search`)
- Settings: profile, avatar upload, language preferences (i18n)
- Admin: dashboard, moderation, topics, user management (roles)

### Roles
- **USER** — create content, manage own threads/comments
- **MODERATOR** — moderation queue, topic management
- **ADMIN** — full admin including user management

---

## API Overview

Base URL: `http://localhost:8888/api` via nginx (`http://localhost:8080/api` when the backend runs natively)

| Area | Endpoints |
|------|-----------|
| Auth | `/auth/login`, `/auth/register`, `/auth/verify-email`, `/auth/resend-verification`, `/auth/google`, `/auth/config`, `/auth/me`, … |
| Threads | `/threads`, `/threads/{id}`, `/threads/search` |
| Comments | `/threads/{id}/comments`, `/comments/{id}` |
| Topics | `/topics`, `/topics/{id}/threads` |
| Search | `/search` (Elasticsearch) |
| Notifications | `/notifications`, `/notifications/unread-count`, WebSocket `/ws` |
| Settings | `/settings`, `/files/avatar` |
| Admin | `/admin/**` |

Full reference: [documentations/api/](documentations/api/) and Swagger UI.

---

## Project Structure

```
forum_project-0/
├── backend/                 # Spring Boot API
├── frontend/                # Vue 3 SPA
├── docker/                  # Docker Compose + K8s samples
├── documentations/          # Docs, learning tracks, testcases
└── logs/                    # Persistent logs (Docker)
```

---

## Development

**Full stack Docker:** `docker compose up -d --build` in `docker/` (details, tests and live rebuild: [docker/README.md](docker/README.md))

**Native dev:** MySQL/ES/Kafka/Redis running locally + `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev` (profile `dev` in `application.yml`) + `npm run dev` (Vite on 5173 proxies `/api`, `/ws` to `localhost:8080`)

---

## Testing

```bash
cd backend && ./mvnw test
```

Manual testcases: [documentations/testcases/](documentations/testcases/)

---

## Deployment

Production guide: [documentations/deployment.md](documentations/deployment.md)

---

## Roadmap

| Phase | Status |
|-------|--------|
| 1–7 Features | Done |
| 8 Tests & optimization | Pending |
| 9 Docs & deployment | Done |

Details: [documentations/roadmap.md](documentations/roadmap.md)

---

## License

MIT
