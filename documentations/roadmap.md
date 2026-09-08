# Roadmap — Forum Project

Theo [`forum_website_plan.md`](../../learn/personal/forum_website_plan.md), rút gọn cho stack hiện tại (MySQL + JWT, chưa Kafka/Redis/ES).

| Phase | Scope | Status |
|-------|--------|--------|
| 1 | Project setup, Docker, JWT, Vue scaffold | Done |
| 2 | Auth & user (login/register/password) | Done |
| 3 | Thread & Comment CRUD, visibility, pagination | **In progress** (self-test) |
| 4 | Inbox notifications + WebSocket STOMP | **In progress** |
| 5 | Search (Elasticsearch) | Pending |
| 6 | Settings & i18n (profile, language prefs) | Pending |
| 7 | Admin dashboard (users, moderation, stats) | Pending |
| 8 | Tests & optimization | Pending |
| 9 | Docs & deployment | Pending |

## Phase 3

Code đã có (Topic/Thread/Comment API + Home feed). Chốt Done khi tick xong [testcases/phase-3-thread-comment.md](./testcases/phase-3-thread-comment.md).

## Phase 4

In-process notify (không Kafka) + persist `inbox_notifications` + STOMP `/user/queue/notifications`.  
Verify: [testcases/phase-4-notifications.md](./testcases/phase-4-notifications.md). API: [api/notifications.md](./api/notifications.md).

## Deferred (sau Phase 4)

- Kafka events
- Elasticsearch search
- Redis cache
