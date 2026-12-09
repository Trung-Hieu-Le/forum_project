# [BD13] Thiết kế xử lý bất đồng bộ (outbox, Kafka, job nền)

| Mục | Nội dung |
|-----|----------|
| Dự án | Forum Project |
| Phiên bản | 2.0 |
| Ngày tạo | 2026-09-29 |
| Trạng thái | Draft |

## Ghi chú

Event nghiệp vụ không gửi thẳng lên Kafka mà đi qua **transactional outbox**: `EventPublisher` ghi một dòng `outbox_events` trong cùng transaction với thay đổi (propagation `MANDATORY`), `OutboxRelay` đọc các dòng đến hạn và gửi sang Kafka. Nhờ đó event tồn tại khi và chỉ khi thay đổi được commit. Việc giao là **at-least-once**, nên consumer phải chịu được message trùng.

Job nền gồm `OutboxRelay` (relay + purge), `RefreshTokenService.purgeExpired` và job reindex Elasticsearch chạy theo yêu cầu. Email xác minh / reset password gửi đồng bộ trong request (không qua Kafka).

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới |
| 1.1 | 2026-10-05 | Sửa producer/sequence JOB-KAFKA-01; bổ sung JOB-KAFKA-02/03; thêm JOB-STARTUP-01 |
| 2.0 | 2026-12-08 | Producer qua transactional outbox (JOB-OUTBOX-01/02); retry + DLT; reindex theo yêu cầu (JOB-REINDEX-01, thay JOB-STARTUP-01); job purge refresh token |

---

## Topic Kafka

| Topic | Key | Payload | Partition / replica |
|-------|-----|---------|---------------------|
| `forum.thread-events` | threadId | `ThreadEvent(threadId, action, actorId)` | 3 / 1 |
| `forum.comment-events` | commentId | `CommentEvent(commentId, action, actorId)` | 3 / 1 |
| `forum.thread-events.DLT`, `forum.comment-events.DLT` | — | Record lỗi sau khi hết retry | 3 / 1 |

`EventAction`: CREATED, UPDATED, DELETED, HIDDEN, UNHIDDEN. Tên topic cấu hình qua `app.kafka.topics` (`application.yml`); topic được tạo bởi `KafkaConfig` (`NewTopic`).

## JOB-OUTBOX-01 — Relay outbox → Kafka

| Mục | Nội dung |
|-----|----------|
| Class | `OutboxRelay.relayDueEvents` |
| Trigger | `@Scheduled(fixedDelay)` mỗi `app.outbox.poll-interval-ms` (mặc định 1000 ms); bật bởi `app.outbox.enabled` (mặc định `true`) |
| Input | Tối đa 50 dòng `outbox_events` `PENDING` có `next_attempt_at <= now` (khóa dòng khi đọc) |
| Xử lý | Gửi `kafka.send(topic, event_key, payload)` và chờ ack tối đa 10 giây; thành công → `SENT`, `sent_at` |
| Lỗi | `attempts++`, `last_error` (≤ 500 ký tự), `next_attempt_at = now + min(300, 2^attempts)` giây; đủ 10 lần → `FAILED` (giữ lại để kiểm tra, không xóa) |
| Đảm bảo | At-least-once; message có thể trùng nếu ack bị mất |

## JOB-OUTBOX-02 — Dọn outbox đã gửi

| Mục | Nội dung |
|-----|----------|
| Class | `OutboxRelay.purgeDelivered` |
| Trigger | Cron `0 23 3 * * *` (03:23 hằng ngày) |
| Xử lý | Xóa dòng `SENT` cũ hơn 7 ngày; dòng `FAILED` được giữ lại |

## JOB-KAFKA-01 — Notification on comment

| Mục | Nội dung |
|-----|----------|
| Function | F-NOT-02 |
| Trigger | Message trên topic `forum.comment-events` |
| Producer | `CommentService` gọi `EventPublisher.publish(CommentEvent)` → ghi outbox cùng transaction; `OutboxRelay` gửi sang Kafka (key = commentId) |
| Consumer | `NotificationEventListener.onCommentEvent` |
| Group ID | `notification-group` |
| Input | `CommentEvent` (chỉ xử lý action = CREATED) |
| Output | Row `notifications` (THREAD_COMMENT cho chủ thread khi là comment gốc / COMMENT_REPLY cho tác giả comment cha khi là reply; không tự thông báo cho chính mình) + sau commit: evict cache `unreadCount` và STOMP push `/user/queue/notifications` |
| Retry | Lỗi được ném lại: retry 3 lần cách 1 giây, sau đó chuyển vào `forum.comment-events.DLT` |
| Lưu ý | Consumer không khử trùng lặp; message giao lặp có thể tạo thông báo lặp |
| End condition | Xử lý xong hoặc bỏ qua (action ≠ CREATED) |

```mermaid
sequenceDiagram
    participant API as CommentService
    participant DB as MySQL
    participant R as OutboxRelay
    participant K as Kafka
    participant L as NotificationEventListener
    participant N as NotificationService
    participant WS as STOMP

    API->>DB: save comment + insert outbox_events (cùng transaction)
    R->>DB: lấy outbox đến hạn
    R->>K: send (key = commentId)
    K->>L: deliver
    L->>N: notifyForNewComment(commentId)
    N->>DB: insert notification
    N->>WS: evict unreadCount + convertAndSendToUser (afterCommit)
```

## JOB-KAFKA-02 — Search index thread

| Mục | Nội dung |
|-----|----------|
| Function | F-SRH-02 |
| Topic | `forum.thread-events` |
| Consumer | `SearchIndexListener.onThreadEvent` |
| Group ID | `search-index-group` |
| Producer | `ThreadService` (create/update/delete/đổi visibility) và moderation (đổi status/visibility → UPDATED/HIDDEN/UNHIDDEN), qua outbox |
| Actions | Mọi action ≠ DELETED → index (upsert); DELETED → xóa khỏi index |
| Retry | 3 lần cách 1 giây, sau đó `forum.thread-events.DLT`; index idempotent |

## JOB-KAFKA-03 — Search index comment

| Mục | Nội dung |
|-----|----------|
| Function | F-SRH-02 |
| Topic | `forum.comment-events` |
| Consumer | `SearchIndexListener.onCommentEvent` |
| Group ID | `search-index-group` |
| Actions | Mọi action ≠ DELETED → index (upsert); DELETED → xóa khỏi index |
| Retry | 3 lần cách 1 giây, sau đó `forum.comment-events.DLT`; index idempotent |

Message không parse được (`ErrorHandlingDeserializer`) cũng được chuyển vào DLT thay vì chặn partition.

## JOB-REINDEX-01 — Reindex Elasticsearch theo yêu cầu

| Mục | Nội dung |
|-----|----------|
| Function | F-SRH-03 |
| Trigger | `POST /api/admin/search/reindex` (ADMIN) — không chạy khi khởi động, không lặp lịch |
| Class | `SearchReindexer.start` → thread ảo `search-reindex` → `SearchIndexer.reindexAll()` |
| Phản hồi | 202 Accepted khi bắt đầu; 409 nếu một reindex đang chạy (tối đa một job mỗi instance) |
| Xử lý | Duyệt thread `status ≠ DELETED` theo trang, index thread và comment của thread; nếu toàn bộ thành công thì xóa document cũ không còn trong DB (prune) |
| Lỗi | Log error; nếu có trang lỗi thì bỏ qua bước prune để document cũ vẫn tìm được |

## JOB-AUTH-01 — Dọn refresh token hết hạn

| Mục | Nội dung |
|-----|----------|
| Class | `RefreshTokenService.purgeExpired` |
| Trigger | Cron `0 17 3 * * *` (03:17 hằng ngày) |
| Xử lý | Xóa `refresh_tokens` có `expires_at` cũ hơn 1 ngày |
