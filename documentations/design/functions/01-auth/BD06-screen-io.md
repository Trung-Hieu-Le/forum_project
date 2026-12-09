# [BD06] I/O màn hình — Auth

| Mục | Nội dung |
|-----|----------|
| Module | 01-auth |
| Phiên bản | 2.0 |

## SCR-001 Login

| Field | I/O | Kiểu | Bắt buộc | API field |
|-------|-----|------|----------|-----------|
| username | In | string (3–20) | Y | username |
| password | In | string (≥ 6) | Y | password |
| token | Out | string (access JWT, giữ trong bộ nhớ) | — | response.data.token |
| user | Out | object | — | response.data.user |
| forum_refresh | Out | cookie HttpOnly (trình duyệt tự lưu, JS không đọc được) | — | Set-Cookie |
| error | In (query) | string | N | `?error=<key>` sau Google sign-in thất bại |

## SCR-002 Register

| Field | I/O | Kiểu | Bắt buộc |
|-------|-----|------|----------|
| fullname | In | string (2–100) | Y |
| username | In | string (3–20) | Y |
| email | In | string (email) | Y |
| phone | In | string `^[+]?[0-9]{7,15}$` | N |
| password | In | string (8–128) | Y |
| confirmPassword | In | string | Y |
| message | Out | string | — |

## SCR-003 Forgot

| Field | I/O | Bắt buộc |
|-------|-----|----------|
| email | In | Y |
| message | Out | — |

## SCR-004 Reset

| Field | I/O | Bắt buộc |
|-------|-----|----------|
| token | In (query `?token=`) | Y |
| newPassword | In (8–128) | Y |
| confirmPassword | In | Y |
| message | Out | — |

## SCR-001 Google sign-in (F-AUTH-11, F-AUTH-12)

| Field | I/O | Kiểu | Bắt buộc | API field |
|-------|-----|------|----------|-----------|
| googleEnabled | Out | boolean | — | GET /config → data.googleEnabled |
| emailVerificationRequired | Out | boolean | — | GET /config → data.emailVerificationRequired |

Luồng đăng nhập Google không có input/output JSON: nút điều hướng trình duyệt tới `/oauth2/authorization/google`; kết quả là redirect tới SCR-019 (`/auth/callback`) hoặc `/login?error=<key>`.

## SCR-017 Verify email

| Field | I/O | Kiểu | Bắt buộc | API field |
|-------|-----|------|----------|-----------|
| token | In (query) | string | Y | token |
| message | Out | string | — | response.message |

## SCR-018 Resend verification

| Field | I/O | Kiểu | Bắt buộc | API field |
|-------|-----|------|----------|-----------|
| email | In | string (email) | Y | email |
| message | Out | string | — | response.message |

## SCR-019 Google sign-in callback

| Field | I/O | Kiểu | Mô tả |
|-------|-----|------|-------|
| forum_refresh | In | cookie HttpOnly do backend đặt | Đổi lấy access token qua `POST /api/auth/refresh` |
| token | Out | string | `response.data.token` (lưu trong bộ nhớ) |
| user | Out | object | `response.data.user` |
