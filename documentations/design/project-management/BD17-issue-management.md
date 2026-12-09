# [BD17] Bảng quản lý vấn đề

| Mục | Nội dung |
|-----|----------|
| Dự án | Forum Project |
| Phiên bản | 2.0 |
| Ngày tạo | 2026-09-29 |
| Trạng thái | Draft |

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Khởi tạo |
| 2.0 | 2026-12-08 | ISS-002 đóng (Flyway); ISS-001 đổi sang load test / tuning hiệu năng |

---

| ID | Mô tả | Loại | Ưu tiên | Trạng thái | Ghi chú |
|----|--------|------|---------|------------|---------|
| ISS-001 | Chưa có load test / tuning hiệu năng chuyên sâu (NFR-PERF-01/02 chưa đo) | Tech debt | Medium | Open | [../../roadmap.md](../../roadmap.md) |
| ISS-002 | Production nên dùng Flyway, tắt ddl-auto=update | Ops | High | Closed | Flyway `V1..V4`, `ddl-auto=validate` — [../database/procedures.md](../database/procedures.md) |
| ISS-003 | Self-test phase 5/7 pending trên roadmap | QA | Low | Open | [../../testcases/phase-5-search.md](../../testcases/phase-5-search.md), [../../testcases/phase-7-admin.md](../../testcases/phase-7-admin.md) |
| ISS-004 | SMTP (reset password, xác minh email) tùy môi trường — không có `spring.mail.host` thì chỉ ghi log; profile `production` reset password báo lỗi | Config | Low | Open | F-AUTH-03, F-AUTH-02/09/10 |

*Cập nhật khi review hoặc phát sinh issue mới.*
