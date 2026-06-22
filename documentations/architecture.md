# Architecture — Forum Project Auth MVP

## Tổng quan

Monorepo chứa backend (Spring Boot) và frontend (Vue 3), share Git history và versioning.

## Kiến trúc tổng thể

```
┌─────────────┐          ┌─────────────┐          ┌─────────┐
│   Browser   │ ◄──────► │   Vue SPA   │ ◄──────► │  MySQL  │
│  (Client)   │          │  (Vite dev  │          │         │
└─────────────┘          │   :5173)    │          └─────────┘
                         └──────┬──────┘
                                │ Proxy /api
                                ▼
                         ┌─────────────┐
                         │  Spring     │
                         │  Boot API   │
                         │   :8080     │
                         └─────────────┘
```

## Backend — Layered Architecture

| Layer | Package | Trách nhiệm |
|-------|---------|-------------|
| Controller | `controller/` | REST endpoints, JSON response |
| Service | `service/` | Business logic (auth, user mgmt) |
| Repository | `repository/` | JPA/Hibernate data access |
| Entity | `entity/` | JPA entities (User) |
| Security | `security/` | JWT, filter, UserDetails |
| Config | `config/` | Spring beans, CORS, locale |

## Frontend — Component-based (Vue 3)

- **Router**: Navigation + route guards (auth, admin)
- **Store (Pinia)**: Auth state (token, user)
- **Services**: Axios API calls
- **Views**: Pages (Login, Register, Home, Admin)

## Auth Flow (Bearer JWT)

```
1. User POST /api/auth/login { username, password }
2. Backend: AuthenticationManager verify → generate JWT
3. Response: { token, user }
4. Frontend: save token to localStorage
5. Subsequent requests: Authorization: Bearer <token>
6. Backend: JwtAuthFilter validate token → set SecurityContext
7. Controller: access via @AuthenticationPrincipal
```

## Security

- **JWT**: HS256, secret trong `application.properties`
- **Password**: BCrypt
- **CORS**: `localhost:5173` allowed
- **Stateless**: không session, chỉ JWT

## Database

- MySQL 8 (Docker)
- JPA/Hibernate `ddl-auto: update` (dev)
- Seed admin user qua `DataInitializer`

## i18n

Backend hỗ trợ en, vi, ja via `MessageSource` + `Accept-Language` header.
