# [Module 09] Tài khoản bị hạn chế, hồ sơ công khai, follow

| Mục | Nội dung |
|-----|----------|
| Module | 09-account-profile-follow |
| Phiên bản | 1.0 |
| Ngày | 2026-12-09 |
| Trace | F-ACC-01…02, F-USR-01, F-FOL-01, F-NOT-04…05, F-ADM-05 |
| Code | `backend/.../auth/DisabledAccountFilter`, `user/AccountService`, `user/UserFollow*`, `thread/ThreadFollow*`, `profile/`; `frontend/src/features/{users,follows}`, `features/auth/components/DisabledBanner.vue`, `shared/ui/UserLink.vue` |

API chi tiết: [api/auth.md](../../api/auth.md) (Account state), [api/users.md](../../api/users.md), [api/admin.md](../../api/admin.md) (pin). Bảng: [BD10](../database/BD10-table-definition.md) (`users.disabled_*`, `thread_follows`, `user_follows`, `threads.pinned`).

## 1. Tài khoản bị hạn chế (F-ACC)

| Trạng thái | Điều kiện | Đăng nhập | Ghi |
|------------|-----------|-----------|-----|
| Active | `enabled=true` | có | có |
| Disabled | `enabled=false` | **có** | không: 403 `account.disabled` |
| Deleted | `deleted_at != null` | không (401 `auth.deleted`, "tài khoản đã bị xóa") | — |

- `DisabledAccountFilter` (thêm sau `JwtAuthenticationFilter`, không phải `@Component`) chặn mọi method khác GET/HEAD/OPTIONS với tài khoản disabled, trừ `/api/auth/logout`, `/api/auth/refresh`, `/api/me/enable`, `/api/me/enable-request`.
- Hai loại disable theo `users.disabled_by`: admin disable (user chỉ gửi được yêu cầu gỡ) và tự disable (`disabled_by` = chính user, tự `POST /api/me/enable`).
- `POST /api/me/enable-request`: tối đa 1 lần / 24h (429), publish event `EnableRequested` → `NotificationEventListener` → thông báo `ENABLE_REQUEST` cho admin ở `disabled_by` (hoặc admin đầu tiên). Admin enable thì xóa `enable_requested_at`.
- ADMIN không thể bị hạ quyền, disable hay xóa (403 `admin.adminProtected`) và không tự disable (`account.admin.cannotDisable`).
- Frontend: `DisabledBanner.vue` trong `DefaultLayout` (nút "Xin gỡ hạn chế" hoặc "Bật lại"); `authStore.isDisabled`.

## 2. Hồ sơ công khai (F-USR)

- Package `profile` (`ProfileController`, `ProfileService`): `GET /api/users/{id}` (cần đăng nhập) trả số liệu (thread, comment, follower, following), `followedByMe`, `status` ACTIVE|DISABLED|DELETED; không bao giờ có email/phone. Disabled/deleted chỉ trả id, tên, avatar, status (staff vẫn xem được hồ sơ user disabled).
- `GET /api/users/{id}/comments`: comment hiển thị, thread người xem đọc được. Thread của user: `GET /api/threads/user/{id}` (trống nếu profile bị hạn chế, trừ staff).
- Frontend: `/users/:id` (`UserProfilePage.vue`, tab Threads/Comments); `UserLink.vue` dùng ở ThreadCard, ThreadDetailPage, CommentItem, FollowingPage.

## 3. Follow (F-FOL)

- `thread_follows`, `user_follows` (PK ghép, FK `on delete cascade`). Code thread-follow ở package `thread`, user-follow ở `user` để không tạo vòng phụ thuộc (notification phụ thuộc cả hai, không ngược lại).
- Follow idempotent bằng `INSERT IGNORE`. Không tự follow, không follow user disabled/xóa, thread phải đọc được.
- `ThreadResponse` không có `followed` (feed được cache dùng chung): trang chi tiết gọi `GET /api/threads/{id}/follow`.
- Thông báo (F-NOT-05): `FOLLOWED_THREAD_COMMENT` ưu tiên reply > chủ thread > follow, bỏ qua actor; `FOLLOWED_USER_POST` từ Kafka `ThreadEvent.CREATED` (chỉ thread public). Gửi theo lô 500, bỏ qua follower disabled/xóa, thread private chỉ báo staff.
- Frontend: `FollowButton.vue`, trang `/following` (tab Threads/Users).

## 4. Ghim thread (F-ADM-05)

- `PATCH /api/admin/moderation/threads/{id}/pin` `{pinned}` (ADMIN, MODERATOR). Chỉ ghim thread public ACTIVE/LOCKED.
- Mỗi topic tối đa 1 bài ghim, đảm bảo bởi cột sinh `pin_slot` + unique index `uk_threads_pin_slot` (V11). `ThreadService.setPinned` khóa dòng topic (`SELECT … FOR UPDATE`) và đọc bài ghim hiện tại bằng locking read, nên các request ghim đồng thời xếp hàng; ghim bài mới tự bỏ ghim bài cũ (`replacedThreadId`).
- Ẩn / archive / xóa bài ghim → `ForumThread.dropPinIfNotPinnable()` tự bỏ ghim. Feed toàn cục (`GET /api/threads`) và trang topic đều đưa bài ghim lên đầu bất kể kiểu sắp xếp (`ORDER BY pinned DESC` rồi mới tới sort được chọn); tìm kiếm giữ thứ tự theo độ liên quan.
- Ghi `moderation_logs` `PIN_THREAD` / `UNPIN_THREAD`.
