# 11. Testing: JUnit 5, Mockito, Spring Boot Test, Testcontainers, ArchUnit

> Thư mục [`backend/src/test/java/com/forum/`](../../backend/src/test/java/com/forum/) và
> [`backend/src/test/resources/application-test.yml`](../../backend/src/test/resources/application-test.yml).
> Nền tảng chung cho test tích hợp:
> [`support/IntegrationTestBase.java`](../../backend/src/test/java/com/forum/support/IntegrationTestBase.java).

**Sau bài này bạn sẽ:**

1. Hiểu vì sao viết test và chọn đúng *loại* test (đơn vị, tích hợp, kiến trúc).
2. Viết unit test bằng JUnit 5 + Mockito + AssertJ.
3. Viết test tích hợp bằng `@SpringBootTest`, `MockMvc`, `@MockitoBean` (Spring Boot 4) và Testcontainers.
4. Chạy toàn bộ bộ test của dự án chỉ bằng Docker, không cần JDK trên máy.

---

## 11.1. Vì sao test, và test cái gì

Test là **bằng chứng tự động** rằng hành vi vẫn đúng sau khi sửa code. Ba lợi ích thực tế:

- Refactor không sợ: dự án vừa đổi sang Spring Boot 4, Java 25, Jackson 3, Flyway: sai chỗ nào, test báo ngay.
- Test là tài liệu sống: `refreshRotatesTokenAndRetiredTokenRevokesTheFamily` nói rõ hơn một đoạn văn.
- Các lỗi bảo mật (bài [09](09-spring-security-jwt.md)) chỉ "hết" khi có test chứng minh, ví dụ ma trận 401/403.

### Kim tự tháp test

```
          /\
         /  \    Ít, chậm, sát thực tế: tích hợp (SpringBootTest + MySQL/Redis thật)
        /----\
       /      \  Vừa phải: slice test (@WebMvcTest, @DataJpaTest)
      /--------\
     /          \ Nhiều, nhanh, rẻ: unit test (Mockito, không có Spring)
    /____________\
```

Quy tắc ngón tay cái: **đẩy logic nghiệp vụ xuống tầng có thể unit-test nhanh**, và chỉ dùng test tích hợp cho thứ mock không chứng minh được: SQL thật, lazy loading, serialize Redis, cấu hình bảo mật.

### Bộ test thật của dự án: 97 test

| Loại | Số lượng | Ví dụ | Chạy với |
|---|---|---|---|
| Unit test (Mockito) | phần lớn | `ThreadPolicyTest`, `CommentServiceTest`, `GoogleAuthServiceTest`, `JwtChannelInterceptorTest`, `StompSessionsTest` | JUnit + Mockito, không khởi động Spring |
| Tích hợp toàn ứng dụng | ~10 lớp | `AuthSessionFlowTest`, `AccessControlMatrixTest`, `ForumFlowTest`, `OutboxTest`, `ProblemResponseTest`, `GoogleRedirectFlowTest`, `ApplicationStartupTest` | Spring Boot thật + MySQL và Redis thật (Testcontainers) |
| Kiến trúc | 3 quy tắc | `ArchitectureTest` | ArchUnit |

Cách đếm ra 97: **88** method `@Test`, **+6** ca của một `@ParameterizedTest` (`JwtSecretValidatorTest`: `null`, rỗng và 4 chuỗi), **+3** quy tắc `@ArchTest`. Số này phản ánh mã nguồn hiện tại và thay đổi khi bạn thêm test.

---

## 11.2. Công cụ nền tảng

`pom.xml` của dự án dùng **starter test theo module** (Spring Boot 4 tách bộ test cũ thành nhiều module nhỏ hơn):

| Dependency | Cho gì |
|---|---|
| `spring-boot-starter-test` | JUnit 5 (Jupiter), AssertJ, Mockito, Hamcrest, JSONPath, Spring Test |
| `spring-boot-starter-webmvc-test` | `@AutoConfigureMockMvc`, `@WebMvcTest`, `MockMvc` |
| `spring-boot-starter-data-jpa-test` | `@DataJpaTest` (dự án khai báo nhưng chưa dùng slice này) |
| `spring-security-test` | tiện ích test bảo mật |
| `spring-boot-testcontainers` + `testcontainers-junit-jupiter` + `testcontainers-mysql` | container thật cho test |
| `archunit-junit5` | test kiến trúc |

Thay đổi so với Boot 3 mà bạn sẽ gặp ngay:

- **`@MockBean` / `@SpyBean` không còn** trong Spring Boot 4 (đã kiểm: `spring-boot-test-4.1.0.jar` không có chúng). Thay bằng **`@MockitoBean` / `@MockitoSpyBean`** của chính Spring Framework: `org.springframework.test.context.bean.override.mockito.MockitoBean`.
- `@AutoConfigureMockMvc` chuyển sang gói `org.springframework.boot.webmvc.test.autoconfigure` (xem `import` trong `IntegrationTestBase`).
- Testcontainers 2.x đổi tên artifact và gói: `org.testcontainers:testcontainers-mysql`, lớp `org.testcontainers.mysql.MySQLContainer` (không còn generic `MySQLContainer<?>`).
- Có thêm `MockMvcTester` (API AssertJ cho MockMvc) và `RestTestClient`; dự án vẫn dùng `MockMvc` kiểu cũ, cả hai đều hợp lệ.

---

## 11.3. Unit test: JUnit 5 + Mockito + AssertJ

### Cấu trúc một test: Arrange - Act - Assert

```java
@Test
void lockedAndArchivedThreadsRejectMemberWrites() {
    userHasRole(MEMBER, UserRole.USER);                                        // Arrange
    for (ThreadStatus status : new ThreadStatus[] {ThreadStatus.LOCKED, ThreadStatus.ARCHIVED}) {
        assertThatThrownBy(() -> helper.requireWritableThread(threadWith(status), MEMBER))   // Act + Assert
            .isInstanceOf(ForbiddenException.class)
            .hasMessage("thread.locked");
    }
}
```

([`ThreadPolicyTest`](../../backend/src/test/java/com/forum/thread/ThreadPolicyTest.java).) Tên method mô tả **hành vi**, không phải tên hàm.

### Mockito: thay phụ thuộc bằng "đồ giả"

Unit test chỉ kiểm **một lớp**; các phụ thuộc (repository, policy, publisher) được thay bằng mock. Cú pháp của dự án:

```java
@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

    @Mock CommentRepository commentRepository;
    @Mock ThreadPolicy threadPolicy;
    @Mock EventPublisher eventPublisher;
    ...

    @BeforeEach
    void setUp() {
        service = new CommentService(commentRepository, threadRepository, topicRepository, userRepository,
            commentMapper, threadPolicy, eventPublisher, threadDetailCache);
        ...
        when(threadPolicy.requireReadableThread(THREAD_ID, MEMBER)).thenReturn(lockedThread);
    }

    @Test
    void createCommentOnLockedThreadIsRejected() {
        assertThatThrownBy(() -> service.createComment(THREAD_ID, request, MEMBER))
            .isInstanceOf(ForbiddenException.class)
            .hasMessage("thread.locked");
        verify(commentRepository, never()).save(any());     // không có gì được ghi
    }
}
```

([`CommentServiceTest`](../../backend/src/test/java/com/forum/comment/CommentServiceTest.java).) Nhờ constructor injection (bài [05](05-spring-core-di.md)), test tự `new CommentService(...)` với các mock mà không cần Spring: nhanh và không có phép màu. Lệnh `verify(..., never())` chứng minh **tác dụng phụ không xảy ra**: test ca lỗi mà thiếu bước này dễ "xanh giả".

Các hàm hay dùng: `when(x.foo()).thenReturn(y)`, `verify(x).foo()`, `verify(x, never()).foo()`, `any()`, `eq()`, `ArgumentCaptor`.

### Đừng mock quá tay

- Không mock kiểu dữ liệu đơn giản (`record`, entity): dựng thật bằng `new`.
- Mock quá nhiều khiến test chỉ kiểm "gọi A rồi B" mà không kiểm hành vi: khi refactor test vỡ dù hành vi đúng.
- Điều mock **không** chứng minh được: câu SQL đúng không, ánh xạ entity có khớp bảng không, JSON Redis đọc lại được không. Đó là việc của test tích hợp (11.4).

### Test tham số hoá

Một test, nhiều đầu vào ([`JwtSecretValidatorTest`](../../backend/src/test/java/com/forum/auth/JwtSecretValidatorTest.java)):

```java
@ParameterizedTest
@NullAndEmptySource
@ValueSource(strings = { "short", "forum_secret_key_change_in_production_...", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa" })
void rejectsMissingShortPlaceholderOrLowEntropySecrets(String secret) {
    assertThatThrownBy(() -> JwtSecretValidator.validate(secret)).isInstanceOf(IllegalStateException.class);
}
```

---

## 11.4. Test tích hợp: Spring Boot Test + Testcontainers

### Vì sao không dùng H2/mock cho DB

Test chạy trên H2 (DB giả trong bộ nhớ) đi qua dù production dùng MySQL là một "xanh giả" kinh điển: khác dialect, khác kiểu `enum`, khác hành vi khoá. Dự án dùng **Flyway** + `ddl-auto: validate` (bài [07](07-spring-data-jpa.md)): chỉ chạy trên **MySQL thật** mới chứng minh migration và entity khớp nhau. **Testcontainers** khởi động container Docker thật (MySQL 8.4, Redis 7) cho test rồi dọn đi.

### Nền tảng `IntegrationTestBase`

```java
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTestBase {

    private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");
    private static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    static {
        MYSQL.start();
        REDIS.start();
    }

    @DynamicPropertySource
    static void containerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @MockitoBean SearchService searchService;
    @MockitoBean SearchDocumentRepository searchDocumentRepository;

    @Autowired protected MockMvc mockMvc;
    ...
}
```

Giải nghĩa từng quyết định:

- **`@SpringBootTest`** dựng cả `ApplicationContext` thật; **`@AutoConfigureMockMvc`** thêm `MockMvc` để gọi controller qua toàn bộ filter chain (cả Spring Security) mà không mở cổng mạng.
- **`@ActiveProfiles("test")`** nạp [`application-test.yml`](../../backend/src/test/resources/application-test.yml): tắt listener Kafka (`spring.kafka.listener.auto-startup: false`), tắt outbox relay (`app.outbox.enabled: false`), tắt health check ES/mail, trỏ ES tới cổng không tồn tại.
- **Container `static` + khởi động trong khối `static {}`**: mỗi JVM chỉ khởi động MySQL/Redis **một lần** và mọi lớp test con dùng chung (khởi động container là phần đắt nhất). Container tự dọn bởi Ryuk của Testcontainers khi JVM thoát.
- **`@DynamicPropertySource`**: cổng container được cấp ngẫu nhiên, nên phải điền động vào `Environment` (không thể viết cứng trong YAML). Spring Boot còn có `@ServiceConnection` (tự tạo `ConnectionDetails`, không cần `@DynamicPropertySource`); dự án chọn cách tường minh này vì dùng chung một container cho cả bộ.
- **`@MockitoBean`** thay bean thật trong `ApplicationContext` bằng mock Mockito. Ở đây thay `SearchService` và `SearchDocumentRepository`: **Elasticsearch và Kafka được thay bằng mock/tắt** vì hành vi của chúng đã có test riêng, và khởi động broker/ES chỉ làm mỗi lần dựng context chậm đi. Nguyên tắc: *test tích hợp chứng minh phần ghép nối của thứ bạn thật sự cần chứng minh*, không phải mọi hạ tầng.

Lưu ý quan trọng về tốc độ: Spring **cache `ApplicationContext`** giữa các lớp test. Mọi khác biệt về `@MockitoBean`/`@TestPropertySource` tạo ra context **mới** (chậm). Đó là lý do mock được đặt ở lớp cha để tất cả lớp con dùng cùng một context; `GoogleRedirectFlowTest` dùng `@TestPropertySource` nên mất thêm một lần dựng context, và đó là chủ đích (cần credential Google giả).

### Một test tích hợp hoàn chỉnh

[`AuthSessionFlowTest`](../../backend/src/test/java/com/forum/AuthSessionFlowTest.java), đi một vòng *đăng ký -> đăng nhập -> refresh -> dùng lại token cũ*:

```java
@Test
void refreshRotatesTokenAndRetiredTokenRevokesTheFamily() throws Exception {
    register("sess2");
    String first = refreshCookieValue(login("sess2"));

    MvcResult rotated = refresh(first).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.token").isNotEmpty())
        .andExpect(jsonPath("$.data.user.username").value("sess2")).andReturn();
    String second = refreshCookieValue(rotated);
    assertThat(second).isNotEqualTo(first);

    // Replaying the retired token is theft: it fails AND kills the legitimate successor.
    refresh(first).andExpect(status().isUnauthorized());
    refresh(second).andExpect(status().isUnauthorized());
}
```

`MockMvc`: `perform(post(...))` dựng request giả -> `andExpect(status()...)` / `jsonPath(...)` kiểm response. Các helper `register`, `login`, `refresh` giữ test dễ đọc. Mỗi test dùng username riêng (`sess1`, `sess2`...) vì container **dùng chung** giữa các test; test không được dựa vào trạng thái của test khác.

### Test ma trận 401/403

[`AccessControlMatrixTest`](../../backend/src/test/java/com/forum/AccessControlMatrixTest.java) kiểm cùng lúc: ẩn danh -> 401 và có `WWW-Authenticate: Bearer`; token rác -> 401; role `USER`/`MODERATOR`/`ADMIN` đối với `/api/admin/...` -> 403/200 đúng; reindex chỉ `ADMIN`. Test kiểu bảng như vậy là cách rẻ nhất để canh các lỗi phân quyền.

### Test chứng minh thứ mock không chứng minh được

- [`ForumFlowTest`](../../backend/src/test/java/com/forum/ForumFlowTest.java): tạo thread, đọc danh sách **hai lần** (lần đầu nạp cache Redis, lần hai đọc từ cache) trên MySQL + Redis thật; canh lazy loading khi `open-in-view` tắt, entity khớp schema, và vòng JSON của Redis (bài [13](13-redis-cache.md)).
- [`OutboxTest`](../../backend/src/test/java/com/forum/shared/event/OutboxTest.java): event chỉ tồn tại khi transaction commit; publish ngoài transaction bị từ chối; relay gửi thành công hoặc retry hoặc chuyển `FAILED` (bài [12](12-kafka-events.md)).
- [`ApplicationStartupTest`](../../backend/src/test/java/com/forum/ApplicationStartupTest.java): Flyway đã áp migration V1 và `/actuator/health` công khai.
- [`ProblemResponseTest`](../../backend/src/test/java/com/forum/ProblemResponseTest.java): JSON sai, thiếu field, sai method đều trả 4xx dạng `application/problem+json`, không bao giờ 500.

### Slice test (đáng biết, dự án chưa dùng)

`@WebMvcTest(Controller.class)` chỉ dựng tầng web (controller, `@ControllerAdvice`, filter, Spring Security) và yêu cầu `@MockitoBean` cho service. `@DataJpaTest` chỉ dựng JPA + DB. Chúng nhanh hơn `@SpringBootTest` nhưng với bảo mật tuỳ biến nhiều như dự án này, một test tích hợp đầy đủ cho kết quả đáng tin hơn. Biết cả ba để chọn khi cần.

---

## 11.5. Test kiến trúc với ArchUnit

Code review khó phát hiện "ai import ai". ArchUnit biến quy ước thành test ([`ArchitectureTest`](../../backend/src/test/java/com/forum/ArchitectureTest.java)):

```java
@AnalyzeClasses(packages = "com.forum", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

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

Ba quy tắc bảo vệ cấu trúc *package-by-feature* (bài [04](04-maven-project-structure.md)):

1. `shared` là lá: nó không được phụ thuộc vào bất kỳ feature nào.
2. Các feature **không có vòng phụ thuộc** (`auth` <-> `user` chẳng hạn). Đó là lý do module `auth` phát sự kiện `UserSessionsEnded` thay vì gọi trực tiếp module WebSocket (bài [10](10-websocket.md)).
3. Controller đi qua service, không chọc thẳng repository.

Dự án **không** dùng Spring Modulith (`pom.xml` không có `spring-modulith`, không có `ApplicationModules.verify()`): ArchUnit thuần là đủ cho ba quy tắc trên. Spring Modulith là lựa chọn thay thế nếu bạn muốn kiểm tra ở mức "module" kèm sơ đồ và test sự kiện giữa các module; hãy coi đó là hướng mở rộng, không phải thứ có trong code hiện tại.

---

## 11.6. Chạy test chỉ bằng Docker

Máy phát triển **không cần JDK/Maven**. Từ thư mục `docker/`:

```bash
cd docker
docker compose --profile test run --rm backend-test
```

Profile `test` trong [`compose.yaml`](../../docker/compose.yaml):

```yaml
backend-test:
  profiles: [test]
  image: maven:3-eclipse-temurin-25
  working_dir: /src/backend
  volumes:
    - ../backend:/src/backend
    - maven_cache:/root/.m2
    - /var/run/docker.sock:/var/run/docker.sock
  environment:
    TESTCONTAINERS_HOST_OVERRIDE: host.docker.internal
  extra_hosts:
    - "host.docker.internal:host-gateway"
  command: ["mvn", "-B", "verify"]
```

Từng dòng giải quyết một vấn đề:

| Dòng | Vì sao |
|---|---|
| `profiles: [test]` | Container này không chạy khi `docker compose up`; chỉ chạy khi gọi tường minh `--profile test` |
| `image: maven:3-eclipse-temurin-25` | Có sẵn JDK 25 + Maven |
| `../backend:/src/backend` | Mount mã nguồn vào container |
| `maven_cache:/root/.m2` | Volume đặt tên để dependency Maven chỉ tải lần đầu |
| `/var/run/docker.sock` | **Testcontainers cần nói chuyện với Docker daemon** để khởi động MySQL/Redis. Container test dùng daemon của máy chủ (kiểu "Docker-out-of-Docker"): MySQL/Redis là container **anh em**, không phải con |
| `TESTCONTAINERS_HOST_OVERRIDE` + `extra_hosts` | Container test phải kết nối được tới cổng mà MySQL/Redis map ra ở **máy chủ**: `host.docker.internal` trỏ về host |
| `mvn -B verify` | `-B` batch mode (log gọn); `verify` chạy mọi giai đoạn tới sau test |

Mẹo thường dùng:

```bash
# Chỉ một lớp test
docker compose --profile test run --rm backend-test mvn -B test -Dtest=OutboxTest

# Một method
docker compose --profile test run --rm backend-test mvn -B test -Dtest=AuthSessionFlowTest#refreshRotatesTokenAndRetiredTokenRevokesTheFamily

# Chỉ test kiến trúc (nhanh, không cần Docker socket)
docker compose --profile test run --rm backend-test mvn -B test -Dtest=ArchitectureTest
```

Kết quả: dòng cuối `Tests run: 97, Failures: 0, Errors: 0` và `BUILD SUCCESS` (số lượng sẽ đổi khi dự án thêm test). Báo cáo nằm ở `backend/target/surefire-reports/`.

**Lỗi thường gặp**

| Hiện tượng | Nguyên nhân / cách xử lý |
|---|---|
| `Could not find a valid Docker environment` | Chưa mount `docker.sock`, hoặc user không có quyền socket |
| Test kết nối MySQL bị `Connection refused` | Thiếu `TESTCONTAINERS_HOST_OVERRIDE`/`extra_hosts` |
| Chạy lần đầu rất lâu | Đang tải image `mysql:8.4`, `redis:7-alpine` và dependency; lần sau nhanh hơn |
| Port đã dùng | Testcontainers dùng cổng ngẫu nhiên nên hiếm, nhưng kiểm lại nếu có proxy Docker lạ |

Nếu môi trường của bạn không cho mount `docker.sock`, phương án dự phòng là trỏ test tích hợp vào các service MySQL/Redis của compose thay cho Testcontainers; dự án hiện **không** làm vậy (luôn dùng Testcontainers).

---

## 11.7. Độ phủ (coverage) với JaCoCo: tuỳ chọn

Dự án **chưa** cấu hình JaCoCo. Coverage chỉ cho biết dòng nào *chưa được chạy*, không cho biết test có *kiểm đúng* không (100% coverage vẫn có thể không có `assert` nào). Dùng nó để tìm vùng bị bỏ quên, không phải để đạt một con số. Muốn thử, thêm vào `<build><plugins>` của `pom.xml`:

```xml
<plugin>
  <groupId>org.jacoco</groupId>
  <artifactId>jacoco-maven-plugin</artifactId>
  <version>0.8.x</version> <!-- chọn bản mới nhất tại thời điểm làm -->
  <executions>
    <execution><goals><goal>prepare-agent</goal></goals></execution>
    <execution>
      <id>report</id>
      <phase>verify</phase>
      <goals><goal>report</goal></goals>
    </execution>
  </executions>
</plugin>
```

`prepare-agent` (mặc định gắn vào phase `initialize`) gắn agent vào JVM chạy test; `report` (mặc định phase `verify`) sinh `target/site/jacoco/index.html`. JaCoCo dùng agent bytecode nên cần bản hỗ trợ class file của Java 25: kiểm phiên bản trước khi dùng. (Mục này **chưa được chạy thử** trong dự án.)

---

## 11.8. Nguyên tắc viết test tốt

1. **Một test, một hành vi**; tên nói hành vi.
2. **Độc lập**: không dựa thứ tự chạy; dữ liệu mỗi test tự dựng (username riêng).
3. **Ổn định**: không `Thread.sleep`, không phụ thuộc giờ thật hay mạng ngoài.
4. **Kiểm cả ca lỗi** và tác dụng phụ không mong muốn (`verify(..., never())`).
5. **Test hành vi quan sát được** (HTTP trả gì, DB chứa gì), không phải chi tiết cài đặt.
6. **Test bảo mật là bắt buộc**: mỗi lỗ hổng đã sửa phải có test chặn tái phát.
7. Khi test đỏ: sửa code hoặc sửa test cho đúng; **không** xoá test.

---

## 11.9. Bài tập

**Bài 1 (chạy).** Chạy `docker compose --profile test run --rm backend-test` và đọc tổng kết. Sau đó chạy riêng `-Dtest=ArchitectureTest`. Vì sao lần thứ hai nhanh hơn nhiều?

**Bài 2 (unit).** Viết `RefreshTokenServiceTest` (Mockito, không Spring): với `RefreshTokenRepository` giả trả về một token có `status = ROTATED`, kiểm `rotate()` ném `InvalidTokenException` **và** gọi `updateStatusByFamilyId(familyId, REVOKED)`. Gợi ý: dùng `ArgumentCaptor`/`verify`.

**Bài 3 (tích hợp).** Thêm vào `AuthSessionFlowTest` một test: sau khi admin disable user, `POST /api/auth/refresh` bằng cookie cũ trả 401 (vì `endAll` thu hồi mọi family; user vẫn có thể đăng nhập lại ở chế độ chỉ đọc). Cần chuẩn bị gì (token admin, id user)? Xem `AccessControlMatrixTest.tokenFor`.

**Bài 4 (kiến trúc).** Thêm một quy tắc ArchUnit: lớp có tên kết thúc `Controller` không được phụ thuộc vào gói `jakarta.persistence..`. Chạy thử và xem có vi phạm nào không.

**Bài 5 (phân tích).** Vì sao `OutboxTest` dùng `TransactionTemplate` thay vì `@Transactional` trên method test? (Gợi ý: `@Transactional` ở test tự rollback; ở đây ta cần *commit thật* để chứng minh hành vi "chỉ tồn tại khi commit".)

<details>
<summary>Gợi ý đáp án</summary>

- Bài 1: ArchUnit chỉ phân tích bytecode, không dựng context, không khởi động container.
- Bài 3: đăng ký user thường, đăng nhập lấy cookie; đăng ký admin (`tokenFor("..", UserRole.ADMIN)`), gọi toggle-enabled; rồi refresh. Mong 401 vì `endAll` đã thu hồi mọi family.
- Bài 5: nếu test bọc trong transaction rồi rollback thì không bao giờ có commit; `TransactionTemplate.executeWithoutResult` mở và commit transaction thật, đúng như production.
</details>

---

## 11.10. Liên hệ dự án

| Khái niệm | File |
|---|---|
| Nền tảng test tích hợp | [`support/IntegrationTestBase.java`](../../backend/src/test/java/com/forum/support/IntegrationTestBase.java) |
| Cấu hình profile test | [`application-test.yml`](../../backend/src/test/resources/application-test.yml) |
| Builder cấu hình cho unit test | [`support/TestProperties.java`](../../backend/src/test/java/com/forum/support/TestProperties.java) |
| Kiến trúc | [`ArchitectureTest.java`](../../backend/src/test/java/com/forum/ArchitectureTest.java) |
| Chạy bằng Docker | [`docker/compose.yaml`](../../docker/compose.yaml) (service `backend-test`) |
| Khai báo dependency test | [`backend/pom.xml`](../../backend/pom.xml) |

## Nguồn tham khảo

- Spring Boot Reference, Testing (`@SpringBootTest`, `@MockitoBean`, `MockMvcTester`, Testcontainers, `@ServiceConnection`): https://docs.spring.io/spring-boot/reference/testing/index.html
- Spring Framework, Bean Override (`@MockitoBean`): https://docs.spring.io/spring-framework/reference/testing/annotations/integration-spring/annotation-mockitobean.html
- Testcontainers for Java: https://java.testcontainers.org/
- JUnit 5 User Guide: https://docs.junit.org/
- Mockito: https://site.mockito.org/
- AssertJ: https://assertj.github.io/doc/
- ArchUnit User Guide: https://www.archunit.org/userguide/html/000_Index.html
- JaCoCo Maven plugin: https://www.jacoco.org/jacoco/trunk/doc/maven.html
