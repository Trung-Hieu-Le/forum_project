# User Guide — Forum Project

Hướng dẫn sử dụng forum cho người dùng thường, moderator và admin.

---

## Đăng ký và đăng nhập

1. Truy cập `http://localhost:8888` (hoặc URL production).
2. **Register**: tạo tài khoản với username, email, password.
3. **Verify email** (mặc định bật, `APP_REQUIRE_EMAIL_VERIFICATION=true`): sau khi đăng ký, mở link trong email (`/verify-email?token=…`, hạn 24h) trước khi đăng nhập. Link hết hạn / không nhận được → trang **Resend verification** (`/resend-verification`; trang login hiện link này khi login bị chặn vì chưa verify). Tài khoản cũ và seed users không cần verify.
4. **Login**: bằng username + password; nhận JWT token, tự động lưu trong browser.
5. **Continue with Google** (tùy chọn): nút chỉ hiện trên trang login khi server cấu hình `GOOGLE_CLIENT_ID`. Nếu email Google trùng tài khoản có sẵn thì liên kết vào tài khoản đó; nếu chưa có thì tạo tài khoản mới (đã verify).
6. **Forgot password**: nhận link reset (`/reset-password?token=…`) qua email khi server cấu hình SMTP (`SPRING_MAIL_*`). Dev không có SMTP: link được ghi ra log backend ở mức DEBUG — set `LOGGING_LEVEL_COM_FORUM=DEBUG` trong `docker/.env` rồi `docker compose up -d backend` (xem [docker/CONFIG.md](../docker/CONFIG.md)). Link verify email cũng vậy.

**Seed users (dev):**

| Username | Password | Role |
|----------|----------|------|
| `admin` | `admin123` | ADMIN |
| `moderator` | `moderator123` | MODERATOR |
| `user` | `user123` | USER |

---

## Trang chủ và thread

### Xem feed
- **Home** (`/home`): feed thread mới nhất.
- **Thread list** (`/threads`): danh sách có phân trang, sắp xếp.

### Tạo thread
1. Chọn topic.
2. Nhập title và nội dung (TipTap editor, hỗ trợ HTML).
3. Chọn visibility: **PUBLIC** (mọi người thấy) hoặc **PRIVATE** (chỉ bạn + admin).

### Xem / sửa / xóa thread
- Click thread → **Thread detail** (`/thread/:id`).
- Chủ thread hoặc admin có nút Edit, Delete, Hide (toggle visibility).

### Comment
- Viết comment trên thread detail.
- Reply comment (nested).
- Chủ comment có thể edit/delete/hide.

---

## Tìm kiếm

- Trang **Search** (`/search`): tìm thread và comment qua Elasticsearch.
- Gõ từ khóa → kết quả phân trang.
- Thread ẩn (PRIVATE/HIDDEN) không xuất hiện trong search (trừ owner/admin).

---

## Thông báo (Inbox)

- Icon **Notification bell** trên navbar.
- Nhận thông báo khi: ai comment thread của bạn, reply comment của bạn.
- Realtime qua WebSocket (STOMP); danh sách lưu trong inbox.
- Mark as read / mark all read.

---

## Cài đặt (Settings)

### Profile (`/settings/profile`)
- Cập nhật fullname, phone (email chỉ hiển thị, không sửa được).
- Upload avatar (multipart, lưu `/uploads/avatars/`).

### Password (`/settings/password`)
- Đổi password (yêu cầu password hiện tại).

### Preferences (`/settings/preferences`)
- Chọn ngôn ngữ: English, Tiếng Việt, 日本語.
- Frontend đổi locale + gửi `Accept-Language` cho API messages.

---

## Admin & Moderation

### Ai vào được?
| Route | ADMIN | MODERATOR | USER |
|-------|-------|-----------|------|
| `/admin` (dashboard) | yes | yes | no |
| `/admin/moderation` | yes | yes | no |
| `/admin/topics` | yes | yes | no |
| `/admin/users` | yes | no | no |

### Dashboard (`/admin`)
- Thống kê: users, threads, comments, topics.

### Moderation queue (`/admin/moderation`)
- Xem thread/comment bị report hoặc cần review.
- Hide/unhide, xóa nội dung.
- Audit trail trong `ModerationLog`.

### Topic management (`/admin/topics`)
- Tạo/sửa/xóa topic.

### User management (`/admin/users`) — ADMIN only
- Xem danh sách user.
- Đổi role (USER / MODERATOR / ADMIN).
- Enable/disable tài khoản (không áp dụng cho ADMIN; admin không bị hạ quyền hay xóa). User bị disable vẫn đăng nhập được nhưng chỉ đọc; họ bấm "Xin gỡ hạn chế" (1 lần/24h) và admin nhận thông báo dẫn tới trang này.
- Sửa / xóa (ẩn danh hóa) user.

### Hồ sơ, theo dõi, ghim
- Bấm tên tác giả bất kỳ hoặc tên mình ở header để mở hồ sơ công khai `/users/:id` (phải đăng nhập). Hồ sơ của user bị disable/xóa chỉ hiện banner.
- "Theo dõi" thread hoặc user; danh sách ở `/following` (2 tab); có thông báo khi thread đang theo dõi có comment mới và khi người đang theo dõi đăng thread mới.
- Admin/Moderator ghim 1 thread mỗi topic (ghim bài mới thay bài cũ); bài ghim lên đầu trang chủ và trang topic (dù sắp xếp theo gì) kèm icon 📌.
- Settings → Preferences: user thường có thể tự vô hiệu hóa tài khoản và tự bật lại.

---

## Ngôn ngữ (i18n)

- Đổi ngôn ngữ trong Settings → Preferences hoặc language selector trên navbar.
- UI labels: vue-i18n.
- API error/success messages: backend `MessageSource` theo `Accept-Language`.

---

## Troubleshooting

| Vấn đề | Gợi ý |
|--------|-------|
| 401 Unauthorized | Token hết hạn → login lại |
| Login báo "Vui lòng xác minh email" | Mở link verify trong email hoặc dùng **Resend verification**; dev không SMTP: xem log DEBUG hoặc set `APP_REQUIRE_EMAIL_VERIFICATION=false` |
| Không thấy nút Google | Server chưa set `GOOGLE_CLIENT_ID` |
| Không thấy thread PRIVATE của người khác | Đúng thiết kế — chỉ owner/admin thấy |
| Search không có kết quả | Đợi Kafka index ES; kiểm tra Elasticsearch healthy |
| Avatar không hiển thị | Kiểm tra nginx proxy `/uploads/` |
