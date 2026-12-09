# API Reference — Comments

Base URL: `http://localhost:8080/api`

All endpoints require authentication (Bearer JWT).

---

## GET /threads/{threadId}/comments

List comments for a thread (paginated top-level comments, each with its replies). Hidden comments are only returned to their author or staff; deleted comments are excluded.

**Errors:** **404** thread not found/deleted, **403** PRIVATE thread not readable by caller.

**Query params:**
| Param | Default | Description |
|-------|---------|-------------|
| `page` | `0` | Page index |
| `size` | `10` | Page size (max `50`) |

**Response (200):**
```json
{
  "status": "ok",
  "type": "SUCCESS",
  "message": "Comments fetched successfully",
  "data": {
    "content": [
      {
        "id": 1,
        "body": "Great post!",
        "createdBy": { "id": 2, "username": "user", "fullname": "Regular User", "avatar": null },
        "createdAt": "2026-08-01T11:00:00",
        "updatedAt": "2026-08-01T11:00:00",
        "visible": true,
        "replies": []
      }
    ],
    "totalElements": 1,
    "totalPages": 1
  }
}
```

---

## POST /threads/{threadId}/comments

Create a comment or reply. Requires role `USER`, `MODERATOR` or `ADMIN`.

**Request:**
```json
{
  "body": "My comment text",
  "parentCommentId": null
}
```

| Field | Required | Notes |
|-------|----------|-------|
| `body` | yes | 1–5000 chars |
| `parentCommentId` | no | Set to reply to a top-level comment |

`body` is HTML-sanitized; empty content after sanitizing → **400**.

Replies are one level deep only. **400** if the parent belongs to another thread, is itself a reply, or is deleted; replying to a hidden parent requires being its author or staff (**403**).

**Response (201):** Created `CommentResponse` in `data` (no `replies` field — null fields are omitted).

Side effects: Kafka event → notification to thread owner / parent author; search index update.

---

## PUT /comments/{id}

Update comment body. Owner, or staff whose role is at least the author's (a MODERATOR cannot edit an ADMIN's comment: **403** `moderation.cannotEditHigherRole`). Deleted comment → **404**. Same `body` rules as create; `parentCommentId` is ignored.

**Request:**
```json
{
  "body": "Updated comment text"
}
```

**Response (200):** Updated `CommentResponse`.

---

## DELETE /comments/{id}

Soft-delete comment. The author, or staff whose role is at least the author's: a moderator cannot delete an admin's comment (**403** `moderation.cannotDeleteHigherRole`).

**Response (200):** `data: null`

---

## PATCH /comments/{id}/visibility

Toggle comment `visible` flag (hide/unhide). Owner or staff (ADMIN, MODERATOR) only. Deleted comment → **404**.

Same hierarchy as [`PATCH /threads/{id}/visibility`](./threads.md): a moderator cannot hide an admin's comment (**403** `moderation.cannotHideHigherRole`), and a comment hidden by staff can only be restored by an equal or higher role (**403** `moderation.hiddenByStaff`). `CommentResponse.hiddenByRole` tells clients who hid it (absent when the author hid it).

**Response (200):** Updated `CommentResponse`.
