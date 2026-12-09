# [Module 08] Admin

| Mục | Nội dung |
|-----|----------|
| Module | 08-admin |
| Phiên bản | 2.0 |
| Ngày | 2026-12-08 |
| Trace | F-ADM-01…04 (+ F-TOP-03, F-SRH-03); SCR-006…009; API-ADM-01…13 |
| Code | `backend/src/main/java/com/forum/admin/`, `com/forum/moderation/`; `frontend/src/features/admin/`, `frontend/src/layouts/AdminLayout.vue` |

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới (6 file BD03/04/06/07 + DD) |
| 2.0 | 2026-12-08 | Gộp thành một file; class cụ thể theo package-by-feature, event qua outbox, `SessionService.endAll` khi khóa user, reindex ES (ADMIN) |

---

## 1. Chức năng (BD03)

| ID | Mô tả | Screen |
|----|--------|--------|
| F-ADM-01 | Dashboard stats (ADMIN, MODERATOR) | SCR-006 |
| F-ADM-02 | Moderation queue: list threads (lọc status/visibility), list comment bị ẩn; toggle visibility thread/comment, đổi status thread, xóa (soft) thread/comment (ADMIN, MODERATOR) | SCR-007 |
| F-ADM-03 | Moderation logs (lọc actorId hoặc targetType) (ADMIN, MODERATOR) | SCR-007 |
| F-ADM-04 | User mgmt: list/search (role, keyword), xem chi tiết, đổi role, enable/disable (ADMIN only; ADMIN không bị hạ quyền/disable/xóa) | SCR-009 |
| F-ADM-05 | Ghim / bỏ ghim thread (ADMIN, MODERATOR) — xem [module 09](./09-account-profile-follow.md) | SCR-005, SCR-007 |

SCR-008 (Admin topics) dùng F-TOP-03 (xem [module 04](./04-topics.md)). Reindex Elasticsearch (`POST /api/admin/search/reindex`, ADMIN only, F-SRH-03) không có màn hình — xem [module 05](./05-search.md).

Services: `StatisticsService`, `AdminModerationService`, `ModerationLogService`, `AdminUserService`, `AdminTopicService`.

Moderation, đổi role/enabled user và CUD topic đều ghi `moderation_logs` (`ModerationLogService.log`).

Thread status do staff đổi: `ACTIVE` ↔ `LOCKED` (đóng ghi với người không phải staff, vẫn hiện trong feed/search), `ARCHIVED` (ẩn khỏi feed/search), `DELETED` (chuyển sang luồng xóa soft delete). Chi tiết ảnh hưởng ở [module 03](./03-thread-comment.md) (TC-01).

## 2. Màn hình (BD04)

| SCR | Page (`features/admin/pages/`) |
|-----|--------------------------------|
| SCR-006 | `DashboardPage.vue` — 6 cards stats: totalUsers, totalThreads, activeThreads, totalComments, hiddenComments, totalTopics |
| SCR-007 | `ModerationPage.vue` — 3 tabs: threads (filter status, visibility — mặc định PRIVATE), hidden comments, logs; pagination `BasePagination` |
| SCR-008 | `TopicsPage.vue` — form name/description/icon (create/update) + list topic (edit, delete) |
| SCR-009 | `UsersPage.vue` — filter keyword + role, bảng ID/username/email/role (select)/enabled, nút enable/disable, pagination |

Layout: `layouts/AdminLayout.vue` (nav Dashboard / Moderation / Topics; link Users chỉ hiện khi `authStore.isAdmin`), guard `requiresStaff` (SCR-006–008) / `requiresAdmin` (SCR-009); không đủ quyền → `/error/403`.

## 3. I/O màn hình (BD06)

Dashboard out (`DashboardStatsResponse`): totalUsers, totalThreads, activeThreads, lockedThreads, deletedThreads, totalComments, hiddenComments, totalTopics (UI hiển thị 6 field, không hiển thị lockedThreads/deletedThreads).

Moderation:
- List threads in: `status` (ACTIVE/LOCKED/ARCHIVED/DELETED, optional), `visibility` (PUBLIC/PRIVATE, optional), `page`, `size`. Out: page `ThreadResponse`.
- List hidden comments in: `page`, `size`. Out: page `CommentResponse` (visible = false, chưa xóa).
- Đổi status in: `status` (ThreadStatus, NotNull). Toggle visibility / delete: chỉ path `id`.
- Logs in: `actorId`, `targetType` (THREAD/COMMENT/TOPIC/USER), `page`, `size`. Out (`ModerationLogResponse`): id, actor (UserResponse), action (`ModerationAction`), targetType, targetId, reason, createdAt. `reason` do server tự sinh (vd `from=ACTIVE,to=LOCKED`, tên topic) — không có input reason từ UI.

Topics (SCR-008) in: name (NotBlank, ≤ 100, unique), description (≤ 500), icon (≤ 50).

Users:
- List in: `role` (USER/MODERATOR/ADMIN, optional), `keyword` (khớp username/email/fullname), `page`, `size`.
- Out (`UserResponse`): id, username, email, fullname, phone, avatar, role, enabled, emailVerified, preferredLanguage.
- Đổi role in: `role` (UserRole, NotNull). Enable/disable in: `enabled` (boolean, NotNull).

## 4. Action màn hình (BD07)

| Action | API |
|--------|-----|
| Load dashboard | GET /api/admin/dashboard |
| List threads (moderation) | GET /api/admin/moderation/threads?status&visibility&page&size |
| List hidden comments | GET /api/admin/moderation/comments?page&size |
| Hide/show thread | PATCH /api/admin/moderation/threads/{id}/visibility |
| Lock thread | PATCH /api/admin/moderation/threads/{id}/status (UI gửi `LOCKED`) |
| Delete thread | DELETE /api/admin/moderation/threads/{id} (confirm) |
| Show comment | PATCH /api/admin/moderation/comments/{id}/visibility |
| Delete comment | DELETE /api/admin/moderation/comments/{id} (confirm) |
| Create / update topic | POST /api/admin/topics, PUT /api/admin/topics/{id} |
| Delete topic | DELETE /api/admin/topics/{id} (confirm) |
| List users | GET /api/admin/users?role&keyword&page&size (ADMIN) |
| Change user role | PATCH /api/admin/users/{id}/role (ADMIN, confirm) |
| Enable/disable user | PATCH /api/admin/users/{id}/enabled (ADMIN, confirm) |
| Sửa user (username, email, fullname, phone) | PUT /api/admin/users/{id} (ADMIN; modal trong `UsersPage.vue`) |
| Xóa user (ẩn danh hóa, giữ thread/comment) | DELETE /api/admin/users/{id} (ADMIN, confirm; không xóa chính mình / bất kỳ ADMIN nào) |
| Reindex Elasticsearch | POST /api/admin/search/reindex (ADMIN; chỉ API, không có UI) |

Audit list: GET /api/admin/moderation/logs (UI chỉ truyền page; API hỗ trợ thêm `actorId`, `targetType`).

`GET /api/admin/users/{id}` có ở backend nhưng UI chưa dùng; `PATCH .../status` chỉ được UI dùng với `LOCKED`, các giá trị khác (`ACTIVE`, `ARCHIVED`, `DELETED`) chỉ gọi được qua API.

Sau mỗi action thành công: toast + reload list hiện tại. Lỗi chính:
- 403: đổi role / disable chính mình (`admin.cannotChangeOwnRole`, `admin.cannotDisableSelf`), hạ quyền / disable / xóa một ADMIN (`admin.adminProtected`) — `ForbiddenException`; UI disable select role và ẩn nút enable/disable ở dòng của chính mình.
- 404: thread/comment/topic/user không tồn tại.
- 409: tên topic trùng (`DuplicateResourceException`).
- 400: xóa topic còn thread; status không hợp lệ.

Disable user gọi `SessionService.endAll`: tăng `token_version`, thu hồi mọi refresh token và đóng WebSocket của user — mọi token hiện tại bị vô hiệu.

## 5. Detail design — Backend

Controllers: `AdminController` (`/api/admin/dashboard`), `AdminModerationController` (`/api/admin/moderation`), `AdminUserController` (`/api/admin/users`), `AdminTopicController` (`/api/admin/topics`); reindex ở `SearchAdminController` (package `search`).

Phân quyền: `@PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")` trên từng method của Admin/AdminModeration/AdminTopic controller; `@PreAuthorize("hasRole('ADMIN')")` trên mọi method `AdminUserController` và `SearchAdminController`. `SecurityConfig` bổ sung ở tầng URL: `/api/admin/users/**` → ADMIN, `/api/admin/**` → ADMIN hoặc MODERATOR. Actor lấy qua `SecurityUtils.getCurrentUserId()`.

- `StatisticsService.getDashboardStats()`: `userRepository.count()`, `threadRepository.countByStatus(...)` (totalThreads = ACTIVE + LOCKED + DELETED + ARCHIVED), `commentRepository.countByDeletedFalse()`, `countByVisibleFalseAndDeletedFalse()`, `topicRepository.count()`.
- `AdminModerationService`: `listThreads` (`threadRepository.findForAdmin`), `listHiddenComments` (→ `CommentService.getHiddenComments`), `toggleThreadVisibility` / `deleteThread` (→ `ThreadService`), `toggleCommentVisibility` / `deleteComment` (→ `CommentService`), `updateThreadStatus` (status DELETED → chuyển sang `deleteThread`; còn lại set status, evict cache `threadFeed`/`threadDetail`/`topicsList`, publish `ThreadEvent` UPDATED qua `EventPublisher` vào outbox), `listLogs` (ưu tiên lọc `actorId`, sau đó `targetType`, mặc định `findAllByOrderByCreatedAtDesc`).
- `AdminUserService`: `listUsers` (`userRepository.searchUsers(role, keyword)`), `getUser`, `updateRole` (chặn tự đổi role và hạ quyền ADMIN → `ForbiddenException`), `toggleEnabled` (chặn tự disable và disable ADMIN; disable ghi `disabled_by/disabled_at` + `SessionService.endAll`, enable xóa chúng cùng `enable_requested_at`). Map bằng `UserMapper.toPrivateResponse`.
- `AdminTopicService`: `createTopic` / `updateTopic` (tên trùng → `DuplicateResourceException`), `deleteTopic` (còn thread → `ValidationException`); evict cache `topicsList`.

`ModerationLog` entity (`moderation_logs`) được ghi qua `ModerationLogService.log(actorId, action, targetType, targetId, reason)` cho mọi staff action:

| Action | ModerationAction | targetType |
|--------|------------------|------------|
| Toggle visibility thread | HIDE_THREAD / SHOW_THREAD | THREAD |
| Đổi status thread | LOCK_THREAD / UNLOCK_THREAD / SHOW_THREAD / ARCHIVE_THREAD (reason `from=..,to=..`) | THREAD |
| Xóa thread | DELETE_THREAD | THREAD |
| Toggle / xóa comment | HIDE_COMMENT / SHOW_COMMENT / DELETE_COMMENT | COMMENT |
| CUD topic | CREATE_TOPIC / UPDATE_TOPIC / DELETE_TOPIC (reason = tên topic) | TOPIC |
| Đổi role / enabled | CHANGE_USER_ROLE (reason `from=..,to=..`) / ENABLE_USER / DISABLE_USER | USER |
| Sửa / xóa user | UPDATE_USER / DELETE_USER | USER |

```mermaid
classDiagram
    AdminController --> StatisticsService
    AdminModerationController --> AdminModerationService
    AdminUserController --> AdminUserService
    AdminTopicController --> AdminTopicService
    AdminModerationService --> ModerationLogService
    AdminModerationService --> ThreadService
    AdminModerationService --> CommentService
    AdminModerationService --> ModerationLogRepository
    AdminModerationService --> EventPublisher
    AdminUserService --> UserRepository
    AdminUserService --> ModerationLogService
    AdminUserService --> SessionService
    AdminTopicService --> TopicRepository
    AdminTopicService --> ModerationLogService
    ModerationLogService --> ModerationLogRepository
```

## 6. Detail design — Frontend

Router meta `requiresAuth` (từ `DefaultLayout`) + `requiresStaff` cho `/admin`, `/admin/moderation`, `/admin/topics`; `/admin/users` thêm `requiresAdmin`. Guard `authGuard` dùng getter `authStore.isStaff` (ADMIN hoặc MODERATOR) / `authStore.isAdmin`; thiếu quyền → `/error/403`. Page gọi `/api/admin/**` qua store `admin` → `features/admin/api.js` (`adminService`).

- `features/admin/store.js` (Pinia `admin`): `fetchDashboard`, `fetchUsers`, `fetchModerationThreads`, `fetchHiddenComments`, `fetchModerationLogs` — lưu list + `{ page, totalPages, totalElements }` từ Spring `Page`; action ghi (`updateUserRole`, `updateUserEnabled`, `toggleThreadVisibility`, `lockThread`, `deleteThread`, `toggleCommentVisibility`, `deleteComment`) bọc `adminService`, page gọi rồi reload list.
- `TopicsPage.vue` dùng store `topic` (`fetchTopics`, `createTopic`, `updateTopic`, `deleteTopic` — gọi `/api/admin/topics` và nạp lại `GET /api/topics`).

Dashboard cards bind `DashboardStatsResponse` (từ `StatisticsService`). Moderation tables dùng `shared/ui/BasePagination.vue` (props `page`, `totalPages`; emit `prev`/`next`); `UsersPage.vue` dùng pagination riêng trong page. Enum (status, visibility) hiển thị qua nhãn i18n (`miscUi.admin.*`), giá trị gốc là data.

Doc: [api/admin.md](../../api/admin.md).
