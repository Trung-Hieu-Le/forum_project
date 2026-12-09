# Admin API

Base path: `/api/admin`

All endpoints require JWT. Role requirements noted per section; wrong role → **403**. Paginated endpoints: `page` (default `0`), `size` (default `10`, max `50`).

## PATCH /api/admin/moderation/threads/{id}/pin

ADMIN or MODERATOR. Body `{ "pinned": true|false }`. Each topic has **at most one** pinned thread: pinning replaces the previous pin in the same transaction and returns `{ "thread": ThreadResponse, "replacedThreadId": <id|null> }`. Only an `ACTIVE`/`LOCKED` **public** thread can be pinned (**400** `thread.pin.notPinnable`). Hiding, archiving or deleting a pinned thread unpins it. Logged as `PIN_THREAD` / `UNPIN_THREAD`. `GET /api/threads` and `GET /api/topics/{id}/threads` put pinned threads first whatever the sort; search keeps relevance order. `ThreadResponse.pinned` tells the client to show the pin icon.

## Dashboard

### `GET /api/admin/dashboard`

**Roles:** ADMIN, MODERATOR

**Response data:** `DashboardStatsResponse`

```json
{
  "totalUsers": 3,
  "totalThreads": 12,
  "activeThreads": 10,
  "lockedThreads": 1,
  "deletedThreads": 1,
  "totalComments": 45,
  "hiddenComments": 2,
  "totalTopics": 4
}
```

## User Management

**Roles:** ADMIN only

### `GET /api/admin/users`

Query: `page`, `size`, `role` (USER|MODERATOR|ADMIN), `keyword`

Returns paginated `UserResponse` (private fields including `role`, `enabled`, `emailVerified`).

### `GET /api/admin/users/{id}`

**404** if not found.

### `PATCH /api/admin/users/{id}/role`

Body: `{ "role": "MODERATOR" }`

Cannot change own role (**403**). An ADMIN can never be demoted (**403** `admin.adminProtected`).

### `PUT /api/admin/users/{id}`

Edit a user (ADMIN). Body: `{ "username", "email", "fullname", "phone" }` (value rules from `GET /api/limits`; `phone` optional). `409` if the username or email belongs to another user. Logged as `UPDATE_USER`.

### `DELETE /api/admin/users/{id}`

Delete a user (ADMIN). The account is **anonymised**, not removed, so threads, comments and the audit trail keep their foreign keys: username `deleted-{id}`, email `deleted-{id}@deleted.invalid`, fullname `Deleted user`; phone, avatar, Google id and tokens cleared; random password; `enabled=false`; `users.deleted_at` set; all sessions ended. Deleted users disappear from the list and `GET /{id}` returns 404. `403` for your own account or any ADMIN. Logged as `DELETE_USER`.

### `PATCH /api/admin/users/{id}/enabled`

Body: `{ "enabled": false }`

Disabling bumps `tokenVersion` (invalidates sessions). Cannot disable self (**403**).

## Moderation

**Roles:** ADMIN, MODERATOR

Base: `/api/admin/moderation`

### `GET /threads`

Query: `status`, `visibility`, `page`, `size`

### `GET /comments`

Hidden comments queue (`visible=false`).

### `PATCH /threads/{id}/visibility`

Toggle PUBLIC/PRIVATE.

### `PATCH /threads/{id}/status`

Body: `{ "status": "LOCKED" }` — ACTIVE, LOCKED, ARCHIVED, DELETED (`DELETED` soft-deletes and returns the pre-delete snapshot). A thread that is already `DELETED` cannot change status (**404**): leaving that state would need the topic thread count restored, so deletion is final.

### `DELETE /threads/{id}`

Soft-delete thread.

### `PATCH /comments/{id}/visibility`

### `DELETE /comments/{id}`

### `GET /logs`

Query: `actorId`, `targetType` (THREAD|COMMENT|TOPIC|USER), `page`, `size` — filters are not combined: `actorId` takes precedence over `targetType`; with neither, newest first.

Returns paginated `ModerationLogResponse`: `id`, `actor`, `action`, `targetType`, `targetId`, `reason`, `createdAt`.

## Topics

**Roles:** ADMIN, MODERATOR

Base: `/api/admin/topics`

### `POST /`

Body: `{ "name": "...", "description": "...", "icon": "..." }` — `name` required (max 100), `description` max 500, `icon` max 50.

**201** with created `TopicResponse`. **409** if name already exists.

### `PUT /{id}`

Same body and rules as create. **409** if name already exists.

### `DELETE /{id}`

Fails with **400** if topic has threads (`admin.topic.delete.hasThreads`) or comments (`admin.topic.delete.hasComments`).

## Seed Users (dev/docker)

| Username | Password | Role |
|----------|----------|------|
| admin | admin123 | ADMIN |
| moderator | moderator123 | MODERATOR |
| user | user123 | USER |
