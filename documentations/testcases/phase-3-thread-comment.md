# Phase 3 — Thread & Comment (self-test)

**Status:** In progress  
**App:** http://localhost:8888  
**Seed:** `admin` / `admin123`, `user` / `user123`

Tick khi pass. Phase 3 chỉ Done khi A–F xong.

---

## A. Auth (cần pass trước thread)

- [ ] Login `user` → vào `/home`
- [ ] Logout → token mất, vào `/home` bị redirect `/login`
- [ ] Login `admin` → vào `/admin` OK
- [ ] Login `user` vào `/admin` bị chặn

---

## B. Thread list (`/home` hoặc `/threads`)

- [ ] Load list khi vào trang (topic seed: General, Tech Tips, Q&A, Announcements)
- [ ] Create thread (title + body + topic + PUBLIC/PRIVATE)
- [ ] Edit thread của mình
- [ ] Delete thread của mình (có confirm)
- [ ] Search theo keyword
- [ ] Sort (date / title nếu UI có)
- [ ] Pagination / Load more — tạo >10 thread (per page = 10)
- [ ] Click card → vào `/thread/:id`

---

## C. Thread detail + Comment

- [ ] Load đúng thread
- [ ] Post comment
- [ ] Edit comment của mình
- [ ] Delete comment của mình
- [ ] Reply nested — UI hiện reply đúng cấp
- [ ] User A không edit/delete được thread/comment của User B (chỉ owner hoặc admin)

---

## D. Visibility (show/hide)

- [ ] Owner/admin toggle hide thread → user khác không thấy trên list (PRIVATE)
- [ ] Owner vẫn thấy thread của mình
- [ ] Admin thấy / toggle được thread của người khác
- [ ] Admin toggle hide comment của người khác → comment ẩn với user thường

---

## E. Ownership / Admin

- [ ] `user` sửa/xóa thread của `admin` → fail (403)
- [ ] `admin` sửa/xóa / hide thread+comment của `user` → OK

---

## F. Edge / regression

- [ ] Create thread thiếu title/body → validation error hiện field
- [ ] Request không token tới `POST /api/threads` → 401
- [ ] Soft-delete: thread/comment xóa không làm list 500

---

## Out of scope Phase 3

Kafka, WebSocket inbox, Elasticsearch, Redis, Admin moderation UI, Settings profile.
