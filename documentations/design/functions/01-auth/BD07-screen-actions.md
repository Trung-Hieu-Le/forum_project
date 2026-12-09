# [BD07] Action màn hình — Auth

| Mục | Nội dung |
|-----|----------|
| Module | 01-auth |
| Phiên bản | 2.0 |

| Action ID | Screen | Trigger | Precondition | Hành vi | Kết quả |
|-----------|--------|---------|--------------|---------|---------|
| ACT-001-01 | SCR-001 | click btnLogin | form valid | POST /api/auth/login | Lưu access token vào bộ nhớ (cookie refresh do trình duyệt giữ), redirect `redirect` query (chỉ đường dẫn nội bộ) hoặc /home; 403 (email chưa xác minh) → hiện linkResendVerification |
| ACT-001-02 | SCR-001 | click linkRegister | — | navigate | SCR-002 |
| ACT-001-03 | SCR-001 | mount (GoogleSignInButton) | — | GET /api/auth/config | Hiện btnGoogle khi `googleEnabled = true`, ẩn nếu không |
| ACT-001-04 | SCR-001 | click btnGoogle | `googleEnabled = true` | Trình duyệt điều hướng `GET /oauth2/authorization/google` → Google → `/login/oauth2/code/google` (backend) | Backend đặt cookie rồi redirect SCR-019; lỗi → `/login?error=<key>` |
| ACT-001-05 | SCR-001 | click linkResendVerification | đã nhận 403 | navigate | SCR-018 |
| ACT-001-06 | SCR-001 | click linkForgot | — | navigate | SCR-003 |
| ACT-001-07 | SCR-001 | mount với `?error=<key>` | — | Hiện toast theo key | Người dùng thử lại |
| ACT-002-01 | SCR-002 | submit register | valid | POST /api/auth/register | Toast message, sau 3 giây → SCR-001 (khi bật xác minh email: user mở link trong email → SCR-017) |
| ACT-003-01 | SCR-003 | submit | email valid | POST forgot-password | Thông báo thành công; 429 → báo quá nhiều request |
| ACT-004-01 | SCR-004 | submit | token hợp lệ | POST reset-password | Sau 2 giây → SCR-001 |
| ACT-017-01 | SCR-017 | mount | — | Đọc `?token`, xóa khỏi URL, POST /api/auth/verify-email | Hiển thị success / error |
| ACT-017-02 | SCR-017 | click linkResendVerification | trạng thái error | navigate | SCR-018 |
| ACT-017-03 | SCR-017 | click linkLogin | — | navigate | SCR-001 |
| ACT-018-01 | SCR-018 | submit | email nhập | POST /api/auth/resend-verification | Toast message (luôn thành công nếu hợp lệ); 429 → báo quá nhiều request |
| ACT-018-02 | SCR-018 | click linkLogin | — | navigate | SCR-001 |
| ACT-019-01 | SCR-019 | mount | backend vừa redirect về | `authStore.hydrate()` → POST /api/auth/refresh (cookie) | Thành công → /home; thất bại → `/login?error=googleLogin.invalid` |

Guard: `meta.guest` (SCR-001–004, SCR-018) — user đã auth redirect `/home`; SCR-017 và SCR-019 không có `meta.guest` ([BD05](../BD05-screen-transition.md)).
