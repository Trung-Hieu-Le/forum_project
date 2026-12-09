# [BD15] Thiết kế bảo mật

| Mục | Nội dung |
|-----|----------|
| Dự án | Forum Project |
| Phiên bản | 2.0 |
| Ngày tạo | 2026-09-29 |
| Trạng thái | Draft |

## Traceability

- BD12: [../integration/BD12-api-design.md](../integration/BD12-api-design.md)
- Auth chi tiết: [../functions/01-auth/DD-backend-auth.md](../functions/01-auth/DD-backend-auth.md)

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới |
| 1.1 | 2026-10-05 | Bổ sung email verification, Google sign-in, rate limiting, hash token |
| 2.0 | 2026-12-08 | Access token trong bộ nhớ SPA + refresh token cookie xoay vòng; Google Authorization Code + PKCE; Argon2id; OriginGuard; CSP/header ở nginx; xác thực WebSocket |

---

## 1. Authentication

| Mục | Thiết kế |
|-----|----------|
| Access token | JWT HS256, hạn 15 phút (`JWT_EXPIRATION_MS`), `iss=forum-backend`, `aud=forum-web`, có `jti` và claim `tv` (= `users.token_version`). SPA giữ trong bộ nhớ (Pinia), không ghi vào localStorage |
| Refresh token | Chuỗi ngẫu nhiên 32 byte (base64url), hạn 7 ngày (`JWT_REFRESH_EXPIRATION_MS`). DB chỉ lưu SHA-256 trong `refresh_tokens`; xoay vòng mỗi lần `POST /api/auth/refresh`; dùng lại token đã `ROTATED`/`REVOKED` thu hồi cả family |
| Cookie | `forum_refresh`: `HttpOnly`, `SameSite=Strict`, `Path=/api/auth`, `Secure` theo `APP_AUTH_REFRESH_COOKIE_SECURE` (mặc định `true`; compose chạy HTTP localhost đặt `false`) |
| Kiểm tra Origin | `OriginGuard` cho `/api/auth/refresh` và `/api/auth/logout`: request mang header `Origin` phải thuộc `app.cors.allowed-origins` |
| Filter | `JwtAuthenticationFilter` trước `UsernamePasswordAuthenticationFilter`; token hợp lệ khi chữ ký, hạn, `iss`, `aud` đúng và `tv` khớp `users.token_version`, user còn `enabled` |
| Kết thúc phiên | Logout thu hồi family của cookie. Đổi/reset mật khẩu hoặc khóa tài khoản gọi `SessionService.endAll`: tăng `token_version`, thu hồi mọi refresh token, phát `UserSessionsEnded` để đóng WebSocket của user |
| Mật khẩu | Argon2id; hash bcrypt cũ vẫn xác thực và được hash lại thành Argon2id khi đăng nhập thành công. Độ dài 8–128, không nằm trong danh sách mật khẩu phổ biến (không có quy tắc ký tự bắt buộc) |
| Secret | `JWT_SECRET`: Docker Compose bắt buộc. `JwtSecretValidator` từ chối secret rỗng, ngắn hơn 32 byte, chứa từ placeholder hoặc quá ít ký tự khác nhau, ở mọi profile ngoài `dev`/`local`/`test` |
| Email verification | Đăng ký local phải verify email trước khi login (`APP_REQUIRE_EMAIL_VERIFICATION`, mặc định `true`); token ngẫu nhiên 32 byte, lưu SHA-256, hạn 24h; login chưa verify trả 403 |
| Google sign-in | Tùy chọn, bật khi có cả `GOOGLE_CLIENT_ID` và `GOOGLE_CLIENT_SECRET`. Spring Security `oauth2Login`, Authorization Code + PKCE; backend nhận code và đổi lấy ID token, SPA không xử lý token Google. `GoogleLoginHandler` đặt cookie refresh rồi redirect `/auth/callback` (thất bại: `/login?error=<key>`). Tài khoản local chỉ được liên kết khi email đã xác minh |
| Rate limiting | `RateLimitingInterceptor` (in-memory, cửa sổ cố định, theo IP) cho các endpoint auth public; vượt → 429. Địa chỉ client lấy từ `server.forward-headers-strategy=native`, chỉ tin `X-Forwarded-For` do proxy nội bộ thêm |
| WebSocket | `/ws` (STOMP native). `JwtChannelInterceptor`: CONNECT cần access JWT hợp lệ trong header `Authorization`; SUBSCRIBE chỉ `/user/queue/notifications`; SEND bị cấm. Handshake kiểm tra Origin theo `app.cors.allowed-origins` |

## 2. Phân quyền

| Vai trò | Backend | Frontend |
|---------|---------|----------|
| USER | `@PreAuthorize("isAuthenticated()")` và kiểm tra owner trong service | `requiresAuth` |
| MODERATOR | `/api/admin/**` (trừ user management và reindex) | `requiresStaff` |
| ADMIN | `/api/admin/users/**`, `/api/admin/search/**` | `requiresAdmin` |

Quy tắc bổ sung: thread `LOCKED` chỉ staff được ghi (comment, sửa) — người khác nhận 403 `thread.locked`; thread `PRIVATE`/`DELETED` chỉ owner hoặc staff xem được; admin không tự khóa chính mình.

## 3. API security matrix (tóm tắt)

| Nhóm API | Guest | USER | MODERATOR | ADMIN |
|----------|:-----:|:----:|:---------:|:-----:|
| /api/auth/login, register, forgot/reset-password, refresh, logout, verify-email, resend-verification, config; /oauth2/**, /login/oauth2/** | ✓ | | | |
| /api/auth/me, change-password, profile | | ✓ | ✓ | ✓ |
| /api/threads, comments, topics, search, notifications, settings, files | | ✓ | ✓ | ✓ |
| /api/admin/moderation, dashboard, topics | | | ✓ | ✓ |
| /api/admin/users, /api/admin/search/reindex | | | | ✓ |

## 4. Dữ liệu nhạy cảm

| Dữ liệu | Phân loại | Bảo vệ |
|---------|-----------|--------|
| password | PII/secret | Hash Argon2id, `@JsonIgnore` |
| refresh token | Secret | DB chỉ lưu SHA-256; token thô chỉ nằm trong cookie HttpOnly |
| reset_token, email_verification_token | Secret | Lưu SHA-256 hash, không trả về API; link gửi qua SMTP (hoặc chỉ ghi log DEBUG khi không cấu hình mail) |
| email, phone | PII | Chỉ user/admin authorized |
| Nội dung thread/comment | Dữ liệu người dùng | `HtmlSanitizer` (jsoup `Safelist.relaxed()` + `h2`, `h3`, `a[href,target,rel]`) trước khi lưu; link `target=_blank` luôn có `rel="noopener noreferrer"` |

## 5. Upload avatar

- Endpoint `POST /api/files/avatar`; tối đa 2 MB (`spring.servlet.multipart`), chỉ nhận `image/jpeg`, `image/png`, `image/webp` (nhận diện theo nội dung file, không tin header).
- `FileUploadService` giải mã ảnh, từ chối ảnh quá 25 triệu pixel (decompression bomb), cắt vuông giữa, resize 256×256 và ghi lại dạng JPEG với tên do server sinh (`/uploads/avatars/...`).
- File phục vụ bởi backend (`WebConfig` resource handler `/uploads/**`, thư mục `APP_UPLOAD_DIR`, cache 365 ngày); nginx proxy `/uploads/`.

## 6. CORS & transport

- CORS và WebSocket handshake dùng chung `CORS_ALLOWED_ORIGINS` (mặc định gồm `http://localhost:5173`, `http://localhost:8888`, `http://127.0.0.1:8888`). Qua nginx là same-origin nên không cần.
- nginx đặt header bảo mật: `Content-Security-Policy` (`script-src 'self'`, `frame-ancestors 'none'`, …), `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: strict-origin-when-cross-origin`, `Permissions-Policy`; `server_tokens off`; `/actuator/` trả 404 từ bên ngoài.
- Production: TLS tại reverse proxy; bật `APP_AUTH_REFRESH_COOKIE_SECURE=true`.
