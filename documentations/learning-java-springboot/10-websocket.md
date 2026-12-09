# 10. WebSocket và STOMP: đẩy thông báo realtime

> File tham chiếu (thư mục [`notification/websocket/`](../../backend/src/main/java/com/forum/notification/websocket/)):
> [`WebSocketConfig.java`](../../backend/src/main/java/com/forum/notification/websocket/WebSocketConfig.java),
> [`JwtChannelInterceptor.java`](../../backend/src/main/java/com/forum/notification/websocket/JwtChannelInterceptor.java),
> [`StompSessions.java`](../../backend/src/main/java/com/forum/notification/websocket/StompSessions.java),
> [`NotificationService.java`](../../backend/src/main/java/com/forum/notification/NotificationService.java)
> và phía trình duyệt [`wsClient.js`](../../frontend/src/shared/api/wsClient.js)

**Sau bài này bạn sẽ:**

1. Phân biệt HTTP request/response với WebSocket và biết khi nào cần WebSocket.
2. Hiểu STOMP (giao thức tin nhắn chạy trên WebSocket), broker, destination, user destination.
3. Tự xác thực kết nối WebSocket bằng JWT và chặn subscribe sai chỗ.
4. Biết các tấn công phổ biến (Cross-Site WebSocket Hijacking, nghe lén broker, session sống sau khi bị ban) và cách dự án xử lý.

---

## 10.1. Vấn đề: server cần chủ động nói trước

HTTP chỉ chạy một chiều: client hỏi, server trả lời. Khi ai đó trả lời bình luận của bạn, server muốn báo ngay, nhưng không có request nào để trả lời.

| Cách | Ý tưởng | Nhược điểm |
|---|---|---|
| **Polling** | Client hỏi mỗi 5 giây "có gì mới không?" | Lãng phí request, vẫn trễ |
| **Long polling** | Server giữ request mở đến khi có tin | Phức tạp, tốn kết nối |
| **Server-Sent Events** | Server đẩy một chiều qua HTTP | Chỉ một chiều |
| **WebSocket** | Một kết nối TCP **song công** (hai chiều) kéo dài | Phải tự lo xác thực, mở rộng, ngắt kết nối |

**WebSocket** bắt đầu bằng một request HTTP đặc biệt (`Upgrade: websocket`, gọi là *handshake*); nếu server đồng ý, kết nối "nâng cấp" thành kênh hai chiều. Từ đó hai bên gửi *frame* bất cứ lúc nào, không còn header HTTP mỗi lần.

WebSocket chỉ cho bạn **cái ống**. Nó không nói "tin này gửi cho ai", "đăng ký nhận chủ đề nào". Phần đó cần một giao thức ứng dụng ở trên: ở đây là **STOMP**.

---

## 10.2. STOMP: giao thức tin nhắn đơn giản

STOMP (Simple Text Oriented Messaging Protocol) giống HTTP ở chỗ là văn bản gồm *command* + *header* + *body*. Các command quan trọng:

| Command | Hướng | Ý nghĩa |
|---|---|---|
| `CONNECT` | client -> server | Mở phiên STOMP, mang header (ví dụ `Authorization`) |
| `SUBSCRIBE` | client -> server | "Cho tôi nhận mọi tin gửi tới destination này" |
| `SEND` | client -> server | Gửi tin tới một destination (thường `/app/...`) |
| `MESSAGE` | server -> client | Tin đẩy tới subscriber |
| `DISCONNECT` | client -> server | Đóng phiên |

Ví dụ khung `CONNECT` (rút gọn):

```
CONNECT
Authorization:Bearer eyJhbGciOi...
accept-version:1.2
heart-beat:10000,10000

^@
```

### Destination và broker

*Destination* là một chuỗi giống đường dẫn (`/topic/news`, `/queue/notifications`). Một thành phần gọi là **message broker** nhận tin và chuyển cho mọi subscriber của destination đó. Spring có sẵn **Simple Broker** (trong bộ nhớ, đủ cho một instance) và có thể thay bằng RabbitMQ/ActiveMQ qua *broker relay* khi cần nhiều instance.

Cấu hình của dự án ([`WebSocketConfig`](../../backend/src/main/java/com/forum/notification/websocket/WebSocketConfig.java)):

```java
@Override
public void registerStompEndpoints(StompEndpointRegistry registry) {
    registry.addEndpoint("/ws")
        .setAllowedOriginPatterns(appProperties.cors().allowedOrigins().toArray(String[]::new));
}

@Override
public void configureMessageBroker(MessageBrokerRegistry registry) {
    registry.enableSimpleBroker("/topic", "/queue");
    registry.setApplicationDestinationPrefixes("/app");
    registry.setUserDestinationPrefix("/user");
}
```

- **Endpoint `/ws`**: URL thực hiện handshake. Không dùng SockJS (`.withSockJS()` đã bỏ): mọi trình duyệt hiện nay hỗ trợ WebSocket gốc, SockJS chỉ còn là gánh nặng và một lớp bề mặt tấn công thừa. Client dùng `brokerURL: 'ws://...'`.
- **`/app`**: tiền tố cho tin client gửi vào *controller* (`@MessageMapping`). Dự án không nhận tin từ client, nên không có handler nào (và còn bị chặn, xem 10.4).
- **`/topic`, `/queue`**: destination của broker. Quy ước: `/topic` là phát cho nhiều người, `/queue` là gửi cho một người.
- **`/user`**: tiền tố **user destination**, xem dưới đây.

### User destination: gửi riêng cho một người

Nếu ai cũng subscribe `/queue/notifications` thì tin của Alice tới Bob. Spring giải quyết bằng *user destination*:

```
Server:   messagingTemplate.convertAndSendToUser("alice", "/queue/notifications", dto)
Client:   subscribe('/user/queue/notifications')
```

Spring dịch `/user/queue/notifications` thành destination riêng theo phiên (`/queue/notifications-user<sessionId>`) dựa trên **Principal** của kết nối. Tin gửi cho `alice` chỉ tới các phiên có Principal là `alice`. Điều kiện: kết nối phải có Principal, tức là **phải được xác thực** (10.3).

Trong dự án, [`NotificationService`](../../backend/src/main/java/com/forum/notification/NotificationService.java) đẩy sau khi transaction commit:

```java
messagingTemplate.convertAndSendToUser(username, USER_QUEUE, dto);   // USER_QUEUE = "/queue/notifications"
```

"Sau commit" quan trọng: nếu đẩy trước commit rồi transaction rollback, người dùng nhận thông báo về thứ không tồn tại.

---

## 10.3. Xác thực WebSocket: vì sao khó hơn REST

REST: mỗi request có header `Authorization`. WebSocket: chỉ **một** handshake lúc đầu, và API `WebSocket` của trình duyệt **không cho tự đặt header** cho handshake. Tài liệu Spring Framework nêu rõ: RFC 6455 không quy định cách xác thực trong handshake; trình duyệt chỉ có thể dùng cookie hoặc header chuẩn.

Các lựa chọn:

| Cách | Vấn đề |
|---|---|
| Token trong query string `/ws?token=...` | Token nằm trong URL, vào access log, history, Referer. **Tránh.** |
| Cookie session | Tự gửi theo handshake, nhưng dính **CSWSH** (10.5) |
| **Token trong header của frame `CONNECT` (STOMP)** | Không nằm trong URL; ta kiểm bằng `ChannelInterceptor`. **Dự án dùng cách này.** |

Phía trình duyệt ([`wsClient.js`](../../frontend/src/shared/api/wsClient.js)):

```js
client = new Client({
  brokerURL: brokerUrl(),
  connectHeaders: {
    Authorization: `Bearer ${token}`,
  },
  reconnectDelay: 5000,
  ...
  onConnect: () => {
    client.subscribe('/user/queue/notifications', (message) => { ... })
  },
})
client.activate()
```

Phía server, `JwtChannelInterceptor` đứng trên **kênh nhận của client** (`clientInboundChannel`) và xem mọi frame trước khi Spring xử lý:

```java
@Override
public void configureClientInboundChannel(ChannelRegistration registration) {
    registration.interceptors(jwtChannelInterceptor);
}
```

[`JwtChannelInterceptor.preSend`](../../backend/src/main/java/com/forum/notification/websocket/JwtChannelInterceptor.java):

```java
StompCommand command = accessor.getCommand();
if (command == StompCommand.CONNECT) {
    authenticateConnect(accessor);
    return message;
}
if (command == StompCommand.SUBSCRIBE) {
    authorizeSubscribe(accessor);
    return message;
}
if (command == StompCommand.SEND) {
    throw new IllegalArgumentException("STOMP SEND is not allowed");
}
return message;
```

Ba quy tắc, mỗi quy tắc một lỗi phòng ngừa:

**1. `CONNECT`: không có/sai JWT -> ném lỗi, kết nối bị từ chối.** Dự án làm đúng như bên REST: kiểm chữ ký/`iss`/`aud`/`exp`, tra user, yêu cầu user chưa bị xóa và `tokenVersion` khớp (user bị xóa, bị disable hoặc đổi mật khẩu đều làm tăng `tokenVersion` nên token cũ không connect được; sau khi đăng nhập lại, user chỉ bị disable vẫn connect được vì tài khoản chỉ bị chặn ghi). Sau đó gắn danh tính:

```java
UsernamePasswordAuthenticationToken authentication =
    new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
accessor.setUser(authentication);
stompSessions.bind(accessor.getSessionId(), userId);
```

`accessor.setUser(...)` là cách Spring ghi nhớ Principal cho mọi frame sau trong cùng phiên; nhờ đó `convertAndSendToUser` tìm đúng người.

**2. `SUBSCRIBE`: chỉ cho phép đúng một destination.**

```java
if (accessor.getUser() == null) {
    throw new IllegalArgumentException("Unauthenticated SUBSCRIBE");
}
String destination = accessor.getDestination();
if (!INBOX_USER_DESTINATION.equals(destination)) {   // "/user/queue/notifications"
    // Block direct /queue/** and /topic/** (cross-user Simple Broker leak)
    throw new IllegalArgumentException("Subscribing to destination is not allowed");
}
```

Đây là lỗ hổng rất hay gặp: **Simple Broker không biết ai được xem cái gì**. Nếu client được `SUBSCRIBE /queue/notifications` (không có `/user`), nó nhận tin chung của mọi người. Whitelist đúng một destination là cách dễ nhất.

**3. `SEND`: cấm hẳn.** Server chỉ đẩy xuống; client không có lý do gửi lên. Không nhận input -> không có bề mặt tấn công (không phải lo giới hạn kích thước message, rate limit, validate, `@MessageMapping`).

> Nguyên tắc: **mặc định từ chối, chỉ mở những gì cần**. Chú ý ở dự án này, endpoint `/ws/**` được `permitAll()` ở tầng HTTP trong `SecurityConfig` (vì handshake không có token); việc xác thực thật sự diễn ra ở frame `CONNECT`. Hậu quả: **quên kiểm tra ở interceptor = ai cũng vào được**, nên interceptor có test riêng (10.7).

### Lưu ý về thời hạn token

Access token chỉ sống 15 phút (bài [09](09-spring-security-jwt.md)), nhưng kết nối WebSocket có thể sống hàng giờ. Token chỉ được kiểm lúc `CONNECT`. Hai việc cần nhớ:

- Client dựng kết nối mới mỗi khi access token đổi: [`useInboxSocket`](../../frontend/src/features/notifications/useInboxSocket.js) `watch` trên `authStore.token`, có token mới thì `connectInboxSocket(token, ...)` (nó gọi `disconnectInboxSocket()` rồi kết nối lại). Khi logout (`token` rỗng) thì ngắt kết nối.
- Token cũ trong header `connectHeaders` sẽ **lỗi thời** nếu thư viện tự reconnect sau khi mất mạng (`reconnectDelay`). Vì vậy bài học: kết nối lại phải dùng token **mới nhất**, và khi server từ chối thì để luồng refresh của app xử lý.

---

## 10.4. Ngắt phiên khi người dùng bị ban/đăng xuất

Chỉ kiểm lúc `CONNECT` thì chưa đủ: user bị ban lúc 10:00, nhưng socket mở từ 09:55 vẫn nhận thông báo đến khi đứt. Dự án đóng socket ngay khi phiên bị thu hồi, bằng hai mảnh ghép:

**Mảnh 1: biết socket nào thuộc user nào.** [`StompSessions`](../../backend/src/main/java/com/forum/notification/websocket/StompSessions.java) giữ hai bảng (`ConcurrentHashMap`):

```java
private final Map<String, WebSocketSession> transports = new ConcurrentHashMap<>();
private final Map<String, Long> userBySession = new ConcurrentHashMap<>();
```

`WebSocketConfig` đăng ký một `WebSocketHandlerDecorator` để biết lúc socket mở/đóng (`stompSessions.opened(session)` / `closed(sessionId)`); khi `CONNECT` hợp lệ, interceptor gọi `bind(sessionId, userId)`.

**Mảnh 2: lắng nghe sự kiện thu hồi.** Module `auth` publish `UserSessionsEnded(userId)` mỗi khi logout, đổi/reset mật khẩu, hoặc ban (xem `SessionService`, bài 09). `StompSessions` bắt sự kiện đó:

```java
@TransactionalEventListener(fallbackExecution = true)
void onSessionsEnded(UserSessionsEnded event) {
    userBySession.forEach((sessionId, userId) -> {
        if (userId.equals(event.userId())) {
            close(sessionId);
        }
    });
}

private void close(String sessionId) {
    WebSocketSession session = transports.get(sessionId);
    ...
    session.close(CloseStatus.POLICY_VIOLATION.withReason("session ended"));
}
```

- `@TransactionalEventListener` chạy **sau khi transaction commit** (chỉ đóng socket khi việc thu hồi đã chắc chắn lưu). `fallbackExecution = true` để vẫn chạy nếu sự kiện được publish ngoài transaction.
- Dùng `ApplicationEvent` thay vì để `auth` gọi trực tiếp `StompSessions`: package `auth` không phụ thuộc `notification`; test ArchUnit ở bài [11](11-testing.md) giữ quy tắc tránh vòng phụ thuộc giữa các feature.
- Hạn chế: bảng nằm **trong bộ nhớ một instance**. Nếu chạy nhiều backend phía sau load balancer, sự kiện chỉ đóng được socket nằm trên instance đã xử lý yêu cầu logout. Mở rộng cần broker chung (Redis pub/sub, Kafka...). Một cách giảm nhẹ: access token 15 phút và `tokenVersion` chặn kết nối lại.

Client bị đóng sẽ tự thử kết nối lại (`reconnectDelay: 5000`); nếu vẫn được phép (ví dụ chỉ logout một tab) thì kết nối lại bằng token mới.

---

## 10.5. Tấn công hay gặp và cách phòng

| Tấn công | Mô tả | Phòng thủ trong dự án / khuyến nghị |
|---|---|---|
| **Cross-Site WebSocket Hijacking (CSWSH)** | Trang `evil.com` mở WebSocket tới `forum.com`; trình duyệt tự gửi **cookie** theo handshake, kết nối chạy với quyền nạn nhân | Kiểm `Origin` của handshake theo danh sách cho phép (`setAllowedOriginPatterns`); **không dựa vào cookie** để xác thực WebSocket (dùng token ở `CONNECT`) |
| **Nghe lén broker** | Subscribe `/queue/...` hay `/topic/...` để đọc tin người khác | Whitelist destination trong interceptor; chỉ dùng `/user/**` cho dữ liệu riêng |
| **Gửi tin giả** | `SEND` tới `/app/...` để kích hoạt handler | Cấm `SEND` |
| **Session sống sau khi bị ban** | Socket đã mở không bị ảnh hưởng | `StompSessions` đóng theo sự kiện `UserSessionsEnded` |
| **Token trong URL** | Lộ qua log/history | Token trong header của `CONNECT` |
| **Nghe lén đường truyền** | `ws://` không mã hoá | Dùng `wss://` ở môi trường thật (TLS ở nginx/ingress) |
| **Flood / DoS** | Mở hàng ngàn kết nối, gửi tin cực lớn | Giới hạn kích thước message, rate limit (OWASP gợi ý đặt trần vài chục KB mỗi message); ở dự án client không gửi được gì (`SEND` bị chặn) |

OWASP WebSocket Security Cheat Sheet nhấn mạnh đúng các điểm: kiểm `Origin` theo allowlist (không wildcard), tự xác thực vì WebSocket không có cơ chế sẵn, đóng kết nối khi phiên hết hạn hoặc logout, `wss://`, giới hạn kích thước message.

**Origin ở đâu ra?** `setAllowedOriginPatterns(appProperties.cors().allowedOrigins())` dùng chung danh sách `CORS_ALLOWED_ORIGINS`. Khi chạy Docker mọi thứ cùng origin `http://localhost:8888`, nginx chuyển `/ws` về backend với `Upgrade`/`Connection` ([`nginx.conf`](../../docker/nginx/nginx.conf): `proxy_read_timeout 3600s` để kết nối không bị cắt sớm).

---

## 10.6. Phía client: kết nối, đăng ký, đẩy vào store

Luồng ở frontend (xem bài Vue cho chi tiết):

```
auth store có token
   -> useInboxSocket (watch token) -> connectInboxSocket(token)
        CONNECT (Authorization: Bearer ...)  ->  server xác thực
        subscribe('/user/queue/notifications')
   <- MESSAGE {id, kind, message, ...}
        -> inboxStore.prependFromSocket(payload)   (cập nhật store Pinia)
```

WebSocket chỉ là **kênh đẩy sự kiện vào store**; dữ liệu đầy đủ vẫn lấy qua REST (`fetchUnreadCount` ngay khi `onConnected`). Hai lý do: tin bị bỏ lỡ khi mất mạng thì WebSocket không phát lại; và REST là nguồn sự thật. STOMP gốc không bảo đảm giao tin: nếu cần "đã nhận chưa", phải thiết kế riêng.

Heartbeat (`heartbeatIncoming/Outgoing: 10000`) giúp hai phía phát hiện kết nối chết (proxy/NAT hay âm thầm cắt kết nối rảnh).

---

## 10.7. Test

[`JwtChannelInterceptorTest`](../../backend/src/test/java/com/forum/notification/websocket/JwtChannelInterceptorTest.java) là test đơn vị thuần (không khởi động Spring): dựng frame `CONNECT` bằng `StompHeaderAccessor`, `mock` repository, kiểm hai ca:

- user đã bị xóa (`isDeleted()`) -> `IllegalArgumentException` (user chỉ disabled vẫn kết nối được), và `sessions.bind` **không** được gọi;
- `tokenVersion` lệch (token cũ trước khi đổi mật khẩu) -> từ chối.

[`StompSessionsTest`](../../backend/src/test/java/com/forum/notification/websocket/StompSessionsTest.java) kiểm: sự kiện chỉ đóng socket của đúng user; socket đã đóng thì bị quên; socket chưa xác thực không bị chạm.

Chưa có test end-to-end bằng STOMP client thật (kết nối thật vào cổng chạy thử). Đó là hạn chế hiện tại và là một bài tập hay (10.8, bài 4).

---

## 10.8. Bài tập

**Bài 1 (dự đoán).** Nếu xoá hẳn đoạn kiểm tra `destination` trong `authorizeSubscribe`, user Mallory (đã đăng nhập hợp lệ) làm gì để đọc thông báo của Alice? Ghi destination cụ thể.

**Bài 2 (tìm lỗi).** Một đồng nghiệp đề xuất đặt token vào `ws://host/ws?token=<jwt>` "cho dễ". Liệt kê ít nhất ba nơi token có thể lộ.

**Bài 3 (thiết kế).** Admin muốn gửi thông báo hệ thống cho **tất cả** người dùng. Chọn destination nào (`/topic/...`)? Ai được `SUBSCRIBE`? Sửa `authorizeSubscribe` thế nào để vẫn an toàn?

**Bài 4 (kiểm thử).** Viết test tích hợp (bằng `WebSocketStompClient` của Spring, trên cổng ngẫu nhiên `@SpringBootTest(webEnvironment = RANDOM_PORT)`, kế thừa `IntegrationTestBase` ở bài [11](11-testing.md)) chứng minh: (a) không token -> kết nối lỗi; (b) có token, user bị ban sau khi kết nối -> socket bị đóng.

**Bài 5 (mở rộng).** Với hai instance backend, `StompSessions` còn đóng đúng socket không? Nêu hai hướng sửa (gợi ý: publish `UserSessionsEnded` lên Kafka/Redis pub/sub; hoặc broker relay).

<details>
<summary>Gợi ý đáp án</summary>

- Bài 1: `SUBSCRIBE /queue/notifications` hoặc `/topic/...` hoặc đoán `/queue/notifications-user<sessionId>`; Simple Broker không phân biệt chủ sở hữu.
- Bài 2: access log của nginx/backend, lịch sử trình duyệt, header Referer khi trang chuyển hướng, công cụ giám sát/proxy, ảnh chụp màn hình khi hỗ trợ.
- Bài 3: `/topic/announcements`; mọi user đã `CONNECT` hợp lệ được subscribe; thêm vào whitelist **đúng một** destination thứ hai, vẫn chặn phần còn lại. Chỉ server (qua `SimpMessagingTemplate`) mới gửi được vào topic (vì `SEND` bị cấm).
- Bài 5: không; sự kiện chỉ chạy trong JVM xử lý. Cần kênh chia sẻ giữa các instance.
</details>

---

## 10.9. Liên hệ dự án

| Mục | File |
|---|---|
| Cấu hình endpoint và broker | [`WebSocketConfig`](../../backend/src/main/java/com/forum/notification/websocket/WebSocketConfig.java) |
| Xác thực `CONNECT`, whitelist `SUBSCRIBE`, cấm `SEND` | [`JwtChannelInterceptor`](../../backend/src/main/java/com/forum/notification/websocket/JwtChannelInterceptor.java) |
| Đóng socket khi thu hồi phiên | [`StompSessions`](../../backend/src/main/java/com/forum/notification/websocket/StompSessions.java), [`UserSessionsEnded`](../../backend/src/main/java/com/forum/shared/event/UserSessionsEnded.java) |
| Đẩy thông báo sau commit | [`NotificationService`](../../backend/src/main/java/com/forum/notification/NotificationService.java) |
| Nguồn thông báo | [`NotificationEventListener`](../../backend/src/main/java/com/forum/notification/NotificationEventListener.java) (nhận sự kiện từ Kafka, bài [12](12-kafka-events.md)) |
| Client | [`wsClient.js`](../../frontend/src/shared/api/wsClient.js), [`useInboxSocket.js`](../../frontend/src/features/notifications/useInboxSocket.js) |
| Proxy | [`docker/nginx/nginx.conf`](../../docker/nginx/nginx.conf) (`location /ws`) |

Luồng thông báo trọn vẹn: người dùng bình luận -> `CommentService` ghi sự kiện vào outbox cùng transaction -> relay gửi Kafka -> `NotificationEventListener` -> `NotificationService` lưu DB và đẩy `/user/queue/notifications` sau commit -> trình duyệt nhận qua STOMP.

## Nguồn tham khảo

- Spring Framework Reference, WebSocket Messaging (STOMP): https://docs.spring.io/spring-framework/reference/web/websocket/stomp.html (mục "Authentication" và "Token Authentication")
- Spring Security Reference, WebSocket Security (`@EnableWebSocketSecurity`, `AuthorizationManager<Message<?>>`): https://docs.spring.io/spring-security/reference/servlet/integrations/websocket.html. Dự án không dùng cấu hình này mà tự kiểm bằng `ChannelInterceptor`; đây là phương án khai báo thay thế, đáng thử ở bài tập mở rộng.
- STOMP 1.2 specification: https://stomp.github.io/stomp-specification-1.2.html
- RFC 6455, The WebSocket Protocol: https://datatracker.ietf.org/doc/html/rfc6455
- OWASP WebSocket Security Cheat Sheet: https://cheatsheetseries.owasp.org/cheatsheets/WebSocket_Security_Cheat_Sheet.html
