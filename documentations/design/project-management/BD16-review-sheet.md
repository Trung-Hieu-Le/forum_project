# [BD16] Phiếu review tài liệu

| Mục | Nội dung |
|-----|----------|
| Dự án | Forum Project |
| Phiên bản | 2.0 |
| Ngày tạo | 2026-09-29 |
| Trạng thái | Draft |

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Checklist ban đầu |
| 2.0 | 2026-12-08 | Cập nhật mục review theo cấu trúc file module gộp |

---

## 1. Checklist chung

| # | Tiêu chí | OK | Ghi chú |
|---|----------|:--:|---------|
| R-G01 | Header metadata đầy đủ | ☐ | |
| R-G02 | Lịch sử thay đổi | ☐ | |
| R-G03 | Thuật ngữ glossary | ☐ | |
| R-G06 | Link traceability hợp lệ | ☐ | |
| R-G07 | Không mâu thuẫn SRS ↔ BD | ☐ | |
| R-G08 | ID function/screen duy nhất | ☐ | |
| R-G09 | Mô tả khớp code hiện tại (đường dẫn, endpoint, cấu hình) | ☐ | |
| R-G10 | Link tương đối trong `design/` trỏ tới file tồn tại | ☐ | |

## 2. Review theo loại (mẫu)

| Tài liệu | Reviewer | Ngày | Kết quả |
|----------|----------|------|---------|
| SRS.md | | | |
| BD09 ↔ BD10 | | | |
| BD12 ↔ api/ | | | |
| BD05 ↔ mục Màn hình của các file module (`functions/01-auth/BD04-screens.md`, `functions/02..08-*.md`) | | | |
| BD13 ↔ code outbox/Kafka | | | |

## 3. Ghi chú review as-built

Tài liệu mô tả code tại commit hiện tại; mọi thay đổi API cần cập nhật BD12 và mục Chức năng (BD03) của module tương ứng đồng bộ.
