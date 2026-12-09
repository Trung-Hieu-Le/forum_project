# [SRS] Software Requirements Specification — Forum Project

| Mục | Nội dung |
|-----|----------|
| Dự án | Forum Project |
| Phiên bản | 2.0 |
| Ngày tạo | 2026-09-29 |
| Trạng thái | Draft (as-built) |

## Lịch sử thay đổi

| Phiên bản | Ngày | Người thực hiện | Nội dung thay đổi |
|-----------|------|-----------------|-------------------|
| 1.0 | 2026-09-29 | — | Khôi phục SRS từ hệ thống đã triển khai |
| 2.0 | 2026-12-08 | — | Viết lại theo code hiện tại: access/refresh token, Google Authorization Code + PKCE, Argon2id, outbox, Flyway, reindex theo yêu cầu (F-SRH-03) |

---

## 1. Giới thiệu

### 1.1 Mục đích tài liệu

Mô tả yêu cầu phần mềm cho **ứng dụng diễn đàn web** (monorepo Spring Boot + Vue 3). SRS làm căn cứ traceability cho BD/DD trong [design/](./README.md).

### 1.2 Phạm vi hệ thống

**Trong phạm vi (đã implement):**

- Đăng ký (xác minh email), đăng nhập username/password hoặc Google, quên/đổi mật khẩu; phiên đăng nhập gồm access JWT ngắn hạn + refresh token xoay vòng (cookie HttpOnly)
- Feed trang chủ, danh sách thread, chi tiết thread, comment (kể cả reply)
- Danh sách topic (chọn khi tạo thread); API lọc thread theo topic
- Tìm kiếm full-text (Elasticsearch)
- Thông báo inbox + push realtime (Kafka + WebSocket STOMP)
- Cài đặt hồ sơ, ngôn ngữ, avatar
- Admin: dashboard, moderation, quản lý topic, quản lý user (ADMIN)
- i18n en / vi / ja

**Ngoài phạm vi:**

- Ứng dụng mobile native
- Thanh toán, quảng cáo
- Hạ tầng mail: email reset password / xác minh email chỉ gửi thật khi cấu hình SMTP (`spring.mail.host`); nếu không chỉ ghi log
- Tối ưu hiệu năng chuyên sâu / load test (chưa thực hiện)

### 1.3 Định nghĩa & từ viết tắt

Xem [glossary.md](./glossary.md).

### 1.4 Tài liệu tham chiếu

| # | Tài liệu | Ghi chú |
|---|----------|---------|
| 1 | [../architecture.md](../architecture.md) | Kiến trúc runtime |
| 2 | [../api/README.md](../api/README.md) | API markdown |
| 3 | [../user-guide.md](../user-guide.md) | Hướng dẫn sử dụng |
| 4 | [../deployment.md](../deployment.md) | Triển khai |
| 5 | IEEE 830 (tham khảo cấu trúc SRS) | — |

### 1.5 Tổng quan tài liệu

Mục 2 — bối cảnh; 3 — giao diện ngoài; 4 — chức năng; 5 — phi chức năng; 6 — phụ lục.

---

## 2. Mô tả tổng quan hệ thống

### 2.1 Bối cảnh

Người dùng cần thảo luận theo chủ đề, theo dõi phản hồi và tìm nội dung cũ. Hệ thống cung cấp web SPA, API REST, tìm kiếm và thông báo realtime.

### 2.2 Kiến trúc tổng quan

```mermaid
graph TB
    Browser[Browser]
    Nginx[Nginx host :8888]
    SPA[Vue3 SPA]
    API[Spring Boot :8080]
    MySQL[(MySQL)]
    Redis[(Redis)]
    ES[(Elasticsearch)]
    Kafka[Kafka]

    Browser --> Nginx
    Nginx --> SPA
    Nginx -->|"/api /ws /uploads /oauth2"| API
    API --> MySQL
    API --> Redis
    API --> ES
    API --> Kafka
    Kafka --> API
```

*Ghi chú: Kafka consumer và outbox relay chạy trong cùng backend (notification, search index).*

### 2.3 Người dùng & vai trò

| Vai trò | Mô tả |
|---------|--------|
| Guest | Chỉ auth screens (login/register/forgot/reset/verify email/resend verification, Google callback) |
| USER | Thread/comment/settings/search/notifications |
| MODERATOR | USER + admin moderation/topics/dashboard |
| ADMIN | MODERATOR + quản lý user |

| Chức năng | USER | MODERATOR | ADMIN |
|-----------|:----:|:---------:|:-----:|
| CRUD thread/comment của mình | ✓ | ✓ | ✓ |
| Moderation queue | | ✓ | ✓ |
| Admin topics | | ✓ | ✓ |
| User management | | | ✓ |

### 2.4 Giả định & ràng buộc

- Trình duyệt hiện đại (ES module)
- Docker Compose cho môi trường dev/full stack
- Schema MySQL do Flyway (`db/migration/V1..V4`), Hibernate `ddl-auto=validate`
- `JWT_SECRET` (≥ 32 byte, không phải placeholder) và `REDIS_PASSWORD` cấu hình qua env, không có default trong Docker
- Google sign-in bật khi có cả `GOOGLE_CLIENT_ID` và `GOOGLE_CLIENT_SECRET`; xác minh email bật mặc định (`app.auth.require-email-verification=true`)
- Mọi thời điểm lưu/trả dạng `Instant` (UTC)

---

## 3. Yêu cầu giao diện ngoài

### 3.1 Giao diện người dùng

Web responsive; route map tại [functions/BD05-screen-transition.md](./functions/BD05-screen-transition.md).

### 3.2 Giao diện phần cứng

Không yêu cầu phần cứng đặc biệt (client PC/mobile browser).

### 3.3 Giao diện phần mềm

| Hệ thống | Giao thức | Mục đích |
|----------|-----------|----------|
| MySQL | JDBC | Persistence |
| Redis | Redis protocol | Cache |
| Elasticsearch | HTTP | Search index |
| Kafka | Kafka protocol | Events |
| Client | HTTPS REST + WSS STOMP | UI |
| Google OAuth2 / OpenID Connect | HTTPS | Google sign-in (Authorization Code + PKCE, backend đổi code lấy ID token) |
| SMTP (tùy chọn) | SMTP | Gửi email reset password / xác minh email |

Chi tiết API: [integration/BD12-api-design.md](./integration/BD12-api-design.md).

### 3.4 Giao diện truyền thông

HTTPS (TLS do reverse proxy); WebSocket STOMP native (không SockJS) cho notification.

---

## 4. Yêu cầu chức năng

### 4.1 Auth (F-AUTH)

| ID | Mô tả | Ưu tiên |
|----|--------|---------|
| F-AUTH-01 | Đăng nhập username/password, nhận access token (JSON) + refresh cookie (từ chối 403 nếu email chưa xác minh) | Must |
| F-AUTH-02 | Đăng ký tài khoản USER, gửi email xác minh | Must |
| F-AUTH-03 | Quên mật khẩu (token reset) | Must |
| F-AUTH-04 | Đặt lại mật khẩu bằng token (đồng thời xác minh email) | Must |
| F-AUTH-05 | Đổi mật khẩu khi đã đăng nhập | Must |
| F-AUTH-06 | Lấy thông tin user hiện tại (`/me`) | Must |
| F-AUTH-07 | Refresh (xoay vòng refresh cookie) / logout (thu hồi family) | Must |
| F-AUTH-08 | Cập nhật profile (fullname, phone) | Must |
| F-AUTH-09 | Xác minh email bằng link token (hạn 24h) | Must |
| F-AUTH-10 | Gửi lại email xác minh | Must |
| F-AUTH-11 | Đăng nhập bằng Google (Authorization Code + PKCE; liên kết theo email đã xác minh hoặc tạo user mới) | Should |
| F-AUTH-12 | Cấu hình auth công khai `GET /api/auth/config` (`googleEnabled`, `emailVerificationRequired`) | Should |

BD: [functions/01-auth/](./functions/01-auth/BD03-functions.md)

### 4.2 Home & feed (F-HOME)

| ID | Mô tả |
|----|--------|
| F-HOME-01 | Feed trang chủ (thread mới, infinite scroll, sort) |
| F-HOME-02 | Danh sách thread (`/threads`) |
| F-HOME-03 | Thread theo user (chỉ API) |

BD: [functions/02-home-thread-feed.md](./functions/02-home-thread-feed.md)

### 4.3 Thread & comment (F-THR, F-CMT)

| ID | Mô tả |
|----|--------|
| F-THR-01 | Xem chi tiết thread |
| F-THR-02 | Tạo / sửa / xóa thread (owner hoặc staff) |
| F-THR-03 | Đổi visibility thread |
| F-CMT-01 | Liệt kê comment (pagination, top-level) |
| F-CMT-02 | Tạo comment / reply |
| F-CMT-03 | Sửa / xóa comment (owner hoặc staff) |
| F-CMT-04 | Ẩn/hiện comment (owner hoặc staff) |

BD: [functions/03-thread-comment.md](./functions/03-thread-comment.md)

### 4.4 Topics (F-TOP)

| ID | Mô tả |
|----|--------|
| F-TOP-01 | Danh sách topic (yêu cầu đăng nhập) |
| F-TOP-02 | Chi tiết topic + thread trong topic (chỉ API) |
| F-TOP-03 | Admin CRUD topic |

BD: [functions/04-topics.md](./functions/04-topics.md)

### 4.5 Search (F-SRH)

| ID | Mô tả |
|----|--------|
| F-SRH-01 | Tìm thread/comment trong ES, lọc type |
| F-SRH-02 | Index async qua Kafka khi tạo/sửa/ẩn/hiện/xóa nội dung |
| F-SRH-03 | Reindex theo yêu cầu: `POST /api/admin/search/reindex` (ADMIN, 202 hoặc 409 nếu đang chạy) |

BD: [functions/05-search.md](./functions/05-search.md)

### 4.6 Notifications (F-NOT)

| ID | Mô tả |
|----|--------|
| F-NOT-01 | Inbox REST (list, unread count, mark read) |
| F-NOT-02 | Tạo notification khi có comment mới: comment gốc → chủ thread, reply → tác giả comment cha (Kafka) |
| F-NOT-03 | Push STOMP tới user đang online |
| F-NOT-04 | Thông báo `ENABLE_REQUEST` tới admin khi user bị vô hiệu hóa xin gỡ (event Spring nội bộ, không qua Kafka) |
| F-NOT-05 | Thông báo `FOLLOWED_THREAD_COMMENT` / `FOLLOWED_USER_POST` cho người follow thread / user (Kafka, gửi theo lô 500, tối đa 1 thông báo cho mỗi comment) |

BD: [functions/06-notifications.md](./functions/06-notifications.md)

### 4.7 Settings (F-SET)

| ID | Mô tả |
|----|--------|
| F-SET-01 | Xem/cập nhật settings user (`GET/PUT /api/settings`: ngôn ngữ ưa thích) |
| F-SET-02 | Đổi ngôn ngữ ưa thích (selector trên header, lưu qua `PUT /api/settings`) |
| F-SET-03 | Upload avatar |

BD: [functions/07-settings.md](./functions/07-settings.md)

### 4.8 Admin (F-ADM)

| ID | Mô tả |
|----|--------|
| F-ADM-01 | Dashboard thống kê |
| F-ADM-02 | Moderation threads/comments |
| F-ADM-03 | Audit moderation_logs |
| F-ADM-04 | Quản lý user (tìm kiếm, xem, role, enabled) — ADMIN only; ADMIN không thể bị hạ quyền, disable hay xóa |
| F-ADM-05 | Ghim / bỏ ghim thread (`PATCH /api/admin/moderation/threads/{id}/pin`): tối đa 1 bài ghim mỗi topic, ADMIN + MODERATOR |

### 4.9 Tài khoản, hồ sơ, follow (F-ACC, F-USR, F-FOL)

| ID | Mô tả |
|----|--------|
| F-ACC-01 | Tài khoản disabled vẫn đăng nhập và đọc được nhưng mọi thao tác ghi bị 403 `account.disabled` (trừ logout, refresh, enable, enable-request); chỉ tài khoản đã xóa không đăng nhập được |
| F-ACC-02 | Tự disable / tự enable (`/api/me/disable`, `/api/me/enable`); bị admin disable chỉ có thể gửi yêu cầu gỡ `POST /api/me/enable-request` (tối đa 1 lần / 24h) |
| F-USR-01 | Hồ sơ công khai `GET /api/users/{id}` (cần đăng nhập, không lộ email/phone) và `GET /api/users/{id}/comments`; user disabled/xóa chỉ hiện banner |
| F-FOL-01 | Follow / unfollow thread và user (idempotent), danh sách `/api/me/follows/threads|users`, trang `/following` |

BD: [functions/09-account-profile-follow.md](./functions/09-account-profile-follow.md)

BD: [functions/08-admin.md](./functions/08-admin.md)

---

## 5. Yêu cầu phi chức năng

| ID | Mô tả | Metric / ghi chú |
|----|--------|------------------|
| NFR-PERF-01 | Feed/thread detail có cache Redis | TTL theo cấu hình cache |
| NFR-PERF-02 | Search p95 | Mục tiêu vận hành &lt; 2s (ES query) — đo tại STG |
| NFR-SEC-01 | Mật khẩu Argon2id (bcrypt cũ được nâng cấp khi đăng nhập), access JWT HS256 15 phút, refresh token opaque xoay vòng | Không lưu plaintext; refresh/reset/verification token chỉ lưu SHA-256 |
| NFR-SEC-02 | Phân quyền `@PreAuthorize` / route guard | MODERATOR vs ADMIN |
| NFR-AVL-01 | API stateless (access JWT; refresh token lưu DB) | Scale horizontal backend |
| NFR-REL-01 | Event qua transactional outbox → Kafka, at-least-once, consumer idempotent, lỗi quá retry vào DLT | [BD13](./integration/BD13-batch-design.md) |
| NFR-I18N-01 | UI 3 locale; API message theo Accept-Language | en, vi, ja |
| NFR-OPS-01 | Triển khai Docker/K8s sample | [../deployment.md](../deployment.md) |

Chi tiết: [nonfunctional/BD14-nonfunctional.md](./nonfunctional/BD14-nonfunctional.md), [BD15-security.md](./nonfunctional/BD15-security.md).

---

## 6. Phụ lục

### 6.1 Traceability

Ma trận tóm tắt: [README.md](./README.md#ma-trận-traceability-tóm-tắt).

### 6.2 Hạng mục chưa thực hiện

Load test và tuning hiệu năng chuyên sâu — ghi nhận trong [project-management/BD17-issue-management.md](./project-management/BD17-issue-management.md).
