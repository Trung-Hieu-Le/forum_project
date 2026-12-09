# 09. Xác thực và bảo mật: access token, refresh token, Google login

> File tham chiếu chính (thư mục [`auth/`](../../backend/src/main/java/com/forum/auth/)):
> [`SecurityConfig.java`](../../backend/src/main/java/com/forum/auth/SecurityConfig.java),
> [`JwtUtil.java`](../../backend/src/main/java/com/forum/auth/JwtUtil.java),
> [`JwtAuthenticationFilter.java`](../../backend/src/main/java/com/forum/auth/JwtAuthenticationFilter.java),
> [`RefreshTokenService.java`](../../backend/src/main/java/com/forum/auth/RefreshTokenService.java),
> [`SessionService.java`](../../backend/src/main/java/com/forum/auth/SessionService.java),
> [`RefreshCookie.java`](../../backend/src/main/java/com/forum/auth/RefreshCookie.java),
> [`GoogleOAuthConfig.java`](../../backend/src/main/java/com/forum/auth/GoogleOAuthConfig.java)
>
> Tên file giữ là `09-spring-security-jwt.md` để các liên kết cũ không gãy; nội dung đã viết lại hoàn toàn.

**Sau bài này bạn sẽ:**

1. Phân biệt authentication / authorization, 401 / 403.
2. Giải thích vì sao một hệ thống tốt dùng **hai** loại token (access ngắn hạn + refresh dài hạn) thay vì một JWT sống lâu.
3. Hiểu **rotation + reuse detection**, cookie `HttpOnly` / `SameSite`, và vì sao có thể tắt CSRF filter mà vẫn an toàn.
4. Lưu mật khẩu đúng cách (Argon2id, nâng cấp hash cũ).
5. Hiểu Authorization Code + PKCE và đọc được luồng "Đăng nhập với Google" của dự án.

---

## 9.1. Khái niệm nền: hai câu hỏi khác nhau

| | Câu hỏi | Ví dụ | Sai thì trả |
|---|---|---|---|
| **Authentication** (xác thực) | Bạn là ai? | đăng nhập, kiểm tra token | **401 Unauthorized** |
| **Authorization** (phân quyền) | Bạn được làm gì? | vai trò `ADMIN`, chủ bài viết | **403 Forbidden** |

Tên mã 401 gây hiểu nhầm: nó thực ra nghĩa là "chưa xác thực / thông tin xác thực không hợp lệ". HTTP quy định 401 phải kèm header `WWW-Authenticate` để nói client nên xác thực kiểu gì (ở đây là `Bearer`).

Hai tình huống cần nhớ:

- Không gửi token, token hết hạn, token giả -> **401**.
- Token tốt nhưng role `USER` gọi `/api/admin/users` -> **403** (server biết bạn là ai, và từ chối).

Dự án cấu hình đúng hai trường hợp này ở
[`SecurityConfig.java`](../../backend/src/main/java/com/forum/auth/SecurityConfig.java):

```java
.exceptionHandling(ex -> ex
    .authenticationEntryPoint((request, response, authException) -> {
        response.setHeader("WWW-Authenticate", "Bearer");
        problemWriter.write(response, HttpStatus.UNAUTHORIZED, "auth.notAuthenticated");
    })
    .accessDeniedHandler((request, response, accessDeniedException) -> {
        problemWriter.write(response, HttpStatus.FORBIDDEN, "error.access.denied");
    })
);
```

Vì sao phải tự viết hai handler này? Mặc định Spring Security có thể trả về HTML hoặc body rỗng, còn API cần một định dạng lỗi thống nhất (`ProblemDetail`, RFC 9457, xem bài [08](08-validation-exception.md)). `ExceptionTranslationFilter` là cầu nối giữa exception và HTTP response: `AuthenticationException` đi vào `authenticationEntryPoint`; `AccessDeniedException` của người **đã** đăng nhập đi vào `accessDeniedHandler` (người ẩn danh bị từ chối vẫn nhận 401).

> **Tự kiểm tra 9.1** — Một user đã đăng nhập, bị đổi role từ `ADMIN` xuống `USER`, vẫn dùng access token cũ gọi `/api/admin/users`. Kết quả mong đợi là 401 hay 403? (Gợi ý: token vẫn hợp lệ, server biết user là ai. Xem 9.8 để biết role được đọc từ đâu.)

---

## 9.2. Vì sao không dùng "một JWT sống lâu"?

### Session truyền thống và JWT

| Session cookie | JWT (bearer token) |
|---|---|
| Server lưu trạng thái, client giữ id | Token tự chứa thông tin, server kiểm bằng chữ ký |
| Thu hồi dễ (xoá session) | Thu hồi **khó**: token hợp lệ đến khi hết hạn |
| Cần chia sẻ session giữa nhiều máy chủ | Máy nào có khoá cũng xác thực được |

### Cấu trúc JWT

```
eyJhbGciOiJIUzI1NiJ9 . eyJzdWIiOiIxIiwidHYiOjB9 . SflKxwRJSMeKKF2QT4f...
      HEADER                    PAYLOAD                    SIGNATURE
```

- **Header**: thuật toán ký (HS256).
- **Payload**: các *claim*: `sub` (id user), `exp` (hết hạn), `iss` (ai cấp), `aud` (cấp cho ai), `jti` (id token)...
- **Signature**: ký bằng khoá bí mật của server.

Payload chỉ được mã hoá **Base64URL**, **không** phải mã hoá bảo mật: ai cũng đọc được. Chữ ký chỉ chứng minh token **không bị sửa**. Vì vậy: không bỏ mật khẩu, email, dữ liệu nhạy cảm vào payload. Bạn có thể thử dán một JWT vào [jwt.io](https://jwt.io) để thấy payload hiện ra rõ ràng.

### Vấn đề: JWT khó thu hồi

Nếu cấp JWT sống 30 ngày:

- Token bị đánh cắp (XSS, máy dùng chung, log) -> kẻ trộm dùng được 30 ngày.
- User đổi mật khẩu, admin ban user -> token cũ vẫn chạy.
- Muốn "thu hồi" thì phải lưu danh sách token bị huỷ trên server -> mất luôn lợi thế "stateless".

### Lời giải: hai token, hai vai trò

| | **Access token** | **Refresh token** |
|---|---|---|
| Hình thức | JWT, tự chứa | Chuỗi ngẫu nhiên **opaque** (không mang thông tin) |
| Sống | **Ngắn**: 15 phút (`jwt.expiration-ms`) | **Dài**: 7 ngày (`jwt.refresh-expiration-ms`) |
| Gửi đi | Header `Authorization: Bearer ...` mỗi request API | Chỉ cookie, chỉ tới `/api/auth/*` |
| Client giữ ở đâu | **Bộ nhớ** (biến JS), mất khi tải lại trang | Cookie `HttpOnly` (JS không đọc được) |
| Server lưu | Không (nhưng xem 9.8) | Có: **chỉ lưu hash** trong bảng `refresh_tokens` |
| Thu hồi | Chờ hết hạn (tối đa 15 phút) | Thu hồi ngay bằng cách đánh dấu trong DB |

Ý tưởng: token *thường xuyên bị gửi đi* thì cho sống ngắn để rủi ro lộ thấp; token *sống lâu* thì ít khi bị gửi, nằm ở nơi JS không với tới, và server kiểm soát được.

Cấu hình thời hạn nằm ở [`JwtProperties.java`](../../backend/src/main/java/com/forum/auth/JwtProperties.java) (một `record` gắn `@ConfigurationProperties("jwt")`, xem bài [05](05-spring-core-di.md)) và [`application.yml`](../../backend/src/main/resources/application.yml):

```yaml
jwt:
  # Access token: 15 min. Refresh token: 7 days, rotated on every use.
  secret: ${JWT_SECRET:default_dev_key_minimum_32_characters_for_dev_only_change_in_prod}
  expiration-ms: ${JWT_EXPIRATION_MS:900000}
  refresh-expiration-ms: ${JWT_REFRESH_EXPIRATION_MS:604800000}
```

---

## 9.3. Phát và kiểm tra access token

[`JwtUtil.java`](../../backend/src/main/java/com/forum/auth/JwtUtil.java) dùng thư viện jjwt:

```java
public String generateToken(Long userId, Long tokenVersion) {
    Date now = new Date();
    return Jwts.builder()
            .id(UUID.randomUUID().toString())
            .issuer(ISSUER)
            .audience().add(AUDIENCE).and()
            .subject(String.valueOf(userId))
            .claim(CLAIM_TOKEN_VERSION, tokenVersion != null ? tokenVersion : 0L)
            .issuedAt(now)
            .expiration(new Date(now.getTime() + expirationMs))
            .signWith(signingKey, Jwts.SIG.HS256)
            .compact();
}

private Claims parseClaims(String token) {
    return Jwts.parser()
            .verifyWith(signingKey)
            .requireIssuer(ISSUER)
            .requireAudience(AUDIENCE)
            .build()
            .parseSignedClaims(token)
            .getPayload();
}
```

Chú ý các quyết định phòng thủ:

- **Thuật toán cố định**: `verifyWith(signingKey)` chỉ chấp nhận chữ ký HMAC với khoá này. Không tin trường `alg` trong header token.
- **`iss` và `aud`** bắt buộc khớp: token của hệ thống khác (dù cùng khoá) không dùng được.
- **`exp`** do `parseSignedClaims` tự kiểm.
- **`jti`** là id duy nhất mỗi token, hữu ích khi cần log hoặc thêm denylist.
- Khoá phải đủ dài: constructor ném lỗi nếu secret < 32 byte (256 bit, đúng độ dài đầu ra của HS256).

### Tấn công hay gặp với JWT

| Tấn công | Cách hoạt động | Phòng thủ |
|---|---|---|
| **`alg: none`** | Kẻ tấn công sửa header thành "không ký", thư viện cũ chấp nhận | Parser chỉ nhận thuật toán/khoá do server chỉ định |
| **Khoá yếu** | Secret ngắn/đoán được -> brute force offline, tự ký token cho admin | Khoá ngẫu nhiên >= 256 bit. [`JwtSecretValidator`](../../backend/src/main/java/com/forum/auth/JwtSecretValidator.java) từ chối secret mẫu, quá ngắn, ít ký tự khác nhau ở profile triển khai |
| **Trộm token** (XSS) | Script độc đọc `localStorage` | Access token chỉ trong bộ nhớ + sống ngắn; refresh token `HttpOnly` |
| **Token không thu hồi được** | Sống lâu, lộ rồi không làm gì được | Hai token + `tokenVersion` (9.8) |

Sinh khoá đúng cách: `openssl rand -base64 48`. `JwtSecretValidator` chặn cả những chuỗi chứa "change", "default", "secret_key"... vì đó là khoá mẫu trong tài liệu và kẻ tấn công thử chúng đầu tiên. Test của nó: [`JwtSecretValidatorTest`](../../backend/src/test/java/com/forum/auth/JwtSecretValidatorTest.java).

> **Tự kiểm tra 9.3**
> 1. Tại sao việc "payload chỉ là Base64" không phải lỗ hổng, nhưng "đặt số điện thoại vào payload" thì là thiết kế sai?
> 2. Hai hệ thống A, B dùng chung secret nhưng khác `aud`. Token của A có vào được B không? Dòng code nào quyết định?

---

## 9.4. Refresh token: opaque, hash trong DB, rotation, reuse detection

### Vì sao opaque và chỉ lưu hash?

- Refresh token là **mật khẩu tạm thời**. Nếu DB bị lộ (SQL injection, backup rò rỉ), kẻ tấn công không được đọc ra token dùng được. Vì vậy lưu **SHA-256** của token, giống cách lưu mật khẩu. (Token là 256 bit ngẫu nhiên nên SHA-256 nhanh là đủ; mật khẩu do người dùng chọn thì cần hash chậm như Argon2, xem 9.7.)
- Opaque nghĩa là server tra cứu trong DB: muốn thu hồi chỉ cần đổi trạng thái.

```java
private Issued store(Long userId, String familyId) {
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);                              // SecureRandom, 256 bit
    String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    repository.save(new RefreshToken(userId, TokenHashUtil.sha256(raw), familyId,
        Instant.now().plusNanos(lifetimeMs * 1_000_000)));
    return new Issued(userId, raw);                       // raw chỉ trả cho client, không lưu
}
```

Bảng ([`V2__refresh_tokens.sql`](../../backend/src/main/resources/db/migration/V2__refresh_tokens.sql)): `token_hash` (unique), `family_id`, `status` (`ACTIVE` / `ROTATED` / `REVOKED`), `expires_at`.

### Rotation: mỗi lần dùng là đổi token mới

Mỗi lần gọi `/api/auth/refresh`:

1. Server tìm token theo hash.
2. Đánh dấu token đó `ROTATED` (đã dùng).
3. Cấp token mới **cùng `family_id`**, trả qua cookie.

Một **family** là chuỗi token của *một lần đăng nhập* (một thiết bị/tab). Đăng nhập lần nữa -> family mới.

```
Login            -> T1 (ACTIVE)             family F
refresh bằng T1  -> T1 ROTATED, T2 ACTIVE   family F
refresh bằng T2  -> T2 ROTATED, T3 ACTIVE   family F
```

### Reuse detection: phát hiện token bị trộm

Tình huống: kẻ trộm sao chép T1 trước khi chủ nhân refresh.

```
Chủ nhân:  refresh bằng T1 -> nhận T2 (T1 ROTATED)
Kẻ trộm:   refresh bằng T1 -> T1 đã ROTATED mà vẫn được đưa lại!
```

Một token đã đổi mà còn xuất hiện nghĩa là có hai bên cùng giữ nó: **chắc chắn có rò rỉ** (hoặc client chạy đua, hiếm). Phản ứng an toàn: thu hồi **cả family**, buộc đăng nhập lại. Code ở
[`RefreshTokenService.rotate`](../../backend/src/main/java/com/forum/auth/RefreshTokenService.java):

```java
@Transactional(noRollbackFor = InvalidTokenException.class)
public Issued rotate(String rawToken) {
    RefreshToken current = repository.findForUpdateByTokenHash(TokenHashUtil.sha256(rawToken))
        .orElseThrow(() -> new InvalidTokenException(INVALID));
    if (current.getStatus() != RefreshTokenStatus.ACTIVE) {
        repository.updateStatusByFamilyId(current.getFamilyId(), RefreshTokenStatus.REVOKED);
        log.warn("Refresh token reuse detected for user id={}; family revoked", current.getUserId());
        throw new InvalidTokenException(INVALID);
    }
    if (current.getExpiresAt().isBefore(Instant.now())) {
        throw new InvalidTokenException(INVALID);
    }
    current.setStatus(RefreshTokenStatus.ROTATED);
    return store(current.getUserId(), current.getFamilyId());
}
```

Hai chi tiết đáng học:

1. **`noRollbackFor = InvalidTokenException.class`**. Mặc định `@Transactional` rollback khi có `RuntimeException`. Nếu rollback thì việc "thu hồi family" cũng bị huỷ, và reuse detection vô dụng! Đây là lỗi kinh điển: *thao tác bảo vệ mà bị rollback cùng lỗi*. (Xem lại bài [07](07-spring-data-jpa.md) về transaction.)
2. **`findForUpdateByTokenHash` + `PESSIMISTIC_WRITE`** ([`RefreshTokenRepository`](../../backend/src/main/java/com/forum/auth/RefreshTokenRepository.java)): hai request dùng cùng token cùng lúc sẽ xếp hàng ở mức DB (`SELECT ... FOR UPDATE`); chỉ một request thấy `ACTIVE`, request kia thấy `ROTATED`. Không có khoá này, cả hai cùng nhận token mới: lọt race condition.

Chuẩn tham chiếu: RFC 9700 (OAuth 2.0 Security Best Current Practice, 2025) yêu cầu refresh token của public client phải *sender-constrained* hoặc dùng *rotation*; reuse detection là phần bổ sung phổ biến cho rotation.

### Bài toán thực tế: hai tab refresh cùng lúc

Hai tab cùng gặp 401 và cùng gọi refresh với cùng cookie -> tab thứ hai trông như "dùng lại token" -> cả family bị thu hồi, user bị đăng xuất oan. Cách giải **phía client**: *single-flight refresh* (chỉ một lời gọi refresh tại một thời điểm, các request khác chờ kết quả) và đồng bộ giữa tab bằng `BroadcastChannel`. Code ở frontend:
[`shared/api/http.js`](../../frontend/src/shared/api/http.js) và [`refreshCoordinator.js`](../../frontend/src/shared/api/refreshCoordinator.js). Đọc tiếp ở bài Vue về `http.js`.

> **Tự kiểm tra 9.4**
> 1. Nếu bỏ cột `family_id` và chỉ thu hồi *đúng token bị dùng lại*, kẻ trộm có thể làm gì tiếp?
> 2. Vì sao so sánh hash bằng `findByTokenHash` (tra index unique) là chấp nhận được, còn so sánh mật khẩu thì không?
> 3. Chuyện gì xảy ra nếu hai request refresh cùng token đến cùng lúc và không có `FOR UPDATE`?

---

## 9.5. Cookie `HttpOnly`, `SameSite`, và CSRF

[`RefreshCookie.java`](../../backend/src/main/java/com/forum/auth/RefreshCookie.java):

```java
private ResponseCookie build(String value, Duration age) {
    return ResponseCookie.from(NAME, value)      // NAME = "forum_refresh"
        .httpOnly(true)
        .secure(secure)
        .sameSite("Strict")
        .path(PATH)                              // PATH = "/api/auth"
        .maxAge(age)
        .build();
}
```

| Thuộc tính | Tác dụng | Chống |
|---|---|---|
| `HttpOnly` | JavaScript không đọc được `document.cookie` | Trộm token qua XSS |
| `Secure` | Chỉ gửi qua HTTPS | Nghe lén trên HTTP |
| `SameSite=Strict` | Trình duyệt **không** gửi cookie khi request khởi nguồn từ trang của site khác | CSRF |
| `Path=/api/auth` | Chỉ gửi tới các endpoint auth, không kèm theo mọi request API | Giảm phạm vi tiếp xúc |
| `Max-Age` | Thời gian sống, bằng thời hạn refresh | |

Thuộc tính `Secure` đọc từ cấu hình (`app.auth.refresh-cookie-secure`): mặc định `true`; chạy Docker trên `http://localhost:8888` thì đặt `false` (xem [`application.yml`](../../backend/src/main/resources/application.yml)). Triển khai thật phải là HTTPS và `true`.

### CSRF là gì, và vì sao dự án tắt `csrf()`?

**CSRF** (Cross-Site Request Forgery): trang độc `evil.com` khiến trình duyệt của nạn nhân gửi request tới `forum.com`; trình duyệt **tự đính kèm cookie** của `forum.com`. Nếu cookie đủ để xác thực, request giả được chấp nhận.

Trong `SecurityConfig` có `.csrf(csrf -> csrf.disable())`. Tắt CSRF chỉ an toàn khi **không có credential nào được trình duyệt tự gửi**. Phân tích cho dự án:

- API thường (`/api/threads`...) xác thực bằng header `Authorization`: trình duyệt **không** tự thêm header này -> không CSRF được.
- Nhưng **`/api/auth/refresh` và `/api/auth/logout` xác thực bằng cookie** -> về nguyên tắc có thể bị CSRF. (Tài liệu Spring Security nhấn mạnh: ứng dụng "stateless" dùng cookie tuỳ chỉnh vẫn có thể bị CSRF.)

Dự án chặn hai endpoint này bằng **hai lớp**:

1. `SameSite=Strict`: trình duyệt hiện đại không gửi cookie trong request cross-site.
2. [`OriginGuard`](../../backend/src/main/java/com/forum/auth/OriginGuard.java): nếu request mang header `Origin` thì phải thuộc danh sách frontend được phép, nếu không -> 403.

```java
public void check(HttpServletRequest request) {
    String origin = request.getHeader(HttpHeaders.ORIGIN);
    if (origin != null && !allowed.contains(origin)) {
        throw new ForbiddenException("auth.originNotAllowed");
    }
}
```

Đây là **defence in depth** (phòng thủ nhiều lớp): một lớp thủng, lớp kia còn đỡ. Kết quả refresh cũng chỉ trả access token trong *body* mà trang `evil.com` không đọc được (CORS), nên CSRF vào refresh gần như vô hại; lớp kiểm `Origin` loại bỏ nốt rủi ro đăng xuất cưỡng bức.

Test: [`AuthSessionFlowTest.refreshWithoutCookieOrFromForeignOriginIsRejected`](../../backend/src/test/java/com/forum/AuthSessionFlowTest.java) gửi `Origin: https://evil.example` và mong 403.

### CORS (đừng nhầm với CSRF)

CORS quyết định *trang nào được đọc response* của API. `SecurityConfig.corsConfigurationSource()` cho phép `Authorization`, `Content-Type`, `Accept`, `Accept-Language`, `X-Requested-With` và danh sách origin lấy từ cấu hình, kèm `allowCredentials(true)`. Quy tắc: **không** dùng `*` cùng với credentials. Khi chạy Docker, mọi thứ cùng origin `:8888` qua nginx nên CORS gần như không phát huy; nó phục vụ lúc dev bằng Vite (cổng 5173).

---

## 9.6. Vòng đời đầy đủ của một phiên

```
POST /api/auth/login        {username, password}
   -> AuthService.authenticate -> SessionService.start
   <- body: { token: <access JWT>, user }   Set-Cookie: forum_refresh=<opaque>

GET /api/threads            Authorization: Bearer <access>      (15 phút)
   <- 401 khi access hết hạn

POST /api/auth/refresh      Cookie: forum_refresh=<T1>
   -> RefreshTokenService.rotate: T1 -> ROTATED, T2 ACTIVE
   <- body: { token: <access mới> }          Set-Cookie: forum_refresh=<T2>

POST /api/auth/logout       Cookie: forum_refresh=<T2>
   -> thu hồi family + xoá cookie + đóng WebSocket của user
```

[`SessionService`](../../backend/src/main/java/com/forum/auth/SessionService.java) gom các thao tác:

```java
@Transactional
public AuthSession start(User user) {
    return toSession(user, refreshTokens.issue(user.getId()));
}

/** Invalidates every access token (version bump) and every refresh token of the user. */
@Transactional
public void endAll(User user) {
    user.setTokenVersion(user.getTokenVersion() + 1);
    userRepository.save(user);
    refreshTokens.revokeAll(user.getId());
    events.publishEvent(new UserSessionsEnded(user.getId()));
}
```

Nhận xét thiết kế: refresh token **không** nằm trong body JSON (xem comment ở [`AuthSession`](../../backend/src/main/java/com/forum/auth/AuthSession.java)), nên JavaScript không có cơ hội chạm vào nó.

Ghi chú `refresh` trong [`AuthController`](../../backend/src/main/java/com/forum/auth/AuthController.java): khi token xấu, server trả 401 **và xoá cookie** để client không giữ mãi cookie chết.

### Logout và ban: thu hồi ngay

| Sự kiện | Hành động trong code |
|---|---|
| **Logout** một tab | `SessionService.end`: thu hồi family đó; các thiết bị khác không bị ảnh hưởng; đóng WebSocket của user |
| **Đổi mật khẩu / reset mật khẩu** | `endAll`: tăng `tokenVersion`, thu hồi mọi refresh token |
| **Disable user** (`enabled=false`) | `AdminUserService.toggleEnabled` gọi `sessionService.endAll` (mọi phiên cũ phải đăng nhập lại). User vẫn đăng nhập và refresh được nhưng ở chế độ chỉ đọc: `DisabledAccountFilter` trả 403 `account.disabled` cho mọi thao tác ghi |
| **Xóa user** (`deleted_at`) | `deleteUser` gọi `endAll`; đây là trạng thái duy nhất không đăng nhập / refresh được (`User.isDeleted()`) |

Sự kiện `UserSessionsEnded` được publish để module WebSocket đóng các kết nối của user (bài [10](10-websocket.md)). Đó là cách hai module nói chuyện mà không phụ thuộc trực tiếp lẫn nhau (ArchUnit ở bài [11](11-testing.md) giữ điều đó).

---

## 9.7. Mật khẩu: Argon2id và nâng cấp hash cũ

### Hash mật khẩu khác hash thường

- Không bao giờ lưu mật khẩu dạng rõ, và không dùng SHA-256 "nhanh" cho mật khẩu: GPU thử hàng tỷ SHA-256 mỗi giây.
- Cần hàm hash **cố ý chậm và tốn bộ nhớ**, có **salt** riêng mỗi mật khẩu: bcrypt, scrypt, **Argon2id**.
- OWASP Password Storage Cheat Sheet khuyến nghị Argon2id với tối thiểu **19 MiB bộ nhớ (m=19456), 2 vòng lặp, 1 luồng** (hoặc đánh đổi: 46 MiB với 1 vòng, 12 MiB với 3 vòng).
- `Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()` là salt 16 byte, hash 32 byte, p=1, **m=16384 KiB (16 MiB)**, t=2: hơi **thấp hơn** mức tối thiểu OWASP (đã kiểm bằng `javap` trên Spring Security 7.1.0). Dự án vì vậy tự dựng `new Argon2PasswordEncoder(16, 32, 1, 19_456, 2)` đúng mức OWASP. Hash cũ vẫn xác minh được vì tham số (`m=`, `t=`, `p=`) nằm ngay trong chuỗi hash. Nên đo thời gian băm trên máy chủ thật và tăng dần (mục tiêu thường là vài trăm ms mỗi lần đăng nhập).
- bcrypt chỉ xử lý tối đa 72 byte đầu của mật khẩu (OWASP lưu ý điều này). Dự án đặt tối đa **128** ký tự ở `RegisterRequest` và dùng Argon2id làm mặc định, không bị giới hạn 72 byte.

### `DelegatingPasswordEncoder`: nhiều thuật toán cùng tồn tại

Hash lưu dạng `{id}hash`. Id cho biết dùng encoder nào để kiểm; khi mã hoá mới, dùng encoder mặc định:

```
{argon2}$argon2id$v=19$m=19456,t=2,p=1$...
{bcrypt}$2a$10$...
```

[`SecurityConfig.passwordEncoder()`](../../backend/src/main/java/com/forum/auth/SecurityConfig.java):

```java
BCryptPasswordEncoder legacyBcrypt = new BCryptPasswordEncoder();
DelegatingPasswordEncoder encoder = new DelegatingPasswordEncoder("argon2", Map.of(
    "argon2", new Argon2PasswordEncoder(16, 32, 1, 19_456, 2),
    "bcrypt", legacyBcrypt));
encoder.setDefaultPasswordEncoderForMatches(legacyBcrypt);
return encoder;
```

- `"argon2"` là id dùng cho mã hoá **mới**.
- `setDefaultPasswordEncoderForMatches(legacyBcrypt)`: hash cũ lưu từ trước khi có Delegating là bcrypt "trần" (`$2a$...`, không có tiền tố `{id}`); khi không tìm thấy id, dùng bcrypt để kiểm.
- Dự án dùng thư viện BouncyCastle (`bcprov-jdk18on` trong `pom.xml`) vì `Argon2PasswordEncoder` của Spring Security cần nó.

### Tự động nâng cấp khi đăng nhập

`upgradeEncoding` cho biết hash có cần mã hoá lại không. Khi đăng nhập đúng, `DaoAuthenticationProvider` gọi `UserDetailsPasswordService.updatePassword` nếu hash lỗi thời. [`UserDetailsServiceImpl`](../../backend/src/main/java/com/forum/auth/UserDetailsServiceImpl.java) implement interface đó:

```java
/** Called by Spring Security after a successful login when the stored hash is outdated (bcrypt -> Argon2id). */
@Override
@Transactional
public UserDetails updatePassword(UserDetails userDetails, String newEncodedPassword) {
    User user = userRepository.findByUsername(userDetails.getUsername())
        .orElseThrow(() -> new UsernameNotFoundException("User not found: " + userDetails.getUsername()));
    user.setPassword(newEncodedPassword);
    return buildUserDetails(userRepository.save(user));
}
```

Kết quả: người dùng cũ không phải làm gì; sau lần đăng nhập kế tiếp, hash trong DB tự đổi từ bcrypt sang `{argon2}...`. Bằng chứng: test `legacyBcryptHashIsAcceptedAndUpgradedToArgon2id` ở [`AuthSessionFlowTest`](../../backend/src/test/java/com/forum/AuthSessionFlowTest.java).

### Quy tắc chọn mật khẩu (theo NIST/OWASP hiện đại)

Dự án làm: dài tối thiểu 8, tối đa 128; **không** ép "phải có chữ hoa, số, ký tự đặc biệt"; **từ chối mật khẩu nằm trong danh sách phổ biến** qua annotation tự viết `@NotCommonPassword`:

```java
@NotBlank(message = "{register.password.notBlank}")
@Size(min = 8, max = 128, message = "{password.size}")
@NotCommonPassword
String password,
```

([`RegisterRequest`](../../backend/src/main/java/com/forum/auth/RegisterRequest.java), [`CommonPasswordValidator`](../../backend/src/main/java/com/forum/auth/CommonPasswordValidator.java), danh sách ở `resources/common-passwords.txt`.) Quy tắc hình thức dễ dẫn tới `Password1!` (nằm trong mọi từ điển); độ dài và việc chặn mật khẩu phổ biến hiệu quả hơn.

Các thứ đi kèm: giới hạn tần suất đăng nhập 5 lần/phút theo IP ([`RateLimitingInterceptor`](../../backend/src/main/java/com/forum/shared/web/RateLimitingInterceptor.java); IP thật nhờ `server.forward-headers-strategy: native` sau nginx), thông báo lỗi chung chung ("sai thông tin đăng nhập", không tiết lộ username có tồn tại không), và log **không** chứa mật khẩu hay token.

> **Tự kiểm tra 9.7**
> 1. Vì sao API "quên mật khẩu" của dự án luôn trả thông báo thành công dù email không tồn tại? (Đọc `AuthService.initiatePasswordReset`.)
> 2. Reset token được lưu dạng nào trong DB và vì sao?

---

## 9.8. Mỗi request: `JwtAuthenticationFilter` và `tokenVersion`

Filter chain: `Request -> CORS -> JwtAuthenticationFilter -> kiểm tra quyền (authorizeHttpRequests) -> Controller`. Trong `SecurityConfig`:

```java
.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
...
.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
```

`STATELESS` nghĩa là Spring Security không tạo `HttpSession` để nhớ người dùng; mỗi request phải tự chứng minh bằng token.

[`JwtAuthenticationFilter`](../../backend/src/main/java/com/forum/auth/JwtAuthenticationFilter.java) làm gì:

1. Lấy `Authorization: Bearer ...`.
2. `jwtUtil.validateToken` (chữ ký, `iss`, `aud`, `exp`).
3. **Tra DB** lấy user; chỉ tin nếu user chưa bị xóa (`!isDeleted()`; user chỉ bị disable vẫn xác thực được nhưng chỉ đọc) **và** `user.tokenVersion == claim tv`.
4. Nếu hợp lệ -> đặt `Authentication` vào `SecurityContextHolder`. Nếu không -> **không làm gì cả** và cho request đi tiếp; về sau `anyRequest().authenticated()` sẽ từ chối với 401.

Điểm hay: filter không tự trả 401. Nó chỉ "điền" thông tin nếu có; quyết định chặn thuộc về `authorizeHttpRequests`. Tách vai trò như vậy giúp endpoint công khai (login, register) vẫn đi qua filter mà không lỗi.

Điểm cần hiểu: access token là JWT nhưng **không còn "thuần stateless"** vì filter tra DB mỗi request (đổi lại: ban hoặc đổi mật khẩu có hiệu lực **ngay**, không phải chờ 15 phút). Đánh đổi này có chủ ý:

- `tokenVersion` (claim `tv`) là một số nguyên trong bảng `users`. `endAll` tăng nó -> mọi access token cũ lệch phiên bản -> bị từ chối.
- Role cũng lấy từ DB (`buildUserDetails`), nên đổi role có hiệu lực ngay; role không nằm trong JWT.
- Không còn "tăng `tokenVersion` mỗi lần refresh" (lỗi cũ làm logout mọi tab); chỉ tăng khi đổi/reset mật khẩu hoặc ban.

Muốn thuần stateless hơn, có thể bỏ lần tra DB và chấp nhận cửa sổ 15 phút; đây là quyết định thiết kế, không có đáp án đúng tuyệt đối.

### Phân quyền: URL và method

```java
.requestMatchers("/api/admin/users/**").hasRole("ADMIN")
.requestMatchers("/api/admin/**").hasAnyRole("ADMIN", "MODERATOR")
.anyRequest().authenticated()
```

Thứ tự matcher quan trọng: **khớp đầu tiên thắng**, nên quy tắc hẹp (`/api/admin/users/**`) phải đứng trước quy tắc rộng. Mặc định an toàn là `anyRequest().authenticated()`: endpoint mới quên khai báo vẫn bị khoá.

Ngoài URL còn có `@EnableMethodSecurity` + `@PreAuthorize` ở từng method (`@PreAuthorize("hasRole('ADMIN')")` ở [`SearchAdminController`](../../backend/src/main/java/com/forum/search/SearchAdminController.java)), và quy tắc nghiệp vụ như "chủ bài mới sửa được" trong [`ThreadPolicy`](../../backend/src/main/java/com/forum/thread/ThreadPolicy.java). Quy tắc nghiệp vụ nên nằm ở service/policy, không rải trong controller.

Bài học: **quyền luôn kiểm ở server**. Frontend ẩn nút "Xoá" chỉ là UX; kẻ tấn công gọi API trực tiếp.

Test matrix 401/403 cho từng nhóm endpoint: [`AccessControlMatrixTest`](../../backend/src/test/java/com/forum/AccessControlMatrixTest.java).

---

## 9.9. Google login: Authorization Code + PKCE

### OAuth 2.0 và OpenID Connect trong một đoạn

- **OAuth 2.0**: cho phép ứng dụng (forum) xin quyền *thay mặt* người dùng với nhà cung cấp (Google), mà không biết mật khẩu Google.
- **OpenID Connect (OIDC)**: lớp xác thực đặt trên OAuth 2.0. Ngoài access token còn có **ID token** (một JWT) chứa danh tính: `sub` (id ổn định), `email`, `email_verified`...
- Forum là một **client**, Google là **authorization server**.

### Vì sao Authorization Code (và bỏ Implicit)?

Luồng cũ *Implicit* trả token thẳng trên URL fragment: lộ qua history, Referer, extension. RFC 9700 khuyên **không dùng Implicit**; dùng **Authorization Code**: Google chỉ trả về một **code** dùng một lần, backend đổi code lấy token ở kênh server-to-server.

### PKCE: vì sao code vẫn cần được "khoá"

Code chạy qua trình duyệt, kẻ tấn công có thể cướp (extension độc, app đăng ký cùng scheme...). **PKCE** (Proof Key for Code Exchange, đọc "pixy") gắn code với bên đã xin nó:

```
1. Client tạo code_verifier (chuỗi ngẫu nhiên dài), code_challenge = BASE64URL(SHA256(verifier))
2. Chuyển hướng tới Google kèm code_challenge (+ method S256)
3. Google trả về ?code=... (code đã gắn với challenge)
4. Client đổi code lấy token, gửi kèm code_verifier gốc
5. Google tự hash verifier, so với challenge; không khớp -> từ chối
```

Kẻ cướp có code nhưng không có `verifier` (chỉ nằm trong server của forum) -> vô dụng. RFC 9700: public client **bắt buộc** PKCE, confidential client **nên** dùng; dùng `S256`.

### Cấu hình thật trong dự án

[`GoogleOAuthConfig`](../../backend/src/main/java/com/forum/auth/GoogleOAuthConfig.java):

```java
ClientRegistration registration = CommonOAuth2Provider.GOOGLE.getBuilder("google")
    .clientId(google.clientId())
    .clientSecret(google.clientSecret())
    .scope("openid", "email", "profile")
    // Spring enables PKCE by itself only for public clients; this client has a secret, so ask for it.
    .clientSettings(ClientRegistration.ClientSettings.builder().requireProofKey(true).build())
    .build();
```

Tài liệu Spring Security 7: PKCE tự bật khi là *public client* (không secret, `client-authentication-method: none`) **hoặc** khi `requireProofKey = true`. Forum là *confidential client* (có secret, backend giữ), nên phải bật `requireProofKey(true)` bằng tay, đúng như code trên. Spring lo luôn `state` (chống CSRF luồng login), `nonce` (chống replay ID token) và kiểm chữ ký, `iss`, `aud`, `exp` của ID token.

Bean này chỉ được tạo khi có cả `GOOGLE_CLIENT_ID` và `GOOGLE_CLIENT_SECRET` (`@ConditionalOnExpression`). Thiếu thì đơn giản không có Google login, ứng dụng vẫn chạy.

### Luồng đầy đủ

```
Trình duyệt          Backend (Spring Security)                 Google
   |  GET /oauth2/authorization/google  |                           |
   |----------------------------------->| state, nonce, PKCE        |
   |<--- 302 accounts.google.com/...&code_challenge=...&state=... ---|
   |------------------------ đăng nhập + đồng ý ------------------->|
   |<--- 302 /login/oauth2/code/google?code=...&state=... ----------|
   |----------------------------------->| đổi code + code_verifier  |
   |                                    |-------------------------->|
   |                                    |<-- ID token + access token|
   |                                    | kiểm tra ID token         |
   |                                    | GoogleLoginHandler        |
   |<--- 302 /auth/callback + Set-Cookie: forum_refresh=...         |
   |  SPA gọi POST /api/auth/refresh -> nhận access token vào bộ nhớ|
```

Điểm thiết kế quan trọng ở [`GoogleLoginHandler`](../../backend/src/main/java/com/forum/auth/GoogleLoginHandler.java): sau khi đăng nhập thành công **không đưa token lên URL**. Handler đặt cookie refresh, chuyển hướng tới `/auth/callback`, trang này gọi `/api/auth/refresh` để lấy access token trong body. Phiên HTTP tạm (chỉ để giữ `state`/PKCE trong lúc chuyển hướng) bị huỷ (`session.invalidate()`) ngay sau đó.

Redirect URI là `{baseUrl}/login/oauth2/code/google`, và **phải đăng ký chính xác từng origin** trong Google Cloud Console (RFC 9700 yêu cầu so khớp chuỗi chính xác, không pattern: wildcard từng gây tấn công). Sau nginx phải có `forward-headers-strategy: native` thì Spring mới dựng đúng host/scheme khi tạo URI.

### Lỗ hổng "chiếm tài khoản qua liên kết email" (account pre-hijacking)

Kịch bản tấn công:

1. Kẻ tấn công đăng ký tài khoản local với email **của nạn nhân** `victim@gmail.com` và đặt mật khẩu `X`. (Chưa xác minh email.)
2. Nạn nhân sau đó đăng nhập bằng Google. Nếu hệ thống tự "liên kết" theo email, tài khoản của kẻ tấn công được gắn Google của nạn nhân.
3. Nạn nhân dùng bình thường, nhưng kẻ tấn công **vẫn biết mật khẩu X** và vào được.

Phòng thủ trong [`GoogleAuthService`](../../backend/src/main/java/com/forum/auth/GoogleAuthService.java):

```java
if (sub == null || email == null || !profile.emailVerified()) {
    throw new AuthException("googleLogin.invalid");     // chỉ tin email Google đã xác minh
}
...
private Optional<User> linkableLocalAccount(String email) {
    return userRepository.findByEmail(email).map(existing -> {
        if (!Boolean.TRUE.equals(existing.getEmailVerified())) {
            throw new AuthException("googleLogin.emailNotVerifiedLocally");  // từ chối, không chiếm
        }
        return existing;
    });
}
```

- Chỉ chấp nhận email Google đã `email_verified`.
- Chỉ **tự liên kết** khi tài khoản local **đã xác minh email**. Chưa xác minh -> từ chối.
- Tài khoản mới tạo qua Google nhận một mật khẩu ngẫu nhiên không dùng được.
- Định danh ổn định là `google_id` (claim `sub`), không phải email (email có thể đổi).

Test: [`GoogleAuthServiceTest`](../../backend/src/test/java/com/forum/auth/GoogleAuthServiceTest.java), [`GoogleLoginHandlerTest`](../../backend/src/test/java/com/forum/auth/GoogleLoginHandlerTest.java), [`GoogleRedirectFlowTest`](../../backend/src/test/java/com/forum/GoogleRedirectFlowTest.java) (kiểm URL chuyển hướng có `state`, `nonce`, `code_challenge_method=S256`).

Lưu ý: đăng xuất khỏi forum **không** đăng xuất khỏi Google.

---

## 9.10. Bảng lỗi/tấn công và cách dự án phòng

| Mối đe doạ | Nơi phòng thủ |
|---|---|
| Trộm token qua XSS | access token chỉ trong bộ nhớ; refresh `HttpOnly` |
| Refresh token bị sao chép | rotation + reuse detection thu hồi family |
| Race hai request refresh | `PESSIMISTIC_WRITE` khi tìm token |
| DB lộ | refresh token và reset token chỉ lưu SHA-256; mật khẩu Argon2id |
| CSRF vào refresh/logout | `SameSite=Strict` + `OriginGuard` |
| Khoá JWT yếu/mẫu | `JwtSecretValidator` chặn khi khởi động |
| `alg: none`, token của hệ thống khác | parser cố định khoá/thuật toán, kiểm `iss`/`aud` |
| Ban/đổi mật khẩu mà token còn sống | `tokenVersion` + thu hồi mọi family + đóng WebSocket |
| Brute force đăng nhập | rate limit theo IP, mật khẩu phổ biến bị chặn |
| Chiếm tài khoản qua Google | chỉ liên kết khi email local đã verify |
| Nghe lén cookie | `Secure` (bật ở HTTPS) |

---

## 9.11. Bài tập

**Bài 1 (đọc).** Đọc [`AuthSessionFlowTest`](../../backend/src/test/java/com/forum/AuthSessionFlowTest.java). Liệt kê 7 test và nói mỗi test chứng minh thuộc tính bảo mật nào.

**Bài 2 (dự đoán).** Một người dùng đăng nhập trên máy A và máy B (hai family). Tại máy A bấm "Đăng xuất". Máy B còn dùng được không? Nếu admin ban user thì sao? Đối chiếu với `SessionService.end` / `endAll`.

**Bài 3 (thiết kế).** Hãy đề xuất cách thêm trang "Thiết bị đang đăng nhập" cho phép user thấy và huỷ từng family. Cần thêm cột gì vào `refresh_tokens`? (Gợi ý: `user_agent`, `last_used_at`, `created_at`.) Endpoint nào cần?

**Bài 4 (an toàn).** Tìm trong `SecurityConfig` những đường dẫn đang `permitAll()`. Với mỗi đường dẫn, giải thích vì sao cho phép công khai và rủi ro nếu cho nhầm. Riêng `/ws/**` công khai ở tầng HTTP: ai kiểm tra danh tính? (Xem bài [10](10-websocket.md).)

**Bài 5 (thực hành, cần Docker).** Chạy stack, rồi dùng `curl -i -c cookies.txt` đăng nhập, quan sát header `Set-Cookie`. Gọi `/api/auth/refresh` hai lần với **cùng** cookie cũ và quan sát lần hai.

<details>
<summary>Gợi ý đáp án</summary>

- 9.1: 403. Role đọc từ DB mỗi request nên token cũ nhưng user đã xuống `USER` bị từ chối quyền, không phải thiếu xác thực.
- 9.3(1): payload công khai theo thiết kế, chữ ký chống sửa; nhưng dữ liệu cá nhân trong token bị lộ cho bất kỳ ai cầm token. (2) Không: `requireAudience(AUDIENCE)` ở `parseClaims`.
- 9.4(1): kẻ trộm vẫn dùng T2... chuỗi token tiếp theo (nếu chủ nhân đã rotate), tức duy trì phiên. (2) Token ngẫu nhiên 256 bit không brute force được, và cần tra theo index; mật khẩu có entropy thấp nên cần hash chậm. (3) Cả hai cùng thấy `ACTIVE`, cùng phát token mới: hai nhánh token sống song song, reuse detection vô hiệu.
- 9.7(1): chống liệt kê email (user enumeration). (2) Hash SHA-256 (`TokenHashUtil.sha256`) để DB lộ không lộ token dùng được.
- Bài 2: máy B vẫn dùng được khi logout ở A (chỉ family của A bị thu hồi). Ban thì cả hai bị chặn.
</details>

---

## 9.12. Liên hệ dự án

| Khái niệm | File |
|---|---|
| Filter chain, 401/403, matcher | [`SecurityConfig`](../../backend/src/main/java/com/forum/auth/SecurityConfig.java) |
| Access token | [`JwtUtil`](../../backend/src/main/java/com/forum/auth/JwtUtil.java), [`JwtProperties`](../../backend/src/main/java/com/forum/auth/JwtProperties.java), [`JwtSecretValidator`](../../backend/src/main/java/com/forum/auth/JwtSecretValidator.java) |
| Mỗi request | [`JwtAuthenticationFilter`](../../backend/src/main/java/com/forum/auth/JwtAuthenticationFilter.java) |
| Refresh, rotation, reuse | [`RefreshTokenService`](../../backend/src/main/java/com/forum/auth/RefreshTokenService.java), [`RefreshToken`](../../backend/src/main/java/com/forum/auth/RefreshToken.java), [`RefreshTokenRepository`](../../backend/src/main/java/com/forum/auth/RefreshTokenRepository.java) |
| Cookie và Origin | [`RefreshCookie`](../../backend/src/main/java/com/forum/auth/RefreshCookie.java), [`OriginGuard`](../../backend/src/main/java/com/forum/auth/OriginGuard.java) |
| Phiên, logout, ban | [`SessionService`](../../backend/src/main/java/com/forum/auth/SessionService.java), [`AuthController`](../../backend/src/main/java/com/forum/auth/AuthController.java) |
| Mật khẩu | [`SecurityConfig.passwordEncoder`](../../backend/src/main/java/com/forum/auth/SecurityConfig.java), [`UserDetailsServiceImpl`](../../backend/src/main/java/com/forum/auth/UserDetailsServiceImpl.java), [`CommonPasswordValidator`](../../backend/src/main/java/com/forum/auth/CommonPasswordValidator.java) |
| Google | [`GoogleOAuthConfig`](../../backend/src/main/java/com/forum/auth/GoogleOAuthConfig.java), [`GoogleLoginHandler`](../../backend/src/main/java/com/forum/auth/GoogleLoginHandler.java), [`GoogleAuthService`](../../backend/src/main/java/com/forum/auth/GoogleAuthService.java) |
| Test | [`AuthSessionFlowTest`](../../backend/src/test/java/com/forum/AuthSessionFlowTest.java), [`AccessControlMatrixTest`](../../backend/src/test/java/com/forum/AccessControlMatrixTest.java), [`GoogleRedirectFlowTest`](../../backend/src/test/java/com/forum/GoogleRedirectFlowTest.java) |

Phía trình duyệt: [`frontend/src/shared/api/http.js`](../../frontend/src/shared/api/http.js) (gắn `Authorization`, single-flight refresh khi 401).

## Nguồn tham khảo

- Spring Security Reference (7.0): Password Storage, OAuth2 Client (Authorization Grant Support), CSRF, Exploit Protection: https://docs.spring.io/spring-security/reference/
- RFC 9700, Best Current Practice for OAuth 2.0 Security: https://datatracker.ietf.org/doc/html/rfc9700
- RFC 7636, PKCE: https://datatracker.ietf.org/doc/html/rfc7636
- RFC 9457, Problem Details for HTTP APIs: https://datatracker.ietf.org/doc/html/rfc9457
- OWASP Cheat Sheets: Password Storage, JSON Web Token, Session Management, CSRF Prevention: https://cheatsheetseries.owasp.org/
