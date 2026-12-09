# [BD02] Tài liệu kiến trúc phần mềm

| Mục | Nội dung |
|-----|----------|
| Dự án | Forum Project |
| Phiên bản | 2.0 |
| Ngày tạo | 2026-09-29 |
| Trạng thái | Draft |

## Traceability

- SRS: §2, §3.3
- BD01: [BD01-system-architecture.md](./BD01-system-architecture.md)

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới |
| 2.0 | 2026-12-08 | Viết lại: package-by-feature, `shared`, outbox, refresh token, Google Code + PKCE, cấu trúc frontend theo `features/` |

---

## 1. Backend — package-by-feature

Gốc `com.forum`. Mỗi feature gom controller, service, repository, entity và DTO (record) vào một package; service là class cụ thể (chỉ giữ interface khi có nhiều implementation, ví dụ `EmailVerificationNotifier`, `PasswordResetNotifier`).

```mermaid
graph TB
    subgraph Features
        AUTH[auth]
        USER[user]
        TOPIC[topic]
        THREAD[thread]
        COMMENT[comment]
        NOTI[notification]
        SEARCH[search]
        MOD[moderation]
        ADMIN[admin]
    end
    subgraph Shared["shared (leaf)"]
        CFG[config]
        ERR[error]
        EVT[event]
        SEC[security]
        WEB[web]
        UTIL[util / i18n]
    end
    Features --> Shared
```

| Package | Nội dung chính |
|---------|----------------|
| `auth` | `AuthController`, `AuthService`, `SessionService`, `RefreshTokenService`, `RefreshCookie`, `OriginGuard`, `JwtUtil`, `JwtAuthenticationFilter`, `SecurityConfig`, `GoogleOAuthConfig`, `GoogleLoginHandler`, `GoogleAuthService`, `EmailVerificationService`, notifier (Mail/Logging/Unconfigured), `CommonPasswordValidator` |
| `user` | `User`, `UserService`, `SettingController/Service`, `FileController`, `FileUploadService` (avatar), `HomeController` |
| `topic` | `Topic`, `TopicController`, `TopicService` |
| `thread` | `ForumThread`, `ThreadController`, `TopicThreadController`, `ThreadService` (ghi), `ThreadQueryService` (đọc), `ThreadPolicy`, `ThreadStatus`, `Visibility` |
| `comment` | `Comment`, `CommentController`, `CommentService` |
| `notification` | `Notification`, `NotificationController/Service`, `NotificationEventListener`, `websocket/` (`WebSocketConfig`, `JwtChannelInterceptor`, `StompSessions`) |
| `search` | `SearchDocument`, `SearchService` (truy vấn), `SearchIndexer` (ghi chỉ mục), `SearchController`, `SearchAdminController`, `SearchReindexer`, `SearchIndexListener` |
| `moderation` | `ModerationLog`, `ModerationLogService`, `ModerationAction`, `ModerationTargetType` |
| `admin` | `AdminController`, `AdminUserController`, `AdminModerationController`, `AdminTopicController`, các `Admin*Service`, `StatisticsService` |
| `bootstrap` | `DataInitializer` (seed theo profile) |
| `shared/config` | `AppProperties` (`@ConfigurationProperties` record), `KafkaConfig`, `RedisConfig`, `LocaleConfig`, `WebConfig`, `OpenApiConfig` |
| `shared/error` | `DomainException` (+ `AuthException`, `ForbiddenException`, `ValidationException`, `ResourceNotFoundException`, `DuplicateResourceException`, `InvalidTokenException`), `GlobalExceptionHandler`, `ProblemWriter` |
| `shared/event` | `EventPublisher`, `OutboxEvent`, `OutboxRelay`, `ThreadEvent`, `CommentEvent`, `UserSessionsEnded` |
| `shared/web` | `ApiResponse`, `PageResponse`, `PageableFactory`, `RateLimitingInterceptor` |
| `shared/security`, `shared/util`, `shared/i18n` | `SecurityUtils`, `CustomUserDetails`, `HtmlSanitizer`, `MessageUtil` |

Ràng buộc kiến trúc kiểm bằng ArchUnit (`ArchitectureTest`): `shared` không phụ thuộc feature; các feature không tạo cycle; controller không dùng repository trực tiếp.

**Cấu hình backend:** một file `application.yml` (mọi giá trị đọc env với default: `JWT_*`, `APP_*`, `MYSQL_*`, `GOOGLE_*`, `CORS_ALLOWED_ORIGINS`, …); hai document profile ở cuối file: `dev` (chạy native, `refresh-cookie-secure=false`, log DEBUG) và `docker` (hostname container `elasticsearch`/`kafka`/`redis`, log ra `/app/logs`). Schema do Flyway (`db/migration/V1..V4`), Hibernate `ddl-auto=validate`. Trong Docker, mọi biến không comment trong `docker/.env` được nạp vào container backend (`env_file`) và bind vào Spring (relaxed binding).

## 2. Frontend — features + shared

```
frontend/src/
├── app/        main.js, App.vue, router/(index.js, routes.js, guards.js), plugins/pinia.js, pages/ErrorPage.vue
├── layouts/    DefaultLayout, AuthLayout, AdminLayout, SettingsLayout   (parent route, luôn mounted)
├── features/   auth | threads | comments | topics | search | notifications | settings | admin
│                 mỗi feature: api.js (gọi HTTP), store.js (Pinia), components/, pages/*Page.vue
├── shared/     api/(http.js, session.js, refreshCoordinator.js, wsClient.js, errors.js)
│               composables/ ui/ utils/ constants/ i18n/(index.js, locales/{en,vi,ja}.json)
└── assets/styles/base.css
```

| Layer | Vị trí | Trách nhiệm |
|-------|--------|-------------|
| Page | `features/*/pages/*Page.vue` | Màn hình; **không** gọi `api` trực tiếp, chỉ qua store |
| Component | `features/*/components`, `shared/ui` | UI tái sử dụng (`<script setup>`, tên ≥ 2 từ) |
| Store | `features/*/store.js` | Pinia: `auth`, `thread`, `comment`, `topic`, `inbox`, `setting`, `admin`, `search`; chỉ store gọi `api.js` |
| API | `features/*/api.js`, `shared/api/http.js` | Axios (`/api` hoặc `VITE_API_BASE_URL`), gắn `Authorization` + `Accept-Language`, single-flight refresh |
| Router | `app/router` | Route + guard (`guest`, `requiresAuth`, `requiresStaff`, `requiresAdmin`) |
| i18n | `shared/i18n` | vue-i18n (en bundled, vi/ja lazy-load); `useLocale()` là nơi duy nhất đổi ngôn ngữ |

Logout / mất session gọi `resetAllStores` (Pinia plugin `sessionResetPlugin`) để `$reset` mọi store. Test: Vitest + Vue Test Utils (`npm test`), Playwright E2E (`npm run e2e`).

## 3. Quyết định kiến trúc (ADR tóm tắt)

| Quyết định | Lý do |
|------------|--------|
| Access JWT ngắn hạn (15 phút, HS256) giữ trong memory của SPA | Giảm tác hại XSS; không lưu `localStorage` |
| Refresh token opaque, xoay vòng, lưu hash, cookie HttpOnly `forum_refresh` | Phát hiện đánh cắp (reuse → thu hồi cả family); logout một thiết bị không ảnh hưởng thiết bị khác |
| Argon2id mặc định, bcrypt cũ vẫn verify và tự nâng cấp | Chuẩn hash hiện tại, không bắt user đổi mật khẩu |
| Google: Authorization Code + PKCE xử lý ở backend (`oauth2Login`) | Không có token trên URL; Spring kiểm `state`, `nonce`, PKCE, chữ ký/`iss`/`aud`/`exp` của ID token |
| Transactional outbox → Kafka | Event ghi cùng transaction với thay đổi dữ liệu; relay retry có backoff; consumer retry + DLT |
| Flyway + `ddl-auto=validate` | Schema có phiên bản, không để Hibernate tự sửa |
| Redis cache feed/detail/topics/unread | Giảm tải MySQL cho read-heavy |
| Elasticsearch | Full-text thay vì LIKE MySQL; reindex theo yêu cầu (admin) |
| ProblemDetail (RFC 9457) cho mọi lỗi | Một dạng lỗi duy nhất, có `message` và `errors` cho frontend |
| Layout là parent route | Layout và WebSocket không remount mỗi lần chuyển trang |
| Notifier chọn theo `spring.mail.host` | Dev không cần SMTP (link ghi log), production gửi mail thật |

## 4. Luồng dữ liệu chính

### 4.1 Đọc feed

Browser → Nginx → `GET /api/threads` → `ThreadQueryService` (cache Redis `threadFeed`) → MySQL → `ApiResponse{data: PageResponse}`.

### 4.2 Tạo comment + notification

Browser → `POST /api/threads/{id}/comments` → `CommentService` ghi comment + `outbox_events` trong cùng transaction → commit → `OutboxRelay` gửi Kafka (`forum.comment-events`) → `NotificationEventListener` tạo inbox + push STOMP `/user/queue/notifications`; `SearchIndexListener` cập nhật Elasticsearch.

### 4.3 Đăng ký + email verification

Browser → `POST /api/auth/register` → user `emailVerified=false` (khi `APP_REQUIRE_EMAIL_VERIFICATION=true`) → token SHA-256 lưu DB (hạn 24h) → Mail/Logging notifier gửi link `/verify-email?token=…` → `POST /api/auth/verify-email` → cho phép login.

### 4.4 Đăng nhập, refresh, logout

`POST /api/auth/login` → body `{token, user}` + `Set-Cookie: forum_refresh` (HttpOnly, SameSite=Strict, Path `/api/auth`). SPA giữ `token` trong memory; khi 401 hoặc sau reload gọi `POST /api/auth/refresh` (cookie) để xoay token và lấy access token mới. `POST /api/auth/logout` thu hồi family của cookie, xoá cookie và đóng WebSocket của user.

### 4.5 Google sign-in

Browser → `GET /oauth2/authorization/google` → Google → `GET /login/oauth2/code/google` → `GoogleLoginHandler` tìm/tạo user, phát refresh cookie, redirect `{APP_FRONTEND_URL}/auth/callback` (hoặc `/login?error=<key>`) → `AuthCallbackPage` gọi `/api/auth/refresh` lấy access token vào memory.

Chi tiết DD: từng module trong [functions/](./functions/).
