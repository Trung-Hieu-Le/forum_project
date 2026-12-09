# Phase 6 — Settings & i18n

**Status:** In progress (implementation done; pending self-test)  
**App:** http://localhost:8888

---

## i18n

- [ ] Guest: đổi ngôn ngữ (⚙️) → UI settings/auth labels đổi theo (en/vi/ja)
- [ ] Request API gửi header `Accept-Language` khớp locale hiện tại
- [ ] Lỗi validation backend trả message theo ngôn ngữ (thử `Accept-Language: vi`)

---

## Language persistence

- [ ] Login user → đổi ngôn ngữ → logout → login lại → ngôn ngữ được khôi phục từ DB
- [ ] `GET /api/settings` trả `preferredLanguage` đúng

---

## Profile

- [ ] `/settings/profile` — sửa fullname, phone → Save → `GET /api/auth/me` cập nhật
- [ ] Upload avatar JPG/PNG/WebP (< 2MB) → preview + header hiện ảnh
- [ ] Upload lại → ảnh cũ thay thế, URL mới
- [ ] Upload file > 2MB hoặc .gif → lỗi có message

---

## Password

- [ ] `/settings/password` — đổi mật khẩu thành công → login lại với mật khẩu mới

---

## Preferences

- [ ] `/settings/preferences` — chỉ còn chọn ngôn ngữ → Save → `GET /api/settings` khớp `preferredLanguage`
- [ ] Danger zone: user thường tự disable → banner "Bật lại" → enable lại được; ADMIN không thấy vùng này
- [ ] Đổi language trong preferences → UI đổi ngay

---

## Avatar display

- [ ] Comment của user có avatar → hiện ảnh thay vì chữ cái đầu

---

## Docker

- [ ] `docker compose up -d --build` → upload avatar qua `:8888`
- [ ] `GET http://localhost:8888/uploads/avatars/...` trả ảnh
- [ ] Restart backend container → ảnh vẫn còn (volume `uploads_data`)

---

## Out of scope Phase 6

Admin dashboard, email thực sự theo notification prefs (các cờ này đã bị xóa ở V9), S3 storage, i18n toàn bộ thread/search UI.
