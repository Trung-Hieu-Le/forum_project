# Forum Project — Auth MVP

Forum website với Spring Boot 3 (Java 21) + Vue 3, focus vào auth flow.

## Tech Stack

**Backend:**
- Spring Boot 3.x (Java 21)
- Spring Security + JWT (jjwt 0.12.x, Bearer token)
- MySQL 8
- Maven

**Frontend:**
- Vue 3
- Vite
- Pinia (state management)
- Vue Router
- Axios

**Infra:**
- Docker (MySQL + optional full stack: backend + frontend + nginx)

---

## Quick Start

Full stack Docker (build tất cả cùng lúc):

```bash
cd docker
cp .env.example .env
docker compose up -d --build
```

Truy cập: **http://localhost:8888** (nginx proxy frontend + API)

**Seed users:**
- Admin: `admin` / `admin123` (role: ADMIN)
- User: `user` / `user123` (role: USER)

**Documentation:**
- **[docker/CONFIG.md](docker/CONFIG.md)** — Change port, password, secrets (edit `.env` only)
- **[docker/README.md](docker/README.md)** — Docker commands, logs, debugging
- **[documentations/](documentations/)** — Architecture, API, code review guidelines

---

## Features (MVP)

### Auth
- ✅ Register (username, email, password)
- ✅ Login (trả JWT Bearer token)
- ✅ Logout (client xóa token)
- ✅ Forgot Password (tạo reset token)
- ✅ Reset Password
- ✅ Change Password (authenticated)

### Protected Pages
- ✅ Home (`/home`) — requires authentication
- ✅ Admin (`/admin`) — requires ROLE_ADMIN

---

## API Endpoints

Base URL: `http://localhost:8080/api`

### Public
- `POST /auth/login` - Login
- `POST /auth/register` - Register
- `POST /auth/forgot-password` - Forgot password
- `POST /auth/reset-password` - Reset password

### Authenticated
- `GET /auth/me` - Get current user
- `POST /auth/change-password` - Change password
- `GET /home` - Home data

### Admin Only
- `GET /admin/dashboard` - Admin dashboard

---

## Project Structure

```
forum_project/
├── backend/                    # Spring Boot
│   ├── src/main/java/com/forum/
│   │   ├── config/            # Security, Locale, DataInit
│   │   ├── controller/        # Auth, Home, Admin
│   │   ├── dto/               # Request/Response
│   │   ├── entity/            # JPA entities
│   │   ├── enums/             # UserRole, ToastType
│   │   ├── exception/         # Custom exceptions + GlobalHandler
│   │   ├── repository/        # JPA repositories
│   │   ├── security/          # JWT, filters, UserDetails
│   │   ├── service/           # Business logic
│   │   └── util/              # MessageUtil
│   └── src/main/resources/
│       ├── application.properties
│       ├── application-dev.yml
│       └── i18n/              # messages (en, vi, ja)
├── frontend/                   # Vue 3
│   ├── src/
│   │   ├── router/            # Vue Router + guards
│   │   ├── stores/            # Pinia (auth store)
│   │   ├── services/          # Axios + authService
│   │   └── views/             # Login, Register, Home, Admin
│   └── vite.config.js
├── docker/                     # Docker
│   ├── docker-compose.yml           # Full stack (mysql + backend + frontend + nginx)
│   ├── backend/Dockerfile
│   ├── frontend/Dockerfile
│   └── nginx/
└── README.md                   # This file
```

---

## Development Workflow

1. **Full stack**: `docker compose up -d --build` trong `docker/`
2. **Dev native**: MySQL Docker + `mvn spring-boot:run` + `npm run dev`

---

## Testing

### Backend
```bash
cd backend
./mvnw test
```

### Frontend
Chạy manual:
1. Register user mới
2. Login → nhận token
3. Truy cập `/home` (protected)
4. Login admin → truy cập `/admin`

---

## Troubleshooting

### Backend không connect MySQL
- Check Docker: `docker ps` → mysql phải healthy
- Check credentials trong `application.properties`
- Test: `mysql -h 127.0.0.1 -u forum_user -pforum_pass forum_db`

### Frontend lỗi CORS
- Backend có `CorsConfigurationSource` cho `localhost:5173`
- Check SecurityConfig

### 401 Unauthorized
- Token hết hạn (24h mặc định)
- Logout + login lại

---

## Roadmap

Xem **[documentations/roadmap.md](documentations/roadmap.md)**.

- Phase 3 Thread/Comment: **in progress** (self-test [documentations/testcases/phase-3-thread-comment.md](documentations/testcases/phase-3-thread-comment.md))
- Phase 4 Notifications + WebSocket: **in progress**
- [ ] Kafka events
- [ ] Elasticsearch search
- [ ] Redis cache

---

## License

MIT
