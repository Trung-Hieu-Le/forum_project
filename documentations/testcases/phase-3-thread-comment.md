# Phase 3 — Thread & Comment (self-test)

**Status:** Done  
**App:** http://localhost:8888  
**Seed:** `admin` / `admin123`, `user` / `user123`

---

## A. Auth (cần pass trước thread)

- [x] Login `user` → vào `/home`
- [x] Logout → token mất, vào `/home` bị redirect `/login`
- [x] Login `admin` → vào `/admin` OK
- [x] Login `user` vào `/admin` bị chặn

---

## B. Thread list (`/home` hoặc `/threads`)

- [x] Load list khi vào trang (topic seed: General, Tech Tips, Q&A, Announcements)
- [x] Create thread (title + body + topic + PUBLIC/PRIVATE)
- [x] Edit thread của mình
- [x] Delete thread của mình (có confirm)
- [x] Search theo keyword
- [x] Sort (date / title nếu UI có)
- [x] Pagination / Load more — tạo >10 thread (per page = 10)
- [x] Click card → vào `/thread/:id`

---

## C. Thread detail + Comment

- [x] Load đúng thread
- [x] Post comment
- [x] Edit comment của mình
- [x] Delete comment của mình
- [x] Reply nested — UI hiện reply đúng cấp
- [x] User A không edit/delete được thread/comment của User B (chỉ owner hoặc admin)

---

## D. Visibility (show/hide)

- [x] Owner/admin toggle hide thread → user khác không thấy trên list (PRIVATE)
- [x] Owner vẫn thấy thread của mình
- [x] Admin thấy / toggle được thread của người khác
- [x] Admin toggle hide comment của người khác → comment ẩn với user thường

---

## E. Ownership / Admin

- [x] `user` sửa/xóa thread của `admin` → fail (403)
- [x] `admin` sửa/xóa / hide thread+comment của `user` → OK

---

## F. Edge / regression

- [x] Create thread thiếu title/body → validation error hiện field
- [x] Request không token tới `POST /api/threads` → 401
- [x] Soft-delete: thread/comment xóa không làm list 500

---

## Out of scope Phase 3

Kafka, WebSocket inbox, Elasticsearch, Redis, Admin moderation UI, Settings profile.
