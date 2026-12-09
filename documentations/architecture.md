# Architecture — Forum Project

## Tổng quan

Monorepo gồm backend (Spring Boot 4.1, Java 25), frontend (Vue 3.5 + JavaScript, Vite, Pinia 3) và bộ Docker. Toàn bộ stack chạy bằng Docker Compose: MySQL 8.4, Elasticsearch 9.4, Kafka 4.1, Redis 7, backend, frontend và nginx làm reverse proxy. Máy host chỉ cần Docker để build, test và chạy ([Build và test chỉ bằng Docker](#build-và-test-chỉ-bằng-docker)).

Khi chạy bằng Docker, trình duyệt chỉ nói chuyện với nginx (host `8888`, container `8080`) nên frontend, API, WebSocket và OAuth callback luôn cùng một origin. Cổng `5173` chỉ có khi chạy Vite native (`npm run dev`).

## Kiến trúc tổng thể

```
Browser ──► nginx (host :8888 → container :8080)
              ├── /                          → frontend (nginx-unprivileged, static SPA)
              ├── /api  /oauth2  /login/oauth2 → backend :8080
              ├── /ws                        → backend :8080 (WebSocket STOMP)
              ├── /uploads                   → backend :8080 (avatar)
              └── /actuator/                 → 404 (chỉ dùng trong mạng nội bộ)

backend ──► MySQL :3306          (dữ liệu chính, Flyway)
        ──► Redis :6379          (cache, có password)
        ──► Elasticsearch :9200  (full-text search)
        ──► Kafka :9092          (event; không publish ra host)
```

Cổng publish ra host (compose): chỉ nginx mở ra mọi interface (`NGINX_HTTP_PORT`, mặc định `8888`). MySQL (`3316`), Elasticsearch (`9200`) và Redis (`6379`) chỉ bind `127.0.0.1`. Backend, frontend và Kafka không publish cổng nào. Chi tiết: [`docker/README.md`](../docker/README.md), [`docker/CONFIG.md`](../docker/CONFIG.md), [`deployment.md`](./deployment.md).

## Backend — package-by-feature

Gói gốc `com.forum`, chia theo tính năng; mỗi feature giữ controller, service, repository, entity và DTO của chính nó.

| Package | Nội dung chính |
|---------|----------------|
| `auth` | `AuthController`, `AuthService`, `SessionService`, `RefreshTokenService`, `RefreshCookie`, `OriginGuard`, `JwtUtil`, `JwtAuthenticationFilter`, `SecurityConfig`, Google (`GoogleOAuthConfig`, `GoogleLoginHandler`, `GoogleAuthService`), email verification, password reset, `NotCommonPassword` |
| `user` | `User`, `UserService`, `AccountService` + `AccountController` (`/api/me`: disable/enable/enable-request), `UserFollow*` (follow user), `SettingController` (`/api/settings`), `FileController` (`/api/files/avatar`), `FileUploadService`, `HomeController` |
| `profile` | `ProfileController` (`/api/users/{id}`, `/{id}/comments`), `ProfileService`, `ProfileResponse` |
| `topic` | `Topic`, `TopicController`, `TopicService` |
| `thread` | `ForumThread`, `ThreadController`, `TopicThreadController`, `ThreadService` (ghi), `ThreadQueryService` (đọc: feed, chi tiết, tìm kiếm), `ThreadPolicy`, `ThreadStatus`, `Visibility`, `ThreadFollow*` (follow thread, `/api/threads/{id}/follow`), pin (`ThreadService.setPinned`) |
| `comment` | `Comment`, `CommentController`, `CommentService` |
| `notification` | `Notification`, `NotificationController`, `NotificationService`, `NotificationEventListener`, `websocket/` (`WebSocketConfig`, `JwtChannelInterceptor`, `StompSessions`) |
| `search` | `SearchDocument`, `SearchController`, `SearchService` (truy vấn), `SearchIndexer` (ghi chỉ mục, reindex), `SearchIndexListener`, `SearchReindexer`, `SearchAdminController` |
| `moderation` | `ModerationLog`, `ModerationLogService`, `ModerationAction`, `ModerationTargetType` |
| `admin` | `AdminController`, `AdminUserController`, `AdminModerationController`, `AdminTopicController` và service tương ứng, `StatisticsService` |
| `bootstrap` | `DataInitializer` (seed topic, seed tài khoản theo profile) |
| `shared` | `config` (`AppProperties`, `KafkaConfig`, `RedisConfig`, `WebConfig`, `LocaleConfig`, `OpenApiConfig`), `error` (`GlobalExceptionHandler`, `ProblemWriter`, `DomainException` và các lớp con), `event` (outbox), `security` (`SecurityUtils`, `CustomUserDetails`), `web` (`ApiResponse`, `PageResponse`, `PageableFactory`, `RateLimitingInterceptor`), `util` (`HtmlSanitizer`, `UrlValidator`), `i18n` (`MessageUtil`) |

Quy ước:

- Class nội bộ của feature (controller, service, listener, config...) để **package-private**; chỉ entity, DTO, enum và những service/repository mà feature khác thật sự gọi (`ThreadService`, `ThreadPolicy`, `UserRepository`...) là `public`.
- Phụ thuộc chéo feature đi qua abstraction khi cần: `ThreadSearchIndex` (thread định nghĩa, search implement), `UserDetailsService` của Spring (WebSocket), `SecurityUtils.currentRoleName` (`ThreadPolicy` không import class cụ thể của `auth`).
- Service là class cụ thể (không có interface + `Impl`), inject qua constructor.
- Request/response DTO là `record`; entity không bao giờ trả thẳng ra JSON.
- Controller chỉ validate (`@Valid`), gọi service rồi bọc kết quả vào `ApiResponse`; quyền khai báo bằng `@PreAuthorize` và `SecurityFilterChain`.
- `shared` là lá: không phụ thuộc feature nào. Feature không tạo vòng phụ thuộc, controller không đụng repository. Ba luật này được `ArchitectureTest` (ArchUnit) bảo vệ.
- Cấu hình có kiểu qua `@ConfigurationProperties` record (`AppProperties` cho `app.*`, `JwtProperties` cho `jwt.*`), không dùng `@Value`/`System.getenv`.
- Thời gian lưu và trả dạng `Instant` (UTC, JSON ISO-8601 có hậu tố `Z`).

### Format response

Thành công: `ApiResponse` `{ status, type, message, data }`. Danh sách phân trang đi qua `PageResponse<T>`:

```json
{ "content": [], "number": 0, "size": 10, "totalElements": 0, "totalPages": 0, "first": true, "last": true }
```

Lỗi: RFC 9457 `application/problem+json` do `GlobalExceptionHandler` / `ProblemWriter` tạo, luôn có `status`, `title`, `detail`, thêm `message` (bản sao của `detail`, frontend đọc field này) và `errors` (`{ field: message }`, chỉ khi validation lỗi). Lỗi đầu vào của Spring (JSON sai, tham số sai, file quá lớn) trả 4xx đúng nghĩa, lỗi chưa dự đoán trả 500 với message chung. Chi tiết từng endpoint: [`api/`](./api/README.md).

## Frontend — feature folders (Vue 3)

```
frontend/src/
├── app/            main.js, App.vue, router/(index.js, routes.js, guards.js), plugins/pinia.js, pages/ErrorPage.vue
├── layouts/        AuthLayout, DefaultLayout, SettingsLayout, AdminLayout   (parent route, không remount khi đổi trang)
├── features/
│   ├── auth/  threads/  comments/  notifications/  settings/  search/  topics/  admin/
│   │     mỗi feature: api.js (gọi HTTP), store.js (Pinia), components/, pages/*Page.vue
├── shared/
│   ├── api/         http.js (axios), session.js, refreshCoordinator.js, wsClient.js, errors.js
│   ├── ui/          AppToaster, BasePagination, RichTextEditor, editorExtensions
│   ├── composables/ useLocale, useSessionReset, useNotification, useInfiniteScroll
│   ├── utils/       html.js (sanitize), navigation.js, format.js, password.js, string.js, user.js
│   ├── constants/   pagination.js
│   └── i18n/        index.js + locales/{en,vi,ja}.json
└── assets/styles/  base.css
```

Quy ước:

- `<script setup>`; tên component từ hai từ trở lên, trang có hậu tố `Page`; alias `@` trỏ tới `src/`.
- Luồng dữ liệu: `Page/Component → store action → features/<x>/api.js → shared/api/http.js → backend`. View không gọi `api` trực tiếp.
- Mỗi feature một store: `auth`, `thread`, `comment`, `topic`, `inbox`, `setting`, `admin`, `search`. Chỉ store gọi `api`; sau mutation store gọi lại action hoặc nhận sự kiện WebSocket để cập nhật.
- Logout / mất session gọi `resetAllStores()` (`useSessionReset`) để `$reset` mọi store, nên người dùng kế tiếp không thấy dữ liệu của người trước.
- Router: `routes.js` khai báo layout là parent route; `guards.js` (`authGuard`) hydrate session một lần rồi kiểm meta `guest`, `requiresAuth`, `requiresStaff`, `requiresAdmin`. Guard chỉ là UX, quyền thật ở backend.
- Cấu hình bằng `.env.*`: `VITE_API_BASE_URL=/api`, `VITE_WS_URL=/ws`. Vite dev proxy chỉ chuyển `/api` và `/ws` về `localhost:8080` (đăng nhập Google và `/uploads` cần chạy qua nginx).
- i18n: `vue-i18n` (en, vi, ja); `en` bundle sẵn làm fallback, `vi`/`ja` lazy-load. Header `Accept-Language` luôn lấy từ `currentLocale()`.
- Editor TipTap (`editorExtensions.js`) chỉ bật những thẻ mà `sanitizeHtml` (DOMPurify) cho phép: `p br strong em u s a ul ol li blockquote h2 h3`, nên nội dung lưu xong không bị mất định dạng. Link chỉ `http`/`https`, `rel="noopener noreferrer"`.

## Auth flow

### Access token và refresh token

```
1. POST /api/auth/login { username, password }
2. Backend: AuthenticationManager xác thực → SessionService.start(user)
     - access token: JWT HS256, hết hạn sau 15 phút (jwt.expiration-ms), claim iss/aud/jti/sub/tv
     - refresh token: chuỗi ngẫu nhiên 32 byte, DB chỉ lưu SHA-256 (bảng refresh_tokens)
3. Response body: { token, user }; refresh token đi trong cookie HttpOnly
     Set-Cookie: forum_refresh=...; HttpOnly; SameSite=Strict; Path=/api/auth; Max-Age=7 ngày; Secure (theo cấu hình)
4. Frontend giữ access token trong memory (shared/api/session.js), không dùng localStorage
5. Request sau đó: Authorization: Bearer <token>; JwtAuthenticationFilter kiểm chữ ký, iss, aud, hạn,
   user còn enabled và claim tv == users.token_version
```

- `POST /api/auth/refresh` đọc cookie, **xoay** token: token cũ thành `ROTATED`, token mới cùng `family_id` được cấp và set lại cookie. Dùng lại token `ROTATED` quá 10 giây sau khi xoay (hoặc token `REVOKED`) nghĩa là bị lộ, cả family bị `REVOKED` và client phải đăng nhập lại. Trong 10 giây đầu (`REUSE_GRACE`) token vừa xoay vẫn được chấp nhận một lần nữa và cấp token mới cùng family, để hai tab refresh cùng lúc không bị đăng xuất. Token sai/hết hạn trả 401 và xoá cookie. Endpoint kiểm thêm `Origin` (`OriginGuard`) ngoài `SameSite=Strict`.
- `POST /api/auth/logout` thu hồi family của cookie, xoá cookie và đóng WebSocket của user (`UserSessionsEnded`). Endpoint public vì phải chạy được khi access token đã hết hạn.
- Đổi mật khẩu, reset mật khẩu, ban user gọi `SessionService.endAll`: tăng `token_version`, thu hồi mọi refresh token, đóng mọi WebSocket của user. `token_version` không tăng khi refresh bình thường nên các tab/thiết bị khác không bị đăng xuất.
- `JwtSecretValidator` chặn khởi động ở profile khác `dev/local/test` nếu `JWT_SECRET` thiếu, ngắn hơn 32 byte, chứa từ giống placeholder hoặc ít ký tự khác nhau.
- 401 kèm header `WWW-Authenticate: Bearer`; 403 khi thiếu quyền. Cả hai là `problem+json`. `AccessControlMatrixTest` kiểm ma trận 401/403.

### Frontend: single-flight refresh

`shared/api/http.js` gắn Bearer token, và khi gặp 401 (trừ các path login/register/forgot/reset/refresh/logout) gọi `coordinator.refresh()` đúng một lần rồi gửi lại request. `refreshCoordinator.js` gom các lần refresh đồng thời trong một tab bằng một promise, giữa các tab bằng Web Lock `forum-refresh` và `BroadcastChannel('forum-auth')` (tab thắng chia sẻ token mới, logout được phát cho mọi tab). Lý do: refresh token xoay vòng nên hai refresh song song sẽ bị coi là tái sử dụng. Reload trang: `authStore.hydrate()` đổi cookie lấy access token (401 nghĩa là chưa đăng nhập).

### Mật khẩu

Hash mới dùng Argon2id (`Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()`) qua `DelegatingPasswordEncoder`; hash bcrypt cũ vẫn verify và được hash lại thành Argon2id ở lần đăng nhập đúng kế tiếp. Quy tắc: 8–128 ký tự, không ép chữ hoa/số/ký tự đặc biệt, từ chối mật khẩu nằm trong `common-passwords.txt` (`@NotCommonPassword`).

### Email verification, reset password, mail

- Email verification (`app.auth.require-email-verification`, env `APP_REQUIRE_EMAIL_VERIFICATION`, mặc định `true`): user đăng ký local có `emailVerified=false`, nhận link `/verify-email?token=…` (hạn 24 giờ, token lưu SHA-256); login trả 403 cho đến khi `POST /api/auth/verify-email` thành công. Gửi lại: `POST /api/auth/resend-verification` (luôn 200, không lộ tài khoản có tồn tại hay không).
- Reset password: `POST /api/auth/forgot-password` (luôn 200), link hạn 1 giờ, `POST /api/auth/reset-password` đặt `emailVerified=true` và gọi `endAll`.
- Mail gửi bất đồng bộ trên virtual thread và chỉ sau khi transaction bao quanh commit (`MailDispatcher` đăng ký `afterCommit`): rollback thì không có thư nào được gửi, và người nhận không bấm được link trước khi token được lưu.
- Mail: khi `spring.mail.host` có giá trị, `MailPasswordResetNotifier` / `MailEmailVerificationNotifier` gửi email thật; nếu không, `Logging*Notifier` ghi link ra log ở mức DEBUG; profile `production` không có mail thì `UnconfiguredPasswordResetNotifier` từ chối reset.
- Khoá tài khoản (`LoginAttemptTracker`, Redis `login-fail:<username>`): sai mật khẩu `app.auth.max-failed-logins` lần (mặc định 10) thì login bị từ chối 429 `auth.locked` trong `app.auth.lockout-minutes` (mặc định 15), kể cả khi nhập đúng; đăng nhập thành công xoá bộ đếm. Khoá theo tên gửi lên dù tài khoản có tồn tại hay không (không lộ tên đã đăng ký) và ngắn có chủ đích vì ai cũng khoá được một username đã biết. Redis lỗi thì không khoá (fail-open), vẫn còn rate limit theo IP.
- Rate limit (`RateLimitingInterceptor`, cửa sổ cố định, trả 429 kèm `Retry-After`; bộ đếm ở `RateLimitCounter`: `RedisRateLimitCounter` dùng một Lua script INCR+PEXPIRE nguyên tử nên hạn mức dùng chung cho mọi replica, Redis lỗi thì tự rơi về `InMemoryRateLimitCounter` theo từng instance). Auth theo IP client: login 5/1 phút, register 3/1 phút, forgot-password 3/5 phút, reset-password 5/5 phút, resend-verification 3/5 phút, verify-email 10/5 phút, refresh 30/1 phút. Ghi dữ liệu và endpoint tốn kém giới hạn theo user (IP nếu chưa đăng nhập): tạo thread 10/10 phút, tạo comment 20/1 phút, upload avatar 5/10 phút, đổi mật khẩu 5/5 phút, search 30/1 phút, mọi POST/PUT/PATCH/DELETE `/api` còn lại 60/1 phút. `APP_AUTH_RATE_LIMIT_MULTIPLIER` nhân hạn mức (chỉ stack E2E dùng). IP lấy từ `getRemoteAddr()`; `server.forward-headers-strategy=native` chỉ tin `X-Forwarded-For` do proxy nội bộ (nginx) thêm, nên client không giả được.

### Google sign-in: Authorization Code + PKCE

```
1. Trang login gọi GET /api/auth/config; nếu googleEnabled thì hiện <a href="/oauth2/authorization/google">
2. Spring Security oauth2Login chuyển hướng tới Google (state, nonce, PKCE) rồi nhận
   /login/oauth2/code/google và tự kiểm chữ ký, iss, aud, exp của ID token
3. GoogleLoginHandler → GoogleAuthService.login(profile): chỉ nhận khi email_verified = true
     - tìm theo googleId; chưa có thì liên kết tài khoản local CÙNG email nhưng chỉ khi email local đã verify
       (nếu chưa verify: từ chối, tránh chiếm tài khoản); chưa có nữa thì tạo user mới (emailVerified=true)
4. Handler set cookie forum_refresh rồi redirect {APP_FRONTEND_URL}/auth/callback (không có token trên URL);
   lỗi thì redirect /login?error=<message key>
5. AuthCallbackPage gọi authStore.hydrate() → POST /api/auth/refresh lấy access token vào memory
```

Chỉ bật khi cả `GOOGLE_CLIENT_ID` và `GOOGLE_CLIENT_SECRET` được set (`GoogleOAuthConfig`); khi thiếu, không có OAuth2 login. Redirect URI phải đăng ký đúng từng origin: `<origin>/login/oauth2/code/google`. Trạng thái OAuth tạm thời nằm trong HTTP session của backend (bị huỷ khi kết thúc flow), nên nhiều replica cần session affinity ở ingress. Logout khỏi forum không logout khỏi Google.

## Phân quyền

| Role | Quyền |
|------|-------|
| USER | CRUD thread/comment của mình, settings |
| MODERATOR | Moderation queue, topic CRUD, dashboard (`/api/admin/**` trừ `/api/admin/users/**` và `/api/admin/search/**`) |
| ADMIN | Toàn bộ admin, quản lý user, reindex search |

- `SecurityFilterChain` mở công khai: các endpoint `/api/auth/*` public (login, register, forgot/reset password, refresh, logout, verify/resend, config), `/oauth2/**`, `/login/oauth2/**`, `/actuator/health/**`, `/ws/**` (xác thực ở STOMP), `/uploads/**`, Swagger. Còn lại cần đăng nhập; `/api/admin/users/**` cần ADMIN, `/api/admin/**` cần ADMIN hoặc MODERATOR; `@PreAuthorize` lặp lại ở từng method.
- CORS: `app.cors.allowed-origins` (env `CORS_ALLOWED_ORIGINS`), `allowCredentials=true`, header cho phép liệt kê rõ. Khi đi qua nginx (cùng origin) không cần đến CORS.
- Stateless: không session server-side cho API (trừ HTTP session ngắn của luồng Google).
- `ThreadPolicy` gom luật nghiệp vụ của thread: thread `PRIVATE` chỉ owner và staff đọc được; thread `LOCKED`/`ARCHIVED` không cho comment hoặc sửa với người thường (`thread.locked`), staff vẫn thao tác được; thread `DELETED` coi như không tồn tại. `ThreadStatus.LISTED = ACTIVE + LOCKED`: thread khoá vẫn hiện trong feed/topic/search, chỉ đóng ghi.
- Nội dung HTML của thread/comment được `HtmlSanitizer` (jsoup) làm sạch ở backend, nội dung rỗng sau khi sạch bị từ chối (400).

## Event flow (outbox + Kafka)

```
Service ghi thay đổi + EventPublisher.publish(event)   ← cùng một transaction, ghi vào outbox_events
  → OutboxRelay (poll mỗi 1 giây)   ← transaction ngắn "thuê" (lease) các dòng đến hạn bằng cách đẩy next_attempt_at ra xa, rồi gửi Kafka NGOÀI transaction, chờ ack, ghi kết quả bằng transaction ngắn riêng
                                        (relay chết giữa chừng: dòng được thuê tự đến hạn lại sau khi lease hết)
       thành công: SENT;  lỗi: retry backoff luỹ thừa, sau 10 lần: FAILED (giữ lại để kiểm tra)
  → topics: forum.thread-events, forum.comment-events   (3 partition, key = id thread/comment)
  → NotificationEventListener (comment-events, group notification-group)
        chỉ action CREATED: lưu inbox + đẩy STOMP /user/queue/notifications
  → SearchIndexListener (thread-events + comment-events, group search-index-group)
        upsert hoặc xoá document Elasticsearch
```

- Giao nhận at-least-once: consumer phải chịu được lặp (index Elasticsearch idempotent). Listener lỗi được retry 3 lần cách nhau 1 giây, rồi record vào `<topic>.DLT` (`DefaultErrorHandler` + `DeadLetterPublishingRecoverer`); record không parse được cũng vào DLT (`ErrorHandlingDeserializer`).
- `OutboxRelay` dọn bản ghi đã `SENT` quá 7 ngày lúc 03:23 mỗi ngày; `RefreshTokenService` dọn refresh token hết hạn lúc 03:17.
- Elasticsearch không còn reindex mỗi lần khởi động. Admin gọi `POST /api/admin/search/reindex` (202, chạy nền, 409 nếu đang chạy) để dựng lại index từ MySQL.

## WebSocket (STOMP)

- Endpoint native WebSocket `/ws` (không SockJS); `allowedOriginPatterns` lấy từ `app.cors.allowed-origins`.
- Xác thực ở frame `CONNECT` bằng header `Authorization: Bearer <access token>` (`JwtChannelInterceptor`: token hợp lệ, user chưa bị xóa (tài khoản disabled vẫn kết nối được), `tv` khớp). Chỉ được `SUBSCRIBE /user/queue/notifications`; `SEND` bị cấm.
- `StompSessions` biết socket nào của user nào; khi logout/đổi mật khẩu/ban (`UserSessionsEnded`) socket bị đóng. Frontend (`useInboxSocket`) kết nối lại bằng access token mới khi token đổi và ngắt khi logout.
- JWT chỉ được kiểm tra ở `CONNECT`, nên `StompSessions` lưu thời điểm hết hạn của token dùng để kết nối và một job (`app.websocket.expiry-check-ms`, mặc định 15 giây) đóng socket đã hết hạn. Khi stompjs tự kết nối lại, `wsClient` gọi `getToken` trước mỗi lần (`beforeConnect`): nếu access token sắp hết hạn thì refresh qua `coordinator` rồi mới gửi `CONNECT`.

## Caching (Redis)

- Cache: `threadFeed` (5 phút), `threadDetail` (10 phút), `topicsList` (1 giờ), `unreadCount` (2 giờ), mặc định 10 phút. Tên cache có tiền tố `v2::` (tăng khi đổi shape DTO).
- Key serializer `StringRedisSerializer`; value là JSON có kiểu (`GenericJacksonJsonRedisSerializer`) với allow-list `com.forum.`, `java.util.`, `java.time.`, `java.lang.`, nên dữ liệu trong Redis không thể khiến ứng dụng khởi tạo class tuỳ ý.
- Invalidation: tạo/sửa/xoá thread evict `threadFeed`/`threadDetail`/`topicsList` tương ứng; tạo/xóa comment evict `threadFeed` (toàn bộ), `topicsList` và `threadDetail` của thread đó để số comment trên feed luôn khớp trang chi tiết; đổi hồ sơ/avatar, admin sửa/xóa user evict `threadFeed` và `threadDetail` vì card nhúng tên và avatar tác giả; đánh dấu đã đọc evict `unreadCount` của người nhận.
- Redis bắt buộc có password (`REDIS_PASSWORD`).

## Database

- MySQL 8.4. Schema do Flyway quản lý (`db/migration`: `V1__baseline`, `V2__refresh_tokens`, `V3__outbox_events`, `V4__optimistic_locking`, `V5__hidden_by_role`, `V6__feed_indexes`); Hibernate chỉ `ddl-auto: validate`. DB tạo từ bản cũ được nhận vào bằng `baseline-on-migrate` (baseline version 1).
- `hidden_by_role` (threads, comments) ghi vai trò staff đã ẩn nội dung (NULL = tác giả tự ẩn). Luật: chỉ tác giả hoặc staff có vai trò ≥ tác giả mới ẩn được (moderator không ẩn được nội dung admin); nội dung bị staff ẩn chỉ khôi phục được bởi vai trò ≥ người ẩn (`ThreadPolicy.requireMayHide` / `requireMayUnhide`). Thứ bậc USER < MODERATOR < ADMIN áp cho mọi thao tác lên nội dung người khác — ẩn, hiện, sửa, đổi trạng thái (lock/archive), xoá: vai trò thấp hơn không tác động được lên nội dung của vai trò cao hơn (`ThreadPolicy.requireMayHide/requireMayUnhide/requireMayEdit/requireMayDelete`, 403 `moderation.cannot{Hide,Show,Edit,Delete}HigherRole`). Xoá thread trừ luôn số comment còn sống của thread khỏi `topics.comment_count`. Tìm thread (`GET /api/threads/search`) đi qua Elasticsearch qua interface `ThreadSearchIndex` (package `thread`, `SearchService` implement, để không tạo vòng phụ thuộc), MySQL `LIKE` chỉ là đường dự phòng. Form sửa thread đi qua cùng `ThreadService.applyVisibility` nên không là đường vòng.
- V6 thêm index cho feed: `threads(status, created_at)`, `(topic_id, status, created_at)`, `(user_id, status, created_at)` và `comments(thread_id, deleted, parent_comment_id, created_at)`.
- Thread, comment, topic có cột `version` (optimistic locking); xung đột trả 409 (`error.conflict`).
- Sơ đồ ER và định nghĩa bảng: [`design/database/`](./design/database/BD09-er-diagram.md).

## Validation: một nguồn cho các rule có giá trị

Rule có giá trị (min/max độ dài, regex điện thoại) **đặt trên entity**, cạnh cột mà nó mô tả, dưới dạng hằng số `public static final` (ví dụ `User.USERNAME_MAX = 30`, `ForumThread.TITLE_MAX`, `Topic.NAME_MAX`, `Comment.BODY_MAX`). Các nơi khác chỉ dùng lại, không tự gõ số:

| Nơi | Cách dùng |
|---|---|
| Entity | `@Size(max = ...)` + `@Column(length = ...)` (lớp chốt cuối, chỉ max để không làm hỏng dữ liệu cũ) |
| Request DTO | `@Size(min = User.USERNAME_MIN, max = User.USERNAME_MAX, message = "{...}")`, tuyến đầu, trả 400 có i18n |
| Service | dùng hằng số (vd. `GoogleAuthService` sinh username) |
| DB | migration Flyway giữ độ dài cột khớp hằng số (V7) |
| Frontend | `shared/api/limits.js` đọc `GET /api/limits` (công khai, `limits/LimitsController`), có giá trị mặc định dự phòng |

Thông báo lỗi dùng `{min}`/`{max}` trong `messages_*.properties`, không viết số cứng. `@NotBlank`, `@NotNull`, `@Email`, `@NotCommonPassword` không phải rule giá trị nên vẫn viết thẳng ở DTO. Test `limits/FieldLimitsTest` đối chiếu độ dài cột thật trong MySQL và `/api/limits` với hằng số; `shared/api/limits.test.js` kiểm tra phía frontend.

Khi đổi một giới hạn: sửa hằng số trên entity, thêm migration đổi độ dài cột, cập nhật `DEFAULT_LIMITS` trong `limits.js`.

## i18n

- Backend: `MessageSource` + header `Accept-Language` (`resources/i18n/messages_{en,vi,ja}.properties`); message lỗi/thành công và validation đều dịch.
- Frontend: một nguồn duy nhất là `shared/i18n/index.js` + composable `useLocale()`. Thứ tự chọn lúc khởi động và sau login: `user.preferredLanguage` → `localStorage` (`language`) → `navigator.language` → `en`. `setLocale(code)` cập nhật i18n, `localStorage`, `<html lang>`, rồi `PUT /api/settings` với `preferredLanguage` (lạc quan, lỗi thì rollback và báo toast). Nhiều tab đồng bộ qua sự kiện `storage`.

## Logging

`logback-spring.xml`: console + `application.log` và `error.log` (rolling 10 MB, giữ 10 ngày, application.log tối đa 100 MB). Profile `docker` ghi file vào `/app/logs`, là named volume `backend_logs` của compose. Xem log: `docker compose logs -f backend` hoặc mount volume.

## Build và test chỉ bằng Docker

| Việc | Lệnh (chạy trong `docker/`) |
|------|-----------------------------|
| Chạy stack | `docker compose up -d --build` |
| Backend test | `docker compose --profile test run --rm backend-test` (`mvn -B verify`, image `maven:3-eclipse-temurin-25`, mount Docker socket cho Testcontainers) |
| Frontend lint + unit test + build | `docker compose --profile test run --rm frontend-test` (`npm ci && npm run lint && npm test && npm run build`, image `node:24-alpine`) |
| Live rebuild khi sửa code | `docker compose -f compose.yaml -f compose.dev.yaml watch` |
| E2E (Playwright) | `bash frontend/e2e/run.sh` từ repo root |

- Backend test: `IntegrationTestBase` dựng MySQL 8.4 và Redis 7 thật bằng Testcontainers (Flyway và validate schema chạy thật), mock Elasticsearch và Kafka. Có `AuthSessionFlowTest` (login/refresh/reuse/logout), `GoogleRedirectFlowTest`, `AccessControlMatrixTest`, `ProblemResponseTest`, `ForumFlowTest`, `ArchitectureTest` (ArchUnit) và unit test theo feature.
- Frontend test (Vitest, jsdom): `http.test.js`, `refreshCoordinator.test.js`, `useSessionReset.test.js`, `guards.test.js`, `mount-smoke.test.js`, locale/i18n và `editorExtensions.test.js`. Lint bằng ESLint flat config, format bằng Prettier.
- E2E: `frontend/e2e/*.spec.js` (Playwright), chạy bằng `bash frontend/e2e/run.sh`.

## API Documentation

- Markdown: [`api/`](./api/README.md)
- Swagger UI tắt mặc định (`SPRINGDOC_ENABLED=false`, /swagger-ui và /v3/api-docs trả 404); profile `dev` bật sẵn. Khi bật: `http://localhost:8080/swagger-ui` khi backend chạy native (nginx không proxy `/swagger-ui` và `/v3/api-docs`; backend không publish cổng trong compose).

## Deployment

- Local/full stack: [`docker/README.md`](../docker/README.md); biến môi trường: [`docker/CONFIG.md`](../docker/CONFIG.md); production: [`deployment.md`](./deployment.md); Kubernetes mẫu: [`docker/k8s/`](../docker/k8s/README.md).
- Cấu hình backend: một file `application.yml` (mọi giá trị có thể ghi đè bằng biến môi trường) với hai profile ở cuối file: `dev` (chạy native: `createDatabaseIfNotExist`, log SQL, cookie không `Secure`, seed tài khoản demo) và `docker` (hostname container, log ra `/app/logs`, `show-details: never`).
