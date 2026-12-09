# [DD] Frontend — Auth

| Mục | Nội dung |
|-----|----------|
| Module | 01-auth |
| Phiên bản | 2.0 |
| Code | `frontend/src/features/auth/` (`api.js`, `store.js`, `pages/`, `components/`), `frontend/src/shared/api/` (`http.js`, `session.js`, `refreshCoordinator.js`), `frontend/src/app/router/` |

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới |
| 1.1 | 2026-10-05 | Thêm verify/resend, Google sign-in |
| 2.0 | 2026-12-08 | Cấu trúc `features/auth`; access token chỉ trong bộ nhớ; refresh cookie + single-flight refresh; Google là link điều hướng; `/auth/callback` |

---

## Components & routes

| Route | Page (`features/auth/pages/`) | Store / api |
|-------|-------------------------------|-------------|
| /login | `LoginPage.vue` (+ `components/GoogleSignInButton.vue`) | store `login`, `isGoogleEnabled` |
| /register | `RegisterPage.vue` | store `register` |
| /forgot-password | `ForgotPasswordPage.vue` | store `forgotPassword` |
| /reset-password | `ResetPasswordPage.vue` | store `resetPassword` |
| /verify-email | `VerifyEmailPage.vue` | store `verifyEmail` |
| /resend-verification | `ResendVerificationPage.vue` | store `resendVerification` |
| /auth/callback | `AuthCallbackPage.vue` | store `hydrate` |

Quy ước: page chỉ gọi store, không gọi `api.js` trực tiếp; `api.js` (`authService`) chỉ bọc axios (`shared/api/http.js`).

## Pinia `auth` store

State: `user`, `loading`, `error`, `hydrated`. Getter: `token` (đọc `accessToken` trong bộ nhớ), `isAuthenticated`, `isAdmin`, `isModerator`, `isStaff`, `currentUser`.

| Action | API | Side effect |
|--------|-----|-------------|
| hydrate | POST /api/auth/refresh (qua `coordinator.refresh()`) | Chạy một lần khi khởi động/reload: đổi refresh cookie lấy access token; 401 → `clearSession()`; luôn đặt `hydrated = true` |
| login | POST /api/auth/login | `applySession`: `accessToken` = `data.token`, `setUser(data.user)` |
| register | POST /api/auth/register | Không auto-login; trả `message` cho page |
| logout | POST /api/auth/logout | `clearSession()` (xóa token, user và reset mọi store khác qua `resetAllStores`), `coordinator.announceLogout()` báo các tab khác |
| fetchCurrentUser | GET /api/auth/me | `setUser` |
| updateProfile | PUT /api/auth/profile | `setUser` |
| verifyEmail / resendVerification / forgotPassword / resetPassword / changePassword | POST tương ứng | Không đổi state; lỗi ném ra để page hiển thị |
| isGoogleEnabled | GET /api/auth/config | Trả `googleEnabled` |

`setUser` áp dụng `preferredLanguage` của user vào i18n. `bindSessionHooks(router)` (gọi trong `app/main.js`) nối `shared/api/http.js` với store: khi refresh thành công → `setUser`, khi mất phiên → `clearSession()` và về `/login?redirect=...` nếu route hiện tại cần đăng nhập.

## HTTP layer (`shared/api/http.js`)

- Access token nằm trong `accessToken` (`shared/api/session.js`, `ref` trong bộ nhớ), không ghi localStorage/sessionStorage. Reload trang khôi phục bằng refresh cookie.
- Request interceptor gắn `Authorization: Bearer <token>` và `Accept-Language`.
- Response interceptor: 401 (trừ `/auth/login`, `/register`, `/forgot-password`, `/reset-password`, `/refresh`, `/logout`) → `coordinator.refresh()` rồi retry một lần; thất bại → xóa token, `onSessionLost()`.
- `refreshCoordinator` đảm bảo chỉ một request refresh bay cùng lúc: trong một tab dùng chung một promise; giữa các tab dùng Web Lock `forum-refresh` và `BroadcastChannel('forum-auth')` để chia sẻ access token mới và tín hiệu logout. Lý do: refresh token xoay vòng, hai refresh đồng thời bằng cùng cookie sẽ bị server coi là tái sử dụng và thu hồi cả phiên.
- Cookie `forum_refresh` HttpOnly, frontend cùng origin (nginx proxy `/api`) nên trình duyệt tự gửi; JS không đọc được.

`GoogleSignInButton.vue`: gọi `isGoogleEnabled()` khi mount; nếu `true` hiển thị link `<a href="/oauth2/authorization/google">`. Không tải script Google, không xử lý credential ở client.

## Sequence UI login

```mermaid
sequenceDiagram
    participant V as LoginPage
    participant S as auth store
    participant A as Axios

    V->>S: login(credentials)
    S->>A: POST /api/auth/login
    alt 200
        A-->>S: data {token, user} + Set-Cookie forum_refresh
        S->>S: accessToken = token, setUser(user)
        S-->>V: ok
        V->>V: router.push(safeInternalPath(redirect) hoặc /home)
    else 403 email chưa xác minh
        A-->>V: error
        V->>V: showResend = true (link /resend-verification)
    end
```

## Sequence UI khởi động / hydrate

```mermaid
sequenceDiagram
    participant R as Router guard
    participant S as auth store
    participant C as refreshCoordinator
    participant A as Axios

    R->>S: hydrate() (nếu chưa hydrated)
    S->>C: refresh()
    C->>A: POST /api/auth/refresh (cookie)
    alt 200
        A-->>C: data {token, user}
        C-->>S: accessToken = token, setUser(user)
    else 401
        S->>S: clearSession()
    end
    S-->>R: hydrated = true
    R->>R: kiểm tra meta guest / requiresAuth / requiresStaff / requiresAdmin
```

## Sequence UI Google sign-in

```mermaid
sequenceDiagram
    participant B as GoogleSignInButton
    participant Br as Browser
    participant BE as Backend
    participant CB as AuthCallbackPage
    participant S as auth store

    B->>BE: GET /api/auth/config
    BE-->>B: googleEnabled
    B->>Br: hiện link /oauth2/authorization/google
    Br->>BE: điều hướng, Google, /login/oauth2/code/google
    BE-->>Br: Set-Cookie forum_refresh, redirect /auth/callback
    Br->>CB: mount
    CB->>S: hydrate() → POST /api/auth/refresh
    alt đăng nhập được
        CB->>CB: router.replace('/home')
    else thất bại
        CB->>CB: router.replace('/login?error=googleLogin.invalid')
    end
```

## Sequence UI verify email

```mermaid
sequenceDiagram
    participant V as VerifyEmailPage
    participant S as auth store

    V->>V: đọc route.query.token, router.replace (xóa token khỏi URL)
    V->>S: verifyEmail(token) → POST /api/auth/verify-email {token}
    S-->>V: message (success) / error message
```

## Router guard

`app/router/guards.js` `authGuard` (đăng ký bằng `beforeEach` trong `app/router/index.js`): gọi `hydrate()` nếu chưa; route `meta.guest` mà đã đăng nhập → `/home`; `requiresAuth` chưa đăng nhập → `/login?redirect=<fullPath>`; `requiresAdmin` không phải ADMIN hoặc `requiresStaff` không phải staff → `/error/403`. `/verify-email` và `/auth/callback` không có `meta.guest`. `redirect` sau login đi qua `safeInternalPath` (chỉ nhận đường dẫn nội bộ, chặn `//host`).

Test: `guards.test.js`, `http.test.js`, `refreshCoordinator.test.js`; e2e `frontend/e2e/auth.spec.js`.
