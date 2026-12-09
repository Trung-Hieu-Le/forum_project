# Phase 5 — Search (Elasticsearch + Kafka + Redis)

**Status:** In progress (implementation done; pending self-test)  
**App:** http://localhost:8888

Dùng 2 browser / 2 account: `admin` và `user`.

---

## A. Elasticsearch search

- [ ] Tạo 3 thread: "Spring Boot Tutorial", "Elasticsearch Guide", "Kafka Introduction"
- [ ] `/search?q=elasticsearch` trả về "Elasticsearch Guide"
- [ ] `/search?q=spring` trả về "Spring Boot Tutorial"
- [ ] `/search?q=tutorial` trả về "Spring Boot Tutorial"
- [ ] `/search?q=xyz` trả page rỗng
- [ ] Filter `type=THREAD` chỉ hiện thread, `type=COMMENT` chỉ hiện comment
- [ ] Comment có từ "elasticsearch" xuất hiện khi search "elasticsearch"
- [ ] Click result → vào `/thread/:id`

---

## B. Kafka indexing

- [ ] Tạo thread → search ngay thấy thread mới (không cần refresh)
- [ ] Update thread title → search thấy title mới
- [ ] Delete thread → search không còn thấy
- [ ] Toggle PRIVATE → search của user khác không thấy (admin vẫn thấy)
- [ ] Toggle PUBLIC lại → search thấy trở lại
- [ ] Comment mới → search theo comment body thấy ngay

---

## C. Visibility & Authorization

- [ ] User A tạo PRIVATE thread → User B search không thấy
- [ ] Admin search thấy PRIVATE thread của User A
- [ ] Owner search thấy PRIVATE thread của chính mình
- [ ] Hidden comment không xuất hiện trong search của user thường
- [ ] Admin search thấy hidden comment

---

## D. Kafka notification (chuyển từ Phase 4)

- [ ] User B comment thread của A → A nhận notify qua WebSocket (giống Phase 4)
- [ ] Notification vẫn không self-notify
- [ ] Mark read / mark all read vẫn hoạt động

---

## E. Redis cache

- [ ] Thread feed load lần 1 (cache miss) → load lần 2 nhanh hơn (cache hit)
- [ ] Tạo thread mới → cache evict → feed refresh thấy thread mới
- [ ] Topic list load lần 1 chậm, lần 2 nhanh (cache 1h)
- [ ] Unread count cache → mark read evict cache → count cập nhật
- [ ] Thread detail cache evict khi update thread

---

## F. Docker services

- [ ] `docker compose ps` thấy 7 services: mysql, elasticsearch, kafka, redis, backend, frontend, nginx
- [ ] `docker compose logs elasticsearch` không có error
- [ ] `docker compose logs kafka` không có error
- [ ] Backend startup log có "Starting Elasticsearch reindex" và "Reindex completed"
- [ ] `curl http://localhost:9200/_cat/indices` thấy index `forum_search`
- [ ] `redis-cli ping` trả "PONG" (nếu publish port 6379)

---

## Out of scope Phase 5

Admin moderation UI, i18n language switcher, Spring Session Redis (chỉ cache data, chưa session).
