# API Reference — Topics (Public)

Base URL: `http://localhost:8080/api`

Read endpoints for any authenticated user (Bearer JWT required — not anonymous). Topic CRUD for staff is in [admin.md](./admin.md).

---

## GET /topics

List all topics, ordered by name.

**Response (200):**
```json
{
  "status": "ok",
  "type": "SUCCESS",
  "message": "Topics fetched successfully",
  "data": [
    {
      "id": 1,
      "name": "General",
      "description": "General discussion",
      "icon": "chat",
      "threadCount": 42,
      "commentCount": 120
    }
  ]
}
```

---

## GET /topics/{id}

Get topic by ID.

**Response (200):** Single `TopicResponse` in `data`.

**Error (404):** Topic not found.

---

## GET /topics/{id}/threads

List threads in a topic (paginated).

**Query params:** `page` (default `0`), `size` (default `10`, max `50`)

**Response (200):** Paginated `ThreadResponse` list in `data`. Only `ACTIVE` threads, same visibility rules as `GET /threads`.

**Error (404):** Topic not found.
