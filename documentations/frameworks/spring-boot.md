# Quy tắc Review Code — Spring Boot (forum_project)

## I. Mục tiêu và nguyên tắc áp dụng

- Checklist tối ưu cho AI review commit/PR/diff trên Spring Boot.
- Ưu tiên rủi ro thật sự: security, data integrity, auth bypass, logic regression, transaction.
- Tôn trọng convention của `forum_project`: `controller` → `service` → `repository` → `entity`, package `com.forum`.
- Chỉ review trong phạm vi diff được yêu cầu.

---

## II. Quy tắc review bắt buộc (AI reviewer contract)

### 1. Bằng chứng cho mỗi finding
- (PASS/FAIL) Mỗi finding có đủ: `Severity` + `Vị trí` + `Vấn đề` + `Impact` + `Cách sửa`.
- (PASS/FAIL) Nêu file + layer (Controller/Service/Repository/Entity/Config/Security).
- (PASS/FAIL) Không kết luận cảm tính khi thiếu bằng chứng.

### 2. Mức độ lỗi (Severity)
- **Critical**: bypass auth/authorization, lộ password/JWT secret, SQL injection, mất toàn vẹn dữ liệu, migration/schema nguy hiểm.
- **Major**: bug logic rõ, regression cao, N+1 query, thiếu transaction, exception leak thông tin nhạy cảm.
- **Minor**: maintainability/convention, không chặn merge.

### 3. Luật chặn merge (override điểm)
- (PASS/FAIL) `Cần sửa lại` nếu có Critical.
- (PASS/FAIL) `Cần sửa lại` nếu điểm trung bình < 6.0.
- (PASS/FAIL) `Cần sửa lại` nếu mục Security/Auth/Transaction <= 3.
- (PASS/FAIL) `Được phép merge` khi không có Critical và điểm trung bình >= 7.0.

---

## III. Checklist review Spring Boot

### 1. Clean code
- (PASS/FAIL) Không có code/comment debug dư hoặc import không dùng.
- (PASS/FAIL) Tên class/method/biến rõ nghĩa theo domain (User, Auth, Thread...).
- (PASS/FAIL) Method không quá dài; ưu tiên <= 100 dòng, mỗi dòng <= 120 ký tự (linh hoạt theo module cũ).
- (PASS/FAIL) **Cyclomatic complexity** của method không vượt quá **10**.

### 2. Comment cho logic khó
- (PASS/FAIL) Logic nghiệp vụ khó có comment ngắn giải thích "vì sao", không comment "làm gì" hiển nhiên.

### 3. Error handling
- (PASS/FAIL) Dùng `@RestControllerAdvice` (`GlobalExceptionHandler`) thay vì try-catch rải rác trong controller.
- (PASS/FAIL) Bắt exception domain cụ thể (`AuthException`, `ValidationException`...).
- (PASS/FAIL) Không nuốt exception; log đủ context, trả `ApiResponse` thống nhất.
- (PASS/FAIL) Không expose stack trace / SQL / internal path ra client.

**Ví dụ:**
```java
// Không tốt
@PostMapping("/login")
public ResponseEntity<?> login(@RequestBody LoginRequest req) {
    try {
        return ResponseEntity.ok(userService.authenticate(req));
    } catch (Exception e) {
        return ResponseEntity.badRequest().body(e.getMessage());
    }
}

// Tốt — để GlobalExceptionHandler xử lý
@PostMapping("/login")
public ResponseEntity<ApiResponse> login(@Valid @RequestBody LoginRequest req) {
    AuthResponse auth = userService.authenticate(req);
    return ResponseEntity.ok(ApiResponse.success("login.success", Map.of("token", auth.getToken())));
}
```

### 4. Transaction management
- (PASS/FAIL) Tác vụ ghi nhiều bảng/bước có `@Transactional`.
- (PASS/FAIL) Read-only query dùng `@Transactional(readOnly = true)` khi phù hợp.
- (PASS/FAIL) Không gọi external API dài trong transaction nếu không cần.
- (PASS/FAIL) Race condition (register duplicate, reset token) có guard DB (unique constraint) hoặc lock.

**Ví dụ:**
```java
// Không tốt
public void registerUser(RegisterRequest req) {
    userRepository.save(user);
    roleRepository.save(role); // lỗi giữa chừng → data lệch
}

// Tốt
@Transactional
public void registerUser(RegisterRequest req) {
    if (userRepository.existsByUsername(req.getUsername())) {
        throw new DuplicateResourceException("register.username.exists");
    }
    userRepository.save(user);
}
```

### 5. Performance / Query (JPA)
- (PASS/FAIL) Tránh N+1; dùng `fetch join`, `@EntityGraph`, hoặc `JOIN FETCH` khi cần association.
- (PASS/FAIL) API list có phân trang (`Pageable`, `Page<T>`).
- (PASS/FAIL) Không `findAll()` không giới hạn trên bảng lớn.
- (PASS/FAIL) Chỉ select field cần thiết (DTO projection khi list lớn).

**Ví dụ:**
```java
// Không tốt
List<User> users = userRepository.findAll();
users.forEach(u -> u.getRoles().size()); // N+1

// Tốt
Page<User> users = userRepository.findAll(PageRequest.of(page, size));
```

### 6. Logging
- (PASS/FAIL) Log lỗi auth/business quan trọng đủ context (action, username, không log password).
- (PASS/FAIL) Không log JWT token, password, reset token đầy đủ.
- (PASS/FAIL) Dùng SLF4J (`log.warn`, `log.error`), không `System.out.println`.

**Ví dụ:**
```java
// Không tốt
log.info("Login: username={}, password={}", username, password);

// Tốt
log.warn("Login failed for username={}: {}", username, e.getMessage());
```

### 7. Config / Secret / Env
- (PASS/FAIL) Không hardcode secret, DB password, JWT secret trong source.
- (PASS/FAIL) Dùng `application.yml` + env var (`${JWT_SECRET}`) hoặc profile (`application-docker.yml`).
- (PASS/FAIL) Secret dev khác production; không commit `.env`.

**Ví dụ:**
```yaml
# Không tốt — hardcode trong Java
private String secret = "my-secret";

# Tốt
@Value("${jwt.secret}")
private String secret;
```

### 8. Auth / Authorization (Spring Security)
- (PASS/FAIL) Endpoint nhạy cảm có rule trong `SecurityFilterChain` (`authenticated`, `hasRole`).
- (PASS/FAIL) Không trust role/flag từ request body; lấy role từ `SecurityContext` / DB.
- (PASS/FAIL) `/api/admin/**` yêu cầu `ROLE_ADMIN`.
- (PASS/FAIL) JWT validate đầy đủ (signature, expiry); filter đọc đúng `Authorization: Bearer`.
- (PASS/FAIL) 401/403 trả JSON, không redirect (SPA).

**Ví dụ:**
```java
// Không tốt
@GetMapping("/admin/dashboard")
public ApiResponse dashboard(@RequestParam String role) {
    if ("ADMIN".equals(role)) { ... }
}

// Tốt
.requestMatchers("/api/admin/**").hasRole("ADMIN")
// + @GetMapping trong AdminController, role lấy từ SecurityContext
```

### 9. Dữ liệu nhạy cảm
- (PASS/FAIL) API response không trả `password`, `resetToken`.
- (PASS/FAIL) Entity `User` không serialize trực tiếp ra JSON; dùng `UserResponse` DTO.
- (PASS/FAIL) `@JsonIgnore` hoặc không map field nhạy cảm trong response.

**Ví dụ:**
```java
// Không tốt
return ResponseEntity.ok(user); // có thể lộ password hash

// Tốt
return ResponseEntity.ok(mapToUserResponse(user));
```

### 10. Application security (Injection / Mass assignment)
- (PASS/FAIL) Không nối chuỗi SQL từ input; dùng JPA/Spring Data hoặc parameterized query.
- (PASS/FAIL) Input validate qua `@Valid` + Bean Validation trên DTO request.
- (PASS/FAIL) Không bind trực tiếp entity từ request (tránh client set `role=ADMIN`).
- (PASS/FAIL) CORS cấu hình rõ origin, không `*` kèm credentials trên production.

**Ví dụ:**
```java
// Không tốt
@PostMapping("/register")
public void register(@RequestBody User user) { // client có thể gửi role=ADMIN
    userRepository.save(user);
}

// Tốt
@PostMapping("/register")
public void register(@Valid @RequestBody RegisterRequest req) {
    userService.registerUser(req); // role mặc định USER trong service
}
```

### 11. Concurrency / Idempotency
- (PASS/FAIL) Register/reset password chống duplicate (unique index + check exists).
- (PASS/FAIL) Job/event listener (nếu có) không tạo bản ghi trùng khi retry.
- (PASS/FAIL) Optimistic lock (`@Version`) khi cần concurrent update.

### 12. Validation / DTO / i18n
- (PASS/FAIL) Request DTO có `@NotBlank`, `@Email`, `@Size`... message key i18n (`{login.username.notBlank}`).
- (PASS/FAIL) Controller nhận `*Request`, trả `*Response` / `ApiResponse`, không lộ entity.
- (PASS/FAIL) Message lỗi qua `MessageUtil` + `messages_*.properties` (en/vi/ja).

**Ví dụ:**
```java
// Tốt
@NotBlank(message = "{register.email.notBlank}")
@Email(message = "{register.email.invalid}")
private String email;
```

### 13. Nhất quán kiến trúc repo

#### 13.1 Single Responsibility Principle (SRP)
- (PASS/FAIL) Mỗi class một trách nhiệm chính (Controller điều phối, Service business, Repository data).
- (PASS/FAIL) Không nhồi validate + hash password + generate JWT + map DTO trong cùng controller method dài.

#### 13.2 Skinny Controller, Fat Service
- (PASS/FAIL) Controller chỉ: validate input, gọi service, map response.
- (PASS/FAIL) Business rule (duplicate check, BCrypt, token) nằm ở `UserServiceImpl`.

**Ví dụ:**
```java
// Không tốt — logic trong controller
@PostMapping("/register")
public ApiResponse register(@RequestBody RegisterRequest req) {
    if (userRepository.findByUsername(req.getUsername()).isPresent()) { ... }
    user.setPassword(passwordEncoder.encode(req.getPassword()));
    userRepository.save(user);
}

// Tốt
@PostMapping("/register")
public ApiResponse register(@Valid @RequestBody RegisterRequest req) {
    userService.registerUser(req);
    return ApiResponse.success(messageUtil.getMessage("register.success", null));
}
```

#### 13.3 Repository cho truy vấn phức tạp
- (PASS/FAIL) Query lặp hoặc phức tạp gom vào `UserRepository` / `*RepositoryCustom`, không copy-paste JPQL.

#### 13.4 Đặt tên rõ ràng
- (PASS/FAIL) Tránh `get()`, `process()`, `handle()` chung chung.
- (PASS/FAIL) Method thể hiện ý nghĩa: `authenticate`, `initiatePasswordReset`, `mapToUserResponse`.

#### 13.5 Constants / Enum
- (PASS/FAIL) Tránh magic string role/status; dùng `UserRole` enum.
- (PASS/FAIL) JWT claim name, header prefix gom vào constant class nếu dùng nhiều nơi.

#### 13.6 Response wrapper thống nhất
- (PASS/FAIL) API trả `ApiResponse` (status, type, message, data) theo convention dự án.
- (PASS/FAIL) HTTP status phù hợp: 400 validation, 401 auth, 403 forbidden, 404 not found, 409 conflict.

### 14. Testing
- (PASS/FAIL) Service layer có unit test (`@ExtendWith(MockitoExtension.class)`).
- (PASS/FAIL) Controller có `@WebMvcTest` cho endpoint auth quan trọng.
- (PASS/FAIL) Integration test dùng Testcontainers MySQL (nếu dự án đã setup).

**Ví dụ:**
```bash
cd backend && ./mvnw test
```

### 15. Quản lý phiên bản và Git
- (PASS/FAIL) Commit message rõ nghĩa.
- (PASS/FAIL) Không commit debug (`System.out`, `log.debug` tạm) hoặc comment TODO không giải thích.
- (PASS/FAIL) Mỗi commit/PR tập trung một mục tiêu.

### 16. Kiểm tra chất lượng tự động
- (PASS/FAIL) `./mvnw test` pass trước merge.
- (PASS/FAIL) Không introduce compile warning nghiêm trọng mới (nếu CI check).

### 17. Schema / Migration safety
- (PASS/FAIL) Thay đổi entity có đánh giá impact DB (`ddl-auto: update` chỉ dev; prod dùng Flyway/Liquibase).
- (PASS/FAIL) Migration có rollback hoặc script idempotent.
- (PASS/FAIL) Đổi column/type nêu rõ impact dữ liệu cũ.

### 18. API contract change
- (PASS/FAIL) Thay đổi request/response JSON nêu rõ impact frontend.
- (PASS/FAIL) Không đổi ngầm field (`token` → `accessToken`) mà không cập nhật consumer.
- (PASS/FAIL) Breaking change có versioning hoặc giai đoạn tương thích.

**Ví dụ:**
```json
// Không tốt: đổi ngầm structure login response
{ "accessToken": "..." }

// Tốt: giữ tương thích hoặc bump version API
{ "token": "...", "user": { ... } }
```

### 19. Permission matrix
- (PASS/FAIL) Endpoint mới có ma trận quyền: Guest / USER / ADMIN.
- (PASS/FAIL) Check quyền server-side (`SecurityConfig` + service nếu cần object-level).
- (PASS/FAIL) Không chỉ ẩn nút UI mà thiếu check backend.

| Endpoint | Guest | USER | ADMIN |
|----------|-------|------|-------|
| POST /api/auth/login | ✅ | ✅ | ✅ |
| GET /api/home | ❌ | ✅ | ✅ |
| GET /api/admin/dashboard | ❌ | ❌ | ✅ |

### 20. Observability
- (PASS/FAIL) Luồng auth quan trọng có log đủ trace (không log secret).
- (PASS/FAIL) Actuator health không lộ thông tin nhạy cảm trên production.
- (PASS/FAIL) Exception handler log server-side, client chỉ nhận message an toàn.

---

## IV. Các lỗi tiềm ẩn phải săn trong mọi review

- (PASS/FAIL) Thiếu rule Security cho endpoint mới (`permitAll` nhầm).
- (PASS/FAIL) JWT secret yếu hoặc hardcode.
- (PASS/FAIL) Trả entity thay vì DTO (lộ password hash).
- (PASS/FAIL) Register không chặn set role ADMIN từ client.
- (PASS/FAIL) Ghi DB nhiều bước thiếu `@Transactional`.
- (PASS/FAIL) N+1 hoặc `findAll()` không phân trang.
- (PASS/FAIL) Validation chỉ ở frontend, thiếu `@Valid` backend.
- (PASS/FAIL) Reset password token không expire / reuse được mãi.
- (PASS/FAIL) CORS mở quá rộng trên production.
- (PASS/FAIL) API đổi contract nhưng frontend chưa cập nhật.

---

## V. Anti-noise

- Không lặp một lỗi ở nhiều file; gom theo root cause.
- Không bắt style nhỏ (import order, blank line) nếu không ảnh hưởng runtime/risk.
- Không đề xuất refactor lớn (tách microservice, đổi pattern) ngoài phạm vi diff.
- Nếu thiếu dữ liệu kết luận: ghi rõ giả định/mức tin cậy.

---

## VI. Tham chiếu nhanh — cấu trúc forum_project

```
backend/src/main/java/com/forum/
├── config/          SecurityConfig, LocaleConfig, DataInitializer
├── controller/      AuthController, HomeController, AdminController
├── dto/request/     LoginRequest, RegisterRequest, ...
├── dto/response/    ApiResponse, AuthResponse, UserResponse
├── entity/          User
├── enums/           UserRole, ToastType
├── exception/       GlobalExceptionHandler, *Exception
├── repository/      UserRepository
├── security/        JwtUtil, JwtAuthenticationFilter, CustomUserDetails
├── service/         UserService, UserServiceImpl
└── util/            MessageUtil
```
