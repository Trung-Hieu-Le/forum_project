# [BD05] Sơ đồ chuyển màn hình

| Mục | Nội dung |
|-----|----------|
| Dự án | Forum Project |
| Phiên bản | 2.0 |
| Ngày tạo | 2026-09-29 |
| Trạng thái | Draft |

## Traceability

- Router: `frontend/src/app/router/routes.js` (route table), `frontend/src/app/router/guards.js` (guard `guest` / `requiresAuth` / `requiresStaff` / `requiresAdmin`)
- Layout: `frontend/src/layouts/` (`AuthLayout`, `DefaultLayout`, `SettingsLayout`, `AdminLayout`)
- BD04: mục "Màn hình" trong từng file module — [01-auth](./01-auth/BD04-screens.md), [02](./02-home-thread-feed.md), [03](./03-thread-comment.md), [04](./04-topics.md), [05](./05-search.md), [06](./06-notifications.md), [07](./07-settings.md), [08](./08-admin.md)

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới |
| 1.1 | 2026-10-05 | Thêm SCR-017 Verify email, SCR-018 Resend verification, Google sign-in |
| 2.0 | 2026-12-08 | Cập nhật theo `app/router`, thêm SCR-019 `/auth/callback` (đích redirect sau Google sign-in), guard `hydrate` phiên bằng refresh cookie |

---

## Danh sách màn hình

| SCR-ID | Route | Tên | Auth |
|--------|-------|-----|------|
| SCR-001 | /login | Login | Guest |
| SCR-002 | /register | Register | Guest |
| SCR-003 | /forgot-password | Forgot password | Guest |
| SCR-004 | /reset-password | Reset password | Guest |
| SCR-005 | /home | Home feed | User |
| SCR-006 | /admin | Admin dashboard | Staff |
| SCR-007 | /admin/moderation | Moderation | Staff |
| SCR-008 | /admin/topics | Admin topics | Staff |
| SCR-009 | /admin/users | User management | Admin |
| SCR-010 | /threads | Thread list | User |
| SCR-011 | /thread/:id | Thread detail | User |
| SCR-012 | /search | Search results | User |
| SCR-013 | /settings/profile | Profile settings | User |
| SCR-014 | /settings/password | Password settings | User |
| SCR-015 | /settings/preferences | Preferences | User |
| SCR-016 | /error/:statusCode (403\|404\|500) | Error page | Any |
| SCR-017 | /verify-email | Verify email | Any |
| SCR-018 | /resend-verification | Resend verification | Guest |
| SCR-019 | /auth/callback | Google sign-in callback | Any |

## Sơ đồ chuyển màn hình

```mermaid
stateDiagram-v2
    [*] --> SCR001: chưa đăng nhập (requiresAuth → /login?redirect=)
    SCR001 --> SCR005: login OK (hoặc redirect)
    SCR001 --> SCR019: Google sign-in → backend redirect /auth/callback
    SCR019 --> SCR005: refresh cookie đổi được access token
    SCR019 --> SCR001: thất bại (?error=googleLogin.invalid)
    SCR001 --> SCR002: register link
    SCR001 --> SCR003: forgot password
    SCR001 --> SCR018: resend verification (sau login 403)
    SCR002 --> SCR001: có tài khoản / đăng ký OK (sau 3s)
    SCR003 --> SCR004: link reset trong email (?token=)
    SCR004 --> SCR001: reset OK
    SCR002 --> SCR017: link xác minh trong email (?token=)
    SCR017 --> SCR001: go to login
    SCR017 --> SCR018: lỗi token
    SCR018 --> SCR001: back to login
    SCR018 --> SCR017: link xác minh mới trong email

    SCR005 --> SCR011: chọn thread
    SCR005 --> SCR012: search box (?q=)
    SCR005 --> SCR013: header user-info
    SCR005 --> SCR006: header Admin (staff)

    SCR010 --> SCR011: open thread
    SCR010 --> SCR012: search box (?q=)
    SCR012 --> SCR011: click kết quả
    SCR011 --> SCR005: back to home

    SCR013 --> SCR014: tab password
    SCR013 --> SCR015: tab preferences

    SCR006 --> SCR007: moderation
    SCR006 --> SCR008: topics
    SCR006 --> SCR009: users admin only
    SCR007 --> SCR011: click thread

    SCR005 --> SCR016: route admin khi không đủ quyền (403) / route không tồn tại (404)
    SCR016 --> SCR005: go to home
    SCR016 --> SCR010: go to threads
```

*Chú thích: Khi mở app, guard `authGuard` gọi `authStore.hydrate()` một lần (đổi refresh cookie lấy access token) rồi mới kiểm tra route. Guest đã login bị redirect `/home` khi vào SCR-001–004 và SCR-018 (`meta.guest`); SCR-017 và SCR-019 không có `meta.guest`. Khi backend từ chối Google sign-in, nó redirect về `/login?error=<key>`. Header `MainLayout` (SCR-005–015) có logo (`/` → `/home`), chuông thông báo (click item → SCR-011), link Admin (staff), user-info (SCR-013), logout (→ SCR-001). SCR-010 chỉ được link từ SCR-016. `/settings` redirect `/settings/profile`.*
