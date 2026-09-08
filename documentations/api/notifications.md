# Inbox Notifications API

Base: `/api/notifications` (Bearer required)

Realtime: SockJS + STOMP at `/ws`

---

## REST

### List

`GET /api/notifications?page=0&size=10`

Response `data` is a Spring `Page`:

```json
{
  "content": [
    {
      "id": 1,
      "kind": "THREAD_COMMENT",
      "message": "user commented on your thread",
      "threadId": 12,
      "threadTitle": "How to learn Spring Boot?",
      "commentId": 44,
      "read": false,
      "createdAt": "2026-08-27T08:00:00",
      "actor": { "id": 2, "username": "user", "fullname": "Regular User" }
    }
  ],
  "pageable": { "pageNumber": 0, "pageSize": 10 },
  "totalElements": 1,
  "totalPages": 1
}
```

`kind`: `THREAD_COMMENT` | `COMMENT_REPLY`

### Unread count

`GET /api/notifications/unread-count`

```json
{ "unreadCount": 3 }
```

### Mark one read

`PATCH /api/notifications/{id}/read`

Only the recipient. 404 if not found / not owner.

### Mark all read

`POST /api/notifications/read-all`

```json
{ "updated": 3 }
```

---

## WebSocket

- Endpoint: `/ws` (SockJS)
- Auth: STOMP `CONNECT` header `Authorization: Bearer <JWT>` only (no token in URL)
- Subscribe: `/user/queue/notifications`
- Payload: same object as list item

Triggers (no self-notify, no Kafka):

| Event | Recipient | Kind |
|-------|-----------|------|
| Comment on thread (top-level) | Thread owner | `THREAD_COMMENT` |
| Nested reply | Parent comment author | `COMMENT_REPLY` |

If thread owner is also parent author, only `COMMENT_REPLY` is sent.
