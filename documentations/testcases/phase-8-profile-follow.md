# Phase 8 — Profile, follow, disabled account (manual self-test)

## Prerequisites

- Stack rebuilt: `cd docker && docker compose up -d --build backend frontend` (Flyway chạy V9–V11)
- Hai user thường (A, B), một moderator, một admin

## 1. Hồ sơ công khai

- [ ] Chưa đăng nhập → `GET /api/users/{id}` trả 401
- [ ] Bấm tên tác giả (thread, comment) → `/users/:id`; bấm tên ở header → hồ sơ của mình
- [ ] Hồ sơ không có email/phone; có số thread, comment, follower, following
- [ ] Tab Comments chỉ có comment hiển thị, thread đọc được
- [ ] User bị disable / xóa → chỉ banner, không có tab và nút Follow (staff vẫn xem được hồ sơ disabled)

## 2. Follow

- [ ] A follow thread của B → có trong `/following` tab Threads; unfollow → biến mất
- [ ] A follow B → tab Users; không tự follow (400 `follow.user.self`); không follow user disabled (400 `follow.user.unavailable`)
- [ ] Follow lặp lại không lỗi (idempotent)
- [ ] Thread bị xóa / ẩn khỏi A → tự biến khỏi danh sách

## 3. Tài khoản disabled

- [ ] Admin disable A → A vẫn login, đọc được, mọi ghi trả 403 `account.disabled`, banner "Xin gỡ hạn chế"
- [ ] A bấm xin gỡ → admin nhận thông báo; bấm lại trong 24h → 429
- [ ] A tự disable ở Settings → có nút "Bật lại" và tự enable được
- [ ] Admin xóa A → login trả 401
