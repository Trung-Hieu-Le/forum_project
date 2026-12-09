# API Reference — Threads

Base URL: `http://localhost:8080/api`

All endpoints require authentication (Bearer JWT) unless noted.

---

## GET /threads

List threads with pagination and sorting.

**Query params:**
| Param | Default | Description |
|-------|---------|-------------|
| `page` | `0` | Page index (0-based) |
| `size` | `10` | Page size (max `50`) |
| `sortBy` | `createdAt` | `createdAt`, `updatedAt`, `title`, `viewCount`, `commentCount` |
| `sortDir` | `DESC` | `ASC` or `DESC` |

Invalid `sortBy` / `sortDir` → **400** (`Invalid sort field`).

**Response (200):**
```json
{
  "status": "ok",
  "type": "SUCCESS",
  "message": "Threads fetched successfully",
  "data": {
    "content": [
      {
        "id": 1,
        "title": "Hello Forum",
        "body": "<p>First post</p>",
        "createdBy": { "id": 2, "username": "user" },
        "topic": { "id": 1, "name": "General" },
        "visibility": "PUBLIC",
        "status": "ACTIVE",
        "pinned": false,
        "commentCount": 3,
        "viewCount": 10,
        "createdAt": "2026-08-01T10:00:00",
        "updatedAt": "2026-08-01T10:00:00"
      }
    ],
    "totalElements": 1,
    "totalPages": 1,
    "size": 10,
    "number": 0
  }
}
```

Only `ACTIVE` threads are listed. Visibility rules: user sees PUBLIC threads + own PRIVATE threads; staff (ADMIN, MODERATOR) see all.

---

## GET /threads/{id}

Get thread detail by ID. Increments view count.

**Response (200):** Single `ThreadResponse` in `data`.

**Error (404):** Thread not found or deleted.

**Error (403):** PRIVATE thread and caller is neither owner nor staff.

---

## POST /threads

Create a new thread. Requires role `USER`, `MODERATOR` or `ADMIN`.

**Request:**
```json
{
  "title": "My thread title",
  "body": "<p>Thread content (HTML allowed)</p>",
  "topicId": 1,
  "visibility": "PUBLIC"
}
```

| Field | Required | Notes |
|-------|----------|-------|
| `title` | yes | 3–255 chars |
| `body` | yes | 10–50000 chars |
| `topicId` | yes | Valid topic ID (**404** if not found) |
| `visibility` | no | `PUBLIC` (default) or `PRIVATE` |

`body` is HTML-sanitized; empty content after sanitizing → **400**.

**Response (201):** Created `ThreadResponse` in `data`.

---

## PUT /threads/{id}

Update thread. The author, or staff whose role is at least the author's (**403** `moderation.cannotEditHigherRole` for a moderator editing an admin's thread; `error.access.denied` for anyone else). Admin status change (lock/archive) follows the same rule. Deleted thread → **404**.

**Request:** `title`, `body`, `visibility` (`ThreadUpdateRequest`) — not a partial update: `title` and `body` are required with the same rules as create; omitted `visibility` resets to `PUBLIC`. `topicId` cannot be changed.

**Response (200):** Updated `ThreadResponse`.

---

## DELETE /threads/{id}

Soft-delete thread. The author, or staff whose role is at least the author's: a moderator cannot delete an admin's thread (**403** `moderation.cannotDeleteHigherRole`).

**Response (200):** `data: null`

---

## PATCH /threads/{id}/visibility

Toggle visibility between PUBLIC and PRIVATE. Same hierarchy as below.

**Hierarchy (`ADMIN` > `MODERATOR` > `USER`).** The server records who hid the content in `hiddenByRole` (shown in `ThreadResponse` only while the thread is hidden by staff; absent when the author hid it).

| Action | Allowed when | Otherwise |
|---|---|---|
| Hide | the author, or staff whose role is at least the author's | **403** `moderation.cannotHideHigherRole` (a moderator cannot hide an admin's thread) or `error.access.denied` |
| Restore content hidden by its author | the author, or staff whose role is at least the author's | **403** `moderation.cannotShowHigherRole` or `error.access.denied` |
| Restore content hidden by staff | a role equal to or higher than the hider's | **403** `moderation.hiddenByStaff` (the author cannot undo a staff hide; a moderator cannot undo an admin's) |

The same rules apply to `PUT /threads/{id}` when it changes `visibility`, so the edit form is not a way around them. Clients should send the thread's current `visibility` when editing (an omitted value means `PUBLIC`).

**Response (200):** Updated `ThreadResponse`.

---

## Pinned threads

`ThreadResponse.pinned` is true for the one thread a topic keeps pinned. `GET /threads` and `GET /topics/{topicId}/threads` put pinned threads first whatever the `sortBy`/`sortDir` (`ORDER BY pinned DESC`, then the requested sort), so the feed shows one pinned thread per topic on top. Search results keep relevance order. Staff pin and unpin with `PATCH /api/admin/moderation/threads/{id}/pin` ([admin.md](./admin.md)). Hiding, archiving or deleting the pinned thread unpins it.

## Following a thread

`GET|PUT|DELETE /api/threads/{id}/follow` and `GET /api/me/follows/threads` — see [users.md](./users.md#following). `followed` is not part of `ThreadResponse` because feeds are cached for all users.

---

## GET /threads/search

Search threads by keyword through Elasticsearch (title and body, ranked by relevance; `sort` is ignored). The index only supplies ids: rows are re-read from MySQL and the visibility rule is applied again, so a stale index entry can never expose a hidden or deleted thread. New or edited threads appear once the Kafka event has been indexed (eventually consistent). If Elasticsearch is unavailable the endpoint falls back to a case-insensitive `LIKE` on the title in MySQL, where `%` and `_` in the keyword match themselves. Same visibility rules as `GET /threads`.

**Query params:** `q` (required), `page`, `size`

Blank `q` returns the normal feed (same as `GET /threads`).

**Note:** Global search across threads and comments uses `GET /api/search` (Elasticsearch). See [search.md](./search.md).

---

## GET /threads/user/{userId}

List threads by a specific user (same visibility rules as `GET /threads`).

**Query params:** `page`, `size`

**Error (404):** User not found.

---

## GET /home

Welcome endpoint for authenticated user.

**Response (200):**
```json
{
  "status": "ok",
  "data": {
    "user": { "id": 1, "username": "user", "role": "USER" },
    "message": "Welcome to Forum Home Page"
  }
}
```
