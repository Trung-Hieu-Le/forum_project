# Design Documentation — Forum Project

Bộ tài liệu thiết kế mô tả hệ thống như đã triển khai (SRS, Basic Design, Detail Design). Nội dung tiếng Việt; thuật ngữ kỹ thuật và tên field giữ tiếng Anh. Cập nhật lần cuối: 2026-12-08.

## Mục lục

| Loại | Đường dẫn |
|------|-----------|
| SRS | [SRS.md](./SRS.md) |
| Basic Design | [BD01](./BD01-system-architecture.md) · [BD02](./BD02-architecture-design.md) |
| Chức năng & màn hình | [functions/](./functions/BD05-screen-transition.md) (BD05 + từng module bên dưới) |
| Cơ sở dữ liệu | [BD09](./database/BD09-er-diagram.md) · [BD10](./database/BD10-table-definition.md) · [BD11](./database/BD11-crud.md) · [procedures](./database/procedures.md) |
| Tích hợp / API / outbox & Kafka | [BD12](./integration/BD12-api-design.md) · [BD13](./integration/BD13-batch-design.md) |
| Phi chức năng & bảo mật | [BD14](./nonfunctional/BD14-nonfunctional.md) · [BD15](./nonfunctional/BD15-security.md) |
| Quản lý dự án | [BD16](./project-management/BD16-review-sheet.md) · [BD17](./project-management/BD17-issue-management.md) |
| Thuật ngữ | [glossary.md](./glossary.md) |

## Module chức năng

Mỗi module 02–08 là một file duy nhất gồm 6 phần: Chức năng (BD03), Màn hình (BD04), I/O màn hình (BD06), Action màn hình (BD07), Detail design backend, Detail design frontend. Module 01 (Auth) giữ thành các file riêng vì nội dung dài.

| Module | Tài liệu |
|--------|----------|
| 01 Auth | [BD03](./functions/01-auth/BD03-functions.md) · [BD04](./functions/01-auth/BD04-screens.md) · [BD06](./functions/01-auth/BD06-screen-io.md) · [BD07](./functions/01-auth/BD07-screen-actions.md) · [DD backend](./functions/01-auth/DD-backend-auth.md) · [DD frontend](./functions/01-auth/DD-frontend-auth.md) |
| 02 Home & feed | [functions/02-home-thread-feed.md](./functions/02-home-thread-feed.md) |
| 03 Thread & comment | [functions/03-thread-comment.md](./functions/03-thread-comment.md) |
| 04 Topics | [functions/04-topics.md](./functions/04-topics.md) |
| 05 Search | [functions/05-search.md](./functions/05-search.md) |
| 06 Notifications | [functions/06-notifications.md](./functions/06-notifications.md) |
| 07 Settings | [functions/07-settings.md](./functions/07-settings.md) |
| 08 Admin | [functions/08-admin.md](./functions/08-admin.md) |
| 09 Tài khoản hạn chế, hồ sơ, follow | [functions/09-account-profile-follow.md](./functions/09-account-profile-follow.md) |

Chuyển màn hình tổng: [functions/BD05-screen-transition.md](./functions/BD05-screen-transition.md).

## Tài liệu không áp dụng

| ID | Lý do |
|----|--------|
| BD08 — Báo cáo / in ấn | Hệ thống không có export PDF/print |
| Stored procedure | Persistence qua JPA; xem [database/procedures.md](./database/procedures.md) |

## Ma trận traceability (tóm tắt)

Quy ước ID chức năng: `F-{MODULE}-{NN}` (vd. `F-AUTH-01`). Màn hình: `SCR-{NNN}`.

| FR (SRS) | Module | Màn hình chính | API (BD12) | DD |
|----------|--------|----------------|------------|-----|
| F-AUTH-* | 01-auth | SCR-001–004, SCR-017–019 (F-AUTH-05/08 tại SCR-014/013) | `/api/auth/*`, `/oauth2/authorization/google`, `/login/oauth2/code/google` | [01-auth](./functions/01-auth/DD-backend-auth.md) |
| F-HOME-* | 02-home-thread-feed | SCR-005, SCR-010 | `/api/threads` (`/api/home` chỉ trả user + lời chào) | [02](./functions/02-home-thread-feed.md) |
| F-THR-*, F-CMT-* | 03-thread-comment | SCR-011 (F-THR-02/03 cả SCR-005, SCR-010) | `/api/threads/*`, `/api/.../comments` | [03](./functions/03-thread-comment.md) |
| F-TOP-* | 04-topics | SCR-008 (F-TOP-03); F-TOP-01 dùng trong modal tạo thread | `/api/topics/*`, `/api/admin/topics/*` | [04](./functions/04-topics.md) |
| F-SRH-* | 05-search | SCR-012 (F-SRH-03 chỉ API) | `/api/search`, `/api/admin/search/reindex` | [05](./functions/05-search.md) |
| F-NOT-* | 06-notifications | (chuông header `DefaultLayout`, SCR-005–015) | `/api/notifications/*`, WS `/ws` | [06](./functions/06-notifications.md) |
| F-SET-* | 07-settings | SCR-015 (F-SET-01), SCR-013 (F-SET-03), header (F-SET-02) | `/api/settings`, `/api/files/*` | [07](./functions/07-settings.md) |
| F-ACC-*, F-USR-*, F-FOL-* | 09-account-profile-follow | `/users/:id`, `/following`, banner disabled | `/api/me/*`, `/api/users/*`, `/api/threads/{id}/follow` | [09](./functions/09-account-profile-follow.md) |
| F-ADM-* | 08-admin | SCR-006, SCR-007, SCR-009 | `/api/admin/*` | [08](./functions/08-admin.md) |

Chi tiết từng FR: [SRS.md §4](./SRS.md#4-yêu-cầu-chức-năng).

## Tài liệu vận hành

- [../api/README.md](../api/README.md) — hướng dẫn API cho dev
- [../user-guide.md](../user-guide.md)
- [../deployment.md](../deployment.md)
- [../architecture.md](../architecture.md) — tổng quan kỹ thuật ngắn
