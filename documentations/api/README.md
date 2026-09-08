# API Reference

Endpoint definitions and API contracts for forum_project.

---

## Authentication API

**File:** [auth.md](./auth.md)

Complete reference for authentication endpoints:
- Login, Register, Logout
- Password reset flow
- Token refresh
- Current user info
- Profile management

**Includes:**
- Request/response examples
- Error codes & messages
- Authorization requirements (public, authenticated, admin)
- JWT token format

---

## Notifications API

**File:** [notifications.md](./notifications.md)

Inbox notifications (persist + WebSocket STOMP):
- List, unread count, mark read
- STOMP `/user/queue/notifications`

---

## How to Use

1. **Frontend integration** — Reference endpoint URLs and contracts
2. **Backend implementation** — Verify controller responses match spec
3. **Testing** — Use examples as test fixtures

---

**Last Updated:** 2026-08-27
