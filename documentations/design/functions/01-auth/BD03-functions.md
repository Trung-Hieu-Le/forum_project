# [BD03] Danh sách & thiết kế chức năng — Auth

| Mục | Nội dung |
|-----|----------|
| Module | 01-auth |
| Phiên bản | 2.0 |
| Ngày tạo | 2026-09-29 |

## Traceability

- SRS: F-AUTH-01 … F-AUTH-12
- Code: `backend/src/main/java/com/forum/auth/`, `com/forum/user/` (profile, `/me`); `frontend/src/features/auth/`

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới |
| 1.1 | 2026-10-05 | Thêm xác minh email (F-AUTH-09/10), Google sign-in (F-AUTH-11), public config (F-AUTH-12) |
| 2.0 | 2026-12-08 | Phiên = access JWT 15 phút + refresh cookie xoay vòng; Google Authorization Code + PKCE; password Argon2id, policy 8–128 + danh sách mật khẩu phổ biến; `GET /config` trả `googleEnabled` |

---

| Function ID | Tên | Mô tả | Role | Screen |
|-------------|-----|-------|------|--------|
| F-AUTH-01 | Login | Xác thực username/password, trả access token trong body + refresh cookie (chặn nếu email chưa xác minh) | Guest | SCR-001 |
| F-AUTH-02 | Register | Tạo user USER; gửi email xác minh khi bật `app.auth.require-email-verification` | Guest | SCR-002 |
| F-AUTH-03 | Forgot password | Tạo reset token (lưu SHA-256, hạn 1h), gửi link | Guest | SCR-003 |
| F-AUTH-04 | Reset password | Đổi pass bằng token; đánh dấu email đã xác minh; kết thúc mọi phiên | Guest | SCR-004 |
| F-AUTH-05 | Change password | User đã login; kết thúc mọi phiên | User | SCR-014 |
| F-AUTH-06 | Current user | GET /me | User | * |
| F-AUTH-07 | Refresh / logout | Xoay vòng refresh cookie lấy access token mới; logout thu hồi family | Guest (cookie) | * |
| F-AUTH-08 | Update profile | fullname, phone | User | SCR-013 |
| F-AUTH-09 | Verify email | Xác minh email bằng token từ link (hạn 24h) | Any | SCR-017 |
| F-AUTH-10 | Resend verification | Gửi lại email xác minh cho tài khoản chưa xác minh | Guest | SCR-018 |
| F-AUTH-11 | Google sign-in | Đăng nhập bằng Google (Authorization Code + PKCE do backend xử lý); liên kết hoặc tạo user | Guest | SCR-001, SCR-019 |
| F-AUTH-12 | Public auth config | GET /config: `googleEnabled`, `emailVerificationRequired` | Guest | SCR-001 |

## F-AUTH-01 — Login

```mermaid
flowchart TD
    A[Nhập username/password] --> B{Valid?}
    B -->|No| E[401 auth.invalid]
    B -->|Yes| C{"Đã bị xóa (deleted_at)?"}
    C -->|Yes| E2[401 auth.deleted]
    C -->|"No (enabled=false vẫn vào, chỉ đọc)"| V{require-email-verification<br/>và email_verified = false?}
    V -->|Yes| E3[403 auth.emailNotVerified]
    V -->|No| D[SessionService.start: access JWT + refresh token mới<br/>Set-Cookie forum_refresh, body: token + user]
```

| Rule | Mô tả |
|------|--------|
| V-01 | username not blank, 3–20 ký tự; password not blank, ≥ 6 ký tự (ràng buộc của request; mật khẩu thật đã qua policy 8–128 lúc đặt) |
| V-02 | `AuthenticationManager` xác thực bằng `PasswordEncoder` ủy quyền: Argon2id; hash bcrypt cũ vẫn khớp và được hash lại thành Argon2id sau khi đăng nhập thành công |
| V-03 | Khi `app.auth.require-email-verification=true` (mặc định) và `email_verified=false` → 403; màn hình Login hiện link "Resend verification email" (SCR-018) |
| V-04 | Rate limit 5 request/phút/IP |
| V-05 | Mỗi lần login bắt đầu một family refresh token mới (`refresh_tokens.family_id`) |

## F-AUTH-02 — Register

```mermaid
flowchart TD
    A[Submit form] --> B{Validate + password = confirmPassword?}
    B -->|No| E[400]
    B -->|Yes| C{username/email tồn tại?}
    C -->|Yes| E2[409]
    C -->|No| D[Tạo user role USER, password Argon2id]
    D --> F{require-email-verification?}
    F -->|Yes| G[email_verified=false<br/>sinh token, lưu SHA-256, hạn 24h<br/>gửi email link /verify-email?token=...]
    F -->|No| H[email_verified=true]
    G --> R[200 register.successVerify]
    H --> R2[200 register.success]
```

Đăng ký không tự đăng nhập: không trả token, không đặt cookie.

## Validation chung register

| Field | Rule |
|-------|------|
| username | not blank, 3–20 ký tự, unique |
| email | not blank, format email, unique |
| fullname | not blank, 2–100 ký tự |
| phone | tùy chọn, `^[+]?[0-9]{7,15}$` |
| password | 8–128 ký tự, không nằm trong danh sách mật khẩu phổ biến (`@NotCommonPassword`); không bắt buộc chữ hoa/thường/số |
| confirmPassword | not blank, bằng password |

Rate limit register: 3 request/phút/IP.

## F-AUTH-03 / F-AUTH-04 — Forgot / Reset password

| Rule | Mô tả |
|------|--------|
| R-01 | Forgot: token raw = UUID, DB lưu SHA-256 tại `reset_token`, hạn 1h tại `reset_token_expiration`; luôn trả thành công kể cả email không tồn tại (không lộ thông tin tài khoản) |
| R-02 | Reset: token raw hash SHA-256 rồi so với `reset_token`; không khớp → 401 `resetPassword.invalidToken`; hết hạn → 401 `resetPassword.tokenExpired` |
| R-03 | newPassword cùng policy với register; khác confirmPassword → 400 |
| R-04 | Thành công: cập nhật password, xóa reset token, `email_verified=true`, `SessionService.endAll` (tăng `token_version`, thu hồi mọi refresh token, đóng WebSocket của user) |
| R-05 | Rate limit: forgot 3 request/5 phút/IP; reset 5 request/5 phút/IP |

## F-AUTH-05 — Change password

Yêu cầu đăng nhập. `currentPassword` phải khớp (`changePassword.currentPassword.invalid` → 401), `newPassword` theo policy register, khác `confirmPassword` → 400. Thành công gọi `SessionService.endAll`: mọi thiết bị, kể cả thiết bị hiện tại, phải đăng nhập lại.

## F-AUTH-07 — Refresh / logout

```mermaid
flowchart TD
    A[POST /api/auth/refresh<br/>cookie forum_refresh] --> O{Origin hợp lệ?}
    O -->|No| E0[403 auth.originNotAllowed]
    O -->|Yes| B{Có cookie?}
    B -->|No| E1[401 refreshToken.invalid]
    B -->|Yes| C{Token ACTIVE và chưa hết hạn?}
    C -->|Không có / hết hạn| E1
    C -->|ROTATED / REVOKED| R[Thu hồi cả family] --> E1
    C -->|Yes| D{User chưa bị xóa?}
    D -->|Đã xóa| E2[Thu hồi mọi token, 401 auth.deleted]
    D -->|Yes| N[Token cũ → ROTATED, phát token mới cùng family<br/>Set-Cookie mới, body: access token + user]
```

| Rule | Mô tả |
|------|--------|
| T-01 | Refresh token: 32 byte ngẫu nhiên (base64url), hạn 7 ngày (`jwt.refresh-expiration-ms`), mỗi lần xoay vòng cấp token mới đủ hạn; DB chỉ lưu SHA-256 (`refresh_tokens.token_hash`) |
| T-02 | Dùng lại token đã `ROTATED`/`REVOKED` được coi là bị lộ → thu hồi cả family; việc thu hồi vẫn commit dù trả 401 (`noRollbackFor`) |
| T-03 | Lỗi 401 từ refresh luôn kèm `Set-Cookie` xóa cookie |
| T-04 | `logout` mở công khai (phải dùng được khi access token đã hết hạn): thu hồi family của cookie, xóa cookie, phát `UserSessionsEnded` để đóng WebSocket; cookie lạ/không có vẫn trả 200 (idempotent) |
| T-05 | `POST /refresh` và `/logout` qua `OriginGuard`: có header `Origin` thì phải thuộc `app.cors.allowed-origins` hoặc `app.frontend-url`, nếu không 403 `auth.originNotAllowed` |
| T-06 | Rate limit refresh: 30 request/phút/IP |
| T-07 | Access token: HS256, 15 phút, `iss=forum-backend`, `aud=forum-web`, `jti`, claim `tv` = `token_version`; `JwtAuthenticationFilter` từ chối nếu `tv` lệch hoặc user bị khóa |

## F-AUTH-09 / F-AUTH-10 — Xác minh email

| Rule | Mô tả |
|------|--------|
| E-01 | Token raw = 32 byte ngẫu nhiên (hex); DB chỉ lưu SHA-256 tại `email_verification_token`, hạn 24h tại `email_verification_expiration` |
| E-02 | Verify: token không khớp → 401 `verifyEmail.invalidToken`; hết hạn → 401 `verifyEmail.tokenExpired`; thành công → `email_verified=true`, xóa token/hạn |
| E-03 | Resend: chỉ gửi nếu email tồn tại và chưa xác minh (sinh token mới); luôn trả thành công |
| E-04 | Email gửi qua SMTP khi cấu hình `spring.mail.host`; nếu không, chỉ ghi log (link ở mức DEBUG). Lỗi gửi mail không làm fail đăng ký |
| E-05 | User có sẵn trước khi thêm cột được coi là đã xác minh (`DEFAULT TRUE`) |
| E-06 | Rate limit: verify 10 request/5 phút/IP; resend 3 request/5 phút/IP |

## F-AUTH-11 — Google sign-in

Toàn bộ luồng OAuth2 (state, nonce, PKCE, kiểm tra chữ ký/iss/aud/hạn của ID token) do Spring Security `oauth2Login` xử lý ở backend. SPA chỉ chuyển hướng trình duyệt tới `/oauth2/authorization/google` và không bao giờ thấy token Google hay token của forum trên URL.

```mermaid
flowchart TD
    A[Click Continue with Google<br/>GET /oauth2/authorization/google] --> B[Redirect Google: Authorization Code + PKCE]
    B --> C[Google redirect /login/oauth2/code/google]
    C --> D{Spring xác thực code, ID token hợp lệ?}
    D -->|No| E0[Redirect /login?error=googleLogin.invalid]
    D -->|Yes| F{sub, email có và email_verified = true?}
    F -->|No| E0
    F -->|Yes| G{Tìm user theo google_id}
    G -->|Có| J{Chưa bị xóa?}
    G -->|Không| H{Tìm user local theo email}
    H -->|Có, email_verified = false| E1[Redirect /login?error=googleLogin.emailNotVerifiedLocally]
    H -->|Có, email_verified = true| J
    H -->|Không| I[Tạo user USER: username duy nhất từ phần trước @,<br/>fullname = name, password ngẫu nhiên, google_id = sub, email_verified = true]
    I --> J
    J -->|Đã xóa| E2[Redirect /login?error=auth.deleted]
    J -->|Yes| K[Liên kết google_id nếu trống<br/>SessionService.start, Set-Cookie forum_refresh<br/>Redirect /auth/callback]
```

| Rule | Mô tả |
|------|--------|
| G-01 | Nút Google chỉ hiển thị khi `GET /api/auth/config` trả `googleEnabled=true` (cấu hình đủ `GOOGLE_CLIENT_ID` và `GOOGLE_CLIENT_SECRET`; thiếu một trong hai thì không đăng ký OAuth2 login) |
| G-02 | `google_id` = claim `sub`, unique |
| G-03 | Chỉ liên kết vào tài khoản local khi email của tài khoản đó đã xác minh; tài khoản chưa xác minh bị từ chối, không bị tiếp quản |
| G-04 | Scope `openid email profile`, `requireProofKey=true` (PKCE) |
| G-05 | Session HTTP tạm chỉ giữ state/PKCE trong vòng redirect, bị hủy ngay khi kết thúc; phiên của forum chỉ nằm ở cookie refresh |
| G-06 | `/auth/callback` (SCR-019) đổi cookie lấy access token bằng `hydrate()` rồi vào `/home`; thất bại → `/login?error=googleLogin.invalid` |

## F-AUTH-12 — Public config

`GET /api/auth/config` → `{ googleEnabled: boolean, emailVerificationRequired: boolean }`. Không cần đăng nhập.

API: [../../integration/BD12-api-design.md](../../integration/BD12-api-design.md)
