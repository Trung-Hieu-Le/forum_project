# 05. Spring Core: IoC Container, Dependency Injection và cấu hình có kiểu

> Mục tiêu: hiểu Spring "tạo và nối" các đối tượng thế nào, vì sao dự án dùng **constructor injection**, và cách đọc
> cấu hình bằng **`@ConfigurationProperties` record** thay vì `@Value`/`System.getenv`.

## 5.1. Vấn đề: tự `new` mọi thứ thì sao?

```java
class ThreadService {
    private final ThreadRepository threadRepository = new ThreadRepository(new DataSource(...));  // tự dựng
    private final EventPublisher eventPublisher = new EventPublisher(...);
}
```

Hệ quả:

- `ThreadService` **biết cách dựng** mọi thứ nó cần, nên đổi cách dựng (đổi database, đổi cấu hình) là sửa khắp nơi.
- **Khó test**: không thay được `ThreadRepository` thật bằng bản giả.
- Cùng một đối tượng đắt đỏ (kết nối, cache) bị tạo nhiều lần.

## 5.2. Giải pháp: Inversion of Control (IoC) và Dependency Injection (DI)

**IoC**: thay vì class tự tạo thứ nó cần, một **container** tạo sẵn và đưa vào. Quyền kiểm soát "ai tạo, tạo khi nào" bị đảo ngược.
**DI** là cách làm cụ thể: dependency được **tiêm** (inject) qua constructor.

Container của Spring là **`ApplicationContext`**. Mỗi đối tượng do nó quản lý gọi là **bean**. Khi ứng dụng khởi động
(`SpringApplication.run(...)` trong `ForumApplication`), Spring:

1. **Quét** các class có annotation `@Component`/`@Service`/...; đọc các method `@Bean`.
2. **Dựng đồ thị phụ thuộc**: `ThreadController` cần `ThreadService`, `ThreadService` cần `ThreadRepository`...
3. **Tạo bean theo thứ tự đúng** và tiêm vào nhau.

Bạn chỉ khai báo "tôi cần gì" ở constructor; Spring lo phần còn lại.

## 5.3. Khai báo bean

### Cách 1: stereotype annotation (dùng nhiều nhất)

| Annotation | Dùng cho | Ví dụ trong dự án |
|---|---|---|
| `@Component` | bean chung | `ThreadPolicy`, `ThreadMapper`, `EventPublisher` |
| `@Service` | logic nghiệp vụ | `ThreadService`, `CommentService` |
| `@Repository` | truy cập dữ liệu | `ThreadRepository` (interface Spring Data) |
| `@RestController` | nhận request HTTP | `ThreadController` |
| `@Configuration` | class chứa các `@Bean` | `GoogleOAuthConfig`, `KafkaConfig` |

Các annotation đều là biến thể của `@Component`; tên khác nhau để **nói rõ vai trò** (và để vài công cụ như exception translation của `@Repository` hoạt động).

### Cách 2: method `@Bean` trong class `@Configuration`

Dùng khi bạn **không sửa được class** (của thư viện) hoặc cần logic khi tạo.
[`KafkaConfig.java`](../../backend/src/main/java/com/forum/shared/config/KafkaConfig.java):

```java
@Configuration
public class KafkaConfig {

    @Bean
    public NewTopic threadEventsTopic(AppProperties properties) {
        return topic(properties.kafka().topics().threadEvents());
    }

    /** Spring Boot applies this to every listener: 3 quick retries, then the record goes to {@code <topic>.DLT}. */
    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, Object> template) {
        return new DefaultErrorHandler(new DeadLetterPublishingRecoverer(template),
            new FixedBackOff(RETRY_INTERVAL_MS, RETRIES));
    }
    ...
}
```

Tham số của method `@Bean` cũng được tiêm: ở đây `AppProperties` và `KafkaTemplate`. Tên method là tên bean (`threadEventsTopic`).

### Component scan tìm bean ở đâu?

`@SpringBootApplication` quét **package của class chính và mọi package con**. `ForumApplication` nằm ở `com.forum` nên mọi
`com.forum.thread`, `com.forum.shared...` đều được quét. Đặt class `@Service` **ngoài** `com.forum` thì Spring không thấy nó.

## 5.4. Ba kiểu tiêm

### (1) Constructor injection: cách đúng, cách dự án dùng

[`UserService.java`](../../backend/src/main/java/com/forum/user/UserService.java):

```java
@Service
public class UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;

    public UserService(UserRepository userRepository, UserMapper userMapper) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
    }
    ...
}
```

Điểm đáng chú ý:

- Class chỉ có **một constructor** thì Spring tự dùng, **không cần `@Autowired`**.
- Field `final`: dependency không bao giờ `null` và không đổi sau khi tạo (an toàn đa luồng).
- **Test dễ**: `new UserService(mockRepo, mockMapper)`, không cần Spring.
- Thiếu dependency hay có vòng phụ thuộc: ứng dụng **không khởi động** và báo lỗi rõ ràng, thay vì lỗi bất ngờ lúc chạy.
- Constructor quá dài (7-8 tham số) là **tín hiệu** class làm quá nhiều việc.

### (2) Rút gọn bằng Lombok

```java
@Service
@RequiredArgsConstructor
public class ThreadService {
    private final ThreadRepository threadRepository;
    private final TopicRepository topicRepository;
    private final UserRepository userRepository;
    private final ThreadMapper threadMapper;
    ...
}
```

`@RequiredArgsConstructor` sinh constructor cho các field `final`. Kết quả giống hệt (1). Dự án trộn cả hai kiểu viết tuỳ file: bản chất vẫn là constructor injection.

### (3) Field injection: tránh

```java
@Autowired
private ThreadRepository threadRepository;   // KHÔNG nên
```

Field không `final`, không test được nếu thiếu Spring (phải dùng reflection), che giấu số lượng dependency. **Không dùng**.

## 5.5. Khi có nhiều bean cùng kiểu

Inject theo kiểu mà có hai bean khớp: Spring báo `NoUniqueBeanDefinitionException`. Các cách chọn:

| Cách | Khi dùng |
|---|---|
| `@Primary` | một bean là lựa chọn mặc định |
| `@Qualifier("tên")` | chọn đích danh tại chỗ tiêm |
| **Điều kiện bật/tắt** (`@ConditionalOnProperty`, `@Profile`) | **chỉ một** bean tồn tại tuỳ cấu hình |

Dự án chọn cách thứ ba cho notifier gửi email: tại mỗi thời điểm **chỉ có một** implementation được tạo.

```java
@Service
@ConditionalOnProperty(name = "spring.mail.host")
public class MailEmailVerificationNotifier implements EmailVerificationNotifier { ... }

@Service
@ConditionalOnProperty(name = "spring.mail.host", matchIfMissing = true, havingValue = "__disabled__")
public class LoggingEmailVerificationNotifier implements EmailVerificationNotifier { ... }
```

Có `spring.mail.host` thì bean `Mail...` tồn tại; không có thì `Logging...` thay vào. Code gọi chỉ viết `EmailVerificationNotifier notifier` trong constructor.
Mẹo `havingValue = "__disabled__"` + `matchIfMissing = true` nghĩa là "chỉ bật khi thuộc tính vắng mặt".

Một cách khác trong dự án: bean **không chắc có** thì dùng `ObjectProvider`. `SecurityConfig` nhận
`ObjectProvider<ClientRegistrationRepository> googleClients` vì bean này chỉ tồn tại khi đã cấu hình Google (xem `GoogleOAuthConfig`, bật bằng
`@ConditionalOnExpression` trên hai thuộc tính client id/secret).

### Lỗi hay gặp

- `NoSuchBeanDefinitionException`: class chưa có annotation, hoặc nằm ngoài package được quét, hoặc điều kiện `@Conditional` không thoả.
- `NoUniqueBeanDefinitionException`: có hai bean cùng kiểu mà chưa phân biệt.
- `BeanCurrentlyInCreationException`: **vòng phụ thuộc** A cần B, B cần A. Cách sửa đúng là tách phần chung ra class thứ ba (hoặc đảo hướng), không phải `@Lazy`.

## 5.6. Scope và vòng đời

Mặc định mọi bean là **singleton**: **một** thể hiện cho cả ứng dụng, dùng chung giữa mọi request (mọi luồng). Hệ quả:

> Bean singleton **không được giữ trạng thái thay đổi theo từng request** trong field thường.

Vi phạm sẽ làm dữ liệu của người dùng này lẫn sang người dùng khác. Trạng thái dùng chung buộc phải thread-safe, như `RateLimitingInterceptor` dùng
`ConcurrentHashMap<String, Window>`. Scope khác (`prototype`, `request`, `session`) hiếm dùng trong API stateless.

**Vòng đời**: tạo (constructor) → tiêm → `@PostConstruct` → sẵn sàng → `@PreDestroy` → đóng. Ví dụ
[`JwtSecretValidator`](../../backend/src/main/java/com/forum/auth/JwtSecretValidator.java) kiểm tra secret ngay lúc khởi động bằng `@PostConstruct`:

```java
@PostConstruct
void validateOnStartup() {
    if (!environment.acceptsProfiles(Profiles.of("dev", "local", "test"))) {
        validate(jwtSecret);
    }
}
```

Nguyên tắc **fail fast**: cấu hình sai (secret ngắn, còn là chuỗi mẫu) thì **không cho ứng dụng chạy**, thay vì chạy tiếp rồi bị tấn công.

## 5.7. Đọc cấu hình: `@ConfigurationProperties` với record

### Vấn đề của `@Value` và `System.getenv`

```java
@Value("${app.frontend-url}") private String frontendUrl;     // rải rác khắp nơi, kiểu String thô
String host = System.getenv("MYSQL_HOST");                    // không test được, không validate, không kiểu
```

- Khoá cấu hình (chuỗi) lặp ở nhiều file, gõ sai không phát hiện được cho tới khi chạy.
- Không gom nhóm, không có mặc định tập trung, không validate.
- `System.getenv` đi vòng qua hệ thống cấu hình của Spring (profile, relaxed binding, test property).

### Giải pháp: gom thành một kiểu có cấu trúc

File thật: [`AppProperties.java`](../../backend/src/main/java/com/forum/shared/config/AppProperties.java) (rút gọn):

```java
@Validated
@ConfigurationProperties("app")
public record AppProperties(
    @NotBlank @DefaultValue("http://localhost:8888") String frontendUrl,
    @DefaultValue Mail mail,
    @DefaultValue Auth auth,
    @DefaultValue Google google,
    @DefaultValue Upload upload,
    @Valid Kafka kafka,
    @DefaultValue Seed seed,
    @DefaultValue Cors cors
) {

    public record Mail(@NotBlank @DefaultValue("noreply@forum.local") String from) {}

    public record Auth(
        @DefaultValue("true") boolean requireEmailVerification,
        @DefaultValue("true") boolean refreshCookieSecure,
        @DefaultValue("1") @Min(1) int rateLimitMultiplier
    ) {}

    public record Google(String clientId, String clientSecret) {
        public boolean configured() {
            return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
        }
    }

    public record Kafka(@Valid Topics topics) {
        public record Topics(@NotBlank String threadEvents, @NotBlank String commentEvents) {}
    }

    public record Cors(List<String> allowedOrigins) {
        public Cors {
            allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
        }
    }
}
```

Kết hợp với `application.yml`:

```yaml
app:
  frontend-url: ${APP_FRONTEND_URL:http://localhost:8888}
  auth:
    refresh-cookie-secure: ${APP_AUTH_REFRESH_COOKIE_SECURE:true}
  kafka:
    topics:
      thread-events: forum.thread-events
      comment-events: forum.comment-events
```

### Cách nó hoạt động

1. **Ràng buộc (binding)**: tiền tố `app` + tên thành phần record. `frontendUrl` ↔ `app.frontend-url` (kebab-case trong YAML).
   `rateLimitMultiplier` ↔ `app.auth.rate-limit-multiplier`. Đây là **relaxed binding**: `APP_AUTH_RATE_LIMIT_MULTIPLIER` (biến môi trường) cũng ánh xạ vào cùng khoá.
2. **Constructor binding**: record chỉ có một constructor chính nên Spring dùng nó để dựng đối tượng, bất biến. Record lồng nhau cũng được bind qua constructor.
3. **`@DefaultValue`**: giá trị khi khoá **vắng mặt** (chuỗi được chuyển kiểu cho đúng: `"true"` → `boolean`). Trên một record lồng (`@DefaultValue Mail mail`) nghĩa là
   "dựng `Mail` với toàn bộ mặc định của nó", nên `properties.mail()` **không bao giờ `null`**. Thiếu `@DefaultValue` thì nested bị `null` khi vắng.
4. **Đăng ký**: `@ConfigurationPropertiesScan` trên `ForumApplication` tự phát hiện mọi `@ConfigurationProperties` trong package. (Cách khác: `@EnableConfigurationProperties(AppProperties.class)`.)
   Chú ý: **không** gắn `@Component` lên class constructor-binding, vì như vậy Spring dùng cơ chế bean thường và không bind bằng constructor.
5. **Dùng**: tiêm như bean bình thường.

```java
@Component
public class LoggingEmailVerificationNotifier ... {
    public LoggingEmailVerificationNotifier(AppProperties properties) {
        this.frontendUrl = properties.frontendUrl();
    }
}
```

Cấu hình có kiểu và có gợi ý: `properties.mail().from()` (không phải `getProperty("app.mail.from")`), IDE tự hoàn thành và refactor được.

### `@Validated` và cái bẫy `@Valid` lồng nhau

`@Validated` + annotation Bean Validation (`@NotBlank`, `@Min`...) làm Spring kiểm tra cấu hình **ngay lúc khởi động**; sai thì ứng dụng không chạy.
Thử với bản demo nhỏ (đã chạy trên Boot 4.1.0): đặt `thread-events` rỗng, ứng dụng dừng với

```
APPLICATION FAILED TO START
    Property: app.kafka.topics.threadEvents
    Reason: must not be blank
```

**Bẫy**: validation chỉ đi **xuống** record lồng nhau nếu thành phần đó có **`@Valid`** (tài liệu Spring Boot nói rõ). Trong `AppProperties` hiện có
`@Valid Kafka kafka` nên `@NotBlank` của topic **được** kiểm tra; còn `@DefaultValue Auth auth` **không** có `@Valid`, nên `@Min(1)` trên
`rateLimitMultiplier` **không bị kiểm tra**. Thí nghiệm trên demo: `APP_AUTH_MULTIPLIER=0` chạy bình thường khi thiếu `@Valid`, và báo
`Property: app.auth.multiplier  Value: "0"  Reason: must be greater than or equal to 1` khi thêm `@Valid`. Đây là bài tập 6.

### Biến môi trường, bí mật và `blank = tắt`

- Thứ tự ưu tiên (cao thắng thấp): tham số dòng lệnh > biến môi trường > `application.yml` > `@DefaultValue`. Nhờ vậy Docker/Kubernetes chỉ cần đặt biến môi trường.
- **Bí mật** (JWT secret, client secret Google) **không đặt trong mã nguồn** mà lấy từ môi trường. [`JwtProperties`](../../backend/src/main/java/com/forum/auth/JwtProperties.java)
  cũng là record có `@NotBlank String secret`, và `JwtSecretValidator` còn chặn secret quá ngắn hoặc là chuỗi mẫu ở profile triển khai.
- Quy ước "**giá trị rỗng = tắt tính năng**": `Google.configured()` trả `true` chỉ khi cả client id lẫn secret không rỗng. Chú ý một nghịch lý của biến môi trường:
  `GOOGLE_CLIENT_ID=` (đặt rỗng) khác với **không đặt**. Vì vậy `GoogleOAuthConfig` dùng `@ConditionalOnExpression("!'${app.google.client-id:}'.isBlank() and ...")`
  (xem comment trong file) thay vì `@ConditionalOnProperty`, loại hẳn trường hợp "có khoá nhưng rỗng".

### Test dễ hơn nhờ record

Vì `AppProperties` là record thường, test dựng nó không cần Spring:
[`TestProperties.java`](../../backend/src/test/java/com/forum/support/TestProperties.java) có
`TestProperties.app()`, `TestProperties.appWithUploadDir(dir)`... gọi `new AppProperties(...)` với đúng giá trị test cần. Không phải bật cả `ApplicationContext` chỉ để thử một class.

### Lỗi hay gặp

| Triệu chứng | Nguyên nhân | Cách sửa |
|---|---|---|
| Giá trị cấu hình luôn là mặc định dù đã đặt biến môi trường | sai tên khoá (`APP_FRONTENDURL` thay vì `APP_FRONTEND_URL`) | tên biến = tiền tố + khoá, gạch ngang thành `_`, in hoa |
| Nested record bị `null` | thiếu `@DefaultValue` trên thành phần nested | thêm `@DefaultValue` |
| `@NotBlank` / `@Min` trong record lồng nhau không có tác dụng | thiếu `@Valid` ở thành phần cha | thêm `@Valid` |
| `ConfigurationProperties` không được tạo / `NoSuchBean` | quên `@ConfigurationPropertiesScan` hoặc `@EnableConfigurationProperties` | thêm vào class chính |
| Constructor binding "không chạy", field `null` | gắn `@Component` lên class properties | bỏ `@Component`, để scan/enable đăng ký |
| `docker compose restart` không đổi cấu hình | `restart` không đọc lại `.env` | `docker compose up -d` |

## 5.8. `@Transactional`: DI phục vụ transaction

`@Transactional` hoạt động nhờ **proxy**: Spring bọc bean bằng một đối tượng trung gian mở transaction trước method, commit/rollback sau method.
Hệ quả quan trọng:

- Chỉ có tác dụng khi gọi **từ bên ngoài bean** (qua proxy). Method gọi method khác **trong cùng class** (`this.foo()`) **không** đi qua proxy,
  nên `@Transactional` trên `foo()` bị bỏ qua. (Trong `ThreadService`, `incrementViewCount` có `@Transactional` nhưng được gọi từ `getThreadById` của chính class;
  transaction thực sự đến từ `@Transactional` mức class.)
- Mặc định chỉ **rollback với unchecked exception** (bài 03).
- `@Transactional(readOnly = true)` cho các method chỉ đọc: gợi ý tối ưu và tránh ghi nhầm (bài 07).
- Với proxy CGLIB (mặc định), class không được `final` (CGLIB tạo class con), method `private` không được proxy; method `public`/`protected` thì được.

`EventPublisher` còn dùng `@Transactional(propagation = Propagation.MANDATORY)`: bắt buộc phải **đã có** transaction đang chạy, nếu không sẽ lỗi.
Đó là cách bảo đảm "sự kiện chỉ được ghi khi thay đổi dữ liệu cùng commit" (bài 12).

## Bài tập / Tự kiểm tra

1. Mở `ThreadService`: liệt kê các dependency (field `final`). Class dùng `@RequiredArgsConstructor`; hãy viết constructor tương đương bằng tay.
2. Tại sao `UserService` không cần `@Autowired` trên constructor?
3. `EmailVerificationNotifier` có hai bean. Đặt `spring.mail.host=smtp.example.com` thì bean nào tồn tại? Bỏ đi thì sao? Tìm ba dòng trong code chứng minh.
4. Vì sao bean singleton không nên có field `private int counter` được tăng mỗi request? `RateLimitingInterceptor` làm gì để chuyện này an toàn?
5. Trong `AppProperties`, thêm thuộc tính `app.upload.max-size` mặc định `2MB`: bạn phải sửa những file nào (record, yaml, test builder)? Có cần sửa chỗ dùng không?
6. **Tìm lỗi**: `@DefaultValue Auth auth` có `@Min(1)` bên trong nhưng không có `@Valid`. Chạy với `APP_AUTH_RATE_LIMIT_MULTIPLIER=0` có lỗi lúc khởi động không? Vì sao? Sửa thế nào?
   *(Đáp án: không lỗi vì thiếu `@Valid`; thêm `@Valid` trên `auth`.)*
7. Tại sao tránh `System.getenv("JWT_SECRET")` trong code mà dùng `JwtProperties`? Nêu ba lý do.

## Liên hệ dự án

- `shared/config/AppProperties.java`, `auth/JwtProperties.java`: cấu hình có kiểu, record.
- `ForumApplication`: `@ConfigurationPropertiesScan`.
- `shared/config/KafkaConfig.java`, `auth/GoogleOAuthConfig.java`: `@Bean`, điều kiện bật/tắt.
- `auth/*Notifier*`: chọn bean bằng điều kiện thay vì `@Primary`.
- `auth/JwtSecretValidator.java`: fail fast với `@PostConstruct`.
- `src/test/java/com/forum/support/TestProperties.java`: dựng cấu hình trong test.

---

Trước: [04. Maven và cấu trúc dự án](04-maven-project-structure.md) | Tiếp theo: [06. Spring Boot và REST API](06-spring-boot-rest.md)
