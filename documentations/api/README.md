# API Reference

Endpoint definitions and API contracts for forum_project.

**Interactive docs:** Swagger UI at `http://localhost:8080/swagger-ui` when the backend runs natively with the `dev` profile (or `SPRINGDOC_ENABLED=true`); it is off by default and returns 404 otherwise. nginx on :8888 does not proxy `/swagger-ui`.

---

## Authentication

**File:** [auth.md](./auth.md)

- Login, Register, Logout
- Email verification, Google sign-in, public auth config
- Password reset flow
- Token refresh
- Current user info, profile update
- Rate limits (public auth endpoints per IP; write and search endpoints per user), account lockout on repeated failed logins

---

## Threads & Comments

**Files:**
- [threads.md](./threads.md) — Thread CRUD, visibility, feed, home
- [comments.md](./comments.md) — Comment CRUD, nested replies
- [topics.md](./topics.md) — Public topic list and threads by topic

---

## Users, profiles and follows

**File:** [users.md](./users.md) — public profile, follow threads/users, `/api/me/follows/*`. Account state (disable / enable / appeal): see [auth.md](./auth.md#account-state-apime).

---

## Search

**File:** [search.md](./search.md)

Elasticsearch full-text search (`GET /api/search`).

---

## Notifications

**File:** [notifications.md](./notifications.md)

Inbox REST + WebSocket STOMP contract.

---

## Settings

**File:** [settings.md](./settings.md)

User preferences, language, avatar upload.

---

## Admin

**File:** [admin.md](./admin.md)

Dashboard stats, user management, moderation queue, topic CRUD.

---

## How to Use

1. **Frontend integration** — Reference endpoint URLs and contracts
2. **Backend implementation** — Verify controller responses match spec
3. **Swagger UI** — Explore and test endpoints interactively
4. **Testing** — Use examples as test fixtures

---

**Last Updated:** 2026-10-05

---

## Rate limiting

Every limit is a fixed window; exceeding it returns **429** (`application/problem+json`) with a `Retry-After` header in seconds. Counters live in Redis, so the budget is shared by all backend instances (if Redis is unreachable each instance falls back to its own counters).

| Scope | Endpoint | Limit |
|---|---|---|
| IP | auth endpoints | see [auth.md](./auth.md) |
| User (IP if anonymous) | `POST /threads` | 10 / 10 min |
| User | `POST /threads/{id}/comments` | 20 / 1 min |
| User | `POST /files/avatar` | 5 / 10 min |
| User | `POST /auth/change-password` | 5 / 5 min |
| User | `GET /search`, `GET /threads/search` | 30 / 1 min |
| User | any other `POST`/`PUT`/`PATCH`/`DELETE` under `/api` | 60 / 1 min |

Other reads are not limited.
