# API Reference — Settings & File Upload

Base URL: `http://localhost:8080/api`

All endpoints require authentication:

```
Authorization: Bearer <token>
Accept-Language: en|vi|ja
```

---

## GET /settings

Return current user preferences.

**Response (200):**
```json
{
  "status": "ok",
  "type": "SUCCESS",
  "message": "Settings fetched successfully",
  "data": {
    "preferredLanguage": "en"
  }
}
```

---

## PUT /settings

Update language preference.

**Request:**
```json
{
  "preferredLanguage": "vi"
}
```

The field is optional. `preferredLanguage` must be `en`, `vi` or `ja` (**400** otherwise).

**Response (200):** `message` = `Settings updated successfully`, `data` = updated settings (same shape as `GET /settings`).

---

## POST /settings/language

Quick language change (header language switcher).

**Request:**
```json
{
  "language": "ja"
}
```

Allowed values: `en`, `vi`, `ja` (required; **400** otherwise).

**Response (200):** `message` = `Language updated successfully`, `data` = updated settings (same shape as `GET /settings`).

---

## POST /files/avatar

Upload avatar image.

**Content-Type:** `multipart/form-data`

**Form field:** `file`

**Constraints:**
- Types: JPEG, PNG, WebP (declared `Content-Type` must match the detected image type)
- Max size: 2 MB; max 25 megapixels
- JPEG/PNG are re-encoded to `.jpg` (metadata stripped); WebP is stored as-is
- Filename is a random UUID; the previous avatar file is deleted

**Errors (400):** `File is required`, `Only JPEG, PNG, and WebP images are allowed`, `File size must not exceed 2 MB`, `Invalid file`, `Failed to upload file`.

**Response (200):**
```json
{
  "status": "ok",
  "type": "SUCCESS",
  "message": "Avatar uploaded successfully",
  "data": {
    "avatar": "/uploads/avatars/a1b2c3d4-e5f6-7890-abcd-ef1234567890.jpg"
  }
}
```

Avatar is publicly readable (no auth) at `GET /uploads/avatars/{filename}`. The user's `avatar` field is updated immediately.

---

## Profile (existing)

`PUT /api/auth/profile` — update fullname and phone only. Avatar is managed exclusively via `POST /api/files/avatar`.
