# Kế hoạch refactor `forum_project-0` theo chuẩn 2026

> Trạng thái: **PLAN – chưa thực hiện**. Mỗi phase làm xong, build xanh, rồi mới sang phase sau.
> Ngày lập: 2026-12-02. Phạm vi: toàn bộ `forum_project-0/` (backend, frontend, docker, documentations).

## 0. Các quyết định đã chốt

| # | Chủ đề | Quyết định |
|---|---|---|
| 1 | Ngôn ngữ frontend | **VueJS + JavaScript** (không TypeScript). Chất lượng giữ bằng ESLint, Prettier, Vitest, JSDoc cho các object quan trọng. TS là bài đọc thêm sau này, không nằm trong refactor |
| 2 | Dữ liệu từ server | **Pinia** (store theo feature + lớp `api` riêng). Không dùng vue-query. Kafka/Redis là của backend, WebSocket chỉ là kênh đẩy sự kiện vào store |
| 3 | Google login | **Authorization Code + PKCE, redirect, xử lý ở backend** (Spring Security `oauth2Login`) |
| 4 | Password hash | **Argon2id** làm mặc định mới, bcrypt cũ vẫn verify và tự nâng cấp khi user đăng nhập |
| 5 | Origin | Chạy Docker: mọi thứ qua nginx cổng **8888** (cùng origin). Cổng 5173 chỉ có khi chạy Vite native |
| 6 | Môi trường | **Chỉ cần Docker** để build và test (không cần JDK/Node trên máy) |
| 7 | Docs | Viết hoàn toàn theo code mới, không giữ phần "trước/sau" |
| 8 | Dọn dẹp | Code, file, docs thừa/sai/lỗi: **xoá luôn** (xem mục 6) |
| 9 | Tài liệu tham khảo ngoài repo | Các bài learning được viết dựa trên kiến thức đó nhưng không nhắc tên, không link, không trích nguyên văn |

## 1. Vấn đề cần sửa

### 1.1 Critical / High
| # | Vấn đề | Vị trí | Phase |
|---|---|---|---|
| 1 | Seed `admin/admin123`, `moderator/moderator123` chạy ở profile `docker` (k8s/prod cũng dùng) | `config/DataInitializer.java:17` | P1 |
| 2 | Chiếm tài khoản qua Google: đăng ký trước bằng email nạn nhân, Google login sau đó link và verify nhưng password của kẻ tấn công vẫn dùng được | `GoogleAuthServiceImpl.java:316-338` | P1, P3 |
| 3 | JWT secret mẫu lọt qua `JwtSecretValidator` | `JwtSecretValidator.java:16` | P1 |
| 4 | Redis không password + default typing `Object.class`; ES 9200 không auth; các cổng DB mở ra mọi interface | `RedisConfig.java:178`, `docker-compose.yml` | P1, P7 |
| 5 | Không có refresh token riêng; `tokenVersion++` mỗi lần refresh nên logout mọi tab; JWT trong `localStorage` | `JwtUtil.java`, `UserServiceImpl.java:388`, `frontend/src/services/api.js` | P3 |
| 6 | Rate limit sai sau nginx (mọi user chung 1 IP) và giả được `X-Forwarded-For` | `RateLimitingInterceptor.java:145,228`, `nginx.conf:24,36` | P1 |
| 7 | Thread LOCKED/ARCHIVED vẫn comment/edit được; lock xong thread biến mất khỏi feed/search | `ThreadAuthorizationHelper.java:283,306` | P1 |
| 8 | Xoá topic trả 500 (FK thread soft-delete) | `AdminTopicServiceImpl.java:362` | P1 |
| 9 | springdoc 2.8.6 (dòng Boot 3), trộn Jackson 2/3, serializer đã deprecated | `pom.xml`, `RedisConfig` | P2 |
| 10 | `ddl-auto=update` mọi profile, không có migration | `application-*.yml` | P2 |
| 11 | Layout bọc trong từng view nên remount mỗi lần chuyển trang, socket ngắt/nối lại, mất notification | `Home.vue:2`, `ThreadDetail.vue:2`, `MainLayout.vue:107` | P6 |
| 12 | Đổi ngôn ngữ bị quay về giá trị cũ (4 nơi lưu + sync trong `onMounted`) | `LanguageSelector.vue:58-90`, `MainLayout.vue:55-62` | P6 |
| 13 | TipTap và sanitizer không khớp (Link đăng ký 2 lần; `code`/`pre`/`hr` bị xoá) | `TipTapEditor.vue:128-165`, `utils/html.js:3` | P6 |
| 14 | Logout chỉ reset store `inbox` | `stores/auth.js:113` | P6 |
| 15 | Kafka `:latest`; k8s thiếu PVC uploads; `/actuator/health` công khai `show-details: always` | `docker-compose.yml:56`, `k8s/` | P1, P7 |

### 1.2 Medium
- Kafka gửi lỗi bị bỏ qua, không retry, không DLT → cần outbox.
- Reindex ES chạy toàn bộ mỗi lần startup, N+1, comment index 2 lần.
- Cache invalidation thiếu; `threadFeed` bị evict toàn bộ mỗi comment.
- Lỗi đầu vào (JSON sai, param sai, file quá lớn, page âm) trả 500 thay vì 4xx.
- WebSocket: không kiểm tra `enabled`, session sống sau khi user bị ban/logout; token reconnect phía client bị cũ.
- MySQL 8.0 hết hỗ trợ, `node:20` hết hỗ trợ.
- nginx thiếu security header; healthcheck lộ root password; backend chạy `USER root`.
- `.dockerignore` chưa loại `.mcp.json` (có token) và các thư mục công cụ AI/`documentations/`.

### 1.3 Lệch convention
- Backend: package theo layer, interface+Impl dư, DTO là class Lombok, `@Data` trên entity, entity tên `Thread`, trả `Map<String,Object>`, cấu hình bằng `@Value`/`System.getenv`, test ít và `contextLoads` cần đủ 4 service hạ tầng.
- Frontend: không lint/format/test; dùng `setup()` thay `<script setup>`; tên component một từ; hai component cùng tên "Notification"; 14 view gọi service trực tiếp; 15/35 file chưa i18n; còn SockJS + hack `global: 'globalThis'`; alias `@` khai báo nhưng không dùng.
- Docker: nên là `compose.yaml`, thiếu BuildKit cache, layered jar, profiles, secrets.

## 2. Cấu trúc mục tiêu

### 2.1 Backend (Spring Boot 4.1, Java 25 LTS, package-by-feature, Spring Modulith)
```
backend/src/main/java/com/forum/
├── ForumApplication.java
├── auth/          controller, service, RefreshToken*, OAuth2 success handler, jwt/, dto/(records)
├── user/          User, UserRepository, UserService, settings/, avatar/
├── topic/
├── thread/        ForumThread (đổi tên), controller/service/repository, ThreadPolicy, dto/
├── comment/
├── notification/  inbox + websocket/ + listener
├── search/        document, indexer, reindex theo yêu cầu
├── moderation/    admin controllers, ModerationLog
└── shared/
    ├── config/    SecurityConfig, *Properties (@ConfigurationProperties records)
    ├── error/     ErrorCode, DomainException, GlobalExceptionHandler → ProblemDetail (RFC 9457)
    ├── web/       PageResponse<T>, rate limit
    ├── event/     outbox, DomainEvent records
    └── persistence/ BaseEntity (@Version, Instant)
resources/ application.yml, application-dev.yml, application-docker.yml, db/migration/V1__baseline.sql…
```
Quy ước: service là class cụ thể (chỉ giữ interface khi có nhiều implementation); constructor injection; DTO là record; entity dùng `@Getter/@Setter`, equals/hashCode theo id, `@Version`, `Instant`; lỗi theo `ProblemDetail`; event qua `@TransactionalEventListener` + outbox.

### 2.2 Frontend (Vue 3.5, JavaScript, Vite, Pinia 3)
```
frontend/src/
├── app/        main.js, App.vue, router/(index.js, routes.js, guards.js), plugins/(pinia.js, i18n.js)
├── layouts/    DefaultLayout, AuthLayout, AdminLayout, SettingsLayout   ← parent route
├── features/
│   ├── auth/  threads/  comments/  notifications/  admin/  settings/  search/  topics/
│   │     mỗi feature: api.js (gọi HTTP), store.js (Pinia), components/, pages/*Page.vue
├── shared/
│   ├── api/        http.js (axios, single-flight refresh, chuẩn hoá lỗi)
│   ├── ui/         AppToaster, BasePagination, RichTextEditor, ConfirmDialog
│   ├── composables/ useToast, useInfiniteScroll, useLocale, useSessionReset
│   ├── utils/      sanitize.js, navigation.js, format.js (Intl)
│   └── i18n/       index.js + locales/{en,vi,ja}.json
└── assets/styles/  tokens.css, base.css
```
Quy ước: `<script setup>`; tên component ≥ 2 từ, trang có hậu tố `Page`; view **không** gọi `api` trực tiếp, chỉ qua store; STOMP dùng WebSocket native (bỏ SockJS và `.withSockJS()`); alias `@` dùng thật; cấu hình qua `.env.*`; tooling: ESLint flat config + Prettier, Vitest + Vue Test Utils, Playwright cho E2E.

### 2.3 Quy tắc state (Pinia)
- Mỗi feature một store, chỉ store được gọi `api`. State có dạng `{ items, loading, error }`.
- Làm mới dữ liệu: gọi lại action sau mutation, hoặc store lắng nghe sự kiện WebSocket để cập nhật.
- Store toàn cục: `auth` (user, access token trong memory), `ui`/`locale`.
- Logout gọi `useSessionReset()` để `$reset` **mọi** store (sửa lỗi #14).
- Kafka và Redis nằm hoàn toàn ở backend; trình duyệt không nói chuyện trực tiếp với chúng.

### 2.4 Docker
```
docker/
├── compose.yaml          (profiles: app | test | dev)
├── compose.dev.yaml      (develop.watch)
├── .env.example
├── backend/Dockerfile    (BuildKit cache, layered jar, non-root, eclipse-temurin:25-jre)
├── frontend/Dockerfile   (node:24, nginx-unprivileged)
├── nginx/                (security headers, $remote_addr, route /api /ws /uploads /oauth2 /login/oauth2, chặn /actuator)
└── k8s/                  (image pin, probes, resources, securityContext, PVC uploads, WS timeout)
```
Hiện trạng đã kiểm tra: backend và frontend **không publish cổng**; chỉ nginx publish `8888`. Vì vậy frontend và API luôn cùng origin khi chạy Docker. MySQL (3316), ES (9200), Kafka (9094), Redis (6379) đang publish ra mọi interface → bind `127.0.0.1` hoặc bỏ publish. Phiên bản: MySQL 8.4 LTS, Kafka pin 4.x, Redis có password, ES bật security hoặc chỉ bind localhost.

## 3. Thiết kế chi tiết các phần quan trọng

### 3.1 Auth (P3)
- **Access token**: JWT ngắn hạn (10–15 phút), HS256 hoặc RS256, `alg` cố định, có `iss`, `aud`, `exp`, `jti`. Frontend giữ trong memory.
- **Refresh token**: chuỗi ngẫu nhiên (opaque), DB chỉ lưu hash, có `family_id`, trạng thái `active/rotated/revoked`. Mỗi lần refresh cấp token mới và đánh dấu token cũ `rotated`. Dùng lại token đã `rotated` → thu hồi cả family, buộc đăng nhập lại.
- **Cookie refresh**: `HttpOnly; Secure; SameSite=Strict; Path=/api/auth/refresh`; endpoint kiểm tra thêm `Origin`. Trên localhost HTTP, thuộc tính `Secure` cấu hình theo profile.
- **Bỏ** `tokenVersion++` khi refresh. Chỉ tăng khi đổi mật khẩu hoặc ban để thu hồi mọi token.
- **Logout**: thu hồi family ở server, xoá cookie, đóng WebSocket session. **Ban user**: thu hồi toàn bộ family và ngắt WebSocket.
- **Single-flight refresh** ở `http.js`: nhiều request 401 cùng lúc chỉ gọi refresh một lần. Đồng bộ giữa tab bằng `BroadcastChannel`.
- Trả 401 kèm `WWW-Authenticate`; viết test matrix 401/403 cho mọi nhóm endpoint.

### 3.2 Google login: Authorization Code + PKCE (P3)
- Backend dùng `spring-boot-starter-oauth2-client`, registration `google`. Spring tự lo `state`, `nonce`, PKCE và kiểm chữ ký, `iss`, `aud`, `exp` của ID token.
- Redirect URI: `{origin}/login/oauth2/code/google` (Docker: `http://localhost:8888/...`). Phải đăng ký đúng từng origin trong Google Cloud Console. Cần `GOOGLE_CLIENT_SECRET` (đưa vào compose `secrets`). Cấu hình `server.forward-headers-strategy=native` để Spring hiểu đúng host/scheme sau nginx.
- Success handler: tìm hoặc tạo user, phát refresh cookie, redirect về `/auth/callback`. **Không đưa token lên URL.** Trang callback gọi `/api/auth/refresh` để lấy access token vào memory.
- **Liên kết tài khoản**: chỉ tự liên kết khi tài khoản local đã verify email. Nếu chưa, vô hiệu mật khẩu cũ và thu hồi session của tài khoản đó trước khi liên kết (sửa lỗi #2). Chỉ chấp nhận khi `email_verified = true`.
- Frontend: nút "Đăng nhập với Google" chỉ là `<a href="/oauth2/authorization/google">`; bỏ `GoogleSignInButton.vue` và script GIS.
- Lưu ý: logout khỏi forum không logout khỏi Google.

### 3.3 Password hash (P3)
- Mặc định mới: **Argon2id** (`Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()`, tham số tối thiểu theo OWASP: ~19 MiB, t=2, p=1; tăng dần theo máy chủ thật).
- Dùng `DelegatingPasswordEncoder`: hash bcrypt cũ vẫn verify được; khi đăng nhập đúng, `upgradeEncoding` tự hash lại bằng Argon2id.
- Quy tắc mật khẩu: tối thiểu 8 ký tự, tối đa 128, **không** ép "phải có chữ hoa/số/ký tự đặc biệt", cho phép dán; từ chối mật khẩu nằm trong danh sách phổ biến (blocklist nhỏ đóng gói sẵn).
- Kèm rate limit đúng IP (lỗi #6) và log không chứa credential.

### 3.4 Xử lý ngôn ngữ (P6)
Nguyên nhân lỗi: 4 nơi lưu (`localStorage`, `user.preferredLanguage`, locale của i18n, DB) và hai nơi ép đồng bộ trong `onMounted`.
Thiết kế mới:
- **Một nguồn**: composable `useLocale()` + store `ui`. Redis không liên quan (đó là cache phía server).
- Thứ tự chọn: `user.preferredLanguage` (đã login) → `localStorage` → `navigator.language` → `en`. Chỉ chạy **lúc khởi động app** và **sau login/logout**.
- `setLocale(code)`: validate `en|vi|ja` → cập nhật i18n locale, `localStorage`, `<html lang>`, header `Accept-Language`, `user.preferredLanguage` (optimistic) → gọi server; lỗi thì rollback và báo toast.
- Đồng bộ nhiều tab bằng sự kiện `storage`. Lazy-load file ngôn ngữ. Ngày giờ, số: `Intl` theo locale.
- Backend: gộp `/settings/language` và `UpdateUserSettings` thành một endpoint; dùng `Accept-Language` cho thông báo lỗi khi chưa login.
- Xoá mọi `onMounted` đồng bộ locale trong `MainLayout`, `LanguageSelector`, `Preferences`.

## 4. Lộ trình

| Phase | Nội dung | Kiểm chứng |
|---|---|---|
| **P0 Baseline** | Commit trạng thái hiện tại (gồm `docker-entrypoint.sh`, `k8s/`, learning tracks, `design/`); thêm `.editorconfig`, `.nvmrc`; dọn `.dockerignore` | Clone mới, `docker compose up --build` chạy được |
| **P1 Hotfix bảo mật** | Lỗi #1–#4, #6–#8, #15 | Test cho từng lỗi |
| **P2 Nâng nền tảng** | Java 25, springdoc 3.x, chỉ Jackson 3, `starter-webmvc`, test starter mới, Flyway baseline + `ddl-auto=validate`, `@ConfigurationProperties`, gộp cấu hình về `application.yml` | Build + test trong container |
| **P3 Auth** | Mục 3.1–3.3; test auth backend; Vitest cho `http.js` | Test luồng login/refresh/reuse/logout/Google (mock IdP) |
| **P4 Cấu trúc backend** | Package-by-feature, `ForumThread`, record DTO, ProblemDetail, `PageResponse`, bỏ Impl thừa, outbox + retry/DLT, reindex theo yêu cầu, sửa cache, auth cho WebSocket | `ApplicationModules.verify()`, ArchUnit, slice test |
| **P5 Tooling frontend** | Vite, Pinia 3, ESLint flat + Prettier, Vitest, `.env.*`, alias `@` | `lint`, `test`, `build` xanh trong container |
| **P6 Cấu trúc frontend** | Layout thành parent route, feature folders, `<script setup>`, đổi tên component, store theo quy tắc 2.3, mục 3.4, đồng bộ TipTap/sanitizer, i18n toàn bộ, bỏ SockJS | Vitest + Playwright: login, tạo thread, comment, notification, đổi ngôn ngữ |
| **P7 Docker/k8s** | Mục 2.4; quy trình chỉ-Docker ở mục 5 | `docker compose up` sạch, healthcheck xanh |
| **P8 Documentations** | Mục 7 | Link không gãy, mọi đoạn code trong docs khớp code thật |

## 5. Build và test chỉ bằng Docker
- Profile `test` trong `compose.yaml`:
  - `backend-test`: image `maven:3-eclipse-temurin-25`, chạy `./mvnw verify`, mount `~/.m2` (cache) và `/var/run/docker.sock` để Testcontainers chạy được; đặt `TESTCONTAINERS_HOST_OVERRIDE` và `extra_hosts: host.docker.internal:host-gateway`.
  - `frontend-test`: image `node:24`, chạy `npm ci && npm run lint && npm test && npm run build`.
  - `e2e`: image Playwright, chạy với stack `app` đang lên.
- Bọc bằng `make test`, `make up`, `make down` (hoặc script `./dev.sh`).
- Rủi ro: Testcontainers trong container cần cấu hình mạng đúng. Phương án dự phòng: test tích hợp dùng thẳng các service của compose profile `test` thay cho Testcontainers.
- Phiên bản image (Java 25, Node 24) phải kiểm tra tồn tại lúc thực hiện P2/P7.

## 6. Chính sách xoá file thừa
Xoá luôn, không giữ bản sao: `Admin.vue` và mọi tham chiếu; `GoogleSignInButton.vue` và script GIS (sau P3); SockJS và hack `global`; interface chỉ có một Impl; các endpoint/DTO trùng (language); `HELP.md`; `backend/BACKEND_SETUP.md`; `frontend/src/ARCHITECTURE.md`; `frontend/IMPLEMENTATION_NOTES.md`; `git-commit-guide-phase-4-9.md`; thư mục `frameworks/` (gộp nội dung còn dùng vào `skills/`); các stub 3–15 dòng trong `design/functions/*` (gộp thành 1 file mỗi feature). Nội dung còn đúng của các file bị xoá được chuyển vào `architecture.md` trước khi xoá.

## 7. Cập nhật `documentations/`
Viết sau khi code ổn định; ngôn ngữ giữ như hiện tại (tiếng Việt, thuật ngữ tiếng Anh). Mọi bài viết hoàn toàn theo code mới.

### learning-docker
| File | Việc |
|---|---|
| README | Bảng stack mới, lộ trình đọc |
| 01-docker-basics | Giữ, cập nhật ví dụ image |
| 02-dockerfile | Viết lại: `# syntax`, non-root, entrypoint thật, HEALTHCHECK |
| 03-multi-stage-build | Viết lại: cache mount, layered jar, so sánh `spring-boot:build-image` |
| 04-docker-compose | Viết lại: `compose.yaml`, `env_file`, `:?` fail-fast, profiles, `watch`, `secrets` |
| 05-network-volume-healthcheck | Sửa: Kafka listener internal/external, nginx security header |
| 06-van-hanh-thuc-te | Sửa phần logs; thêm `compose watch`, debug |
| **07-security-best-practices** (mới) | Non-root, pin image, secrets, quét image, `.dockerignore` |
| **08-kubernetes-co-ban** (mới) | Đi qua `docker/k8s/` |
| **09-build-test-bang-docker** (mới) | Mục 5 |

### learning-java-springboot
| File | Việc |
|---|---|
| README | Java 25, springdoc 3, sơ đồ feature package |
| 01–03 | Pattern matching switch, record/sealed, virtual threads (đúng với code mới) |
| 04 | Viết lại cấu trúc: package-by-feature, Modulith, vì sao bỏ interface+Impl |
| 05 | `@ConfigurationProperties` records thật |
| 06 | `starter-webmvc`, record DTO, `PageResponse` |
| 07 | Vệ sinh entity, `@Version`, `Instant`, Flyway |
| 08 | ProblemDetail, `ErrorCode`, exception |
| 09 | Viết lại hoàn toàn: access/refresh, rotation + reuse detection, cookie, Argon2id, Google Code+PKCE, logout/ban thu hồi, 401 vs 403 |
| 10 | STOMP native, kiểm tra auth, ngắt session khi ban |
| 11 | Test starter Boot 4, `@MockitoBean`, Testcontainers, Modulith, JaCoCo |
| 12 | `JacksonJsonSerializer`, outbox, retry/DLT, idempotency |
| 13 | Sửa theo `CacheManager` thật, invalidation, serializer Jackson 3 |
| 14 | Bỏ `APP_SEARCH_REINDEX` không tồn tại; reindex theo yêu cầu, batch, tránh N+1 |
| **15-observability** (mới, tuỳ chọn) | Actuator, Micrometer, structured logging |

### learning-vuejs
| File | Việc |
|---|---|
| README | Pinia 3, Vite mới, sơ đồ `features/` |
| 01–02 | Giữ (JavaScript) |
| 03, 05 | Ví dụ `<script setup>`, `useTemplateRef` |
| 04 | Viết lại: naming, cây thư mục mới (bỏ `Admin.vue`) |
| 06 | Layout là parent route, lazy route, guard |
| 07 | Quy tắc store theo feature (2.3), `$reset`, sync với WebSocket |
| 08 | `http.js` mới: access token memory, refresh cookie, single-flight, chuẩn hoá lỗi |
| 09 | `useLocale`, `useSessionReset`, `useToast` |
| 10 | i18n (mục 3.4), WebSocket native, TipTap + sanitizer đồng bộ |
| 11 | Mở rộng theo code mới |
| **12-testing** (mới) | Vitest, Vue Test Utils, Playwright |
| **13-tooling** (mới) | ESLint flat, Prettier, `.env` |
| **14-typescript-doc-them** (mới, tuỳ chọn) | Giới thiệu TS cho người muốn học tiếp |

### Docs khác
- Cập nhật `architecture.md`, `deployment.md`, `api/` (ProblemDetail, refresh cookie, OAuth endpoints), `user-guide.md`, `testcases/`.
- Sửa `roadmap.md:3` (link ra ngoài repo).
- Giữ `docker/CONFIG.md` là tài liệu biến môi trường; `docker/README.md` chỉ còn quick start; bỏ phần trùng với `deployment.md`.

## 8. Tiêu chí hoàn thành mỗi phase
1. Build và test xanh trong Docker (mục 5).
2. Không còn tham chiếu tới file đã xoá.
3. Phase có thay đổi hành vi thì có test kèm theo.
4. Docs của phần đó (nếu đã đến P8) khớp code.
