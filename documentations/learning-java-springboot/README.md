# Lộ trình học Java + Spring Boot (bám theo forum_project)

Bộ bài này dạy từ **Java cơ bản** đến **Spring Boot nâng cao** cho người mới. Mỗi bài đi theo cùng một
trình tự:

> khái niệm → vì sao cần → ví dụ nhỏ chạy được → lỗi hay gặp → bài tập / câu hỏi tự kiểm tra → liên hệ dự án

Code của `forum_project-0/backend` chỉ là **ví dụ minh hoạ**: bạn học khái niệm trước, rồi mở đúng file
trong `backend/` để thấy nó được dùng ra sao. Các đoạn trích đều lấy từ file thật.

## Stack thật của dự án

| Thành phần | Phiên bản | Nguồn |
|---|---|---|
| Java | **25** (LTS) | `<java.version>` trong `backend/pom.xml` |
| Spring Boot | **4.1.0** (Spring Framework 7) | `spring-boot-starter-parent` |
| JSON | **Jackson 3** (package `tools.jackson.*`) | đi kèm `spring-boot-starter-webmvc` |
| Build tool | Maven (có `mvnw`) | `backend/pom.xml` |
| Database | MySQL 8.4 (`mysql-connector-j`) | `docker/compose.yaml` |
| Migration | **Flyway** (`spring-boot-starter-flyway` + `flyway-mysql`) | `src/main/resources/db/migration/` |
| ORM | Spring Data JPA / Hibernate | `spring-boot-starter-data-jpa` |
| Bảo mật | Spring Security, JWT (jjwt 0.13.0), Argon2id | `spring-boot-starter-security` |
| Realtime | WebSocket + STOMP | `spring-boot-starter-websocket` |
| Search | Elasticsearch | `spring-boot-starter-data-elasticsearch` |
| Events | Kafka + outbox | `spring-boot-starter-kafka` |
| Cache | Redis | `spring-boot-starter-data-redis` |
| API docs | **springdoc-openapi 3.2.1** | `springdoc-openapi-starter-webmvc-ui` |
| Kiểm tra kiến trúc | ArchUnit 1.4.1 | `src/test/java/com/forum/ArchitectureTest.java` |
| Boilerplate | Lombok (`@Getter`, `@Setter`, `@RequiredArgsConstructor`) | khai báo thêm trong `maven-compiler-plugin` |

> Boot 4 và Spring Framework 7 khác dòng Boot 3 ở nhiều chỗ (starter tách nhỏ, Jackson 3, test annotation đổi
> package...). Mỗi bài có ghi chú **"Khác bản cũ"** ở chỗ liên quan. Khi tra Google/StackOverflow, hãy để ý
> bài viết đó viết cho Boot 3 hay Boot 4.

## Sơ đồ package theo feature

Dự án chia code **theo tính năng** (package-by-feature), không chia theo tầng. Mỗi feature chứa đủ
controller, service, repository, entity và DTO của chính nó:

```
backend/src/main/java/com/forum/
├── ForumApplication.java      @SpringBootApplication + @ConfigurationPropertiesScan
├── auth/          đăng nhập, JWT, refresh token, Google OAuth2, SecurityConfig
├── user/          User, UserRepository, UserService, AccountService, follow user, cài đặt, upload avatar
├── profile/       hồ sơ công khai (ProfileController, ProfileService)
├── topic/         Topic (chuyên mục) + controller/service/repository
├── thread/        ForumThread, ThreadController, ThreadService, ThreadQueryService, ThreadPolicy
├── comment/       Comment + controller/service/repository
├── notification/  inbox + websocket/ (STOMP)
├── search/        Elasticsearch: document, indexer, search API
├── moderation/    ModerationLog (nhật ký kiểm duyệt)
├── admin/         các API quản trị (user, topic, kiểm duyệt, thống kê)
├── bootstrap/     DataInitializer (dữ liệu mẫu cho dev/docker)
└── shared/        dùng chung, KHÔNG phụ thuộc feature nào
    ├── config/    AppProperties (@ConfigurationProperties), Kafka/Redis/Web/OpenApi config
    ├── error/     DomainException + các lớp con, GlobalExceptionHandler, ProblemWriter
    ├── web/       ApiResponse, PageResponse, PageableFactory, rate limit
    ├── event/     outbox: EventPublisher, OutboxRelay, ThreadEvent, CommentEvent
    ├── i18n/      MessageUtil
    ├── security/  SecurityUtils, CustomUserDetails
    └── util/      HtmlSanitizer, UrlValidator...
src/main/resources/
├── application.yml            cấu hình duy nhất (profile dev/docker nằm cuối file)
├── i18n/messages_{en,vi,ja}.properties
└── db/migration/              V1__baseline.sql ... V4__optimistic_locking.sql
```

Luật phụ thuộc (được `ArchitectureTest` kiểm tra tự động, xem bài 04): `shared` không import feature nào,
các feature không phụ thuộc vòng tròn, controller không gọi thẳng repository.

## Thứ tự học

| # | File | Nội dung | Đọc xong hiểu được |
|---|---|---|---|
| 01 | [Java cơ bản](01-java-basics.md) | Kiểu dữ liệu, `switch` expression, text block, Java 25 chạy file đơn | `shared/web/`, `ThreadSortFields` |
| 02 | [OOP trong Java](02-java-oop.md) | Class, interface, enum, **record**, **sealed**, `equals` theo id | `thread/ForumThread.java`, `*Request.java` |
| 03 | [Java nâng cao](03-java-advanced.md) | Generics, Optional, Stream, **pattern matching `switch`**, exception, **virtual threads** | `*Service.java`, `shared/error/` |
| 04 | [Maven và cấu trúc dự án](04-maven-project-structure.md) | `pom.xml`, starter Boot 4, **package-by-feature**, bỏ interface+Impl, **ArchUnit** | `pom.xml`, `ArchitectureTest` |
| 05 | [Spring Core và DI](05-spring-core-di.md) | IoC, bean, constructor injection, **`@ConfigurationProperties` record** | `shared/config/AppProperties.java` |
| 06 | [Spring Boot và REST API](06-spring-boot-rest.md) | `starter-webmvc`, controller, **record DTO**, **`PageResponse`**, Jackson 3 | `thread/ThreadController.java` |
| 07 | [Spring Data JPA](07-spring-data-jpa.md) | Entity, repository, N+1, **`@Version`**, **`Instant`**, **Flyway** | `thread/ForumThread.java`, `db/migration/` |
| 08 | [Validation và Exception](08-validation-exception.md) | Bean Validation, **`ProblemDetail` (RFC 9457)**, `ErrorCode`, exception | `shared/error/` |
| 09 | [Spring Security và JWT](09-spring-security-jwt.md) | Filter chain, access/refresh token, `@PreAuthorize` | `auth/SecurityConfig.java` |
| 10 | [WebSocket realtime](10-websocket.md) | STOMP, broker, xác thực khi handshake | `notification/websocket/` |
| 11 | [Testing](11-testing.md) | JUnit 5, Mockito, `@SpringBootTest`, `@MockitoBean` | `backend/src/test/` |
| 12 | [Kafka events](12-kafka-events.md) | Outbox, producer, consumer, retry/DLT | `shared/event/`, `shared/config/KafkaConfig.java` |
| 13 | [Redis cache](13-redis-cache.md) | `@Cacheable`, `@CacheEvict`, TTL | `thread/ThreadService.java` |
| 14 | [Elasticsearch search](14-elasticsearch-search.md) | Index async, `/api/search` | `search/` |
| 15 | [Observability](15-observability.md) | Actuator, Micrometer, structured logging | `application.yml` (`management.*`) |
| 16 | [Đa luồng và đồng thời](16-concurrency.md) | `Thread`/`Runnable`, race condition, `Atomic*`, `ExecutorService`, `@Async`, `@Scheduled` | `shared/mail/MailDispatcher`, `thread/ThreadViewCounter` |

## Cách học hiệu quả nhất

1. Đọc phần khái niệm và **chạy thử ví dụ nhỏ** (xem bên dưới) trước khi mở code dự án.
2. Mở đúng file trong `backend/` mà bài trỏ tới, tìm lại đoạn vừa học.
3. Làm mục **Bài tập / Tự kiểm tra** ở cuối bài. Đáp án gợi ý nằm ngay dưới câu hỏi.
4. Gặp lỗi lạ: đọc mục **Lỗi hay gặp** của bài tương ứng trước khi tìm kiếm ngoài.

## Chạy thử ví dụ Java mà không cài JDK

Máy chỉ cần Docker. Java 25 chạy được **một file `.java` duy nhất** mà không cần `javac` riêng:

```bash
mkdir -p /tmp/demo && cd /tmp/demo
cat > Hello.java <<'EOF'
void main() {
    IO.println("Xin chào Java 25");
}
EOF
docker run --rm -v "$PWD":/w -w /w maven:3-eclipse-temurin-25 java Hello.java
```

(Image `maven:3-eclipse-temurin-25` cũng là image dự án dùng để build, xem `docker/backend/Dockerfile`.)
Các ví dụ trong bài 01–03 đều chạy được theo cách này, không cần cờ `--enable-preview`.

Chạy test backend của dự án (cần Docker socket cho Testcontainers):

```bash
cd docker
docker compose --profile test run --rm backend-test
```

## Nguồn tham khảo chính thức

- Java SE 25 API: https://docs.oracle.com/en/java/javase/25/docs/api/
- Java Tutorial (dev.java): https://dev.java/learn/
- Spring Boot Reference: https://docs.spring.io/spring-boot/reference/
- Spring Framework Reference: https://docs.spring.io/spring-framework/reference/
- Spring Data JPA: https://docs.spring.io/spring-data/jpa/reference/
- Spring Security: https://docs.spring.io/spring-security/reference/
- Jakarta Bean Validation / Hibernate Validator: https://docs.jboss.org/hibernate/validator/current/reference/en-US/html_single/
- Flyway: https://documentation.red-gate.com/fd/
- springdoc-openapi: https://springdoc.org/
- ArchUnit: https://www.archunit.org/userguide/html/000_Index.html
