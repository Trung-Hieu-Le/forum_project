# [DD] Backend — Auth

| Mục | Nội dung |
|-----|----------|
| Module | 01-auth |
| Phiên bản | 2.0 |
| Trace | F-AUTH-*, API-AUTH-* |
| Package | `com.forum.auth` (+ `com.forum.user` cho `/me` và profile) |

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới |
| 1.1 | 2026-10-05 | Đồng bộ code: JwtUtil, EmailVerificationService, endpoint verify/resend/config |
| 2.0 | 2026-12-08 | Package-by-feature (class cụ thể, không interface + Impl); `SessionService` + `RefreshTokenService` + `RefreshCookie` + `OriginGuard`; Google qua Spring Security `oauth2Login` (`GoogleLoginHandler`, `GoogleAuthService`) |

---

## Class diagram

```mermaid
classDiagram
    class AuthController {
        +publicConfig()
        +verifyEmail(VerifyEmailRequest)
        +resendVerification(ResendVerificationRequest)
        +login(LoginRequest)
        +register(RegisterRequest)
        +forgotPassword(ForgotPasswordRequest)
        +resetPassword(ResetPasswordRequest)
        +changePassword(ChangePasswordRequest)
        +getCurrentUser()
        +logout(HttpServletRequest)
        +refresh(HttpServletRequest)
        +updateProfile(UpdateUserProfileRequest)
    }
    class AuthService {
        +authenticate(LoginRequest) AuthSession
        +registerUser(RegisterRequest)
        +initiatePasswordReset(email)
        +resetPassword(token, newPassword, confirmPassword)
        +changePassword(ChangePasswordRequest)
    }
    class SessionService {
        +start(User) AuthSession
        +refresh(refreshToken) AuthSession
        +end(refreshToken)
        +endAll(User)
    }
    class RefreshTokenService {
        +issue(userId) Issued
        +rotate(rawToken) Issued
        +revokeFamily(rawToken)
        +revokeAll(userId)
        +purgeExpired()
    }
    class EmailVerificationService
    class GoogleAuthService {
        +login(GoogleProfile) AuthSession
    }
    class GoogleLoginHandler
    class JwtUtil
    class RefreshCookie
    class OriginGuard
    class UserService {
        +getCurrentUser()
        +updateProfile(UpdateUserProfileRequest)
    }
    class EmailVerificationNotifier {
        <<interface>>
    }
    class PasswordResetNotifier {
        <<interface>>
    }
    AuthController --> AuthService
    AuthController --> SessionService
    AuthController --> EmailVerificationService
    AuthController --> UserService
    AuthController --> RefreshCookie
    AuthController --> OriginGuard
    AuthService --> SessionService
    AuthService --> EmailVerificationService
    AuthService --> PasswordResetNotifier
    SessionService --> RefreshTokenService
    SessionService --> JwtUtil
    EmailVerificationService --> EmailVerificationNotifier
    GoogleLoginHandler --> GoogleAuthService
    GoogleLoginHandler --> RefreshCookie
    GoogleAuthService --> SessionService
```

Chỉ hai notifier còn là interface (`EmailVerificationNotifier`, `PasswordResetNotifier`) vì có nhiều cài đặt theo cấu hình: `MailEmailVerificationNotifier` / `MailPasswordResetNotifier` khi có `spring.mail.host`; nếu không: `LoggingEmailVerificationNotifier` / `LoggingPasswordResetNotifier` (chỉ log, link ở mức DEBUG), riêng profile `production` dùng `UnconfiguredPasswordResetNotifier` (ném lỗi khi reset password).

Class phụ trợ: `JwtProperties` (`jwt.*`), `JwtSecretValidator` (kiểm tra secret khi khởi động), `JwtAuthenticationFilter`, `SecurityConfig` (filter chain, `PasswordEncoder` Argon2id + bcrypt), `UserDetailsServiceImpl` (cũng là `UserDetailsPasswordService` để nâng cấp hash), `TokenHashUtil.sha256`, `GoogleOAuthConfig` (đăng ký Google khi có đủ credential), `CommonPasswordValidator` / `@NotCommonPassword`.

## AuthController → Service

| Endpoint | Service method | Input | Output | Exception |
|----------|----------------|-------|--------|-----------|
| POST /login | `AuthService.authenticate` → `SessionService.start` | LoginRequest | body `{token, user}` + `Set-Cookie forum_refresh` | AuthException 401 (`auth.invalid`, `auth.deleted`, `auth.failed`); ForbiddenException 403 (`auth.emailNotVerified`) |
| POST /register | `AuthService.registerUser` | RegisterRequest | message `register.successVerify` / `register.success` | ValidationException 400; DuplicateResourceException 409 |
| POST /forgot-password | `AuthService.initiatePasswordReset` | email | message | — (email không tồn tại vẫn trả 200) |
| POST /reset-password | `AuthService.resetPassword` | token, newPassword, confirmPassword | message | ValidationException 400; InvalidTokenException 401 (`resetPassword.invalidToken`, `resetPassword.tokenExpired`) |
| POST /change-password | `AuthService.changePassword` | currentPassword, newPassword, confirmPassword | message | AuthException 401; ValidationException 400 |
| GET /me | `UserService.getCurrentUser` | — | `{user}` | — |
| PUT /profile | `UserService.updateProfile` | fullname, phone | `{user}` | ValidationException 400 |
| POST /verify-email | `EmailVerificationService.verify` | token | message | InvalidTokenException 401 (`verifyEmail.invalidToken`, `verifyEmail.tokenExpired`) |
| POST /resend-verification | `EmailVerificationService.resend` | email | message | — (luôn 200) |
| POST /refresh | `OriginGuard.check` → `SessionService.refresh` | cookie `forum_refresh` | body `{token, user}` + cookie mới | 401 (`refreshToken.invalid`, `auth.deleted`) kèm `Set-Cookie` xóa cookie; 403 `auth.originNotAllowed` |
| POST /logout | `OriginGuard.check` → `SessionService.end` | cookie `forum_refresh` | message + `Set-Cookie` xóa cookie | 403 `auth.originNotAllowed` |
| GET /config | `AppProperties.google().configured()`, `EmailVerificationService.isVerificationRequired` | — | `{googleEnabled, emailVerificationRequired}` | — |

Token: reset token (UUID) và verification token (32 byte hex) chỉ lưu dạng SHA-256 (`TokenHashUtil.sha256`); reset hạn 1h, verification hạn 24h. Refresh token: 32 byte base64url, lưu SHA-256 trong `refresh_tokens`.

## Sequence — login

```mermaid
sequenceDiagram
    participant C as AuthController
    participant A as AuthService
    participant AM as AuthenticationManager
    participant S as SessionService
    participant R as RefreshTokenService
    participant J as JwtUtil

    C->>A: authenticate(request)
    A->>AM: authenticate
    AM-->>A: Authentication
    A->>A: check chưa xóa (deleted_at), email verified
    A->>S: start(user)
    S->>R: issue(userId) (family mới)
    R-->>S: Issued(raw token)
    S->>J: generateToken(userId, tokenVersion)
    S-->>A: AuthSession
    A-->>C: AuthSession
    C-->>C: Set-Cookie forum_refresh + body {token, user}
```

## Sequence — refresh (xoay vòng)

```mermaid
sequenceDiagram
    participant C as AuthController
    participant O as OriginGuard
    participant S as SessionService
    participant R as RefreshTokenService
    participant DB as refresh_tokens

    C->>O: check(request)
    C->>S: refresh(cookie token)
    S->>R: rotate(raw)
    R->>DB: SELECT ... FOR UPDATE theo SHA-256
    alt token ROTATED / REVOKED
        R->>DB: revoke cả family
        R-->>C: InvalidTokenException (vẫn commit)
    else ACTIVE và còn hạn
        R->>DB: token cũ = ROTATED, lưu token mới cùng family
        S->>S: user chưa xóa? generateToken
        S-->>C: AuthSession
    end
```

## Sequence — register + verify email

```mermaid
sequenceDiagram
    participant C as AuthController
    participant A as AuthService
    participant EV as EmailVerificationService
    participant N as EmailVerificationNotifier
    participant DB as UserRepository

    C->>A: registerUser(request)
    A->>DB: save(user, emailVerified = !required)
    opt required
        A->>EV: sendVerification(user)
        EV->>DB: save(SHA-256 token, expiration +24h)
        EV->>N: sendVerificationLink(email, rawToken)
    end
    Note over C,N: User mở {app.frontend-url}/verify-email?token=...
    C->>EV: verify(token)
    EV->>DB: findByEmailVerificationToken(sha256(token))
    EV->>DB: save(emailVerified = true, token = null)
```

## Sequence — Google sign-in

```mermaid
sequenceDiagram
    participant B as Browser
    participant SS as Spring Security oauth2Login
    participant G as Google
    participant H as GoogleLoginHandler
    participant GA as GoogleAuthService
    participant S as SessionService

    B->>SS: GET /oauth2/authorization/google
    SS->>G: redirect (code + PKCE, state, nonce)
    G-->>B: redirect /login/oauth2/code/google?code=...
    B->>SS: GET /login/oauth2/code/google
    SS->>G: đổi code, xác thực ID token
    SS->>H: onAuthenticationSuccess(OidcUser)
    H->>GA: login(GoogleProfile)
    GA->>S: start(user)
    S-->>H: AuthSession
    H-->>B: Set-Cookie forum_refresh, redirect {frontend-url}/auth/callback
```

Lỗi: `AuthException` (`googleLogin.invalid`, `googleLogin.emailNotVerifiedLocally`, `auth.deleted`) và lỗi OAuth2 → redirect `{frontend-url}/login?error=<key>`. HTTP session tạm của luồng redirect bị hủy ở cuối.

## Kết thúc phiên

`SessionService.endAll(user)` (gọi sau reset/change password và khi admin khóa user): tăng `token_version`, `RefreshTokenService.revokeAll` (mọi token → `REVOKED`), phát `UserSessionsEnded`; `StompSessions` lắng nghe và đóng các WebSocket của user. Logout (`end`) chỉ thu hồi family của cookie và phát cùng event.

## Security & rate limit

`SecurityConfig` `permitAll`: `/api/auth/login`, `/register`, `/forgot-password`, `/reset-password`, `/refresh`, `/logout`, `/verify-email`, `/resend-verification`, `/config`, `/oauth2/**`, `/login/oauth2/**`, `/ws/**`, `/uploads/**`, `/actuator/health/**`, swagger; các path `/api/auth/**` khác yêu cầu đăng nhập. Lỗi 401/403 trả RFC 9457 qua `ProblemWriter`. Rate limit (`RateLimitingInterceptor`, theo IP, nhân `APP_AUTH_RATE_LIMIT_MULTIPLIER`): login 5/1 phút, register 3/1 phút, forgot-password 3/5 phút, reset-password 5/5 phút, resend-verification 3/5 phút, verify-email 10/5 phút, refresh 30/1 phút. Chi tiết bảo mật: [BD15](../../nonfunctional/BD15-security.md).
