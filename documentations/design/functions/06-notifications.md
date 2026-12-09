# [Module 06] Notifications

| Mục | Nội dung |
|-----|----------|
| Module | 06-notifications |
| Phiên bản | 2.0 |
| Ngày | 2026-12-08 |
| Trace | F-NOT-01…03; API-NOT-01…04; WebSocket `/ws` |
| Code | `backend/src/main/java/com/forum/notification/` (+ `websocket/`); `frontend/src/features/notifications/`, `frontend/src/shared/api/wsClient.js` |

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới (6 file BD03/04/06/07 + DD) |
| 2.0 | 2026-12-08 | Gộp thành một file; WebSocket STOMP native (không SockJS); consumer nhận event từ outbox, retry + DLT; `StompSessions` đóng socket khi phiên bị thu hồi; `useInboxSocket` |

---

## 1. Chức năng (BD03)

| ID | Mô tả |
|----|--------|
| F-NOT-01 | Inbox REST: list (phân trang), unread-count (cache Redis `unreadCount` TTL 2h), mark read, mark all read — bỏ qua thông báo của thread đã `DELETED` |
| F-NOT-02 | Tạo khi comment mới (Kafka topic `forum.comment-events`, action CREATED, group `notification-group`); không tự thông báo cho chính mình |
| F-NOT-03 | STOMP push `/user/queue/notifications` (sau commit) |

Kind enum: `NotificationKind` — `THREAD_COMMENT` (comment cấp 1 → chủ thread), `COMMENT_REPLY` (reply → tác giả comment cha; chủ thread không nhận thêm), `ENABLE_REQUEST` (user bị admin disable xin gỡ → admin ở `users.disabled_by`; không có thread; frontend dẫn tới `/admin/users?keyword=username`). Bảng `notifications` (V9): `kind` là varchar, `thread_id` nullable.

Giao event ở mức at-least-once ([BD13](../integration/BD13-batch-design.md)), nên `createIfNotSelf` tự khử trùng: không tạo nếu đã có thông báo cùng người nhận + loại + `comment_id` (giao lặp), và không tạo nếu đang có thông báo **chưa đọc** cùng người nhận + loại + actor + thread (nhiều comment liên tiếp chỉ ra một thông báo; đọc rồi thì comment sau tạo mới). `ENABLE_REQUEST` (không có thread) không bị gộp. Thông báo reply/chủ thread không gửi khi thread `PRIVATE` mà người nhận không phải chủ thread hay staff.

## 2. Màn hình (BD04)

Không có route riêng — **inbox dropdown** trên header của `DefaultLayout` (component `features/notifications/components/NotificationBell.vue`). Hiển thị unread badge (>99 → "99+"), list `Notification` (message, threadTitle, thời gian; item chưa đọc được tô nền), nút "Mark all read" (chỉ hiện khi có unread), mark read on click.

SCR tham chiếu: embedded trên mọi màn hình dùng `DefaultLayout` — SCR-005, SCR-010, SCR-011, SCR-012, SCR-013–015 (`SettingsLayout` lồng trong `DefaultLayout`), SCR-006–009 (`AdminLayout` lồng trong `DefaultLayout`).

## 3. I/O màn hình (BD06)

| Item | In/Out | Ghi chú |
|------|--------|---------|
| message, threadTitle, createdAt | Out | hiển thị |
| id, kind, actor | Out | actor = public user info |
| threadId, commentId | Out | navigation (`/thread/{threadId}`) |
| read | In/Out | PATCH read |
| unreadCount | Out | GET unread-count |
| updated | Out | POST read-all (số bản ghi đã cập nhật) |

`NotificationResponse`: id, kind, message, threadId, threadTitle, commentId, read, createdAt, actor.

## 4. Action màn hình (BD07)

| Action | API / WS |
|--------|----------|
| Open inbox (click bell) | GET /api/notifications?page=0&size=10, sau đó GET unread-count |
| Mark one read (click item chưa đọc) | PATCH /api/notifications/{id}/read → GET unread-count → navigate `/thread/{threadId}` |
| Mark all | POST /api/notifications/read-all |
| Live update | STOMP subscribe `/user/queue/notifications` (`useInboxSocket` kết nối khi có access token trong `DefaultLayout`; khi connected → GET unread-count) |
| Click ngoài dropdown | đóng dropdown |

Store: `inbox` Pinia (`useInboxStore`). Lỗi: 401 nếu chưa đăng nhập; 404 khi mark read thông báo không tồn tại / không phải của mình; lỗi hiển thị toast.

## 5. Detail design — Backend

| Class | Vai trò |
|-------|---------|
| `NotificationController` | REST `/api/notifications` (list, unread-count, `{id}/read`, `read-all`), `isAuthenticated()` |
| `NotificationService` | `notifyForNewComment`, `getNotifications`, `unreadCount` (`@Cacheable`), `markRead`, `markAllRead` (`@CacheEvict`) |
| `NotificationEventListener` | `@KafkaListener` `forum.comment-events`, group `notification-group`; chỉ xử lý `CREATED` |
| `WebSocketConfig` | endpoint `/ws` (STOMP native, không SockJS; origin theo `app.cors.allowed-origins`), simple broker `/topic`, `/queue`, user prefix `/user`, app prefix `/app` |
| `JwtChannelInterceptor` | STOMP CONNECT: xác thực access JWT (chữ ký, hạn, `iss`/`aud`, user còn `enabled`, `tv` khớp `token_version`) từ header `Authorization`; chỉ cho SUBSCRIBE `/user/queue/notifications`; chặn SEND |
| `StompSessions` | map WebSocket ↔ user; lắng nghe `UserSessionsEnded` (logout, đổi/reset mật khẩu, khóa user) để đóng socket của user đó; client tự kết nối lại bằng access token mới nếu còn quyền |
| `SimpMessagingTemplate` | `convertAndSendToUser(username, "/queue/notifications", dto)` |

Flow: `CommentEvent CREATED` (ghi outbox cùng transaction, `OutboxRelay` gửi Kafka) → `NotificationEventListener.onCommentEvent` → `notifyForNewComment(commentId)` → reply: notify tác giả comment cha (`COMMENT_REPLY`); comment cấp 1: notify chủ thread (`THREAD_COMMENT`); bỏ qua nếu recipient = actor → save `notifications` → sau commit: evict cache `unreadCount` + push STOMP. Lỗi consumer: retry 3 lần cách 1 giây rồi `forum.comment-events.DLT`.

REST: `getNotifications` và `unreadCount` (`@Cacheable("unreadCount")`, key recipientId, TTL 2h) và `markAllRead` chỉ tính thông báo có thread status ≠ DELETED; `markRead`, `markAllRead` `@CacheEvict unreadCount`. `markRead` không tìm thấy theo (id, recipient) → `ResourceNotFoundException` (404).

Index DB: `idx_inbox_recipient_read_created` (recipient_id, is_read, created_at).

```mermaid
sequenceDiagram
    participant K as Kafka
    participant L as NotificationEventListener
    participant S as NotificationService
    participant DB as MySQL
    participant WS as SimpMessagingTemplate
    K->>L: CommentEvent (CREATED)
    L->>S: notifyForNewComment(commentId)
    S->>DB: CommentRepository.findById
    S->>DB: NotificationRepository.save
    S->>WS: afterCommit: evict unreadCount + convertAndSendToUser
```

## 6. Detail design — Frontend

`shared/api/wsClient.js` (`connectInboxSocket` / `disconnectInboxSocket`): `@stomp/stompjs` với WebSocket native, `brokerURL` từ `VITE_WS_URL` (mặc định `/ws`, đổi sang `ws(s)://`), header `Authorization: Bearer <token>`, reconnect 5s, heartbeat 10s, subscribe `/user/queue/notifications`. Composable `useInboxSocket` (`features/notifications/useInboxSocket.js`, gọi một lần trong `DefaultLayout`) theo dõi `authStore.token`: có token → kết nối (kết nối lại mỗi khi access token được làm mới), mất token → ngắt; ngắt khi layout unmount. Khi logout, `clearSession()` reset mọi store (kể cả `inbox`) qua `resetAllStores`.

Store `inbox` (`features/notifications/store.js`): `prependFromSocket` khi có message (bỏ trùng id, tăng unreadCount); sync unread-count khi socket connected, sau khi mở inbox và sau mark read (không poll định kỳ). REST qua `features/notifications/api.js` (`notificationService`).

Doc: [api/notifications.md](../../api/notifications.md).
