# [Module 03] Thread & Comment

| Mục | Nội dung |
|-----|----------|
| Module | 03-thread-comment |
| Phiên bản | 2.0 |
| Ngày | 2026-12-08 |
| Trace | F-THR-01…03, F-CMT-01…04; SCR-011; API-THR-02…06, API-CMT-01…05 |
| Code | `backend/src/main/java/com/forum/thread/`, `com/forum/comment/`; `frontend/src/features/threads/`, `frontend/src/features/comments/` |

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới (6 file BD03/04/06/07 + DD) |
| 2.0 | 2026-12-08 | Gộp thành một file; thread `LOCKED` đóng ghi (`thread.locked`), outbox thay cho publish afterCommit, `ThreadPolicy`, `@Version` (409), cache evict theo code, sanitize HTML cả server lẫn client |

---

## 1. Chức năng (BD03)

| Function ID | Mô tả | Screen |
|-------------|-------|--------|
| F-THR-01 | Xem chi tiết thread + tăng `view_count` (thread PRIVATE chỉ owner/staff xem được, người khác 403; thread `DELETED` → 404) | SCR-011 |
| F-THR-02 | Tạo / sửa / xóa thread (owner hoặc staff). Tạo qua `ThreadCreateModal` ở feed; sửa qua modal ở feed và SCR-011; xóa = soft delete (`status=DELETED`) | SCR-005, SCR-010, SCR-011 |
| F-THR-03 | Đổi visibility thread PUBLIC ↔ PRIVATE (owner hoặc staff) | SCR-005, SCR-010, SCR-011 |
| F-CMT-01 | List comments top-level (phân trang, infinite scroll) kèm `replies` 1 cấp | SCR-011 |
| F-CMT-02 | Create comment / reply (reply chỉ 1 cấp; frontend gắn reply-của-reply vào comment gốc, backend từ chối nếu parent đã là reply) | SCR-011 |
| F-CMT-03 | Edit / delete comment (owner hoặc staff); delete = soft delete `deleted=true` | SCR-011 |
| F-CMT-04 | Ẩn/hiện comment (`visible` toggle) — owner hoặc staff | SCR-011 |

### Quy tắc nghiệp vụ

| Rule | Mô tả |
|------|--------|
| TC-01 | Thread status: `ACTIVE`, `LOCKED`, `ARCHIVED`, `DELETED`. Thread `LOCKED` vẫn đọc được nhưng đóng ghi: tạo comment và sửa thread/comment với người không phải staff → 403 `thread.locked`; staff vẫn thao tác được. Đổi status do staff thực hiện ở [module 08](./08-admin.md) |
| TC-02 | Sửa thread: `requireWritableThread` + owner/staff. Xóa và đổi visibility: owner/staff (thread `DELETED` → 404). Sửa không đổi được `topicId` |
| TC-03 | Comment mới: parent phải cùng thread (`comment.parent.wrongThread`), không phải reply (`comment.reply.nestedNotAllowed`), chưa bị xóa (`comment.parent.deleted`); parent đang ẩn chỉ owner/staff được reply |
| TC-04 | Body thread/comment được sanitize ở server (`HtmlSanitizer`, jsoup); rỗng sau sanitize → 400 (`thread.body.notBlank` / `comment.body.notBlank`). Client render lại qua DOMPurify (`shared/utils/html.js`) |
| TC-05 | Concurrent edit: `@Version` trên thread/comment/topic; xung đột → 409 `error.conflict` (counter cập nhật bằng câu lệnh UPDATE riêng nên không đổi `version`) |

## Side effects

- Thread/comment CUD + toggle visibility → ghi `outbox_events` trong cùng transaction → `OutboxRelay` gửi Kafka → ES index; riêng comment `CREATED` → notification ([BD13](../integration/BD13-batch-design.md))
- Counter: tạo/xóa thread → `topics.thread_count` ±1; tạo/xóa comment → `threads.comment_count` và `topics.comment_count` ±1
- Cache Redis: xem mục 5

```mermaid
flowchart TD
    POST[POST /api/threads/id/comments] --> SVC[CommentService.createComment]
    SVC --> DB[(MySQL: comment + outbox_events, cùng transaction)]
    DB --> R[OutboxRelay]
    R --> K[Kafka forum.comment-events]
    K -->|action CREATED| N[NotificationEventListener → NotificationService.notifyForNewComment]
    K --> S[SearchIndexListener → SearchIndexer.indexComment / deleteComment]
    N --> IN[(notifications)]
    T[ThreadService CUD/visibility] --> DB2[(MySQL: thread + outbox_events)]
    DB2 --> R2[OutboxRelay]
    R2 --> KT[Kafka forum.thread-events]
    KT --> S2[SearchIndexListener → SearchIndexer.indexThread / deleteThread]
```

Permission: mọi API yêu cầu đăng nhập. Sửa/xóa/đổi visibility thread và comment: owner hoặc MODERATOR/ADMIN (`ThreadPolicy.requireOwnerOrStaff`). Comment ẩn (`visible=false`) chỉ owner/staff thấy.

## 2. Màn hình (BD04)

### SCR-011 Thread detail

| UI-ID | Element |
|-------|---------|
| UI-011-01 | threadTitle |
| UI-011-02 | threadBody (HTML đã sanitize) |
| UI-011-03 | btnEditThread (owner/staff) — mở `ThreadCreateModal` chế độ edit |
| UI-011-04 | commentList (`CommentList.vue`, infinite scroll) |
| UI-011-05 | commentForm (nút "Add Comment" → TipTap editor + Post/Cancel) |
| UI-011-06 | btnReply (mỗi comment, mở form reply TipTap) |
| UI-011-07 | visibilityToggle (Hide/Show Post — owner/staff) |
| UI-011-08 | breadcrumbBackHome (← Back to Home → `/home`) |
| UI-011-09 | threadMeta (topic badge, badge Hidden, Author, Created, Updated) |
| UI-011-10 | btnDeleteThread (owner/staff, confirm) |
| UI-011-11 | commentActions (Hide/Show, Edit, Delete — owner/staff) |
| UI-011-12 | errorState (403/404/lỗi + Retry, Back to Home) |

Page: `features/threads/pages/ThreadDetailPage.vue`; component `features/comments/components/CommentList.vue`, `CommentItem.vue`, `features/threads/components/ThreadCreateModal.vue`. Nested reply hiển thị theo `parent_comment_id`, tối đa 1 cấp.

## 3. I/O màn hình (BD06)

| Field | I/O | Ghi chú |
|-------|-----|---------|
| title | In/Out | thread; bắt buộc, 3–255 ký tự |
| body | In/Out | LONGTEXT; HTML, bắt buộc, 10–50000 ký tự; sanitize server (`HtmlSanitizer`), rỗng sau sanitize → 400 |
| topicId | In | create thread; bắt buộc (không đổi được khi update) |
| visibility | In/Out | `PUBLIC` (mặc định) / `PRIVATE` |
| comment.body | In | create/update comment; bắt buộc, 1–5000 ký tự; sanitize server |
| parentCommentId | In | optional reply; phải cùng thread, không phải reply, chưa bị xóa |
| commentCount, viewCount | Out | read-only |
| comment.visible | Out | `false` = đang ẩn (chỉ owner/staff thấy) |

Out: `ThreadResponse` (id, title, body, createdBy, topic, visibility, status, commentCount, viewCount, createdAt, updatedAt); `CommentResponse` page (id, body, createdBy, createdAt, updatedAt, visible, replies[]). Thời điểm là `Instant` (ISO-8601, UTC).

## 4. Action màn hình (BD07)

| Action | API |
|--------|-----|
| ACT-011-01 load | GET /api/topics (cho modal edit), GET /api/threads/{id}, GET /api/threads/{id}/comments?page,size (cuộn để load thêm) |
| ACT-011-02 post comment | POST /api/threads/{id}/comments |
| ACT-011-03 edit thread | PUT /api/threads/{id} (submit modal → reload GET /api/threads/{id}) |
| ACT-011-04 delete thread | DELETE /api/threads/{id} (confirm → redirect `/home`) |
| ACT-011-05 toggle visibility thread | PATCH /api/threads/{id}/visibility |
| ACT-011-06 reply comment | POST /api/threads/{id}/comments (body + parentCommentId) |
| ACT-011-07 edit comment | PUT /api/comments/{id} |
| ACT-011-08 delete comment | DELETE /api/comments/{id} (confirm) |
| ACT-011-09 toggle visibility comment | PATCH /api/comments/{id}/visibility |

Lỗi: 403 → "You do not have permission to view this post."; 404 → "Post not found."; lỗi khác → toast + nút Retry. Thread `LOCKED`: ghi bị từ chối với 403 `thread.locked` (người không phải staff), hiển thị qua toast.

## 5. Detail design — Backend

| Controller | Service |
|------------|---------|
| `ThreadController` | `ThreadService` (ghi), `ThreadQueryService` (đọc) |
| `CommentController` | `CommentService` |

Phân quyền dùng chung: `ThreadPolicy` (`requireReadableThread`, `requireWritableThread`, `requireActiveThread`, `requireOwnerOrStaff`, `isStaff`).

| Service method | Mô tả |
|----------------|--------|
| `getThreadById` | `ThreadPolicy.requireReadableThread`; đọc cache `threadDetail` (10 phút, CacheManager); `incrementViewCount` (UPDATE tăng 1; response trả `viewCount + 1`) |
| `createThread` | validate user, topic; sanitize body; `topics.thread_count`+1; publish ThreadEvent `CREATED`; evict `threadFeed`, `topicsList` |
| `updateThread` | `requireWritableThread` + `requireOwnerOrStaff`; cập nhật title/body/visibility; ThreadEvent `UPDATED`; evict `threadFeed`, `threadDetail` |
| `deleteThread` | `requireOwnerOrStaff`; soft delete `status=DELETED` (idempotent); `topics.thread_count`−1; ThreadEvent `DELETED`; evict `threadFeed`, `threadDetail`, `topicsList` |
| `toggleThreadVisibility` | `requireActiveThread` + `requireOwnerOrStaff`; PUBLIC ↔ PRIVATE; ThreadEvent `HIDDEN`/`UNHIDDEN`; evict `threadFeed`, `threadDetail` |
| `getCommentsByThread` | `requireReadableThread`; top-level page + replies (`findVisibleRepliesByParentCommentIds`) |
| `createComment` | `requireReadableThread` + `requireWritableThread`; sanitize; validate parent (cùng thread, 1 cấp, chưa xóa); `threads.comment_count`+1, `topics.comment_count`+1; `ThreadDetailCache.evictAfterCommit`; publish CommentEvent `CREATED`; evict `topicsList` (không evict `threadFeed`) |
| `updateComment` | `requireReadableThread` + `requireWritableThread` + `requireOwnerOrStaff`; CommentEvent `UPDATED` |
| `deleteComment` | `requireOwnerOrStaff`; soft delete `deleted=true` (idempotent); counter −1; evict chi tiết thread sau commit; CommentEvent `DELETED`; evict `topicsList` |
| `toggleCommentVisibility` | `requireOwnerOrStaff`; đảo `visible`; CommentEvent `HIDDEN`/`UNHIDDEN` |

Event ghi vào outbox qua `EventPublisher.publish` (propagation `MANDATORY`, cùng transaction), `OutboxRelay` gửi tới topics `forum.thread-events`, `forum.comment-events` (key = id). Consumer: `SearchIndexListener` (thread + comment), `NotificationEventListener` (comment `CREATED`) — xem [BD13](../integration/BD13-batch-design.md).

Lỗi: không tìm thấy / thread `DELETED` → 404 (`ResourceNotFoundException`); không phải owner/staff, thread PRIVATE của người khác, thread `LOCKED` → 403 (`ForbiddenException`); body rỗng sau sanitize, parent sai → 400 (`ValidationException`); xung đột `@Version` → 409.

```mermaid
sequenceDiagram
    participant C as CommentController
    participant S as CommentService
    participant P as ThreadPolicy
    participant R as CommentRepository
    participant E as EventPublisher
    C->>S: createComment(threadId, request, userId)
    S->>P: requireReadableThread + requireWritableThread
    S->>R: save(comment)
    S->>S: incrementCommentCount (thread, topic), evict thread detail sau commit
    S->>E: publish(CommentEvent CREATED) → outbox_events
```

Entities: `ForumThread`, `Comment` — [BD10](../database/BD10-table-definition.md).

## 6. Detail design — Frontend

Page `ThreadDetailPage.vue` + `CommentList.vue` / `CommentItem.vue` + `ThreadCreateModal.vue` (edit). Store Pinia: `thread` (`features/threads/store.js`), `comment` (`features/comments/store.js`), `topic` (`features/topics/store.js`). Api: `features/threads/api.js`, `features/comments/api.js`, `features/topics/api.js`.

| User action | Store → api |
|-------------|-------------|
| load | `topicStore.fetchTopics()`, `threadStore.getThreadDetail(id)` → `threadService.getThreadDetail`; `commentStore.fetchComments(threadId, page)` → `commentService.fetchComments` |
| scroll comments | `commentStore.loadMoreComments` (`useInfiniteScroll`) |
| submit comment / reply | `commentStore.createComment` → `commentService.createComment` (reply gửi `parentCommentId`; reply trong reply dùng id comment gốc) |
| edit / delete comment | `commentStore.updateComment` / `deleteComment` → `commentService.updateComment` / `deleteComment` |
| hide/show comment | `commentStore.toggleCommentVisibility` → `commentService.toggleCommentVisibility` |
| edit thread | `threadStore.updateThread` (trong modal) rồi `getThreadDetail` lại |
| delete thread | `threadStore.deleteThread` → `router.push('/home')` |
| hide/show thread | `threadStore.toggleThreadVisibility` |

Store `comment` giữ cây comment theo `threadId` (`commentsByThreadId`), cập nhật tại chỗ sau create/update/delete/toggle; xóa comment gốc trừ cả số reply khỏi bộ đếm. Store `thread` và `comment` bỏ qua response cũ bằng bộ đếm request. Nội dung thread/comment render bằng `v-html` sau `sanitizeHtml` (DOMPurify). Không có realtime refresh comment (WebSocket chỉ dùng cho notification). Nút Edit/Delete/Hide hiển thị khi owner hoặc `authStore.isStaff`.

Route param: `:id` thread id (route `/thread/:id`, `requiresAuth`, layout `DefaultLayout`).
