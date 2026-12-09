# 06. Spring Boot và REST API

> Mục tiêu: viết được một REST controller đúng chuẩn với Spring Boot 4: nhận dữ liệu (path, query, body), trả `ResponseEntity`,
> dùng **record** làm DTO, phân trang bằng **`PageResponse`**, và hiểu Jackson 3 ở mức đủ dùng.

## 6.1. Spring Boot thêm gì so với Spring thuần

Spring (bài 05) cho IoC/DI. **Spring Boot** thêm ba thứ để bạn không phải cấu hình tay:

1. **Starter**: một dependency kéo theo cả bộ thư viện. Ở bài này là `spring-boot-starter-webmvc`: Spring MVC + Tomcat nhúng + Jackson.
2. **Auto-configuration**: thấy thư viện nào trên classpath thì tự cấu hình bean tương ứng (có `webmvc` thì tự có `DispatcherServlet`, bộ chuyển đổi JSON, Tomcat).
   Bạn có bean riêng cùng loại thì auto-configuration **lùi lại** nhường bạn.
3. **Chạy được ngay**: không cần cài Tomcat; `java -jar` là đủ, mặc định cổng 8080.

> **Khác bản cũ.** Boot 3 dùng `spring-boot-starter-web`; Boot 4 đổi sang **`spring-boot-starter-webmvc`** (bản cũ bị đánh dấu deprecated). JSON mặc định là **Jackson 3**
> (package `tools.jackson.*`). Test web có starter riêng `spring-boot-starter-webmvc-test`, và `@AutoConfigureMockMvc` ở package
> `org.springframework.boot.webmvc.test.autoconfigure` (bài 11).

## 6.2. REST là gì

**REST** là cách thiết kế API HTTP xoay quanh **tài nguyên** (resource): danh từ ở URL, động từ là HTTP method.

| Method | Ý nghĩa | Idempotent* | Trong dự án | Thành công |
|---|---|---|---|---|
| `GET` | đọc | có | `GET /api/threads/{id}` | 200 |
| `POST` | tạo | không | `POST /api/threads` | **201** |
| `PUT` | thay thế toàn bộ | có | `PUT /api/threads/{id}` | 200 |
| `PATCH` | sửa một phần | không bắt buộc | `PATCH /api/threads/{id}/visibility` | 200 |
| `DELETE` | xoá | có | `DELETE /api/threads/{id}` | 200 |

\* Idempotent: gọi lặp nhiều lần cho cùng kết quả cuối cùng như gọi một lần.

Mã trạng thái quan trọng: `200 OK`, `201 Created`, `400 Bad Request` (đầu vào sai), `401 Unauthorized` (chưa xác thực), `403 Forbidden` (đã xác thực nhưng không đủ quyền),
`404 Not Found`, `409 Conflict` (xung đột trạng thái), `500` (lỗi phía server, **không bao giờ** là lỗi của client).
Quy ước đặt URL: danh từ số nhiều (`/threads`), lồng nhau khi có quan hệ sở hữu (`/threads/{id}/comments`), không đặt động từ (`/getThread`).

## 6.3. Khai báo controller

[`ThreadController.java`](../../backend/src/main/java/com/forum/thread/ThreadController.java) (rút gọn):

```java
@RestController
@RequestMapping("/api/threads")
@RequiredArgsConstructor
@Slf4j
public class ThreadController {
    private final ThreadService threadService;           // ghi
    private final ThreadQueryService threadQueryService;  // đọc
    private final MessageUtil messageUtil;

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse> getThreadById(@PathVariable Long id) {
        Long userId = SecurityUtils.getCurrentUserId();
        ThreadResponse thread = threadQueryService.getThreadById(id, userId);

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("thread.fetch.success", null),
            thread
        ));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('USER', 'MODERATOR', 'ADMIN')")
    public ResponseEntity<ApiResponse> createThread(@Valid @RequestBody ThreadCreateRequest request) {
        Long userId = SecurityUtils.getCurrentUserId();
        ThreadResponse thread = threadService.createThread(request, userId);

        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
            messageUtil.getMessage("thread.create.success", null),
            thread
        ));
    }
}
```

- `@RestController` = `@Controller` + `@ResponseBody`: giá trị trả về được **viết thẳng thành JSON**, không tìm view.
- `@RequestMapping("/api/threads")` ở cấp class là tiền tố; `@GetMapping("/{id}")` ghép thành `GET /api/threads/{id}`.
- Controller **mỏng**: chỉ nhận request, gọi service, bọc kết quả. Logic nghiệp vụ nằm ở `ThreadService` (ghi) và `ThreadQueryService` (đọc), quyền ở `ThreadPolicy`.
  Luật kiến trúc (bài 04): controller **không** gọi thẳng repository.
- `@PreAuthorize` kiểm tra vai trò trước khi vào method (bài 09).

Các annotation ánh xạ: `@GetMapping`, `@PostMapping`, `@PutMapping`, `@PatchMapping`, `@DeleteMapping` (đều là dạng rút gọn của `@RequestMapping(method = ...)`).

## 6.4. Nhận dữ liệu từ request

### `@PathVariable`: lấy từ đường dẫn

```java
@GetMapping("/{id}")
public ResponseEntity<ApiResponse> getThreadById(@PathVariable Long id)
```

Gọi `/api/threads/abc` thì Spring không đổi `"abc"` thành `Long` được: trả **400** (`Failed to convert 'id' with value: 'abc'`), không phải 500.

### `@RequestParam`: lấy từ query string

```java
@GetMapping
public ResponseEntity<ApiResponse> getThreads(
    @RequestParam(defaultValue = "0") int page,
    @RequestParam(defaultValue = "" + PaginationConstants.DEFAULT_PAGE_SIZE) int size,
    @RequestParam(defaultValue = "createdAt") String sortBy,
    @RequestParam(defaultValue = "DESC") String sortDir
)
```

`GET /api/threads?page=1&size=20&sortBy=viewCount`. Có `defaultValue` thì tham số tuỳ chọn; không có thì **bắt buộc** (thiếu → 400).
Điều cần làm với mọi tham số từ client: **đừng tin**. `size` bị chặn ở `PageableFactory` (tối đa 50), `sortBy` đi qua danh sách trắng
[`ThreadSortFields`](../../backend/src/main/java/com/forum/thread/ThreadSortFields.java) trước khi vào `Sort.by(...)`.

### `@RequestBody`: lấy từ thân request (JSON), với record DTO

```java
public ResponseEntity<ApiResponse> createThread(@Valid @RequestBody ThreadCreateRequest request)
```

Spring dùng Jackson đọc JSON thành **record** `ThreadCreateRequest` (bài 02): Jackson 3 gọi constructor chính của record, nên **không cần setter, không cần annotation thêm**.
Ví dụ body: `{"title":"Xin chào","body":"<p>Nội dung ...</p>","topicId":1}` (không có `visibility`: compact constructor đặt `PUBLIC`).

`@Valid` kích hoạt Bean Validation trên DTO (bài 08).

**Vì sao request/response dùng DTO riêng thay vì entity?**

- Đừng cho client chọn trường nó không được đặt (`id`, `role`, `commentCount`...): *mass assignment*.
- Đừng để lộ cột nội bộ ra JSON (mật khẩu băm, token). `User` có `@JsonIgnore` để phòng thủ, nhưng chốt chặn chính là DTO.
- API ổn định dù schema bảng đổi.

## 6.5. Trả dữ liệu: `ResponseEntity` và record response

`ResponseEntity<T>` cho phép kiểm soát **status code, header và body**:

```java
return ResponseEntity.ok(body);                                          // 200
return ResponseEntity.status(HttpStatus.CREATED).body(body);             // 201
return ResponseEntity.noContent().build();                               // 204
```

Response cũng là record, dựng từ entity bằng mapper
([`ThreadMapper`](../../backend/src/main/java/com/forum/thread/ThreadMapper.java)) và `@JsonInclude` bỏ trường `null`:

```java
@JsonInclude(JsonInclude.Include.NON_NULL)
@Builder(toBuilder = true)
public record ThreadResponse(
    Long id, String title, String body, UserResponse createdBy, TopicResponse topic,
    String visibility, String status, Long commentCount, Long viewCount,
    Instant createdAt, Instant updatedAt
) {}
```

Chú ý: `com.fasterxml.jackson.annotation.JsonInclude` **vẫn nằm ở package cũ** `com.fasterxml.jackson.annotation` dù Jackson 3 đổi phần còn lại sang `tools.jackson` (xem 6.8).
`Instant` được ghi thành chuỗi ISO-8601 UTC, ví dụ `"createdAt":"2026-12-02T03:04:05.123456Z"` (đã thử trên Boot 4.1).

`UserMapper` có **hai** phương thức: `toPublicResponse` (chỉ `id`, `username`, `fullname`, `avatar`) cho người ngoài xem và `toPrivateResponse` (thêm email, số điện thoại...) cho chính chủ.
Chọn đúng response cho đúng người xem là cách chặn rò rỉ dữ liệu cá nhân.

### Phong bì `ApiResponse`

[`ApiResponse.java`](../../backend/src/main/java/com/forum/shared/web/ApiResponse.java) bọc mọi phản hồi thành công:

```json
{ "status": "ok", "type": "SUCCESS", "message": "Fetched threads", "data": { ... } }
```

Frontend luôn đọc `message` (để hiện toast, đã được dịch theo `Accept-Language`) và `data`. **Lỗi** thì không dùng phong bì này mà dùng `ProblemDetail` (bài 08).

## 6.6. Phân trang và `PageResponse`

### Khái niệm

Trả hàng nghìn bản ghi một lần là chậm và tốn bộ nhớ. **Phân trang**: client xin trang `page` (từ 0) với `size` phần tử. Spring Data biểu diễn bằng
`Pageable` (yêu cầu) và `Page<T>` (kết quả kèm tổng số). Repository chỉ cần nhận `Pageable`:

```java
Page<ForumThread> findByStatusNot(ThreadStatus status, Pageable pageable);
```

### Vì sao cần `PageResponse`

`Page<T>` của Spring Data là **interface với nhiều lớp cài đặt** (`PageImpl`, `Chunk`...). Serialize thẳng nó ra JSON làm hình dạng JSON phụ thuộc vào phiên bản và cài đặt
(Spring Data cũng cảnh báo không nên làm vậy). Hợp đồng API của bạn phải **ổn định**, nên dự án định nghĩa một record riêng,
[`PageResponse`](../../backend/src/main/java/com/forum/shared/web/PageResponse.java):

```java
public record PageResponse<T>(
    List<T> content, int number, int size, long totalElements,
    int totalPages, boolean first, boolean last
) {
    public static <T> PageResponse<T> of(Page<T> page) { ... }
}
```

Và `ApiResponse.success(message, data)` **tự đổi** mọi `Page` thành `PageResponse`, nên controller vẫn chỉ việc truyền `Page<ThreadResponse>`:

```java
public static ApiResponse success(String message, Object data) {
    Object body = data instanceof Page<?> page ? PageResponse.of(page) : data;
    return new ApiResponse("ok", NotificationType.SUCCESS, message, body);
}
```

(Đây là pattern matching cho `instanceof`, bài 03.) JSON nhận được:

```json
{
  "status": "ok", "type": "SUCCESS", "message": "...",
  "data": {
    "content": [ { "id": 1, "title": "..." } ],
    "number": 0, "size": 10, "totalElements": 42, "totalPages": 5, "first": true, "last": false
  }
}
```

Test tích hợp [`ForumFlowTest`](../../backend/src/test/java/com/forum/ForumFlowTest.java) kiểm tra đúng hình dạng này (`$.data.content[0].title`).

### Chặn tham số phân trang bất thường

[`PageableFactory`](../../backend/src/main/java/com/forum/shared/web/PageableFactory.java) giới hạn `size` ≤ `MAX_PAGE_SIZE` (50).
**Chưa** có kiểm tra `page < 0` hay `size < 1`: `PageRequest.of(-1, 10)` ném `IllegalArgumentException`, và vì không có handler riêng cho exception này,
nó rơi vào handler cuối cùng của `GlobalExceptionHandler` và thành **500** (đọc từ code, bài 08 giải thích handler đó). Lỗi của client thì phải là 4xx;
cách sửa gợi ý (bài tập 8): kẹp giá trị trong `PageableFactory` (`Math.max(page, 0)`, `Math.max(size, 1)`) hoặc ném `ValidationException`.

### Lỗi hay gặp

- Cộng thêm `+1` vào `page` khi client đã dùng trang từ 0 (lệch trang).
- Cho phép `size=100000`: một request làm cạn bộ nhớ.
- Sắp xếp theo cột do client gửi nguyên văn: xem `ThreadSortFields`.

## 6.7. Lấy người dùng hiện tại

Không bao giờ tin `userId` do client gửi trong body hay query để xác định "tôi là ai". Lấy từ phiên xác thực
([`SecurityUtils.getCurrentUserId()`](../../backend/src/main/java/com/forum/shared/security/SecurityUtils.java)), nơi `SecurityContext` đã được `JwtAuthenticationFilter` điền (bài 09):

```java
Long userId = SecurityUtils.getCurrentUserId();
```

## 6.8. Jackson 3 (tóm tắt những điều cần biết)

Spring Boot 4 dùng **Jackson 3**. Khác biệt đáng nhớ:

| Chủ đề | Jackson 2 (Boot 3) | Jackson 3 (Boot 4) |
|---|---|---|
| Package | `com.fasterxml.jackson.databind` | **`tools.jackson.databind`** |
| Bean mặc định | `ObjectMapper` | **`JsonMapper`** (`tools.jackson.databind.json.JsonMapper`) |
| Annotation (`@JsonProperty`, `@JsonIgnore`, `@JsonInclude`) | `com.fasterxml.jackson.annotation` | **vẫn** `com.fasterxml.jackson.annotation` |
| Lỗi (de)serialize | `JsonProcessingException` (checked) | `JacksonException` (**unchecked**) |

Hệ quả thấy ngay trong dự án: [`ProblemWriter`](../../backend/src/main/java/com/forum/shared/error/ProblemWriter.java) và
[`EventPublisher`](../../backend/src/main/java/com/forum/shared/event/EventPublisher.java) tiêm `tools.jackson.databind.json.JsonMapper` và gọi
`json.writeValueAsString(event)` **không cần `try/catch`**; trong khi `ThreadResponse` và `User` vẫn import `com.fasterxml.jackson.annotation.*`.

Boot vẫn giữ lớp tương thích Jackson 2 (`spring-boot-jackson2`) nhưng đã đánh dấu deprecated, chỉ để giúp chuyển đổi: **đừng dùng** cho code mới.
Khi tra tài liệu, gặp `ObjectMapper`/`Jackson2ObjectMapperBuilderCustomizer` thì đó là cách của Boot 3.

## 6.9. CORS và tài liệu API

**CORS**: trình duyệt chặn trang ở `origin A` gọi API ở `origin B` trừ khi B cho phép. Khi chạy Docker, mọi thứ đi qua nginx cổng 8888 nên
**cùng origin**, không cần CORS. CORS chỉ cần khi chạy Vite riêng (cổng 5173). Dự án cấu hình ở `SecurityConfig.corsConfigurationSource()`, đọc danh sách origin từ
`AppProperties.Cors` (bài 05): `app.cors.allowed-origins` / biến `CORS_ALLOWED_ORIGINS`. Không dùng `*` khi có `allowCredentials(true)`.

**Tài liệu API**: **springdoc-openapi 3.2.1** (bản dành cho Boot 4) tự sinh OpenAPI từ controller và DTO, phục vụ tại `/v3/api-docs` và giao diện Swagger UI tại `/swagger-ui`
(cấu hình trong `application.yml`, mục `springdoc`). `OpenApiConfig` khai báo thêm sơ đồ bảo mật `bearerAuth` để nút "Authorize" nhận JWT.

## 6.10. Luồng đầy đủ của một request

```
Client ──HTTP──▶ Tomcat
        ──▶ Security filter chain   (JwtAuthenticationFilter: đọc Bearer token, điền SecurityContext)
        ──▶ DispatcherServlet       (tìm controller khớp URL + method)
        ──▶ Interceptor             (RateLimitingInterceptor cho /api/**, đăng ký trong WebConfig)
        ──▶ HttpMessageConverter    (Jackson: JSON → record DTO)
        ──▶ @Valid                  (Bean Validation; sai → MethodArgumentNotValidException)
        ──▶ @PreAuthorize           (kiểm tra vai trò)
        ──▶ Controller → Service (@Transactional) → Repository → MySQL
        ──▶ record DTO → Jackson → JSON → Client
Lỗi ở bất kỳ bước nào ──▶ GlobalExceptionHandler ──▶ ProblemDetail (application/problem+json)
```

Biết đúng "lỗi xảy ra ở bước nào" là kỹ năng debug quan trọng nhất: 401 đến từ filter, 400 đến từ converter/validation, 403 từ `@PreAuthorize` hoặc policy, 404/409 từ service.

## 6.11. Ví dụ nhỏ tự chạy: mini API với Boot 4

Dựng thử riêng (không đụng dự án): `pom.xml` với parent `spring-boot-starter-parent:4.1.0`, dependency `spring-boot-starter-webmvc` và `spring-boot-starter-validation`, `java.version` = 25.

```java
@SpringBootApplication
@RestController
@RequestMapping("/api/threads")
public class Web {
    public static void main(String[] a) { SpringApplication.run(Web.class, a); }

    public record CreateRequest(@NotBlank @Size(min = 3, max = 20) String title, String visibility) {
        public CreateRequest { if (visibility == null) visibility = "PUBLIC"; }
    }
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ThreadResponse(Long id, String title, String note, Instant createdAt) {}

    @GetMapping("/{id}")
    ResponseEntity<ThreadResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(new ThreadResponse(id, "hello", null, Instant.parse("2026-12-02T03:04:05.123456Z")));
    }

    @PostMapping
    ResponseEntity<ThreadResponse> create(@Valid @RequestBody CreateRequest r) {
        return ResponseEntity.status(HttpStatus.CREATED).body(new ThreadResponse(1L, r.title(), r.visibility(), Instant.now()));
    }
}
```

Với `spring.mvc.problemdetails.enabled=true` trong `application.yml`, các lệnh `curl` cho kết quả (đã chạy):

```
GET  /api/threads/5          → 200 {"id":5,"title":"hello","createdAt":"2026-12-02T03:04:05.123456Z"}
POST /api/threads {"title":"abcd"} → 201 {"id":1,"title":"abcd","note":"PUBLIC","createdAt":"..."}
POST /api/threads {"title":"ab"}   → 400 {"detail":"Invalid request content.","instance":"/api/threads","status":400,"title":"Bad Request"}
POST /api/threads {bad             → 400 {"detail":"Failed to read request",...}
PUT  /api/threads                  → 405 {"detail":"Method 'PUT' is not supported.",...}
GET  /api/threads/abc              → 400 {"detail":"Failed to convert 'id' with value: 'abc'",...}
```

Hai quan sát: (1) trường `note` mang giá trị mặc định `PUBLIC` do compact constructor; trường `null` bị bỏ nhờ `@JsonInclude`.
(2) Mặc định lỗi validation chỉ nói `Invalid request content.`: **không cho biết trường nào sai**. Đó là lý do dự án viết `GlobalExceptionHandler` riêng (bài 08).

## Lỗi hay gặp (tổng hợp)

| Triệu chứng | Nguyên nhân | Cách sửa |
|---|---|---|
| `Cannot resolve ... spring-boot-starter-web` hoặc test không tìm thấy `@AutoConfigureMockMvc` | dùng tên Boot 3 | `starter-webmvc`, `starter-webmvc-test`, package `org.springframework.boot.webmvc.test.autoconfigure` |
| 400 `Failed to read request` | JSON sai cú pháp / sai kiểu | kiểm tra body; trả 400 đúng là hành vi mong muốn |
| 415 Unsupported Media Type | thiếu `Content-Type: application/json` | thêm header |
| `ClassNotFound com.fasterxml.jackson.databind...` khi viết code mới | dùng API Jackson 2 | dùng `tools.jackson.databind.json.JsonMapper` |
| Field của DTO luôn `null` | tên thành phần record không khớp tên JSON | sửa tên hoặc dùng `@JsonProperty` |
| JSON trả về lộ trường nhạy cảm | trả entity thay vì DTO | luôn map sang record response |
| Tutorial khai báo `ObjectMapper` bean riêng, JSON bị lệch cấu hình | Boot 4 tự cấu hình bean `JsonMapper` | tiêm và dùng `JsonMapper`; chỉ định nghĩa bean riêng khi thật cần |

## Bài tập / Tự kiểm tra

1. Đọc `ThreadController`. Liệt kê mọi endpoint (method + URL + status thành công). Endpoint nào có `@PreAuthorize`, vì sao `GET` thì không?
2. Gửi `size=100000` vào dự án đang chạy: tối đa bao nhiêu phần tử được trả? Hàm nào chặn?
3. Vì sao `ApiResponse.success(String, Object)` dùng `data instanceof Page<?> page`? Điều gì xảy ra nếu bỏ đoạn đó và trả thẳng `Page`?
4. Tìm trong dự án hai nơi dùng `JsonMapper` và một nơi import `com.fasterxml.jackson.annotation`. Vì sao hai package khác nhau cùng tồn tại?
5. Viết `record CommentCreateRequest(String body, Long parentCommentId)` có `@NotBlank` + `@Size(max = 5000)` cho `body` và một endpoint `POST /api/threads/{id}/comments` trả 201.
   (So với `CommentController` thật.)
6. Dùng `curl` hoặc Swagger UI gọi `GET /api/threads/abc` trên dự án chạy thật. Status là bao nhiêu và Content-Type là gì? Vì sao không phải 500?
7. Giải thích vì sao 401 và 400 "đến từ hai bước khác nhau" trong sơ đồ 6.10.
8. Gửi `GET /api/threads?page=-1` vào dự án đang chạy. Bạn nhận status nào? Đọc `PageableFactory` và `GlobalExceptionHandler` để giải thích, rồi đề xuất cách sửa và test (gợi ý: `MockMvc` + `ProblemResponseTest` làm mẫu).

## Liên hệ dự án

- `thread/ThreadController.java`, `comment/CommentController.java`, `topic/TopicController.java`: controller mỏng, `ResponseEntity<ApiResponse>`.
- `thread/ThreadCreateRequest.java`, `ThreadResponse.java`: record DTO.
- `shared/web/PageResponse.java`, `ApiResponse.java`, `PageableFactory.java`: phân trang ổn định, an toàn.
- `shared/error/ProblemWriter.java`, `shared/event/EventPublisher.java`: Jackson 3 `JsonMapper`.
- `shared/config/OpenApiConfig.java`: springdoc 3.

---

Trước: [05. Spring Core và DI](05-spring-core-di.md) | Tiếp theo: [07. Spring Data JPA](07-spring-data-jpa.md)
