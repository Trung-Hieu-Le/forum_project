# [Module 04] Topics

| Mục | Nội dung |
|-----|----------|
| Module | 04-topics |
| Phiên bản | 2.0 |
| Ngày | 2026-12-08 |
| Trace | F-TOP-01…03; SCR-008; API-TOP-01…06 |
| Code | `backend/src/main/java/com/forum/topic/`, `com/forum/admin/AdminTopic*`, `com/forum/thread/TopicThreadController`; `frontend/src/features/topics/`, `frontend/src/features/admin/pages/TopicsPage.vue` |

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới (6 file BD03/04/06/07 + DD) |
| 2.0 | 2026-12-08 | Gộp thành một file; cập nhật class theo package-by-feature, rule xóa topic kiểm tra theo bản ghi thread, `TopicThreadController` |

---

## 1. Chức năng (BD03)

| ID | Mô tả | Role |
|----|--------|------|
| F-TOP-01 | List topic (sắp xếp theo tên, cache `topicsList`) / detail topic — yêu cầu đăng nhập | USER |
| F-TOP-02 | Threads in topic (phân trang, áp dụng rule visibility như feed: thread `ACTIVE`/`LOCKED`) — chỉ có API, frontend hiện chưa gọi | USER |
| F-TOP-03 | Admin CRUD topic: tên unique (trùng → 409); không xóa được topic còn bất kỳ thread nào tham chiếu, kể cả thread đã soft delete (→ 400 `admin.topic.delete.hasThreads`); mỗi thao tác ghi `moderation_logs` (CREATE_TOPIC / UPDATE_TOPIC / DELETE_TOPIC) | STAFF (ADMIN, MODERATOR) |

API: `TopicController`, `TopicThreadController` (`/api/topics/{topicId}/threads`, nằm ở package `thread` để `topic` không phụ thuộc `thread`), `AdminTopicController`. Entity: `Topic` — counter `thread_count`, `comment_count` (được cập nhật bởi thread/comment service), `@Version`.

## 2. Màn hình (BD04)

Public: không có topic chip / filter trên Home/ThreadList (SCR-005, SCR-010); danh sách topic chỉ dùng cho dropdown "Topic *" trong `ThreadCreateModal` (feed SCR-005/SCR-010 và edit ở SCR-011). Admin: **SCR-008** `features/admin/pages/TopicsPage.vue` (layout `AdminLayout`) — form inline create/edit phía trên, danh sách topic dạng card (tên, số thread, mô tả, nút Edit/Delete), delete confirm (`window.confirm`).

| UI-ID | Element |
|-------|---------|
| UI-008-01 | topicTable (danh sách card: name, badge `threadCount threads`, description) |
| UI-008-02 | btnAddTopic (nút submit Create / Update; Cancel khi đang edit) |
| UI-008-03 | formNameDescriptionIcon |
| UI-008-04 | btnEditTopic (đổ dữ liệu topic vào form) |
| UI-008-05 | btnDeleteTopic (confirm) |

## 3. I/O màn hình (BD06)

| Field | I/O | Ghi chú |
|-------|-----|---------|
| name | In | UK; bắt buộc, ≤ 100 ký tự (trim) |
| description | In | optional, ≤ 500 ký tự |
| icon | In | optional, ≤ 50 ký tự |
| threadCount | Out | read-only |
| commentCount | Out | read-only |

Out: `TopicResponse` (id, name, description, icon, threadCount, commentCount).

## 4. Action màn hình (BD07)

| Action | API |
|--------|-----|
| Load topics (dropdown modal ở feed/SCR-011; danh sách SCR-008) | GET /api/topics |
| Filter feed | GET /api/topics/{id}/threads — chưa được frontend sử dụng |
| Admin save | POST /api/admin/topics, PUT /api/admin/topics/{id} → reload GET /api/topics |
| Admin delete | DELETE /api/admin/topics/{id} (confirm) → reload GET /api/topics |

## 5. Detail design — Backend

| Class | Vai trò |
|-------|---------|
| `TopicService` | `getAllTopics` (`@Cacheable("topicsList")`, TTL 1 giờ), `getTopicById` |
| `TopicController` | GET /api/topics, /api/topics/{id} |
| `TopicThreadController` | GET /api/topics/{topicId}/threads → `ThreadQueryService.getThreadsByTopic` (404 nếu topic không tồn tại) |
| `AdminTopicService` | `createTopic`, `updateTopic`, `deleteTopic` — `@CacheEvict("topicsList", allEntries=true)`, ghi log qua `ModerationLogService.log` |
| `AdminTopicController` | POST/PUT/DELETE /api/admin/topics, `@PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")` |
| `TopicRepository` | `findAllByOrderByNameAsc`, `findByName`, `increment/decrementThreadCount`, `increment/decrementCommentCount` |

Cache `topicsList` cũng bị evict khi tạo/xóa thread, xóa/tạo comment và khi moderation đổi status thread. `SecurityConfig` cũng giới hạn `/api/admin/**` cho ADMIN, MODERATOR. Lỗi: tên trùng → `DuplicateResourceException` 409 (`topic.name.exists`); không tìm thấy → 404; topic còn thread (kể cả đã soft delete, vì FK) → `ValidationException` 400.

## 6. Detail design — Frontend

Admin: `TopicsPage.vue` (route `/admin/topics`, `requiresStaff`) — store `topic` (`fetchTopics`, `createTopic`, `updateTopic`, `deleteTopic`; mỗi thao tác ghi xong thì nạp lại danh sách để counter đúng theo server) qua `features/topics/api.js` (`topicService`), thông báo bằng toast. Public: không có topic filter; `ThreadFeed.vue` và `ThreadDetailPage.vue` gọi `topicStore.fetchTopics()` để truyền `topics` cho `ThreadCreateModal`. `threadService.getThreadsByTopic` và `topicService.getTopicById` có định nghĩa nhưng chưa được page nào sử dụng.

i18n: tên topic không dịch (data); label UI dịch.
