# [BD09] Thiết kế DB — ER diagram

| Mục | Nội dung |
|-----|----------|
| Dự án | Forum Project |
| Phiên bản | 2.0 |
| Ngày tạo | 2026-09-29 |
| Trạng thái | Draft |

## Traceability

- Entity: package-by-feature — `user/User`, `topic/Topic`, `thread/ForumThread`, `comment/Comment`, `notification/Notification`, `moderation/ModerationLog`, `auth/RefreshToken`, `shared/event/OutboxEvent` (dưới `backend/src/main/java/com/forum/`)
- Migration: `backend/src/main/resources/db/migration/V1__baseline.sql` … `V4__optimistic_locking.sql`
- BD10: [BD10-table-definition.md](./BD10-table-definition.md)

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới |
| 1.1 | 2026-10-05 | users: thêm google_id (UK), email_verified |
| 2.0 | 2026-12-08 | Schema do Flyway quản lý; thêm refresh_tokens, outbox_events, cột `version`; Elasticsearch index `forum_search` |

---

## 1. ER diagram (MySQL)

```mermaid
erDiagram
    users ||--o{ threads : creates
    users ||--o{ comments : creates
    topics ||--o{ threads : contains
    threads ||--o{ comments : has
    comments ||--o{ comments : replies
    users ||--o{ notifications : receives
    users ||--o{ notifications : acts
    users ||--o{ moderation_logs : performs
    users ||--o{ refresh_tokens : owns

    users {
        bigint id PK
        string username UK
        string email UK
        string role
        boolean email_verified
        string google_id UK
        bigint token_version
    }
    topics {
        bigint id PK
        string name UK
    }
    threads {
        bigint id PK
        bigint user_id FK
        bigint topic_id FK
        string status
        string visibility
        bigint version
    }
    comments {
        bigint id PK
        bigint thread_id FK
        bigint user_id FK
        bigint parent_comment_id FK
        boolean deleted
        boolean visible
        bigint version
    }
    notifications {
        bigint id PK
        bigint recipient_id FK
        bigint actor_id FK
        string kind
    }
    moderation_logs {
        bigint id PK
        bigint actor_id FK
        string target_type
        bigint target_id
    }
    refresh_tokens {
        bigint id PK
        bigint user_id FK
        string token_hash UK
        string family_id
        string status
        datetime expires_at
    }
    outbox_events {
        bigint id PK
        string topic
        string event_key
        string status
        int attempts
        datetime next_attempt_at
    }
```

*Chú thích: Cardinality logic; chi tiết cột tại BD10. `outbox_events` độc lập (không FK), `refresh_tokens.user_id` có `ON DELETE CASCADE`; `notifications.thread_id/comment_id` không có FK.*

## 2. Elasticsearch (logical index)

Index `forum_search`. Không lưu quan hệ FK. Document search gộp thread/comment (field `type`, `status`, `visibility`, …). Index cập nhật bất đồng bộ qua outbox → Kafka (xem [BD13](../integration/BD13-batch-design.md)); dựng lại toàn bộ theo yêu cầu bằng `POST /api/admin/search/reindex`.

## 3. Ghi chú schema

- Schema do Flyway quản lý (`db/migration/V1..V4`); Hibernate chạy `ddl-auto=validate`, entity phải khớp migration.
- Database đã có sẵn schema trước khi dùng Flyway được baseline ở version 1 (`spring.flyway.baseline-on-migrate`, `baseline-version=1`), nên bỏ qua V1.
- Thời điểm lưu kiểu `datetime(6)`, ánh xạ `Instant` (UTC).
- Charset `utf8mb4` / `utf8mb4_unicode_ci` đặt bằng cờ `--character-set-server` của MySQL trong `docker/compose.yaml`, không có script init riêng.
