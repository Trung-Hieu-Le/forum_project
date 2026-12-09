# Phase 7 — Admin Dashboard (manual self-test)

## Prerequisites

- Stack running: `cd docker && docker compose up -d --build`
- Seed users available (admin / moderator / user)

## 1. Access control

- [ ] Login as `user` → `/admin` redirects to 403
- [ ] Login as `moderator` → `/admin`, `/admin/moderation`, `/admin/topics` accessible
- [ ] Login as `moderator` → `/admin/users` returns 403
- [ ] Login as `admin` → all admin routes accessible
- [ ] Header shows "Admin" link only for admin/moderator

## 2. Dashboard stats

- [ ] `GET /api/admin/dashboard` returns non-zero counts matching DB
- [ ] Dashboard UI shows same numbers as API

## 3. User management (admin only)

- [ ] List users with search/role filter
- [ ] Change user role USER → MODERATOR
- [ ] Disable user → user vẫn login được nhưng mọi thao tác ghi trả 403 `account.disabled`, banner hiện ở UI
- [ ] Disable user → sessions cũ bị thu hồi (phải login lại)
- [ ] Enable user → ghi được lại, `enableRequestedAt` được xóa
- [ ] Delete user → login trả 401
- [ ] Cannot change own role or disable self
- [ ] ADMIN row: không có nút đổi role / disable / delete; API trả 403 `admin.adminProtected`
- [ ] User bị disable bấm "Xin gỡ hạn chế" → admin nhận thông báo `ENABLE_REQUEST`, bấm vào mở `/admin/users?keyword=` có badge "Appeal pending"; gửi lại trong 24h → 429

## 3b. Pin thread

- [ ] Moderator/Admin ghim thread public → 📌 hiện ở thẻ, thread lên đầu cả trang topic lẫn trang chủ, với mọi kiểu "Sắp xếp theo"
- [ ] Ghim thread khác cùng topic → thread cũ tự bỏ ghim (`replacedThreadId`)
- [ ] Topic khác độc lập; USER nhận 403
- [ ] Ẩn / archive / xóa bài ghim → tự bỏ ghim
- [ ] Hai moderator ghim đồng thời hai thread cùng topic → cả hai 200, còn đúng 1 bài ghim

## 4. Moderation queue

- [ ] Hide a thread from feed → appears in moderation threads (PRIVATE filter)
- [ ] Toggle visibility from admin panel
- [ ] Lock thread (status LOCKED)
- [ ] Hide comment → appears in hidden comments tab
- [ ] Show comment from admin panel
- [ ] Delete thread/comment from admin panel

## 5. Moderation logs

- [ ] Each admin action creates a log entry
- [ ] Logs tab shows actor, action, target

## 6. Topic management

- [ ] Create new topic → appears in thread feed topic list
- [ ] Edit topic name/description
- [ ] Delete empty topic succeeds
- [ ] Delete topic with threads fails with error message

## 7. i18n

- [ ] Switch language en/vi/ja → admin nav and labels translate
