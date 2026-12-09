# [BD14] Yêu cầu phi chức năng

| Mục | Nội dung |
|-----|----------|
| Dự án | Forum Project |
| Phiên bản | 2.0 |
| Ngày tạo | 2026-09-29 |
| Trạng thái | Draft |

## Traceability

- SRS §5: [../SRS.md](../SRS.md#5-yêu-cầu-phi-chức-năng)

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới |
| 1.1 | 2026-10-05 | Cập nhật logging theo profile, cấu hình qua `docker/.env`, rate limiting |
| 2.0 | 2026-12-08 | Access token 15 phút + refresh token 7 ngày, Argon2id, outbox/DLT, Flyway, cache prefix `v2::` |

---

| ID | Hạng mục | Metric | Môi trường | Cách đo |
|----|----------|--------|------------|---------|
| NFR-PERF-01 | Cache read | Hit ratio mục tiêu ≥ 70% feed. Cache Redis, key prefix `v2::`, TTL: `threadFeed` 5 phút, `threadDetail` 10 phút, `topicsList` 1 giờ, `unreadCount` 2 giờ | PRD | Redis metrics |
| NFR-PERF-02 | Search latency | p95 < 2s, 100 concurrent users | STG | APM / curl load |
| NFR-SEC-01 | Password | Argon2id (`Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8`); hash bcrypt cũ vẫn khớp và được nâng cấp khi đăng nhập; độ dài 8–128 và không nằm trong danh sách mật khẩu phổ biến (`common-passwords.txt`) | All | Code review, unit test |
| NFR-SEC-02 | Token | Access JWT HS256 15 phút (`JWT_EXPIRATION_MS`, mặc định 900000); refresh token opaque 7 ngày (`JWT_REFRESH_EXPIRATION_MS`, mặc định 604800000), xoay vòng mỗi lần dùng, dùng lại token cũ thu hồi cả family | All | `application.yml`, `RefreshTokenService` |
| NFR-SEC-03 | Rate limit | Giới hạn theo IP cho login, register, forgot/reset password, verify/resend verification, refresh; hệ số `APP_AUTH_RATE_LIMIT_MULTIPLIER` | All | `RateLimitingInterceptor` |
| NFR-AVL-01 | API | Stateless, health `/actuator/health` (liveness/readiness cho K8s) | PRD | K8s probe |
| NFR-REL-01 | Event | Transactional outbox → Kafka (at-least-once), consumer retry 3 lần cách 1 giây rồi vào `<topic>.DLT`; outbox `FAILED` sau 10 lần | PRD | Bảng `outbox_events`, topic DLT |
| NFR-DATA-01 | Schema | Flyway migration, Hibernate `ddl-auto=validate`; `@Version` (optimistic lock) trên threads/comments/topics → 409 khi xung đột; thời điểm lưu UTC | All | `db/migration`, integration test |
| NFR-I18N-01 | Locale | 3 ngôn ngữ UI + API messages (`messages_en/vi/ja.properties`) | All | Manual matrix, e2e `language.spec.js` |
| NFR-OPS-01 | Deploy | Docker Compose + K8s sample; cấu hình qua `docker/.env` | PRD | [../../deployment.md](../../deployment.md), [docker/CONFIG.md](../../../docker/CONFIG.md) |
| NFR-MAINT-01 | Logging | SLF4J/Logback; `com.forum` INFO mặc định, DEBUG ở profile `dev`, INFO ở profile `docker` (override bằng `LOGGING_LEVEL_COM_FORUM`); file rotate 10MB, giữ 10 ngày, tổng 100MB | All | `application.yml`, `logback-spring.xml` |
| NFR-MAINT-02 | Kiến trúc | Package-by-feature; ArchUnit (`ArchitectureTest`) kiểm tra ranh giới package; test backend (JUnit), frontend (Vitest), e2e (Playwright) | CI | Xem [BD02](../BD02-architecture-design.md) |
