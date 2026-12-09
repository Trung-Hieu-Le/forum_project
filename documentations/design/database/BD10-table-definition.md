# [BD10] Định nghĩa bảng

| Mục | Nội dung |
|-----|----------|
| Dự án | Forum Project |
| Phiên bản | 2.0 |
| Ngày tạo | 2026-09-29 |
| Nguồn | Flyway migration `V1..V4` + JPA entity |
| Trạng thái | Draft |

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới |
| 1.1 | 2026-10-05 | users: thêm email_verified, email_verification_token, email_verification_expiration, google_id; moderation_logs.target_type đủ giá trị enum |
| 2.0 | 2026-12-08 | Đối chiếu Flyway: kiểu cột `datetime(6)`/`enum`/`bit`, thêm `refresh_tokens` (V2), `outbox_events` (V3), cột `version` (V4); password Argon2id |

---

Kiểu cột theo MySQL 8.4: `VARCHAR` mặc định `varchar(255)`, `BOOLEAN` là `bit`, `DATETIME` là `datetime(6)` (lưu UTC, ánh xạ `Instant`), cột enum là `enum(...)` của MySQL.

## users

| Cột | Kiểu | NULL | Constraint | Mô tả |
|-----|------|------|------------|--------|
| id | BIGINT | N | PK, AI | |
| fullname | VARCHAR | N | | Họ tên hiển thị |
| username | VARCHAR | N | UK | |
| email | VARCHAR | N | UK | |
| password | VARCHAR | N | | Hash Argon2id (hash bcrypt cũ vẫn xác thực được và được nâng cấp lên Argon2id khi đăng nhập thành công) |
| role | ENUM | N | | USER / MODERATOR / ADMIN |
| reset_token | VARCHAR | Y | | SHA-256 hash của reset token (raw chỉ gửi qua email) |
| reset_token_expiration | DATETIME | Y | | Hạn reset token (1h) |
| token_version | BIGINT | N | | Claim `tv` của access JWT; `SessionService.endAll` tăng khi đổi/reset mật khẩu hoặc khóa tài khoản, vô hiệu hóa mọi access token đã phát (đồng thời thu hồi mọi refresh token) |
| enabled | BOOLEAN | N | | Khóa tài khoản |
| deleted_at | DATETIME(6) | Y | | Admin đã xóa: bản ghi được ẩn danh (V8), giữ lại để các FK từ thread/comment/log còn hợp lệ |
| email_verified | BOOLEAN | N | DEFAULT TRUE | Đã xác minh email. User có sẵn được coi là đã xác minh; đăng ký local mới = FALSE khi bật `app.auth.require-email-verification`; Google sign-in / reset password / verify → TRUE |
| email_verification_token | VARCHAR | Y | | SHA-256 hash của verification token |
| email_verification_expiration | DATETIME | Y | | Hạn verification token (24h) |
| google_id | VARCHAR | Y | UK | Google `sub` (liên kết Google sign-in) |
| avatar | VARCHAR | Y | | URL/path |
| phone | VARCHAR | Y | | |
| preferred_language | VARCHAR(5) | N | default en | |
| created_at | DATETIME(6) | N | DEFAULT now | Ngày tham gia (V9; user có sẵn = thời điểm migrate) |
| disabled_by | BIGINT | Y | FK → users | Người khóa: admin, hoặc chính user khi tự disable. NULL khi đang enabled (hoặc disable trước V9) |
| disabled_at | DATETIME(6) | Y | | |
| enable_requested_at | DATETIME(6) | Y | | Lần cuối user xin gỡ disable; NULL = không có yêu cầu chờ |

## topics

| Cột | Kiểu | NULL | Constraint | Mô tả |
|-----|------|------|------------|--------|
| id | BIGINT | N | PK, AI | |
| name | VARCHAR | N | UK | |
| description | TEXT | Y | | |
| icon | VARCHAR | Y | | |
| thread_count | INT | N | | Denormalized counter |
| comment_count | INT | N | | |
| created_at | DATETIME | N | | |
| updated_at | DATETIME | N | | |
| version | BIGINT | N | DEFAULT 0 | Optimistic lock (`@Version`, V4) |

## threads

| Cột | Kiểu | NULL | Constraint | Mô tả |
|-----|------|------|------------|--------|
| id | BIGINT | N | PK, AI | |
| title | VARCHAR(255) | N | | |
| body | LONGTEXT | N | | |
| user_id | BIGINT | N | FK → users | createdBy |
| topic_id | BIGINT | N | FK → topics | |
| status | ENUM | N | | ThreadStatus (ACTIVE / LOCKED / ARCHIVED / DELETED), default ACTIVE |
| visibility | ENUM | N | | Visibility (PUBLIC / PRIVATE), default PUBLIC |
| pinned | BOOLEAN | N | DEFAULT 0 | Ghim (V11). Tối đa 1 bài ghim mỗi topic |
| pin_slot | BIGINT | Y | UK, generated | `if(pinned=1, topic_id, null)` STORED: unique index ép 1 pin/topic ở mức DB (V11) |
| comment_count | BIGINT | N | | |
| view_count | BIGINT | N | | |
| created_at | DATETIME | N | | |
| updated_at | DATETIME | N | | |
| version | BIGINT | N | DEFAULT 0 | Optimistic lock (`@Version`, V4); update counter hàng loạt không đổi `version` |

## comments

| Cột | Kiểu | NULL | Constraint | Mô tả |
|-----|------|------|------------|--------|
| id | BIGINT | N | PK, AI | |
| body | LONGTEXT | N | | |
| thread_id | BIGINT | N | FK → threads | |
| user_id | BIGINT | N | FK → users | |
| parent_comment_id | BIGINT | Y | FK → comments | Reply |
| created_at | DATETIME | N | | |
| updated_at | DATETIME | N | | |
| deleted | BOOLEAN | N | | Soft delete |
| visible | BOOLEAN | N | | Moderation |
| version | BIGINT | N | DEFAULT 0 | Optimistic lock (`@Version`, V4) |

## notifications (trước V9: inbox_notifications)

| Cột | Kiểu | NULL | Constraint | Mô tả |
|-----|------|------|------------|--------|
| id | BIGINT | N | PK, AI | |
| recipient_id | BIGINT | N | FK → users | |
| actor_id | BIGINT | N | FK → users | |
| kind | VARCHAR(40) | N | | NotificationKind (THREAD_COMMENT / COMMENT_REPLY; V9 bỏ enum MySQL để thêm loại mới không cần migration) |
| message | VARCHAR(500) | N | | |
| thread_id | BIGINT | Y | | NULL với thông báo không thuộc thread |
| thread_title | VARCHAR(255) | Y | | |
| comment_id | BIGINT | Y | | |
| is_read | BOOLEAN | N | | |
| created_at | DATETIME | N | | |

**Index:** `idx_notif_recipient_read_created (recipient_id, is_read, created_at)`

## thread_follows (V10)

| Cột | Kiểu | NULL | Constraint | Mô tả |
|-----|------|------|------------|--------|
| follower_id | BIGINT | N | PK, FK → users (cascade) | |
| thread_id | BIGINT | N | PK, FK → threads (cascade) | |
| created_at | DATETIME(6) | N | DEFAULT now | |

**Index:** `idx_thread_follows_thread (thread_id, follower_id)`

## user_follows (V10)

| Cột | Kiểu | NULL | Constraint | Mô tả |
|-----|------|------|------------|--------|
| follower_id | BIGINT | N | PK, FK → users (cascade) | |
| followed_id | BIGINT | N | PK, FK → users (cascade) | |
| created_at | DATETIME(6) | N | DEFAULT now | |

**Index:** `idx_user_follows_followed (followed_id, follower_id)`

## moderation_logs

| Cột | Kiểu | NULL | Constraint | Mô tả |
|-----|------|------|------------|--------|
| id | BIGINT | N | PK, AI | |
| actor_id | BIGINT | N | FK → users | |
| action | ENUM | N | | ModerationAction: HIDE_THREAD, SHOW_THREAD, DELETE_THREAD, LOCK_THREAD, UNLOCK_THREAD, ARCHIVE_THREAD, HIDE_COMMENT, SHOW_COMMENT, DELETE_COMMENT, CREATE_TOPIC, UPDATE_TOPIC, DELETE_TOPIC, CHANGE_USER_ROLE, DISABLE_USER, ENABLE_USER, UPDATE_USER, DELETE_USER |
| target_type | ENUM | N | | THREAD / COMMENT / TOPIC / USER |
| target_id | BIGINT | N | | |
| reason | VARCHAR(500) | Y | | |
| created_at | DATETIME | N | | |

## refresh_tokens

Migration V2. Lưu refresh token opaque (chỉ lưu hash).

| Cột | Kiểu | NULL | Constraint | Mô tả |
|-----|------|------|------------|--------|
| id | BIGINT | N | PK, AI | |
| user_id | BIGINT | N | FK → users, ON DELETE CASCADE | |
| token_hash | VARCHAR(64) | N | UK | SHA-256 (hex) của token ngẫu nhiên 32 byte; token thô chỉ nằm trong cookie `forum_refresh` |
| family_id | VARCHAR(36) | N | | UUID của chuỗi xoay vòng (một lần đăng nhập = một family) |
| status | ENUM | N | | RefreshTokenStatus: ACTIVE / ROTATED / REVOKED. Dùng lại token ROTATED/REVOKED → thu hồi cả family |
| expires_at | DATETIME | N | | Hạn token |
| created_at | DATETIME | N | | |

**Index:** `idx_refresh_tokens_family (family_id)`, `idx_refresh_tokens_user (user_id)`, `idx_refresh_tokens_expires (expires_at)`

## outbox_events

Migration V3. Transactional outbox: event ghi cùng transaction với thay đổi nghiệp vụ, `OutboxRelay` gửi sang Kafka.

| Cột | Kiểu | NULL | Constraint | Mô tả |
|-----|------|------|------------|--------|
| id | BIGINT | N | PK, AI | |
| topic | VARCHAR(100) | N | | Kafka topic đích |
| event_key | VARCHAR(100) | N | | Message key (giữ thứ tự theo entity) |
| event_type | VARCHAR(200) | N | | Tên class event (vd `ThreadEvent`, `CommentEvent`) |
| payload | TEXT | N | | JSON của event |
| status | ENUM | N | | OutboxStatus: PENDING / SENT / FAILED |
| attempts | INT | N | | Số lần gửi thất bại; gửi lại sau `min(300, 2^attempts)` giây, chuyển FAILED sau 10 lần |
| next_attempt_at | DATETIME | N | | Thời điểm được phép gửi tiếp |
| created_at | DATETIME | N | | |
| sent_at | DATETIME | Y | | |
| last_error | VARCHAR(500) | Y | | |

**Index:** `idx_outbox_pending (status, next_attempt_at, id)`
