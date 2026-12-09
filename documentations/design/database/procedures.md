# Stored Procedure & DDL — Forum Project

| Mục | Nội dung |
|-----|----------|
| Dự án | Forum Project |
| Phiên bản | 2.0 |
| Ngày tạo | 2026-09-29 |
| Trạng thái | N/A (as-built) |

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Xác nhận không dùng stored procedure |
| 2.0 | 2026-12-08 | DDL do Flyway quản lý |

---

## Stored procedure

**Không sử dụng.** Toàn bộ truy cập dữ liệu qua Spring Data JPA repositories và JPQL/query methods.

## DDL

| Nguồn | Mô tả |
|-------|--------|
| `backend/src/main/resources/db/migration/V1__baseline.sql` | Schema gốc: users, topics, threads, comments, notifications, moderation_logs |
| `V2__refresh_tokens.sql` | Bảng `refresh_tokens` |
| `V3__outbox_events.sql` | Bảng `outbox_events` (transactional outbox) |
| `V4__optimistic_locking.sql` | Cột `version` cho threads, comments, topics |
| [BD10-table-definition.md](./BD10-table-definition.md) | Định nghĩa logic của các bảng |

Flyway chạy khi backend khởi động; Hibernate dùng `ddl-auto=validate` nên không tự sửa schema. Thay đổi schema mới = thêm file `V<n>__<mô_tả>.sql` kế tiếp, không sửa file đã áp dụng.
