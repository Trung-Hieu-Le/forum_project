# 08. Validation và xử lý Exception

> Mục tiêu: validate dữ liệu đầu vào bằng Bean Validation, trả lỗi thống nhất theo **RFC 9457
> (`application/problem+json`)** và biết cách làm sạch HTML. Nguồn: tài liệu Spring Framework
> (*Validation*, *Error Responses*) và Jakarta Bean Validation. Code của dự án chỉ là ví dụ:
> [`ThreadCreateRequest.java`](../../backend/src/main/java/com/forum/thread/ThreadCreateRequest.java),
> [`GlobalExceptionHandler.java`](../../backend/src/main/java/com/forum/shared/error/GlobalExceptionHandler.java).

## 8.1. Vì sao phải validate ở backend

Frontend đã kiểm tra rồi vẫn phải kiểm tra lại, vì client có thể bị bỏ qua hoàn toàn:

```bash
curl -X POST http://localhost:8080/api/threads \
  -H "Authorization: Bearer ..." -H "Content-Type: application/json" \
  -d '{"title":"", "body":"x"}'
```

**Quy tắc: không bao giờ tin dữ liệu từ client.** Validate ở frontend để trải nghiệm tốt; validate ở
backend để đúng đắn và an toàn.

## 8.2. Bean Validation trên DTO

Spring Boot tự thêm `spring-boot-starter-validation` (Hibernate Validator, bản triển khai của Jakarta
Bean Validation). Từ Java 16 ta khai báo DTO bằng **`record`**, đặt annotation ngay trên thành phần:

```java
public record ThreadCreateRequest(
    @NotBlank(message = "{thread.title.notBlank}")
    @Size(min = 3, max = 255, message = "{thread.title.size}")
    String title,
    @NotBlank(message = "{thread.body.notBlank}")
    @Size(min = 10, max = 50000, message = "{thread.body.size}")
    String body,
    @NotNull(message = "{thread.topicId.notNull}")
    Long topicId,
    Visibility visibility
) {
    public ThreadCreateRequest {            // compact constructor: giá trị mặc định
        if (visibility == null) {
            visibility = Visibility.PUBLIC;
        }
    }
}
```

Record bất biến, không cần Lombok `@Data`/`@Builder`; giá trị mặc định đặt trong *compact constructor*.

### Các annotation hay dùng

| Annotation | Kiểm tra |
|---|---|
| `@NotNull` | khác `null` |
| `@NotEmpty` | khác null và khác rỗng (chuỗi, collection) |
| `@NotBlank` | khác null, và sau khi trim vẫn còn ký tự |
| `@Size(min, max)` | độ dài chuỗi / kích thước collection |
| `@Min` / `@Max` | giá trị số |
| `@Email` | định dạng email |
| `@Pattern(regexp)` | khớp biểu thức chính quy |

Với chuỗi `"   "`, `@NotEmpty` **cho qua**, `@NotBlank` **chặn**. Dữ liệu người dùng nhập gần như luôn
nên dùng `@NotBlank`.

### `{...}`: thông điệp đa ngôn ngữ

`message = "{thread.title.notBlank}"` (có ngoặc nhọn) là **khoá** tra trong `resources/i18n/messages_*.properties`,
không phải văn bản. Cùng một API trả lỗi tiếng Anh, Việt hay Nhật theo header `Accept-Language`, qua
[`LocaleConfig`](../../backend/src/main/java/com/forum/shared/config/LocaleConfig.java):

- `AcceptHeaderLocaleResolver` với `supportedLocales = en, vi, ja`, mặc định `en` (ngôn ngữ lạ như `fr`
  rơi về tiếng Anh).
- `setFallbackToSystemLocale(false)`: thiếu khoá thì dùng bản tiếng Anh, **không** lấy theo locale của máy chủ.

Viết cứng `message = "Tiêu đề không được trống"` là khoá chặt một ngôn ngữ.

## 8.3. Kích hoạt validation bằng `@Valid`

```java
@PostMapping
public ResponseEntity<ThreadResponse> create(@Valid @RequestBody ThreadCreateRequest request) { ... }
```

**Không có `@Valid` thì mọi annotation ở 8.2 vô tác dụng.** Đây là lỗi hay gặp nhất. Khi vi phạm, Spring
ném `MethodArgumentNotValidException` **trước khi** thân method chạy, nên trong controller `request` luôn
hợp lệ.

Với tham số đơn (`@RequestParam`, `@PathVariable`) đặt `@Validated` trên class controller; vi phạm sẽ là
`ConstraintViolationException` (hoặc `HandlerMethodValidationException` ở Spring 6.1+).

## 8.4. Xử lý lỗi tập trung và RFC 9457

Không có cơ chế tập trung, mỗi controller phải `try/catch` và lặp mã `404`/`403`. Dùng
`@RestControllerAdvice` để gom về một chỗ.

### Chuẩn lỗi `ProblemDetail`

Spring 6+ có sẵn kiểu `ProblemDetail` theo **RFC 9457**: JSON có `type`, `title`, `status`, `detail`,
`instance` và cho phép thêm thuộc tính riêng. Response có `Content-Type: application/problem+json`.

Cách ngắn nhất để mọi lỗi MVC của Spring cũng theo chuẩn này: kế thừa `ResponseEntityExceptionHandler`
(xử lý sẵn JSON hỏng, sai method, thiếu tham số, upload quá lớn... với đúng mã 4xx):

```java
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(DomainException.class)
    ResponseEntity<ProblemDetail> handleDomain(DomainException e) {
        return respond(e.status(), messages.resolveErrorMessage(e), Map.of());
    }

    @Override   // lỗi @Valid: gom từng field vào "errors"
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) { ... }

    @ExceptionHandler(Exception.class)   // lưới an toàn cuối cùng
    ResponseEntity<ProblemDetail> handleUnexpected(Exception e) {
        log.error("Unexpected error", e);
        return respond(HttpStatus.INTERNAL_SERVER_ERROR, problems.text("error.internal"), Map.of());
    }
}
```

Ví dụ response khi `title` quá ngắn (400):

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "Validation failed",
  "message": "Validation failed",
  "errors": { "title": "Title must be between 3 and 255 characters" }
}
```

`message` là trường dự án thêm để frontend dùng chung một chỗ đọc; `errors` là map `field -> thông điệp`
để tô đỏ đúng ô nhập.

### Cây exception nghiệp vụ

Thay vì một class tuỳ ý cho mỗi lỗi, mọi lỗi nghiệp vụ kế thừa một lớp cha mang sẵn HTTP status:

```java
public abstract class DomainException extends RuntimeException {
    private final HttpStatus status;
    protected DomainException(HttpStatus status, String messageKey) { super(messageKey); this.status = status; }
    public HttpStatus status() { return status; }
}

public class ResourceNotFoundException extends DomainException {
    public ResourceNotFoundException(String messageKey) { super(HttpStatus.NOT_FOUND, messageKey); }
}
```

Thêm lỗi mới chỉ cần một subclass nhỏ; handler **không phải sửa** (nguyên tắc Open/Closed).

| Exception | HTTP | Tình huống |
|---|---|---|
| `AuthException`, `InvalidTokenException` | 401 | sai thông tin đăng nhập, token hỏng/hết hạn |
| `ValidationException`, `MethodArgumentNotValidException`, `ConstraintViolationException` | 400 | dữ liệu sai hình dạng hoặc luật nghiệp vụ |
| `ForbiddenException`, `AccessDeniedException` | 403 | không đủ quyền |
| `ResourceNotFoundException`, `UserNotFoundException` | 404 | không thấy tài nguyên |
| `DuplicateResourceException`, `ObjectOptimisticLockingFailureException` | 409 | trùng dữ liệu / sửa đồng thời |
| `Exception` | 500 | lỗi ngoài dự kiến |

Bảng này là **hợp đồng lỗi** giữa backend và frontend: Vue dựa vào 401 để tự refresh token, 403 để chuyển
tới trang lỗi.

### Quy tắc chọn handler

Spring chọn handler khớp **cụ thể nhất** với kiểu exception, nên `Exception.class` chỉ chạy khi không có
handler nào hẹp hơn.

### Handler 500 vừa là lưới an toàn vừa là biện pháp bảo mật

Stack trace chỉ vào log máy chủ; client nhận thông điệp chung chung. Trả `e.getMessage()` có thể lộ tên
bảng, câu SQL, đường dẫn file. Lỗi xác thực chỉ `log.warn` vì token sai là chuyện bình thường: chọn đúng
mức log giúp cảnh báo production không bị nhiễu.

## 8.5. Message key tách service khỏi ngôn ngữ

```java
Topic topic = topicRepository.findById(id)
    .orElseThrow(() -> new ResourceNotFoundException("Topic not found"));
```

Chuỗi truyền vào là khoá/ thông điệp, `MessageUtil.resolveErrorMessage(e)` dịch ở handler. Mỗi tầng chỉ
biết việc của mình:

- Service: "không tìm thấy" (nghiệp vụ)
- Handler: "không tìm thấy nghĩa là 404" (giao thức)
- `MessageUtil`: "hiển thị tiếng nào" (trình bày)

## 8.6. Validation ở tầng nghiệp vụ

Bean Validation chỉ kiểm **hình dạng**. Luật cần tra DB hoặc ngữ cảnh nằm ở service:

```java
if (userRepository.existsByUsername(request.username())) {
    throw new DuplicateResourceException("Username already exists");   // -> 409
}
```

Luật phân quyền "chủ bài hoặc staff" được gom vào một chỗ
([`ThreadPolicy`](../../backend/src/main/java/com/forum/thread/ThreadPolicy.java):
`requireReadableThread`, `requireOwnerOrStaff`, `requireActiveThread`) thay vì lặp lại ở update/delete/toggle
(nguyên tắc DRY).

## 8.7. Làm sạch dữ liệu đầu vào

Validation nói dữ liệu có **hợp lệ** không; sanitize làm nó **an toàn**. `body` của thread là HTML do
TipTap sinh ra; nếu lưu và hiển thị nguyên xi, kẻ tấn công chèn `<script>` hoặc `onclick=` để chạy mã trên
trình duyệt người khác (**XSS**).

[`HtmlSanitizer`](../../backend/src/main/java/com/forum/shared/util/HtmlSanitizer.java) dùng **jsoup**
`Safelist` (danh sách trắng thẻ/thuộc tính), tự thêm `rel="noopener noreferrer"` cho link `target=_blank`,
và có `isBlankContent` để từ chối bình luận mà HTML chỉ còn thẻ rỗng. Phía frontend, DOMPurify là lớp thứ
hai. Phòng thủ nhiều lớp: backend bắt buộc, frontend bổ sung.

## Bài tập

1. Gửi `POST /api/threads` với `title` 2 ký tự. Mã bao nhiêu? Trường `errors` chứa gì? Thêm
   `Accept-Language: vi` thì thông điệp đổi thế nào?
2. Bỏ `@Valid` ở `create` rồi gửi lại. Điều gì xảy ra, vì sao nguy hiểm?
3. Với `username = "   "`, `@NotEmpty` và `@NotBlank` khác nhau ra sao?
4. Thêm `RateLimitExceededException` ánh xạ HTTP 429: chỉ cần subclass `DomainException`; chứng minh
   handler không phải sửa, và thêm khoá i18n cho 3 ngôn ngữ.
5. Cố tình ném `new RuntimeException("select * from users")` trong một controller. Client nhận gì? Log nhận gì?

---

Trước: [07. Spring Data JPA](07-spring-data-jpa.md) | Tiếp: [09. Spring Security và JWT](09-spring-security-jwt.md)
