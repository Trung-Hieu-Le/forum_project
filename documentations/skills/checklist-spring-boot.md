# Checklist review — Spring Boot (backend)

Spring Boot 4.1, Java 25, Maven. Code ở `backend/src/main/java/com/forum/`.

## Cấu trúc thật

- Package-by-feature: `com.forum.<feature>` với `admin`, `auth`, `bootstrap`, `comment`, `moderation`, `notification`, `search`, `thread`, `topic`, `user`. Mỗi feature giữ controller, service, repository, entity, DTO, mapper cùng package (vd `thread/ThreadController.java`, `ThreadService.java`, `ThreadQueryService.java`, `ThreadRepository.java`). Class nội bộ để package-private, chỉ API mà feature khác dùng mới `public`.
- Phần dùng chung ở `com.forum.shared.{web,error,config,security,util,i18n,event}`.
- Ranh giới module được `backend/src/test/java/com/forum/ArchitectureTest.java` kiểm tra; đừng import chéo feature tùy tiện.
- Migration Flyway: `backend/src/main/resources/db/migration/` (`ddl-auto=validate`, không sửa migration cũ).

## Mức độ lỗi và chặn merge

- **Critical** (chặn merge): bypass auth, lộ secret/token, injection/XSS, mất/hỏng dữ liệu, migration phá schema.
- **Major**: bug logic, N+1, thiếu `@Transactional`, race condition, rò rỉ thông tin.
- **Minor**: naming, style, import thừa.
- Mỗi finding phải có file:dòng và cách sửa; không nêu lỗi suy đoán.

## Checklist

### Kiến trúc
- [ ] Controller mỏng (parse, validate, gọi service, trả response); logic nằm trong service.
- [ ] DTO request/response là Java `record` (vd `thread/ThreadCreateRequest.java`, `thread/ThreadResponse.java`); không trả entity ra API.
- [ ] Mapping entity ↔ DTO qua mapper cùng feature (`thread/ThreadMapper.java`).
- [ ] Quyền theo resource đặt trong policy (`thread/ThreadPolicy.java`), không rải `if` role trong controller.
- [ ] Không thêm interface chỉ có một implementation.
- [ ] Hằng số/enum thay magic string (`shared/util/ContentConstants.java`, `thread/ThreadStatus.java`).

### Lỗi và response
- [ ] Lỗi nghiệp vụ ném `DomainException` (hoặc lớp con trong `shared/error/`), không ném `RuntimeException` trần.
- [ ] Mọi lỗi ra ngoài dạng RFC 9457 `application/problem+json` qua `shared/error/GlobalExceptionHandler.java`; không tự build body lỗi trong controller.
- [ ] Message lỗi i18n qua `shared/i18n/MessageUtil.java`; không lộ stack trace/SQL.
- [ ] `ApiResponse` (`shared/web/ApiResponse.java`) chỉ cho response thành công; phân trang dùng `PageResponse` + `PageableFactory`.

### Transaction và dữ liệu
- [ ] `@Transactional` trên service ghi; `readOnly = true` cho đọc.
- [ ] Không gọi Kafka/HTTP ngoài trong transaction; event đi qua outbox (`shared/event/EventPublisher.java`, `OutboxRelay.java`).
- [ ] Cập nhật đồng thời dùng optimistic lock; xử lý `ObjectOptimisticLockingFailureException`.
- [ ] Soft-delete/FK không gây 500 khi xoá (topic, thread).

### Query (JPA)
- [ ] Không N+1: dùng `@EntityGraph`/`JOIN FETCH`/projection.
- [ ] Danh sách luôn phân trang, giới hạn `size` (`shared/web/PaginationConstants.java`); sort field whitelist (`thread/ThreadSortFields.java`).
- [ ] Không nối chuỗi vào JPQL/native query.

### Bảo mật
- [ ] Endpoint mới được khai báo trong `auth/SecurityConfig.java`; deny-by-default; cập nhật `AccessControlMatrixTest`.
- [ ] Access token JWT + refresh token HttpOnly cookie (`auth/RefreshCookie.java`, `auth/RefreshTokenService.java`); không đưa token vào body/log.
- [ ] Endpoint dùng cookie kiểm tra origin (`auth/OriginGuard.java`).
- [ ] Google login là Authorization Code + PKCE (`auth/GoogleOAuthConfig.java`, `auth/GoogleLoginHandler.java`); không có verify ID token từ client.
- [ ] Nội dung người dùng được sanitize (`shared/util/HtmlSanitizer.java`); URL qua `UrlValidator`.
- [ ] Rate limit dựa trên IP đúng (`shared/web/RateLimitingInterceptor.java`), không tin `X-Forwarded-For` thô.
- [ ] Secret/config lấy từ env hoặc `@ConfigurationProperties` (`shared/config/AppProperties.java`, `auth/JwtProperties.java`); không hardcode.
- [ ] Không log password, token, email đầy đủ.

### Validation
- [ ] Bean Validation trên record request (`@NotBlank`, `@Size`...); `@Valid` ở controller.
- [ ] Số min/max không gõ cứng: dùng hằng số trên entity (`User.USERNAME_MAX`...), thông báo i18n dùng `{min}`/`{max}`; xem `architecture.md` mục Validation.
- [ ] Password qua `auth/CommonPasswordValidator.java` (`@NotCommonPassword`).

### Test
- [ ] Logic mới có unit test (`src/test/java/com/forum/<feature>/`); luồng chính có test tích hợp (`ForumFlowTest`, `AuthSessionFlowTest`).
- [ ] Lỗi mới có assert problem+json (`ProblemResponseTest`).
- [ ] Chạy test trong Docker theo `docker/README.md` trước khi merge.

### API contract
- [ ] Đổi request/response → cập nhật `documentations/api/*.md` và frontend `features/<x>/api.js`.
- [ ] Thay đổi schema → migration Flyway mới, tương thích ngược.

## Anti-noise
Không báo lỗi style do formatter xử lý, không đề xuất refactor ngoài phạm vi diff, không báo vấn đề không có bằng chứng trong code.
