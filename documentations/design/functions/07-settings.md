# [Module 07] Settings

| Mục | Nội dung |
|-----|----------|
| Module | 07-settings |
| Phiên bản | 2.0 |
| Ngày | 2026-12-08 |
| Trace | F-SET-01…03; SCR-013…015; API-SET-01, API-SET-02, API-FIL-01 |
| Code | `backend/src/main/java/com/forum/user/` (`SettingController`, `SettingService`, `FileController`, `FileUploadService`); `frontend/src/features/settings/`, `frontend/src/shared/i18n/`, `frontend/src/shared/composables/useLocale.js` |

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới (6 file BD03/04/06/07 + DD) |
| 2.0 | 2026-12-08 | Gộp thành một file; đổi ngôn ngữ qua `PUT /api/settings` (bỏ `/settings/language`); policy mật khẩu 8–128; đổi mật khẩu kết thúc mọi phiên; `useLocale` |

---

## 1. Chức năng (BD03)

| ID | Mô tả | Screen |
|----|--------|--------|
| F-SET-01 | Preferences GET/PUT `/api/settings` (chỉ còn `preferredLanguage`) | SCR-015 |
| F-SET-04 | Tự vô hiệu hóa tài khoản `POST /api/me/disable` (ADMIN bị 403) và tự bật lại `POST /api/me/enable` — xem [api/auth.md](../../api/auth.md) | SCR-015 (danger zone) |
| F-SET-02 | Đổi ngôn ngữ ưa thích: `PUT /api/settings` với `preferredLanguage` (chỉ khi đã login) | Header `LanguageSelector`, SCR-015 |
| F-SET-03 | Avatar upload POST `/api/files/avatar` | SCR-013 |

Profile (fullname, phone) dùng `PUT /api/auth/profile` (F-AUTH-08) — SCR-013. Đổi mật khẩu dùng `POST /api/auth/change-password` (F-AUTH-05) — SCR-014.

Tất cả endpoint `/api/settings` và `/api/files/**` yêu cầu `isAuthenticated()`.

## 2. Màn hình (BD04)

`layouts/SettingsLayout.vue` (lồng trong `DefaultLayout`) — nav trái: SCR-013 Profile, SCR-014 Password, SCR-015 Preferences. `/settings` redirect → `/settings/profile`. Tất cả route kế thừa `meta.requiresAuth` của `DefaultLayout`. Page ở `features/settings/pages/` (`ProfilePage.vue`, `PasswordPage.vue`, `PreferencesPage.vue`).

| UI-ID | Nội dung |
|-------|----------|
| UI-013 | avatar upload (`AvatarUpload.vue`, accept jpeg/png/webp), fullname, phone, email (disabled, chỉ hiển thị) |
| UI-014 | currentPassword, newPassword, confirmPassword |
| UI-015 | language select en/vi/ja; vùng "danger zone" nút Tạm khóa tài khoản (ẩn với ADMIN) |

Ngoài màn hình settings: `LanguageSelector.vue` (icon ⚙️ trên header) — chọn ngôn ngữ en/vi/ja, một đường kẻ phân cách, rồi link "Cài đặt" tới `/settings/profile` (khi đã login). Bấm tên/avatar trên header để vào hồ sơ công khai `/users/:id`.

## 3. I/O màn hình (BD06)

### SCR-013 Profile

| Field | I/O | Kiểu | Ràng buộc |
|-------|-----|------|-----------|
| fullname | In/Out | string | NotBlank, 2–100 ký tự |
| phone | In/Out | string | `^[+]?[0-9]{7,15}$` hoặc rỗng |
| email | Out | string | read-only |
| avatar file | In | multipart `file` | jpeg/png/webp, ≤ 2MB (nhận diện theo nội dung phải khớp Content-Type) |
| avatar | Out | string | `/uploads/avatars/<uuid>.jpg` hoặc `.webp` (jpeg/png được crop vuông + resize 256px, re-encode JPEG; webp giữ nguyên) |

### SCR-014 Password

| Field | I/O | Kiểu | Ràng buộc |
|-------|-----|------|-----------|
| currentPassword | In | string | NotBlank |
| newPassword | In | string | 8–128 ký tự, không nằm trong danh sách mật khẩu phổ biến; không có quy tắc ký tự |
| confirmPassword | In | string | NotBlank, ≥ 8, phải trùng newPassword |

### SCR-015 Preferences

| Field | I/O | Kiểu | Ràng buộc |
|-------|-----|------|-----------|
| preferredLanguage | In/Out | VARCHAR(5) | `en` \| `vi` \| `ja` (mặc định `en`) |

`PUT /api/settings`: field null được bỏ qua (partial update). Response `UserSettingsResponse` chỉ gồm `preferredLanguage` (4 cờ thông báo đã bị xóa ở V9). Map với bảng `users` — [BD10](../database/BD10-table-definition.md).

## 4. Action màn hình (BD07)

| Action | API |
|--------|-----|
| Save profile (SCR-013) | PUT /api/auth/profile → cập nhật `auth` store `user` |
| Change password (SCR-014) | POST /api/auth/change-password (validate client `validatePassword` trước khi gửi; thành công → reset form) |
| Load preferences (SCR-015) | GET /api/settings |
| Save preferences (SCR-015) | PUT /api/settings → `applyLocale` (vue-i18n locale + localStorage `language`) + cập nhật `auth` store `user` |
| Change language (header `LanguageSelector`) | `useLocale().setLocale`: đổi UI ngay, rồi (khi đã login) PUT /api/settings `{preferredLanguage}`; lỗi → hoàn lại ngôn ngữ cũ + toast |
| Upload avatar (SCR-013) | POST /api/files/avatar (multipart `file`) → cập nhật `auth` store `user.avatar` |

Lỗi: 400 validation (sai định dạng, file rỗng/quá lớn/sai loại, confirmPassword không khớp); 401 currentPassword sai (`AuthException`) hoặc chưa login.

Đổi mật khẩu gọi `SessionService.endAll`: tăng `token_version`, thu hồi mọi refresh token — mọi phiên (kể cả phiên hiện tại) phải đăng nhập lại.

Store: `setting` Pinia (`features/settings/store.js`: `fetchSettings`, `updateSettings`, `uploadAvatar`) và `auth` (`updateProfile`, `changePassword`).

## 5. Detail design — Backend

`SettingController` (`/api/settings`, `@PreAuthorize("isAuthenticated()")`) → `SettingService` (`getSettings`, `updateSettings`) — đọc user hiện tại qua `UserService.getCurrentUserEntity()`, lưu `UserRepository`, trả `UserSettingsResponse`. `preferredLanguage` được validate bằng `^(en|vi|ja)$`.

`FileController` (`POST /api/files/avatar`, `isAuthenticated()`) → `FileUploadService.uploadAvatar(file, userId)`: kiểm tra rỗng / ≤ 2MB / Content-Type ∈ {jpeg, png, webp} và loại nhận diện theo nội dung khớp Content-Type; ảnh > 25 triệu pixel bị từ chối; jpeg/png crop vuông, resize 256px, re-encode JPEG (webp giữ nguyên vì JDK không có decoder); lưu `${app.upload.dir}/avatars/<uuid>`; set `users.avatar = /uploads/avatars/<file>`; sau commit xóa avatar cũ (rollback → xóa file mới). Trả `AvatarUploadResponse { avatar }`. Lỗi → `ValidationException` (400). `/uploads/**` public (`SecurityConfig` permitAll, `WebConfig` resource handler, cache 365 ngày).

Profile / password nằm ở `AuthController`: `UserService.updateProfile` (fullname, phone; trả `UserResponse` trong `data.user`) và `AuthService.changePassword` (sai currentPassword → `AuthException` 401; confirm không khớp → `ValidationException` 400; thành công `SessionService.endAll`).

Locale: `Accept-Language` (`LocaleConfig` — `AcceptHeaderLocaleResolver`, mặc định EN, chỉ hỗ trợ en/vi/ja) + `MessageUtil` / `MessageSource` (`i18n/messages_{en,vi,ja}.properties`, không fallback theo locale máy chủ).

```mermaid
classDiagram
    SettingController --> SettingService
    SettingService --> UserService
    SettingService --> UserRepository
    FileController --> FileUploadService
    FileUploadService --> UserRepository
    AuthController --> UserService
    AuthController --> AuthService
```

## 6. Detail design — Frontend

Pages: `ProfilePage.vue`, `PasswordPage.vue`, `PreferencesPage.vue` (layout `SettingsLayout.vue`). Components: `features/settings/components/AvatarUpload.vue` (gọi `settingStore.uploadAvatar`, emit `uploaded`), `features/settings/components/LanguageSelector.vue` (header).

Api / stores:
- `features/settings/api.js` (`settingService`): `getSettings`, `updateSettings`, `uploadAvatar` (FormData, bỏ header `Content-Type` mặc định để browser đặt multipart boundary).
- `features/settings/store.js` (Pinia `setting`): `fetchSettings`, `updateSettings`, `uploadAvatar`.
- `features/auth/store.js`: `updateProfile`, `changePassword` (trang Password gọi qua store, không gọi api trực tiếp).

i18n (`shared/i18n/index.js`, `shared/composables/useLocale.js`): `en` đóng gói sẵn, `vi`/`ja` nạp theo yêu cầu. Thứ tự chọn ngôn ngữ khi khởi động/sau login (`resolveLocale`): `preferredLanguage` của user → localStorage `language` → ngôn ngữ trình duyệt → `en`. `applyLocale` cập nhật vue-i18n, `<html lang>` và localStorage; `watchLocaleAcrossTabs` đồng bộ giữa các tab qua sự kiện `storage`. `useLocale().setLocale` là cách duy nhất UI đổi ngôn ngữ (lạc quan, hoàn lại khi lưu server thất bại). Axios (`shared/api/http.js`) đặt header `Accept-Language` từ `currentLocale()`. e2e: `frontend/e2e/language.spec.js`.
