# 04. Maven và cấu trúc dự án Spring Boot

> Mục tiêu: đọc được `pom.xml`, biết chạy build/test (kể cả chỉ bằng Docker), hiểu **vì sao dự án chia package theo
> tính năng**, vì sao **không có cặp interface + Impl** cho service, và cách **ArchUnit** giữ kiến trúc không bị lệch.

## 4.1. Maven là gì

### Khái niệm

**Maven** là công cụ build và quản lý dependency. Bạn khai báo **thứ bạn cần** trong `pom.xml` (Project Object Model); Maven
tải thư viện về, biên dịch, chạy test, đóng gói JAR theo một **vòng đời chuẩn**.

### Vì sao cần?

Không có Maven bạn phải tự tải từng file `.jar` (và các thư viện mà chúng phụ thuộc, gọi là *transitive dependency*), tự gõ lệnh `javac`.
Maven làm điều đó lặp lại được trên mọi máy: cùng `pom.xml`, cùng kết quả.

### `mvnw`: Maven Wrapper

Thư mục `backend/` có `mvnw` (Linux/macOS) và `mvnw.cmd` (Windows), cấu hình trong `.mvn/wrapper/maven-wrapper.properties`
(Maven 3.9.x). Wrapper tự tải **đúng phiên bản Maven** nên mọi người trong nhóm build giống nhau mà không cần cài Maven.

## 4.2. Cấu trúc thư mục chuẩn

```
backend/
├── pom.xml
├── mvnw, mvnw.cmd, .mvn/
└── src/
    ├── main/
    │   ├── java/com/forum/...        code ứng dụng
    │   └── resources/                application.yml, i18n/, db/migration/
    └── test/
        └── java/com/forum/...        test (cùng cấu trúc package với main)
```

Maven theo **convention over configuration**: đặt file đúng chỗ thì không phải cấu hình gì thêm. `target/` là thư mục sinh ra khi build
(không commit).

## 4.3. Đọc `pom.xml` của dự án

File thật: [`backend/pom.xml`](../../backend/pom.xml).

### Parent: nguồn gốc của "không cần ghi version"

```xml
<parent>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>4.1.0</version>
</parent>
```

`spring-boot-starter-parent` quản lý phiên bản (một **BOM**: Bill of Materials) của hàng trăm thư viện đã được kiểm tra chạy cùng nhau.
Vì vậy bên dưới bạn ghi `spring-boot-starter-data-jpa` mà **không có `<version>`**: Boot tự chọn bản khớp.
Chỉ những thư viện Boot không quản lý (springdoc, jjwt, ArchUnit, jsoup, Testcontainers...) mới phải khai báo version.

### Properties

```xml
<properties>
    <java.version>25</java.version>
    <jjwt.version>0.13.0</jjwt.version>
    <springdoc.version>3.2.1</springdoc.version>
    <archunit.version>1.4.1</archunit.version>
    <testcontainers.version>2.0.5</testcontainers.version>
    ...
</properties>
```

`java.version` quyết định mức ngôn ngữ biên dịch (**25** → dùng được pattern matching, record, sealed, virtual thread...).
Gom version vào `<properties>` để đổi một chỗ.

### Starter: gói dependency theo mục đích

Một **starter** là một dependency "rỗng" kéo theo cả bộ thư viện cho một mục đích. Một số starter của dự án:

| Starter | Dùng để |
|---|---|
| `spring-boot-starter-webmvc` | REST API: Spring MVC + Tomcat + Jackson 3 |
| `spring-boot-starter-data-jpa` | JPA + Hibernate + Spring Data |
| `spring-boot-starter-flyway` + `flyway-mysql` | chạy migration lúc khởi động (cần module riêng cho từng loại DB) |
| `spring-boot-starter-validation` | Bean Validation (`@NotBlank`, `@Valid`) |
| `spring-boot-starter-security` | Spring Security |
| `spring-boot-starter-security-oauth2-client` | đăng nhập Google |
| `spring-boot-starter-kafka` | Kafka |
| `spring-boot-starter-actuator` | `/actuator/health`, metrics |

> **Khác bản cũ.** Boot 4 **tách nhỏ (modularize)** các starter. `spring-boot-starter-web` (Boot 3) nay bị đánh dấu deprecated, thay bằng
> `spring-boot-starter-webmvc`. Flyway và Kafka có starter riêng (`spring-boot-starter-flyway`, `spring-boot-starter-kafka`): auto-configuration của chúng nằm trong module riêng, cần khai starter tương ứng thì mới chạy.
> Test cũng có starter riêng theo công nghệ: `spring-boot-starter-webmvc-test`, `spring-boot-starter-data-jpa-test`.
> JSON mặc định là **Jackson 3** (package `tools.jackson.*`), không còn là Jackson 2. Gặp tutorial dùng `starter-web`/`@MockBean`/`com.fasterxml.jackson.databind` là tutorial cho Boot 3.

### Scope

| Scope | Có lúc biên dịch | Có lúc chạy | Ví dụ |
|---|---|---|---|
| `compile` (mặc định) | có | có | `spring-boot-starter-webmvc` |
| `runtime` | không | có | `mysql-connector-j` (code không import driver trực tiếp) |
| `test` | không (chỉ khi biên dịch test) | chỉ khi test | `spring-boot-starter-test`, `archunit-junit5` |
| `optional` | có | không truyền cho người dùng artifact | `lombok` |

### Lombok và `annotationProcessorPaths`

```xml
<plugin>
    <!-- JDK 23+ no longer runs annotation processors found on the classpath: declare Lombok explicitly -->
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-compiler-plugin</artifactId>
    <configuration>
        <annotationProcessorPaths>
            <path>
                <groupId>org.projectlombok</groupId>
                <artifactId>lombok</artifactId>
            </path>
        </annotationProcessorPaths>
    </configuration>
</plugin>
```

Lombok sinh code lúc biên dịch bằng *annotation processor*. Từ JDK 23 trở đi, `javac` **không còn tự động** chạy processor tìm thấy trên classpath,
nên phải khai báo tường minh. Nếu thiếu, build báo "cannot find symbol: method getId()". Plugin `spring-boot-maven-plugin` thì loại Lombok khỏi JAR cuối (không cần lúc chạy).

## 4.4. Vì sao bỏ interface + Impl

### Mẫu cũ

```
service/ThreadService.java          (interface: chỉ chữ ký)
service/impl/ThreadServiceImpl.java (một implementation duy nhất)
```

### Vì sao từng phổ biến

Hai lý do lịch sử: (1) Spring ngày xưa tạo proxy cho `@Transactional` bằng JDK dynamic proxy, cần interface; (2) muốn "đổi implementation sau này" và
mock trong test dễ.

### Vì sao không còn cần

1. **Proxy**: Spring dùng CGLIB (proxy bằng kế thừa class) từ lâu, không cần interface cho `@Transactional`, `@Cacheable`.
2. **Mock**: Mockito mock được class cụ thể, và `@MockitoBean` (của Spring Framework, thay thế `@MockBean` cũ của Boot) thay một bean bằng mock trong context.
3. **"Đổi implementation sau này" gần như không xảy ra** với service nghiệp vụ. Nếu xảy ra, tách interface mất vài phút bằng IDE (Extract Interface).
4. Chi phí thật: mỗi thay đổi chữ ký phải sửa hai file; điều hướng trong IDE nhảy vào interface rồi phải tìm Impl; số file nhân đôi, che mất cấu trúc thật.

### Khi nào VẪN giữ interface

Khi có **từ hai implementation trở lên thật sự**, hoặc ranh giới cần cắm vào từ bên ngoài. Trong dự án còn hai interface như vậy:

| Interface | Implementation | Chọn bằng |
|---|---|---|
| `EmailVerificationNotifier` | `MailEmailVerificationNotifier`, `LoggingEmailVerificationNotifier` | `@ConditionalOnProperty("spring.mail.host")` |
| `PasswordResetNotifier` | `MailPasswordResetNotifier`, `LoggingPasswordResetNotifier` (profile `!production`), `UnconfiguredPasswordResetNotifier` (profile `production`) | `@ConditionalOnProperty` + `@Profile` |

Ngoài ra Spring Data repository vẫn là `interface`: bản chất khác. Bạn chỉ khai báo hợp đồng, Spring **sinh** cài đặt lúc chạy (bài 07).

Quy tắc ngón tay cái: **`class` cụ thể mặc định, tách interface khi có implementation thứ hai.**

## 4.5. Cấu trúc package: theo tính năng, không theo tầng

### Package-by-layer (kiểu cũ)

```
com.forum/
├── controller/  ThreadController, CommentController, TopicController, ...
├── service/     ThreadService, CommentService, ... (+ impl/)
├── repository/  ThreadRepository, CommentRepository, ...
├── entity/      Thread, Comment, User, ...
└── dto/         request/ , response/
```

Vấn đề: thêm hay sửa một tính năng (ví dụ "thread") phải mở **năm thư mục**. Mọi class đều `public` vì lớp này phải thấy lớp kia xuyên thư mục,
nên không còn ranh giới giữa các tính năng.

### Package-by-feature (dự án này)

```
com.forum/
├── thread/   ForumThread, ThreadController, ThreadService (ghi), ThreadQueryService (đọc),
│             ThreadRepository,
│             ThreadCreateRequest, ThreadResponse, ThreadStatus, ThreadPolicy, ...
├── comment/  Comment, CommentController, CommentService, CommentRepository, ...
├── topic/    ...
├── user/ auth/ notification/ search/ moderation/ admin/
└── shared/   config/ error/ web/ event/ i18n/ security/ util/
```

Lợi ích:

- **Gần nhau thì đổi cùng nhau**: sửa tính năng "thread" chỉ đụng thư mục `thread/`.
- **Có thể dùng package-private** (không ghi `public`) cho những thứ nội bộ của feature, nên ranh giới có thật. Dự án làm vậy với controller, listener, config và các service chỉ dùng trong feature (`ThreadQueryService`, `SearchIndexer`, `NotificationService`...); chỉ entity, DTO, enum và API mà feature khác gọi mới `public`.
- Đọc cây thư mục là biết hệ thống làm gì (thread, comment, topic...) thay vì chỉ thấy "controller, service".
- Tách thành module/microservice về sau dễ hơn nhiều.

### Luật phụ thuộc

1. `shared` là **lá**: không import feature nào (nó phục vụ tất cả).
2. Các feature **không phụ thuộc vòng tròn**: nếu `thread` dùng `topic` thì `topic` không được dùng lại `thread`.
3. Controller đi qua service, **không gọi thẳng repository**.

Một tình huống thật cho thấy luật 2: API "danh sách thread của một topic" là `GET /api/topics/{topicId}/threads`. Về URL nó thuộc topic, nhưng nó cần
`ThreadService`. Nếu đặt trong `TopicController` thì `topic → thread`, mà `thread` đã phụ thuộc `topic` (thread có `Topic topic`) → vòng. Dự án đặt
[`TopicThreadController`](../../backend/src/main/java/com/forum/thread/TopicThreadController.java) **trong package `thread`** và ghi rõ lý do:

```java
/** Threads of one topic. Lives in {@code thread} so that {@code topic} does not depend on it. */
@RestController
@RequestMapping("/api/topics/{topicId}/threads")
public class TopicThreadController { ... }
```

### Vai trò của từng vùng

| Package | Chứa | Ghi chú |
|---|---|---|
| `auth` | login, JWT, refresh token, Google OAuth2, `SecurityConfig` | bài 09 |
| `user` | `User`, tài khoản (disable/enable), cài đặt, upload avatar, follow user | |
| `profile` | hồ sơ công khai `/api/users/{id}` | |
| `thread`, `comment`, `topic` | nghiệp vụ diễn đàn | |
| `notification` | inbox + `websocket/` | bài 10 |
| `search` | Elasticsearch | bài 14 |
| `moderation`, `admin` | kiểm duyệt, API quản trị | |
| `bootstrap` | `DataInitializer`: dữ liệu mẫu cho profile `dev`/`docker` | |
| `shared` | hạ tầng dùng chung | không phụ thuộc feature |

## 4.6. ArchUnit: biến luật kiến trúc thành test

### Khái niệm và vì sao

Luật kiến trúc nếu chỉ nằm trong tài liệu sẽ bị phá dần mà không ai hay. **ArchUnit** cho phép viết luật đó thành **test JUnit**: vi phạm thì build đỏ.

File thật: [`ArchitectureTest.java`](../../backend/src/test/java/com/forum/ArchitectureTest.java).

```java
@AnalyzeClasses(packages = "com.forum", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String[] FEATURES = {
        "com.forum.auth..", "com.forum.user..", "com.forum.topic..", "com.forum.thread..", "com.forum.comment..",
        "com.forum.notification..", "com.forum.search..", "com.forum.admin..", "com.forum.moderation.."
    };

    @ArchTest
    static final ArchRule shared_does_not_depend_on_features =
        noClasses().that().resideInAPackage("com.forum.shared..")
            .should().dependOnClassesThat().resideInAnyPackage(FEATURES);

    @ArchTest
    static final ArchRule features_are_free_of_cycles =
        slices().matching("com.forum.(*)..").should().beFreeOfCycles();

    @ArchTest
    static final ArchRule controllers_do_not_touch_repositories =
        noClasses().that().haveSimpleNameEndingWith("Controller")
            .should().dependOnClassesThat().haveSimpleNameEndingWith("Repository");
}
```

Đọc từng luật:

- `..` trong `"com.forum.shared.."` = package đó và mọi package con.
- `slices().matching("com.forum.(*)..")`: mỗi giá trị `(*)` (`thread`, `comment`, ...) là một "lát" (slice); `beFreeOfCycles()` cấm vòng phụ thuộc giữa các lát.
- Luật 3 dựa vào **quy ước đặt tên** (`...Controller`, `...Repository`), một lý do nữa để giữ tên nhất quán.

Dependency của ArchUnit khai báo scope `test` trong `pom.xml` (`archunit-junit5`), và `ImportOption.DoNotIncludeTests` để chỉ phân tích code chính.

### Spring Modulith: lựa chọn khác

Spring Modulith cũng kiểm tra ranh giới module (`ApplicationModules.verify()`), kèm sự kiện giữa module và tài liệu sinh tự động. Kế hoạch refactor có cân nhắc nó;
hiện dự án dùng **ArchUnit** vì nhẹ và đủ cho ba luật ở trên. Khi số feature lớn lên, đáng xem xét Modulith.

### Lỗi hay gặp

- Thêm import từ `shared` sang một feature (ví dụ `shared/security` dùng `UserRole` của `user`): `shared_does_not_depend_on_features` đỏ. Cách sửa: đưa phần cần dùng xuống `shared`, hoặc đảo hướng phụ thuộc.
- Hai feature gọi qua lại: `features_are_free_of_cycles` đỏ. Cách sửa: tách phần chung xuống `shared`, hoặc đặt class kết nối vào feature "phụ thuộc nhiều hơn" (như `TopicThreadController`).
- Controller inject repository "cho nhanh": luật 3 đỏ; hãy thêm method vào service.

## 4.7. Các lệnh build cần thuộc

Chạy từ thư mục `backend/` (nếu máy có JDK 25):

| Lệnh | Việc |
|---|---|
| `./mvnw clean` | xoá `target/` |
| `./mvnw compile` | biên dịch |
| `./mvnw test` | chạy test |
| `./mvnw package` | đóng gói `target/forum-backend-0.0.1-SNAPSHOT.jar` |
| `./mvnw spring-boot:run` | chạy ứng dụng (dùng `-Dspring-boot.run.profiles=dev`) |

**Chỉ có Docker** (không cần JDK): dùng image Maven + JDK 25 (đã dùng làm tài liệu này):

```bash
cd backend
docker run --rm -v "$PWD":/app -v "$HOME/.m2":/root/.m2 -w /app \
  maven:3-eclipse-temurin-25 mvn -B -q -Dtest=ArchitectureTest test
```

Test tích hợp (`extends IntegrationTestBase`) khởi động MySQL, Redis bằng **Testcontainers** nên cần truy cập Docker socket; để chạy toàn bộ dùng compose của dự án:

```bash
cd docker
docker compose --profile test run --rm backend-test
```

`Dockerfile` backend dựng image qua các bước: `mvn package` → tách JAR thành các lớp (`-Djarmode=tools ... extract --layers`) → chạy trên `eclipse-temurin:25-jre-alpine`
bằng người dùng không phải root.

## 4.8. Cấu hình ứng dụng: `application.yml`

File thật: [`application.yml`](../../backend/src/main/resources/application.yml). Đây là **nơi cấu hình duy nhất**; mọi giá trị đều ghi đè được bằng biến môi trường.

### Cú pháp `${BIEN_MOI_TRUONG:mac_dinh}`

```yaml
spring:
  datasource:
    url: jdbc:mysql://${MYSQL_HOST:localhost}:${MYSQL_PORT:3306}/${MYSQL_DATABASE:forum_db}?...
    username: ${MYSQL_USER:forum_user}
    password: ${MYSQL_PASSWORD:forum_pass}
```

Có biến môi trường `MYSQL_HOST` thì dùng, không thì `localhost`. Cùng một file chạy được ở máy dev, Docker, Kubernetes.

Ngoài ra Spring có **relaxed binding**: `SPRING_DATA_REDIS_HOST` tự ánh xạ vào `spring.data.redis.host`, `APP_FRONTEND_URL` vào `app.frontend-url`,
không cần khai `${...}` cho từng khoá (xem bài 05).

### Profile

Cuối file có nhiều "tài liệu" YAML ngăn bằng `---`, mỗi cái kích hoạt theo profile:

```yaml
---
spring:
  config:
    activate:
      on-profile: docker
  elasticsearch:
    uris: http://elasticsearch:9200
  kafka:
    bootstrap-servers: kafka:9092
  data:
    redis:
      host: redis
```

Chọn profile: `SPRING_PROFILES_ACTIVE=docker` (Docker compose đặt sẵn) hoặc `--spring.profiles.active=dev`. Dự án có hai khối profile trong file chính: `dev` (chạy local, bật SQL log) và `docker`; riêng profile `test` có file `src/test/resources/application-test.yml`.
Mọi thứ ngoài hai khối này dùng chung, nên **không có `application-dev.yml`, `application-docker.yml` riêng**.

### `ddl-auto` và Flyway: cảnh báo quan trọng

```yaml
spring:
  jpa:
    hibernate:
      # The schema is owned by Flyway (db/migration); Hibernate only checks that entities match it.
      ddl-auto: validate
```

`ddl-auto` điều khiển việc Hibernate tự sửa schema. `create`/`create-drop`/`update` rất tiện lúc học nhưng **nguy hiểm** ở môi trường thật (có thể xoá hoặc sửa bảng
ngoài ý muốn, không theo dõi được lịch sử). Dự án dùng **`validate`**: Hibernate chỉ **kiểm tra** entity khớp schema, còn schema do **Flyway** quản lý bằng các file
`V1__baseline.sql`, `V2__...`. Chi tiết ở bài [07](07-spring-data-jpa.md#77-flyway-schema-là-code-có-phiên-bản).

## Lỗi hay gặp (tổng hợp)

| Triệu chứng | Nguyên nhân | Cách sửa |
|---|---|---|
| `cannot find symbol: method getXxx()` | Lombok không chạy | khai báo `annotationProcessorPaths` (JDK 23+) |
| `release version 25 not supported` | JDK cài trên máy thấp hơn 25 | dùng JDK 25 hoặc image `maven:3-eclipse-temurin-25` |
| `Schema-validation: missing table ...` | `ddl-auto: validate` nhưng migration chưa chạy / thiếu | kiểm tra Flyway log và file `db/migration/` |
| Tutorial dùng `spring-boot-starter-web` / `@MockBean` không chạy | tutorial cho Boot 3 | dùng `starter-webmvc`, `@MockitoBean` (bài 11) |
| `ArchitectureTest` đỏ sau khi thêm import | vi phạm luật phụ thuộc | xem mục 4.6 |
| `docker compose restart` không nhận biến `.env` mới | `restart` không đọc lại env | `docker compose up -d` để tạo lại container |

## Bài tập / Tự kiểm tra

1. Mở `pom.xml`. Dependency nào không có `<version>`, và vì sao? Dependency nào bắt buộc có `<version>`?
2. Vì sao `mysql-connector-j` có `scope=runtime` còn `archunit-junit5` có `scope=test`?
3. Chạy lệnh Docker ở mục 4.7 để thực thi `ArchitectureTest`. Sau đó thử thêm một import từ một class trong `shared/` sang `com.forum.user.UserRole`
   (trên **bản sao** của mã nguồn!) và chạy lại, quan sát luật nào đỏ.
4. Liệt kê ba lợi ích của package-by-feature và một trường hợp bạn có thể gặp vòng phụ thuộc giữa hai feature. Giải quyết ra sao?
5. Giải thích bằng ba câu vì sao `ThreadService` không có interface, còn `PasswordResetNotifier` thì có.
6. Tìm trong `application.yml` hai nơi dùng cú pháp `${...:mặc định}` và một khoá chỉ có tác dụng ở profile `docker`.

## Liên hệ dự án

- `backend/pom.xml`: starter Boot 4, version quản lý bằng BOM, Lombok processor.
- `src/test/java/com/forum/ArchitectureTest.java`: luật kiến trúc.
- `thread/TopicThreadController.java`: ví dụ tránh vòng phụ thuộc.
- `auth/*Notifier*.java`: nơi duy nhất còn interface cho service.
- `docker/backend/Dockerfile`: build bằng Maven + JDK 25, chạy trên JRE 25 không root.

---

Trước: [03. Java nâng cao](03-java-advanced.md) | Tiếp theo: [05. Spring Core và DI](05-spring-core-di.md)
