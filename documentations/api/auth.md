# API Reference — Auth Endpoints

Base URL: `http://localhost:8080/api`

## Public Endpoints

### POST /auth/login
Login user.

**Request:**
```json
{
  "username": "admin",
  "password": "admin123"
}
```

**Response (200):**
```json
{
  "status": "ok",
  "type": "SUCCESS",
  "message": "Login successful",
  "data": {
    "token": "eyJhbGciOiJIUzI1NiIs...",
    "user": {
      "id": 1,
      "username": "admin",
      "email": "admin@forum.com",
      "fullname": "Admin User",
      "phone": null,
      "avatar": null,
      "role": "ADMIN",
      "enabled": true,
      "emailVerified": true,
      "preferredLanguage": "en",
      "selfDisabled": false,
      "enableRequestedAt": null
    }
  }
}
```

**Validation:** `username` 3–20 chars, `password` ≥ 6 chars (both required) — **400** on failure.

**Error (401):** wrong credentials (`Invalid username or password`) or a **deleted** account (`auth.deleted`: `This account has been deleted and can no longer sign in`). A *disabled* account still signs in but is read-only: every write (POST/PUT/PATCH/DELETE) returns **403** `account.disabled`, except `logout`, `refresh`, `POST /api/me/enable` and `POST /api/me/enable-request`. See [Account state](#account-state-apime).
```json
{
  "status": "error",
  "type": "ERROR",
  "message": "Invalid username or password"
}
```

**Error (403):** email not verified (`Please verify your email before logging in`) — only when email verification is required.

**Error (429):** the account is locked after too many wrong passwords (`app.auth.max-failed-logins`, default 10; lock lasts `app.auth.lockout-minutes`, default 15). While locked even the correct password is refused, and a successful login clears the count. The count is per submitted username (existing or not), so the response does not reveal which names are registered.

**Rate limit:** 5 requests / minute / IP → **429**.

---

### POST /auth/register
Register new user.

**Request:**
```json
{
  "username": "newuser",
  "email": "user@example.com",
  "fullname": "New User",
  "phone": "0123456789",
  "password": "Password123",
  "confirmPassword": "Password123"
}
```

| Field | Required | Notes |
|-------|----------|-------|
| `username` | yes | 3–20 chars |
| `email` | yes | Valid email |
| `fullname` | yes | 2–100 chars |
| `phone` | no | `^[+]?[0-9]{7,15}$` or empty |
| `password` | yes | ≥ 8 chars, at least one uppercase, one lowercase, one digit |
| `confirmPassword` | yes | Must equal `password` |

**Response (200):**
```json
{
  "status": "ok",
  "type": "SUCCESS",
  "message": "Registration successful"
}
```

When email verification is required, the message is `Registration successful. Please check your email to verify your account` and a verification email is sent.

**Errors:** **400** validation / passwords do not match, **409** username or email already exists.

**Rate limit:** 3 requests / minute / IP → **429**.

---

### GET /auth/config
Public config for the login UI.

**Response (200):** `data` = `{ "googleClientId": "...|null", "emailVerificationRequired": true }`

---

### POST /auth/verify-email
Confirm an email address with the token from the verification link (valid 24h).

**Request:** `{ "token": "..." }` — **200** on success, **401** if invalid/expired.

**Rate limit:** 10 requests / 5 minutes / IP → **429**.

---

### POST /auth/resend-verification
Send a new verification email. Always returns 200 (no account enumeration). Rate-limited.

**Request:** `{ "email": "user@example.com" }`

**Rate limit:** 3 requests / 5 minutes / IP → **429**.

---

### POST /auth/google
Sign in with a Google ID token (from Google Identity Services). Creates the account on first use, or links to an existing account with the same verified email. Same response as `/auth/login`.

**Request:** `{ "credential": "<google id_token>" }` — **401** if the token is invalid, the account is deleted, or Google sign-in is not configured.

**Rate limit:** 10 requests / minute / IP → **429**.

> `POST /auth/login` returns **403** when email verification is required and the email is not yet verified. `POST /auth/register` sends a verification email when verification is required (`app.auth.require-email-verification`, default `true`). Existing users are treated as verified.

---

### POST /auth/forgot-password
Initiate password reset.

**Request:**
```json
{
  "email": "user@example.com"
}
```

**Response (200):**
```json
{
  "status": "ok",
  "type": "SUCCESS",
  "message": "Password reset instructions sent"
}
```

Always returns 200, even for unknown emails (no account enumeration). The reset token is delivered only by email (valid 1h); it is never returned in the response.

**Rate limit:** 3 requests / 5 minutes / IP → **429**.

---

### POST /auth/reset-password
Reset password with token.

**Request:**
```json
{
  "token": "uuid-token-here",
  "newPassword": "NewPassword123",
  "confirmPassword": "NewPassword123"
}
```

`token`: `^[a-zA-Z0-9_-]+$`, max 500 chars. `newPassword`: same rules as register password. `confirmPassword` must match.

**Response (200):**
```json
{
  "status": "ok",
  "type": "SUCCESS",
  "message": "Password reset successful"
}
```

**Errors:** **400** validation / passwords do not match, **401** invalid or expired token. A successful reset also marks the email as verified and invalidates existing sessions.

**Rate limit:** 5 requests / 5 minutes / IP → **429**.

---

### POST /auth/refresh
Rotate the refresh token and get a new access token. Public: the refresh token is the HttpOnly `forum_refresh` cookie (`SameSite=Strict`, `Path=/api/auth`), not a body or header. The `Origin` header is checked.

**Request:** no body.

**Response (200):** `data` = `{ "token": "...", "user": { ... } }` and a new `Set-Cookie: forum_refresh=...`. The old refresh token becomes `ROTATED`; presenting it again revokes the whole token family.

**Error (401):** missing, invalid, expired or reused token. The body is `application/problem+json` (same shape as every other error: `status`, `detail`, `message`) and the cookie is cleared. **403** for a foreign `Origin`.

**Rate limit:** 30 requests / minute / IP → **429**.

---

## Authenticated Endpoints

**Header required:**
```
Authorization: Bearer <token>
```

### GET /auth/me
Get current user info.

**Response (200):**
```json
{
  "status": "ok",
  "type": "SUCCESS",
  "message": "Success",
  "data": {
    "user": {
      "id": 1,
      "username": "admin",
      "email": "admin@forum.com",
      "role": "ADMIN",
      "emailVerified": true
    }
  }
}
```

`user` is the full private `UserResponse` (same fields as in the login response).

---

### POST /auth/change-password
Change password (authenticated).

**Request:**
```json
{
  "currentPassword": "oldpassword",
  "newPassword": "NewPassword123",
  "confirmPassword": "NewPassword123"
}
```

`newPassword`: same rules as register password. `confirmPassword` must match.

**Response (200):**
```json
{
  "status": "ok",
  "type": "SUCCESS",
  "message": "Password changed successfully"
}
```

**Errors:** **400** validation / passwords do not match, **401** current password is incorrect.

---

### POST /auth/logout
Invalidate all sessions of the current user (`tokenVersion` bump).

**Response (200):**
```json
{
  "status": "ok",
  "type": "SUCCESS",
  "message": "Logged out successfully"
}
```

---

### PUT /auth/profile
Update fullname and phone. Avatar is managed via `POST /files/avatar` (see [settings.md](./settings.md)).

**Request:**
```json
{
  "fullname": "New Name",
  "phone": "0123456789"
}
```

`fullname` required, 2–100 chars. `phone` optional, `^[+]?[0-9]{7,15}$` or empty.

**Response (200):** `message` = `Profile updated successfully`, `data` = `{ "user": { ...UserResponse } }`

---

### GET /home
Home page data (authenticated).

**Response (200):**
```json
{
  "status": "ok",
  "type": "SUCCESS",
  "message": "Welcome admin",
  "data": {
    "user": { ... },
    "message": "Welcome to Forum Home Page"
  }
}
```

---

## Admin Endpoints

**Requires:** `Authorization: Bearer <token>` + `ROLE_ADMIN` or `ROLE_MODERATOR`

### GET /admin/dashboard
Admin dashboard stats. Full admin API: [admin.md](./admin.md).

**Response (200):**
```json
{
  "status": "ok",
  "type": "SUCCESS",
  "message": "Dashboard stats loaded successfully",
  "data": {
    "totalUsers": 3,
    "totalThreads": 12,
    "activeThreads": 10,
    "lockedThreads": 1,
    "deletedThreads": 1,
    "totalComments": 45,
    "hiddenComments": 2,
    "totalTopics": 4
  }
}
```

**Error (403):**
```json
{
  "status": "error",
  "type": "ERROR",
  "message": "Access Denied"
}
```

---

## Account state (`/api/me`)

Authenticated. Disabled accounts may call `enable` / `enable-request`. All return the private `UserResponse` (with `enabled`, `selfDisabled`, `enableRequestedAt`).

| Method | Path | Description |
|--------|------|-------------|
| POST | `/api/me/disable` | Disable your own account (no password). `disabled_by` = you. **403** for ADMIN. No sessions are ended: you stay signed in, read-only. |
| POST | `/api/me/enable` | Enable it again. **403** `account.enable.byAdminOnly` if an admin disabled it. |
| POST | `/api/me/enable-request` | Ask the admin who disabled you to lift it (only when an admin disabled you; no message). One pending request per user; a new one only after **24 h** (**429** `account.enableRequest.tooSoon`). Creates one `ENABLE_REQUEST` notification for `disabled_by` (the first admin when unknown). Cleared when an admin enables the account. |
