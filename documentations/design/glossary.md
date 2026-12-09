# Glossary — Forum Project

| Mục | Nội dung |
|-----|----------|
| Dự án | Forum Project |
| Phiên bản | 2.0 |
| Ngày tạo | 2026-09-29 |
| Trạng thái | Draft |

## Lịch sử thay đổi

| Phiên bản | Ngày | Người thực hiện | Nội dung thay đổi |
|-----------|------|-----------------|-------------------|
| 1.0 | 2026-09-29 | — | Tạo mới |
| 2.0 | 2026-12-08 | — | Đồng bộ thuật ngữ auth (refresh token, PKCE, Argon2id), outbox, ProblemDetail; sửa enum |

## Thuật ngữ nghiệp vụ (Vi ↔ Ja)

| Tiếng Việt | 日本語 | English |
|------------|--------|---------|
| Diễn đàn | フォーラム | Forum |
| Chủ đề | トピック | Topic |
| Bài viết / luồng | スレッド | Thread |
| Bình luận | コメント | Comment |
| Thông báo hộp thư | 受信箱通知 | Inbox notification |
| Kiểm duyệt | モデレーション | Moderation |
| Hiển thị / ẩn | 表示 / 非表示 | Visibility |
| Người dùng | ユーザー | User |
| Quản trị viên | 管理者 | Admin |
| Kiểm duyệt viên | モデレーター | Moderator |
| Xác minh email | メール認証 | Email verification |

## Thuật ngữ kỹ thuật

| Thuật ngữ | Giải thích |
|-----------|------------|
| Access token | JWT HS256 ngắn hạn (mặc định 15 phút) có `iss`, `aud`, `jti`, `exp`, claim `tv` (= `users.token_version`); SPA giữ trong memory |
| Refresh token | Chuỗi ngẫu nhiên opaque (32 byte, base64url); DB chỉ lưu SHA-256; gửi qua cookie HttpOnly `forum_refresh`; xoay vòng mỗi lần dùng |
| Token family | Chuỗi refresh token cùng một lần đăng nhập (`family_id`); dùng lại token đã `ROTATED` → thu hồi cả family |
| `token_version` | Số nguyên trên `users`; tăng khi đổi/reset mật khẩu hoặc khoá tài khoản để vô hiệu mọi access token |
| PKCE | Proof Key for Code Exchange — bảo vệ Authorization Code flow; Spring Security tự xử lý cùng `state`, `nonce` |
| OIDC / ID token | OpenID Connect; ID token do Google cấp, Spring kiểm chữ ký, `iss`, `aud`, `exp` |
| Argon2id | Thuật toán hash mật khẩu mặc định (`DelegatingPasswordEncoder`); hash bcrypt cũ vẫn verify và được hash lại khi đăng nhập đúng |
| ProblemDetail | Dạng lỗi RFC 9457 (`application/problem+json`) kèm `message` và `errors` |
| `PageResponse` | Dạng trang kết quả `{content, number, size, totalElements, totalPages, first, last}` |
| Outbox | Bảng `outbox_events`: event ghi cùng transaction với thay đổi, `OutboxRelay` gửi Kafka sau đó (at-least-once) |
| DLT | Dead-letter topic `<topic>.DLT` nhận record consumer xử lý lỗi sau 3 lần retry |
| STOMP | Giao thức messaging trên WebSocket native |
| SPA | Single Page Application (Vue 3) |
| ES | Elasticsearch — full-text search |
| FR / NFR | Functional / Non-functional requirement |
| SCR | Screen ID trong BD04 |
| As-built | Mô tả đúng hệ thống đã triển khai |
| Verification token | Token ngẫu nhiên trong link `/verify-email?token=`; DB chỉ lưu SHA-256, hạn 24h |
| Flyway | Công cụ migration; script `backend/src/main/resources/db/migration/V*.sql` |

## Enum hệ thống

| Enum | Giá trị | Dùng tại |
|------|---------|----------|
| UserRole | USER, MODERATOR, ADMIN | users.role |
| ThreadStatus | ACTIVE, LOCKED, ARCHIVED, DELETED (`LISTED` = ACTIVE + LOCKED) | threads.status |
| Visibility | PUBLIC, PRIVATE | threads.visibility |
| NotificationKind | THREAD_COMMENT, COMMENT_REPLY, ENABLE_REQUEST, FOLLOWED_THREAD_COMMENT, FOLLOWED_USER_POST | notifications.kind |
| RefreshTokenStatus | ACTIVE, ROTATED, REVOKED | refresh_tokens.status |
| OutboxStatus | PENDING, SENT, FAILED | outbox_events.status |
| ModerationAction | HIDE/SHOW/DELETE/LOCK/UNLOCK/ARCHIVE_THREAD, HIDE/SHOW/DELETE_COMMENT, CREATE/UPDATE/DELETE_TOPIC, CHANGE_USER_ROLE, DISABLE_USER, ENABLE_USER, UPDATE_USER, DELETE_USER, PIN_THREAD, UNPIN_THREAD | moderation_logs.action |
| ModerationTargetType | THREAD, COMMENT, TOPIC, USER | moderation_logs.target_type |

(Xem mã: `com.forum.thread.ThreadStatus`, `com.forum.user.UserRole`, `com.forum.moderation.*`, …)
