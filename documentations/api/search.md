# Search API

Base: `/api/search` (Bearer required)

Powered by Elasticsearch 9.4 with Kafka-driven index updates.

---

## Search

`GET /api/search?q=&type=&page=0&size=10`

Parameters:
- `q` (optional): Search query string (multi-match on `title`^2 and `body`)
- `type` (optional): Filter by `THREAD` or `COMMENT`. Omit for all.
- `page` (optional, default 0): Page number
- `size` (optional, default 10, max 50): Page size

Response `data` is a Spring `Page` (`body` is a plain-text snippet, truncated to 200 chars + `...`):

```json
{
  "content": [
    {
      "type": "THREAD",
      "threadId": 5,
      "commentId": null,
      "title": "How to use Elasticsearch with Spring Boot",
      "body": "This guide shows you how to integrate Elasticsearch...",
      "authorUsername": "admin",
      "topicName": "Tech Tips",
      "createdAt": "2026-09-10T10:30:00"
    },
    {
      "type": "COMMENT",
      "threadId": 5,
      "commentId": 12,
      "title": null,
      "body": "Great tutorial! I've been looking for Elasticsearch...",
      "authorUsername": "user",
      "topicName": "Tech Tips",
      "createdAt": "2026-09-10T11:00:00"
    }
  ],
  "pageable": { "pageNumber": 0, "pageSize": 10 },
  "totalElements": 2,
  "totalPages": 1
}
```

### Visibility filtering

- Staff (ADMIN, MODERATOR): no visibility filtering
- PUBLIC threads/comments: visible to all
- PRIVATE threads (and their comments): only thread owner or staff
- Hidden comments: only staff (non-staff never see hidden comments, including their own)
- Only threads with status `ACTIVE` (LOCKED/ARCHIVED excluded)
- Deleted threads/comments: not indexed

### Empty query

If `q` is empty or null, returns empty page (not fallback to home feed).

---

## Indexing

Elasticsearch index `forum_search` updated via Kafka:

- Thread/comment create/update → index
- Thread/comment hide/unhide → re-index (visibility flags updated, filtered at query time)
- Thread/comment delete → remove from index (thread delete also removes its comments)
- Startup: full reindex from MySQL

No manual reindex endpoint; restart backend to trigger `SearchReindexRunner`.

---

## Frontend

Route `/search?q=...` renders `SearchResults.vue`. Thread feed search box navigates there instead of inline JPA search.
