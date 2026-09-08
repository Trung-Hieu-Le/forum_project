# Phase 4 — Inbox notifications + WebSocket

**Status:** In progress  
**App:** http://localhost:8888

Dùng 2 browser / 2 account: `admin` và `user`.

---

## REST

- [ ] Login → `GET /api/notifications/unread-count` trả số (0 lúc mới)
- [ ] `GET /api/notifications` trả page `content`
- [ ] Không token → 401

---

## Realtime (2 session)

- [ ] User B comment thread của A → A thấy bell tăng **không refresh**
- [ ] Dropdown hiện message `{username} commented on your thread`
- [ ] Click item → vào `/thread/:id` và đánh dấu đã đọc (badge giảm)
- [ ] User C reply comment của B → B nhận `{username} replied to your comment`
- [ ] Comment trên thread của chính mình → **không** tự nhận notify
- [ ] Mark all read → unread = 0

---

## Docker / proxy

- [ ] SockJS hoạt động qua nginx `:8888` (`/ws`)
- [ ] Logout → disconnect, login lại vẫn nhận notify mới
