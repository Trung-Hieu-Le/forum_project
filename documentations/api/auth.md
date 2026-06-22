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
      "role": "ADMIN"
    }
  }
}
```

**Error (400):**
```json
{
  "status": "error",
  "type": "ERROR",
  "message": "Invalid username or password"
}
```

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
  "password": "password123",
  "confirmPassword": "password123"
}
```

**Response (200):**
```json
{
  "status": "ok",
  "type": "SUCCESS",
  "message": "Registration successful"
}
```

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
  "message": "Password reset instructions sent",
  "data": {
    "resetToken": "uuid-token-here"
  }
}
```

---

### POST /auth/reset-password
Reset password with token.

**Request:**
```json
{
  "token": "uuid-token-here",
  "newPassword": "newpassword123",
  "confirmPassword": "newpassword123"
}
```

**Response (200):**
```json
{
  "status": "ok",
  "type": "SUCCESS",
  "message": "Password reset successful"
}
```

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
      "role": "ADMIN"
    }
  }
}
```

---

### POST /auth/change-password
Change password (authenticated).

**Request:**
```json
{
  "currentPassword": "oldpassword",
  "newPassword": "newpassword123",
  "confirmPassword": "newpassword123"
}
```

**Response (200):**
```json
{
  "status": "ok",
  "type": "SUCCESS",
  "message": "Password changed successfully"
}
```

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

**Requires:** `Authorization: Bearer <token>` + `ROLE_ADMIN`

### GET /admin/dashboard
Admin dashboard.

**Response (200):**
```json
{
  "status": "ok",
  "type": "SUCCESS",
  "message": "Welcome to Admin Dashboard, admin",
  "data": {
    "user": { ... },
    "message": "Admin Dashboard - Placeholder",
    "stats": {
      "totalUsers": 0,
      "totalThreads": 0,
      "totalComments": 0
    }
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
