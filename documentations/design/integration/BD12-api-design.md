# [BD12] Thiết kế I/F — REST API

| Mục | Nội dung |
|-----|----------|
| Dự án | Forum Project |
| Phiên bản | 2.0 |
| Ngày tạo | 2026-09-29 |
| Trạng thái | Draft |

## Traceability

- Chi tiết ví dụ: [../../api/README.md](../../api/README.md)
- Swagger: `http://localhost:8080/swagger-ui` (backend chạy native; nginx :8888 không proxy `/swagger-ui`)

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới |
| 1.1 | 2026-10-05 | Thêm API verify email / resend / auth config, `GET /api/threads/search`; quyền sửa thread/comment (Owner/Staff), định dạng lỗi + rate limit |
| 2.0 | 2026-12-08 | Refresh/logout dùng cookie `forum_refresh`; Google sign-in qua `/oauth2/authorization/google` (không còn `POST /api/auth/google`); bỏ `/api/settings/language`; thêm `POST /api/admin/search/reindex`; lỗi RFC 9457; rate limit theo code |

---

## Quy ước chung

| Mục | Giá trị |
|-----|---------|
| Base path | `/api` |
| Auth | `Authorization: Bearer <access JWT>` (trừ các API auth Guest; mọi API khác, kể cả topics, đều yêu cầu đăng nhập). Refresh token nằm trong cookie `forum_refresh` (HttpOnly, SameSite=Strict, Path `/api/auth`), không bao giờ trả trong body |
| Content-Type | `application/json` (upload: `multipart/form-data`) |
| i18n | Header `Accept-Language`: en, vi, ja |
| Response thành công | JSON `ApiResponse` `{ status: "ok", type: "SUCCESS", message, data }` (message đã i18n). Danh sách phân trang: `PageResponse` `{ content, number, size, totalElements, totalPages, first, last }` |
| Response lỗi | RFC 9457 `ProblemDetail` (`application/problem+json`) kèm `message` (= `detail`, đã i18n) và `errors` (lỗi theo field khi validation) |
| Mã lỗi | 400 validation, 401 chưa đăng nhập / sai thông tin / token không hợp lệ, 403 forbidden (gồm login khi email chưa xác minh, thread `LOCKED` với non-staff: `thread.locked`), 404 not found, 409 trùng dữ liệu / conflict (gồm optimistic lock), 429 vượt rate limit, 500 lỗi hệ thống |
| Rate limit (theo IP) | login 5/1 phút, register 3/1 phút, forgot-password 3/5 phút, reset-password 5/5 phút, resend-verification 3/5 phút, verify-email 10/5 phút, refresh 30/1 phút; nhân với `APP_AUTH_RATE_LIMIT_MULTIPLIER` (mặc định 1); vượt → 429 |
| CSRF | Tắt (API stateless dùng Bearer). `POST /api/auth/refresh` và `/logout` dựa vào cookie nên có `OriginGuard`: request mang header `Origin` phải thuộc origin frontend được cấu hình (`app.cors.allowed-origins`) |

## Endpoint catalog

| ID | Method | Path | Function | Auth |
|----|--------|------|----------|------|
| API-AUTH-01 | POST | /api/auth/login | F-AUTH-01 | Guest |
| API-AUTH-02 | POST | /api/auth/register | F-AUTH-02 | Guest |
| API-AUTH-03 | POST | /api/auth/forgot-password | F-AUTH-03 | Guest |
| API-AUTH-04 | POST | /api/auth/reset-password | F-AUTH-04 | Guest |
| API-AUTH-05 | POST | /api/auth/change-password | F-AUTH-05 | User |
| API-AUTH-06 | GET | /api/auth/me | F-AUTH-06 | User |
| API-AUTH-07 | POST | /api/auth/logout | F-AUTH-07 | Guest (cookie `forum_refresh`; thu hồi family, xóa cookie) |
| API-AUTH-08 | POST | /api/auth/refresh | F-AUTH-07 | Guest (cookie `forum_refresh`; xoay vòng cookie, trả access token mới) |
| API-AUTH-09 | PUT | /api/auth/profile | F-AUTH-08 | User |
| API-AUTH-10 | POST | /api/auth/verify-email | F-AUTH-09 | Guest |
| API-AUTH-11 | POST | /api/auth/resend-verification | F-AUTH-10 | Guest |
| API-AUTH-12 | GET | /oauth2/authorization/google | F-AUTH-11 | Guest (chuyển hướng sang Google; chỉ khi bật Google) |
| API-AUTH-14 | GET | /login/oauth2/code/google | F-AUTH-11 | Guest (Google redirect về; backend đặt cookie rồi redirect `/auth/callback`) |
| API-AUTH-13 | GET | /api/auth/config | F-AUTH-12 | Guest |
| API-HOME-01 | GET | /api/home | F-HOME-01 | User |
| API-THR-01 | GET | /api/threads | F-HOME-02 | User |
| API-THR-02 | GET | /api/threads/{id} | F-THR-01 | User |
| API-THR-03 | POST | /api/threads | F-THR-02 | User |
| API-THR-04 | PUT | /api/threads/{id} | F-THR-02 | Owner/Staff |
| API-THR-05 | DELETE | /api/threads/{id} | F-THR-02 | Owner/Staff |
| API-THR-06 | PATCH | /api/threads/{id}/visibility | F-THR-03 | Owner/Staff |
| API-THR-07 | GET | /api/threads/user/{userId} | F-HOME-03 | User |
| API-THR-08 | GET | /api/threads/search | F-HOME-02 | User |
| API-CMT-01 | GET | /api/threads/{threadId}/comments | F-CMT-01 | User |
| API-CMT-02 | POST | /api/threads/{threadId}/comments | F-CMT-02 | User |
| API-CMT-03 | PUT | /api/comments/{id} | F-CMT-03 | Owner/Staff |
| API-CMT-04 | DELETE | /api/comments/{id} | F-CMT-03 | Owner/Staff |
| API-CMT-05 | PATCH | /api/comments/{id}/visibility | F-CMT-04 | Owner/Staff |
| API-TOP-01 | GET | /api/topics | F-TOP-01 | User |
| API-TOP-02 | GET | /api/topics/{id} | F-TOP-01 | User |
| API-TOP-03 | GET | /api/topics/{id}/threads | F-TOP-02 | User |
| API-TOP-04 | POST | /api/admin/topics | F-TOP-03 | Staff |
| API-TOP-05 | PUT | /api/admin/topics/{id} | F-TOP-03 | Staff |
| API-TOP-06 | DELETE | /api/admin/topics/{id} | F-TOP-03 | Staff |
| API-SRH-01 | GET | /api/search | F-SRH-01 | User |
| API-NOT-01 | GET | /api/notifications | F-NOT-01 | User |
| API-NOT-02 | GET | /api/notifications/unread-count | F-NOT-01 | User |
| API-NOT-03 | PATCH | /api/notifications/{id}/read | F-NOT-01 | User |
| API-NOT-04 | POST | /api/notifications/read-all | F-NOT-01 | User |
| API-SET-01 | GET | /api/settings | F-SET-01 | User |
| API-SET-02 | PUT | /api/settings | F-SET-01, F-SET-02 | User (gồm `preferredLanguage`) |
| API-FIL-01 | POST | /api/files/avatar | F-SET-03 | User |
| API-ADM-01 | GET | /api/admin/dashboard | F-ADM-01 | Staff |
| API-ADM-02 | GET | /api/admin/moderation/threads | F-ADM-02 | Staff |
| API-ADM-03 | GET | /api/admin/moderation/comments | F-ADM-02 | Staff |
| API-ADM-04 | PATCH | /api/admin/moderation/threads/{id}/visibility | F-ADM-02 | Staff |
| API-ADM-05 | PATCH | /api/admin/moderation/threads/{id}/status | F-ADM-02 | Staff |
| API-ADM-06 | DELETE | /api/admin/moderation/threads/{id} | F-ADM-02 | Staff |
| API-ADM-07 | PATCH | /api/admin/moderation/comments/{id}/visibility | F-ADM-02 | Staff |
| API-ADM-08 | DELETE | /api/admin/moderation/comments/{id} | F-ADM-02 | Staff |
| API-ADM-09 | GET | /api/admin/moderation/logs | F-ADM-03 | Staff |
| API-ADM-10 | GET | /api/admin/users | F-ADM-04 | Admin |
| API-ADM-11 | GET | /api/admin/users/{id} | F-ADM-04 | Admin |
| API-ADM-12 | PATCH | /api/admin/users/{id}/role | F-ADM-04 | Admin |
| API-ADM-13 | PATCH | /api/admin/users/{id}/enabled | F-ADM-04 | Admin |
| API-SRH-02 | POST | /api/admin/search/reindex | F-SRH-03 | Admin (202 Accepted; 409 nếu đang chạy) |

*`/api/admin/**` yêu cầu ADMIN hoặc MODERATOR; `/api/admin/users/**` và `/api/admin/search/**` chỉ ADMIN. Endpoint `/oauth2/**`, `/login/oauth2/**` chỉ tồn tại khi cấu hình đủ `GOOGLE_CLIENT_ID` và `GOOGLE_CLIENT_SECRET`.*

## WebSocket

| Endpoint | Protocol | Mục đích | Function |
|----------|----------|----------|----------|
| `/ws` | STOMP native (không SockJS) | CONNECT kèm header `Authorization: Bearer <access JWT>`; chỉ SUBSCRIBE `/user/queue/notifications`; SEND bị cấm | F-NOT-03 |

Chi tiết: [../../api/notifications.md](../../api/notifications.md).

## Endpoint hạ tầng

| Path | Mô tả |
|------|--------|
| `/uploads/**` | File avatar tĩnh (cache 365 ngày, immutable) |
| `/actuator/health`, `/actuator/health/**` | Health/liveness/readiness cho K8s; nginx trả 404 cho `/actuator/` từ bên ngoài |
