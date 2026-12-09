# [BD04] Thiết kế màn hình — Auth

| Mục | Nội dung |
|-----|----------|
| Module | 01-auth |
| Phiên bản | 2.0 |
| Ngày | 2026-12-08 |

## Traceability

- F-AUTH-* → SCR-001–004, SCR-013–014, SCR-017–019
- Route: [BD05](../BD05-screen-transition.md); page nằm ở `frontend/src/features/auth/pages/`, layout `AuthLayout`

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.1 | 2026-10-05 | Thêm SCR-017, SCR-018, nút Google |
| 2.0 | 2026-12-08 | Cập nhật path page (`features/auth/pages/*Page.vue`); nút Google là link `/oauth2/authorization/google`; thêm SCR-019 |

## SCR-001 Login

| Mục | Nội dung |
|-----|----------|
| Route | `/login` (`meta.guest`) |
| Page | `features/auth/pages/LoginPage.vue` |
| Layout | Form center, nút Google (nếu bật), link Forgot / Resend verification (điều kiện) / Register |

| UI-ID | Element | Loại |
|-------|---------|------|
| UI-001-01 | username | input |
| UI-001-02 | password | input password |
| UI-001-03 | btnLogin | button submit |
| UI-001-04 | linkRegister | router-link |
| UI-001-05 | linkForgot | router-link |
| UI-001-06 | btnGoogle | link `<a href="/oauth2/authorization/google">` (`features/auth/components/GoogleSignInButton.vue`) — chỉ render khi `GET /api/auth/config` trả `googleEnabled = true` |
| UI-001-07 | linkResendVerification | router-link `/resend-verification` — chỉ hiện sau khi login trả 403 (email chưa xác minh) |

Lỗi: toast. 401 → "Invalid username or password"; 403 → `message` từ API + hiện UI-001-07; 429 → thông báo quá nhiều lần thử; 500 → thông báo lỗi máy chủ; khác → `message` từ API (i18n).

Khi mở với `?error=<key>` (backend từ chối Google sign-in): toast theo key — `googleLogin.emailNotVerifiedLocally`, `auth.deleted`, key khác → thông báo Google đăng nhập thất bại.

## SCR-002 Register

| Mục | Nội dung |
|-----|----------|
| Route | `/register` (`meta.guest`) |
| Page | `features/auth/pages/RegisterPage.vue` |

| UI-ID | Element |
|-------|---------|
| UI-002-01 | fullname |
| UI-002-02 | username |
| UI-002-03 | email |
| UI-002-04 | password |
| UI-002-05 | btnRegister |
| UI-002-06 | phone (tùy chọn) |
| UI-002-07 | confirmPassword |
| UI-002-08 | linkLogin |

Thứ tự hiển thị: username, email, fullname, phone, password, confirmPassword. Validate phía client trước khi gọi API (độ dài password 8–128, không có quy tắc ký tự). Thành công: toast `message` từ API (khi bật xác minh email: yêu cầu kiểm tra email) rồi chuyển SCR-001 sau 3 giây.

## SCR-003 / SCR-004

| Mục | Nội dung |
|-----|----------|
| SCR-003 | `/forgot-password` (`meta.guest`), `ForgotPasswordPage.vue`: email input, link Back to Login |
| SCR-004 | `/reset-password` (`meta.guest`), `ResetPasswordPage.vue`: token (query `?token=`, xóa khỏi URL sau khi đọc) + new password + confirm password; thành công → SCR-001 sau 2 giây |

## SCR-017 Verify email

| Mục | Nội dung |
|-----|----------|
| Route | `/verify-email?token=...` (không có `meta.guest` — truy cập được cả khi đã login) |
| Page | `features/auth/pages/VerifyEmailPage.vue` |
| Layout | Tiêu đề + trạng thái (loading / success / error) + link |

| UI-ID | Element | Loại |
|-------|---------|------|
| UI-017-01 | statusMessage | text (Verifying… / message thành công / message lỗi) |
| UI-017-02 | linkResendVerification | router-link `/resend-verification` — chỉ khi lỗi |
| UI-017-03 | linkLogin | router-link `/login` |

Khi mount: đọc `token` từ query, xóa token khỏi URL, gọi POST /api/auth/verify-email. Thiếu token → lỗi ngay, không gọi API.

## SCR-018 Resend verification

| Mục | Nội dung |
|-----|----------|
| Route | `/resend-verification` (`meta.guest`) |
| Page | `features/auth/pages/ResendVerificationPage.vue` |

| UI-ID | Element | Loại |
|-------|---------|------|
| UI-018-01 | email | input email |
| UI-018-02 | btnSend | button submit |
| UI-018-03 | linkLogin | router-link `/login` |

## SCR-019 Google sign-in callback

| Mục | Nội dung |
|-----|----------|
| Route | `/auth/callback` (không có `meta.guest`) |
| Page | `features/auth/pages/AuthCallbackPage.vue` |
| Layout | Một dòng trạng thái ("Signing in…" / thất bại) trong `AuthLayout` |

| UI-ID | Element | Loại |
|-------|---------|------|
| UI-019-01 | statusMessage | text |

Đây là đích backend redirect sau khi xử lý xong Google OAuth2; URL không mang token nào. Khi mount: `authStore.hydrate()` (đổi refresh cookie lấy access token); đăng nhập được → `router.replace('/home')`, ngược lại → `router.replace('/login?error=googleLogin.invalid')`.

## SCR-013 / SCR-014 (profile/password)

Thuộc module [07-settings](../07-settings.md) về route; chức năng F-AUTH-05/08 gọi `/api/auth/*`.
