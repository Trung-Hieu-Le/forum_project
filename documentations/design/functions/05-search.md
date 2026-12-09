# [Module 05] Search

| Mục | Nội dung |
|-----|----------|
| Module | 05-search |
| Phiên bản | 2.0 |
| Ngày | 2026-12-08 |
| Trace | F-SRH-01…03; SCR-012; API-SRH-01, API-SRH-02 |
| Code | `backend/src/main/java/com/forum/search/`; `frontend/src/features/search/` |

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới (6 file BD03/04/06/07 + DD) |
| 2.0 | 2026-12-08 | Gộp thành một file; F-SRH-03 là reindex theo yêu cầu (`POST /api/admin/search/reindex`); thread `LOCKED` có trong kết quả; index thread cũng làm mới doc comment; retry + DLT |

---

## 1. Chức năng (BD03)

| ID | Mô tả |
|----|--------|
| F-SRH-01 | GET /api/search?q=&type=&page=&size= (yêu cầu đăng nhập) |
| F-SRH-02 | Index async qua outbox → Kafka (topic `forum.thread-events`, `forum.comment-events`; consumer `SearchIndexListener`, group `search-index-group`) |
| F-SRH-03 | Reindex toàn bộ theo yêu cầu: `POST /api/admin/search/reindex` (ADMIN) → `SearchReindexer.start` → `SearchIndexer.reindexAll`; 202 khi bắt đầu, 409 nếu đang chạy |

Query ES (index `forum_search`): bool query — `must` multi-match `title^2`, `body`; `filter` `type` (nếu có), `status ∈ ThreadStatus.LISTED` (`ACTIVE`, `LOCKED`); với user không phải staff (ADMIN/MODERATOR) thêm `should` (`visibility = PUBLIC` OR `ownerId = viewer`, minimum_should_match 1) và chỉ lấy thread hoặc comment có `visible = true`, `deleted = false` (`SearchService.search`). `q` rỗng/null → trả trang rỗng (không gọi ES). Thread `LOCKED` có trong kết quả nhưng chỉ đóng ghi; `ARCHIVED`/`DELETED` không có.

## 2. Màn hình (BD04)

### SCR-012 Search

Route `/search` (`name: Search`, `requiresAuth`). Page: `features/search/pages/SearchPage.vue` (trong `DefaultLayout`). Vào từ ô tìm kiếm trên SCR-005/SCR-010 (`ThreadFeed` → `/search?q=`).

| UI-ID | Element |
|-------|---------|
| UI-012-01 | searchInput |
| UI-012-02 | typeFilter (radio All/THREAD/COMMENT) |
| UI-012-03 | resultList (badge type, title, body snippet, author, topic, ngày) |
| UI-012-04 | searchBtn |
| UI-012-05 | loadMoreBtn ("Load More", hiện khi còn trang) |

## 3. I/O màn hình (BD06)

| Item | In/Out | Ghi chú |
|------|--------|---------|
| q | In | UI bắt buộc (trống → không gọi API); backend optional, rỗng → trang rỗng |
| type | In | optional enum `THREAD` / `COMMENT` (trống = All) |
| page, size | In | default 0 / 10; size tối đa 50 (`PageableFactory`) |
| content[] | Out | type, threadId, commentId, title (null với COMMENT), body (snippet ≤200 ký tự + "..."), authorUsername, topicName, createdAt |
| number, totalPages | Out | dùng cho Load More |

Reindex (F-SRH-03) không có UI; gọi bằng API: 202 `search.reindex.started`, 409 `search.reindex.running`.

## 4. Action màn hình (BD07)

- ACT-012-01: submit search (Enter trên UI-012-01 / click UI-012-04 / tự động khi mở với `?q=`) → GET /api/search (page 0, size 10), cập nhật URL `?q=&type=`.
- ACT-012-02: click hit → navigate SCR-011 `/thread/{threadId}`.
- ACT-012-03: đổi UI-012-02 → chạy lại ACT-012-01.
- ACT-012-04: click UI-012-05 → GET /api/search page+1, nối thêm kết quả.

Lỗi: 401 nếu chưa đăng nhập; lỗi khác hiển thị message + toast.

## 5. Detail design — Backend

`SearchController` (`@PreAuthorize("isAuthenticated()")`, tính `isStaff` qua `ThreadPolicy`) → `SearchService.search(q, type, viewerId, viewerIsStaff, pageable)`: `ElasticsearchOperations` + `NativeQuery`, bool query, visibility rules (xem mục 1). Kết quả map sang `SearchResultResponse`.

`SearchIndexListener` giữ index đồng bộ (group `search-index-group`):
- `onThreadEvent`: mọi action ≠ DELETED → `indexThread` (index doc thread và **làm mới các doc comment** của thread vì chúng sao chép `visibility`/`status` của thread); DELETED → `deleteThread` (xóa doc thread + `deleteByThreadId` các comment). Thread ở trạng thái `DELETED` khi index cũng bị xóa khỏi index.
- `onCommentEvent`: mọi action ≠ DELETED → `indexComment`; DELETED → `deleteComment`.
- Lỗi được ném lại: container retry 3 lần cách 1 giây rồi chuyển record vào `forum.thread-events.DLT` / `forum.comment-events.DLT`; indexing idempotent. Event đến từ outbox (`ThreadService`, `CommentService`, `AdminModerationService`) — [BD13](../integration/BD13-batch-design.md).

`SearchReindexer` (`@Component`, `AtomicBoolean`) chạy `reindexAll()` trên thread ảo `search-reindex`, tối đa một job mỗi instance, gọi từ `SearchAdminController` (`POST /api/admin/search/reindex`, `@PreAuthorize("hasRole('ADMIN')")`). `reindexAll` index thread status ≠ DELETED theo trang 200 và comment chưa xóa của thread đó; nếu mọi trang thành công thì prune doc không còn nguồn (đọc tối đa 10 000 doc), nếu có trang lỗi thì bỏ qua prune.

Index `forum_search` (`SearchDocument`), doc id pattern: `thread-{id}`, `comment-{id}`. Field: type, threadId, commentId, title, body (HTML strip bằng Jsoup), authorUsername, authorId, topicName, visibility, ownerId (= owner của thread, kể cả doc comment), status (status thread), visible, deleted, createdAt (UTC, kiểu `LocalDateTime`).

```mermaid
sequenceDiagram
    participant K as Kafka
    participant L as SearchIndexListener
    participant S as SearchService
    participant DB as MySQL
    participant ES as Elasticsearch
    K->>L: ThreadEvent / CommentEvent
    L->>S: indexThread / indexComment / deleteThread / deleteComment
    S->>DB: findByIdWithDetails / findByIdWithSearchGraph
    S->>ES: SearchDocumentRepository.save / saveAll / deleteById / deleteByThreadId
```

## 6. Detail design — Frontend

`SearchPage.vue` đọc query `?q=` và `?type=` từ route, tự search khi mount nếu có `q`. Không debounce: search khi Enter/click nút/đổi filter. Store `search` (`features/search/store.js`) giữ `items`, `query`, `type`, `page`, `totalPages`; `features/search/api.js` `searchService.search(query, type, page, size)` → GET `/search` (chỉ gửi `type` khi có). Phân trang kiểu "Load More" (nối kết quả, `hasMore = page < totalPages - 1`). Click kết quả → `/thread/{threadId}`. API: [api/search.md](../../api/search.md).
