# [BD11] Biểu đồ CRUD

| Mục | Nội dung |
|-----|----------|
| Dự án | Forum Project |
| Phiên bản | 2.0 |
| Ngày tạo | 2026-09-29 |
| Trạng thái | Draft |

## Traceability

- BD03: mục "Chức năng" của từng module trong [README](../README.md) (bảng module)
- BD10: [BD10-table-definition.md](./BD10-table-definition.md)

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới |
| 1.1 | 2026-10-05 | Thêm F-AUTH-01/03/04/06/07/09–11, F-THR-01, F-CMT-01, F-TOP-01/02, F-SRH-02/03, F-SET-02/03, F-ADM-01/03; sửa các dòng theo code (counter topic/thread, moderation_logs) |
| 2.0 | 2026-12-08 | Thêm cột `refresh_tokens` và `outbox_events`; F-SRH-03 là reindex theo yêu cầu |

---

## Ma trận Function × Table

Ký hiệu: **C** Create, **R** Read, **U** Update, **D** Delete (logic/soft).

| Function ID | users | topics | threads | comments | notifications | moderation_logs | refresh_tokens | outbox_events |
|-------------|:-----:|:------:|:-------:|:--------:|:-------------------:|:---------------:|:--------------:|:-------------:|
| F-AUTH-01 | R U | | | | | | C | |
| F-AUTH-02 | C R | | | | | | | |
| F-AUTH-03,04 | R U | | | | | | U | |
| F-AUTH-05 | U | | | | | | U | |
| F-AUTH-08 | U | | | | | | | |
| F-AUTH-06 | R | | | | | | | |
| F-AUTH-07 | R | | | | | | C U | |
| F-AUTH-09,10 | R U | | | | | | | |
| F-AUTH-11 | C R U | | | | | | C | |
| F-HOME-01,02 | R | R | R | | | | | |
| F-THR-01 | R | R | R U | | | | | |
| F-THR-02 | R | R U | C U D | | | | | C |
| F-THR-03 | | | U | | | | | C |
| F-CMT-01 | R | | R | R | | | | |
| F-CMT-02 | R | U | R U | C R | | | | C |
| F-CMT-03 | | U | U | U D | | | | C |
| F-CMT-04 | | | | U | | | | C |
| F-TOP-01 | | R | | | | | | |
| F-TOP-02 | | R | R | | | | | |
| F-TOP-03 | | C R U D | | | | C | | |
| F-SRH-01 | R | | | | | | | |
| F-SRH-02,03 | R | R | R | R | | | | R U |
| F-NOT-01 | R | | R | | R U | | | |
| F-NOT-02 | R | | R | R | C | | | |
| F-SET-01 | R U | | | | | | | |
| F-SET-02,03 | U | | | | | | | |
| F-ADM-01 | R | R | R | R | | | | |
| F-ADM-02 | | U | R U D | R U D | | C | | C |
| F-ADM-03 | R | | | | | R | | |
| F-ADM-04 | R U | | | | | C | U | |

*Elasticsearch: index read/write qua search service, không bảng MySQL (F-SRH-01 chỉ query ES; users R cho kiểm tra staff). F-SRH-03 (reindex theo yêu cầu) đọc các bảng nội dung rồi ghi index ES. `outbox_events` C: event (`ThreadEvent`/`CommentEvent`) được ghi cùng transaction với thay đổi nghiệp vụ; `OutboxRelay` (U) chuyển trạng thái PENDING → SENT/FAILED, nên dòng F-SRH-02,03 ghi `R U` cho bảng này. `refresh_tokens`: F-AUTH-01/11 C (phiên mới), F-AUTH-07 refresh C (token mới) + U (token cũ → ROTATED), logout U (REVOKED), F-AUTH-05/03,04/F-ADM-04 (khóa user) U (thu hồi mọi token). D = xóa logic (thread `status=DELETED`, comment `deleted=true`); riêng F-TOP-03 xóa vật lý.*
