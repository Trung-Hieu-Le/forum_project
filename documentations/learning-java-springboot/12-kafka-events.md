# 12. Kafka và sự kiện: outbox, retry, DLT, idempotency

> File tham chiếu:
> [`shared/event/`](../../backend/src/main/java/com/forum/shared/event/) (`EventPublisher`, `OutboxEvent`, `OutboxRelay`, `CommentEvent`, `ThreadEvent`),
> [`KafkaConfig.java`](../../backend/src/main/java/com/forum/shared/config/KafkaConfig.java),
> [`NotificationEventListener.java`](../../backend/src/main/java/com/forum/notification/NotificationEventListener.java),
> [`SearchIndexListener.java`](../../backend/src/main/java/com/forum/search/SearchIndexListener.java),
> cấu hình `spring.kafka` trong [`application.yml`](../../backend/src/main/resources/application.yml)

**Sau bài này bạn sẽ:**

1. Hiểu Kafka là gì: topic, partition, offset, consumer group.
2. Hiểu vì sao "ghi DB rồi gửi Kafka" **không an toàn** và cách *Transactional Outbox* giải quyết.
3. Cấu hình serialize JSON bằng Jackson 3 (`JacksonJsonSerializer`).
4. Xử lý lỗi consumer: retry, dead-letter topic (DLT), và vì sao consumer phải **idempotent**.

---

## 12.1. Vì sao cần sự kiện

Khi user đăng bình luận, ngoài việc lưu bình luận, hệ thống còn phải: tạo thông báo cho chủ bài, đẩy thông báo qua WebSocket, cập nhật chỉ mục tìm kiếm. Nếu làm hết trong request:

- Request chậm (cộng dồn từng việc).
- Lỗi ở việc phụ (Elasticsearch sập) làm hỏng việc chính (đăng bình luận).
- Controller biết quá nhiều module (thông báo, tìm kiếm...): rối và dính chặt.

Giải pháp: request chỉ **lưu bình luận và phát một sự kiện** `CommentEvent(CREATED)`; ai quan tâm thì tự đăng ký xử lý. Module bình luận không cần biết có bao nhiêu người nghe.

Đánh đổi: hệ thống trở nên **nhất quán cuối cùng** (*eventual consistency*): bình luận có ngay, nhưng thông báo/chỉ mục cập nhật sau vài trăm ms đến vài giây, và có thể bị chậm hoặc lặp khi có sự cố.

---

## 12.2. Khái niệm Kafka

Apache Kafka là một **nhật ký (log) phân tán, chỉ ghi thêm**.

| Khái niệm | Ý nghĩa | Trong dự án |
|---|---|---|
| **Topic** | Một "kênh" tên gọi chứa các bản ghi theo thứ tự | `forum.thread-events`, `forum.comment-events` |
| **Record** | Một sự kiện: key + value (+ header) | `CommentEvent` dạng JSON, key là `commentId` |
| **Partition** | Topic được chia thành các phần; thứ tự **chỉ được đảm bảo trong một partition** | 3 partition mỗi topic |
| **Key** | Cùng key -> cùng partition -> cùng thứ tự | `String.valueOf(commentId)` |
| **Offset** | Số thứ tự của record trong partition; consumer nhớ đã đọc tới đâu | do Kafka quản lý |
| **Producer** | Bên gửi record | `OutboxRelay` qua `KafkaTemplate` |
| **Consumer / Consumer group** | Bên đọc. Trong một **group**, mỗi partition chỉ do một consumer đọc (chia tải). **Mỗi group đọc toàn bộ topic độc lập** | `notification-group`, `search-index-group` |

Hai điều quan trọng:

- Hai listener cùng nghe `forum.comment-events` nhưng ở **hai group khác nhau** (`notification-group` và `search-index-group`) nên **cả hai đều nhận mọi sự kiện**. Nếu cùng group thì chúng sẽ *chia nhau*, mỗi record chỉ một bên nhận.
- Kafka **không xoá** record khi đọc; consumer chỉ dịch offset. Record được giữ theo thời gian cấu hình. Vì vậy có thể "đọc lại từ đầu" (`auto-offset-reset: earliest` trong cấu hình).

### Bảo đảm giao tin

| Mức | Nghĩa | Hệ quả |
|---|---|---|
| At-most-once | Có thể mất, không bao giờ lặp | Không dùng cho việc quan trọng |
| **At-least-once** | Không mất, **có thể lặp** | Mặc định thực tế; consumer phải **idempotent** |
| Exactly-once | Đúng một lần | Chỉ trong phạm vi Kafka-to-Kafka (transactions), khó đạt khi có DB/HTTP bên ngoài |

Dự án dùng **at-least-once + consumer idempotent** (12.6).

---

## 12.3. Bài toán "dual write" và Transactional Outbox

Cách ngây thơ:

```java
commentRepository.save(comment);          // 1. ghi DB
kafka.send("forum.comment-events", event); // 2. gửi Kafka
```

Hai hệ thống khác nhau, **không có transaction chung**. Các kết cục xấu:

- DB commit rồi, bước 2 lỗi (Kafka tạm chết) -> bình luận có nhưng **không bao giờ có thông báo/chỉ mục**. Lỗi im lặng.
- Gửi Kafka trước, rồi DB rollback -> thông báo cho bình luận **không tồn tại**.
- Gửi Kafka trong transaction, chờ lâu -> giữ kết nối DB.

### Lời giải: ghi sự kiện vào **chính DB** trong cùng transaction

```
BEGIN
  INSERT comments ...
  INSERT outbox_events (topic, event_key, payload, status=PENDING)   <- cùng transaction
COMMIT                                  <- hoặc cả hai có, hoặc cả hai không

(tiến trình riêng) đọc outbox_events PENDING -> gửi Kafka -> đánh dấu SENT
```

Nhờ vậy "sự kiện tồn tại **khi và chỉ khi** thay đổi đã commit". Việc gửi Kafka có thể thất bại/chậm bao nhiêu cũng được: bản ghi vẫn nằm trong DB để thử lại. Đây là **Transactional Outbox**.

### Cài đặt trong dự án

**Bảng** ([`V3__outbox_events.sql`](../../backend/src/main/resources/db/migration/V3__outbox_events.sql)): `topic`, `event_key`, `event_type`, `payload` (JSON text), `status` (`PENDING/SENT/FAILED`), `attempts`, `next_attempt_at`, `sent_at`, `last_error`, và index `(status, next_attempt_at, id)`.

**Ghi sự kiện**: [`EventPublisher`](../../backend/src/main/java/com/forum/shared/event/EventPublisher.java):

```java
@Transactional(propagation = Propagation.MANDATORY)
public void publish(CommentEvent event) {
    store(topics.commentEvents(), String.valueOf(event.commentId()), event);
}

private void store(String topic, String key, Object event) {
    outbox.save(new OutboxEvent(topic, key, event.getClass().getSimpleName(), json.writeValueAsString(event)));
}
```

`Propagation.MANDATORY` là điểm tinh tế: method **bắt buộc** chạy trong một transaction đang có; nếu gọi ngoài transaction sẽ ném lỗi. Nó biến "quên bọc transaction" thành lỗi lớn ngay khi chạy thử, thay vì mất sự kiện âm thầm. (Test: `publishingWithoutATransactionIsRejected`.)

Nơi gọi, ví dụ trong `CommentService.createComment`: sau khi `save` bình luận, chỉ cần

```java
eventPublisher.publish(new CommentEvent(saved.getId(), EventAction.CREATED, userId));
```

Sự kiện là `record` bất biến chỉ mang **id**, không mang cả nội dung bình luận ([`CommentEvent`](../../backend/src/main/java/com/forum/shared/event/CommentEvent.java): `commentId`, `action`, `actorId`). Consumer đọc lại dữ liệu mới nhất từ DB theo id; sự kiện nhỏ và không bị lỗi thời.

**Chuyển sang Kafka**: [`OutboxRelay`](../../backend/src/main/java/com/forum/shared/event/OutboxRelay.java) chạy định kỳ mỗi giây (`@Scheduled`):

```java
@Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1000}")
@Transactional
public void relayDueEvents() {
    Instant now = Instant.now();
    List<OutboxEvent> due = outbox.lockDue(now, BATCH_SIZE);   // 50 bản ghi
    for (OutboxEvent event : due) {
        try {
            send(event);
            event.markSent();
        } catch (Exception e) {
            ...
            event.markFailed(e.toString(), MAX_ATTEMPTS, now);
        }
    }
}

private void send(OutboxEvent event) throws Exception {
    ...
    kafka.send(event.getTopic(), event.getEventKey(), payload).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
}
```

- **`.get(10, SECONDS)`**: chờ Kafka xác nhận (ack) rồi mới `markSent`. Nếu không chờ, ta có thể đánh dấu "đã gửi" cho thứ chưa thật sự gửi.
- **`lockDue` dùng `FOR UPDATE SKIP LOCKED`** ([`OutboxRepository`](../../backend/src/main/java/com/forum/shared/event/OutboxRepository.java)): nhiều bản backend chạy cùng lúc sẽ lấy **các dòng khác nhau** thay vì tranh nhau hoặc gửi trùng.
- **Retry có backoff mũ**: [`OutboxEvent.markFailed`](../../backend/src/main/java/com/forum/shared/event/OutboxEvent.java) tăng `attempts`, đặt `next_attempt_at = now + min(300, 2^attempts)` giây. Sau `MAX_ATTEMPTS = 10` lần thì `status = FAILED`: **giữ lại để điều tra, không bao giờ im lặng bỏ**.
- Dọn dẹp: mỗi đêm xoá bản ghi `SENT` cũ hơn 7 ngày.
- Có thể tắt relay bằng `app.outbox.enabled=false` (profile test dùng cách này).

Điều này đồng nghĩa: **việc gửi Kafka là at-least-once**. Ví dụ relay gửi xong, chưa kịp `markSent` thì tiến trình chết -> lần sau gửi lại. Người nhận phải chịu được bản trùng.

---

## 12.4. Serialize JSON với Jackson 3

Kafka chỉ truyền `byte[]`. Cấu hình ở `application.yml`:

```yaml
spring:
  kafka:
    producer:
      key-serializer: org.apache.kafka.common.serialization.StringSerializer
      value-serializer: org.springframework.kafka.support.serializer.JacksonJsonSerializer
    consumer:
      group-id: forum-consumer-group
      auto-offset-reset: earliest
      key-deserializer: org.apache.kafka.common.serialization.StringDeserializer
      # A record that cannot be parsed is dead-lettered instead of blocking the partition.
      value-deserializer: org.springframework.kafka.support.serializer.ErrorHandlingDeserializer
      properties:
        spring.deserializer.value.delegate.class: org.springframework.kafka.support.serializer.JacksonJsonDeserializer
        spring.json.trusted.packages: com.forum.shared.event
```

Điểm cần hiểu:

- **`JacksonJsonSerializer` / `JacksonJsonDeserializer`** là phiên bản dùng **Jackson 3** (`tools.jackson`) của Spring Kafka; thay cho `JsonSerializer`/`JsonDeserializer` (Jackson 2, nay đã deprecated). Tên lớp có chữ "JacksonJson", đừng viết nhầm theo ví dụ cũ trên mạng.
- Serializer mặc định thêm **header kiểu** (`__TypeId__` = tên lớp đầy đủ) vào record; consumer đọc header đó để biết deserialize thành `CommentEvent` hay `ThreadEvent`. Vì vậy `@KafkaListener` khai báo tham số `CommentEvent event` là đủ.
- **`trusted.packages`**: header kiểu là *dữ liệu từ bên ngoài*; nếu tin mù quáng, kẻ gửi có thể ép ứng dụng tạo đối tượng của lớp tuỳ ý (tấn công deserialization). Deserializer chỉ tạo lớp thuộc package được tin cậy: ở đây `com.forum.shared.event`. Mặc định chỉ `java.util`, `java.lang`. Lưu ý quy tắc này là **khớp đúng tên package**, không tự bao gồm package con.
- **`ErrorHandlingDeserializer`** bọc deserializer thật. Nếu không có nó, một record JSON hỏng làm consumer ném lỗi *ngay lúc đọc*, chưa tới listener, và **lặp vô hạn trên cùng record**: partition bị kẹt ("poison pill"). Có nó, lỗi được chuyển thành exception trong listener container để error handler xử lý (đưa vào DLT).

---

## 12.5. Consumer: `@KafkaListener`, retry và dead-letter

Listener của dự án rất ngắn ([`SearchIndexListener`](../../backend/src/main/java/com/forum/search/SearchIndexListener.java)):

```java
@KafkaListener(topics = "${app.kafka.topics.thread-events}", groupId = "search-index-group")
public void onThreadEvent(ThreadEvent event) {
    if (event.action().isUpsert()) {
        searchService.indexThread(event.threadId());
    } else {
        searchService.deleteThread(event.threadId());
    }
}
```

Quy tắc vàng: **không nuốt exception**. Khi `indexThread` ném lỗi, listener ném lại; container sẽ xử lý. Nếu bạn `try/catch` rồi log, Kafka tưởng thành công, **offset tiến lên và sự kiện mất vĩnh viễn**.

### `DefaultErrorHandler` + `DeadLetterPublishingRecoverer`

[`KafkaConfig`](../../backend/src/main/java/com/forum/shared/config/KafkaConfig.java):

```java
@Bean
public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, Object> template) {
    return new DefaultErrorHandler(new DeadLetterPublishingRecoverer(template,
            (record, ex) -> new TopicPartition(record.topic() + DEAD_LETTER_SUFFIX, record.partition())),
        new FixedBackOff(RETRY_INTERVAL_MS, RETRIES));   // 1000 ms, 3 lần
}
```

Spring Boot tự áp bean `CommonErrorHandler` này cho mọi listener. Khi listener ném lỗi:

1. Container **tua lại** offset và gọi lại listener sau 1 giây; lặp tối đa 3 lần thử lại (tổng cộng 4 lần gọi).
2. Hết lượt: `DeadLetterPublishingRecoverer` **gửi record sang một topic "thư chết" (Dead Letter Topic, DLT)** kèm header mô tả lỗi (exception, topic gốc, offset...) rồi bỏ qua record đó để partition chạy tiếp.

Ý nghĩa: lỗi *tạm thời* (ES khởi động lại) được retry; lỗi *vĩnh viễn* (dữ liệu hỏng) không chặn cả hàng đợi mà được **cô lập để người vận hành xem sau**, sửa, rồi phát lại.

Hạn chế của retry kiểu này (blocking retry): trong lúc chờ retry, **partition đó đứng yên** (các record sau phải chờ). Chấp nhận được với 1 giây x 3; muốn retry dài hơn (phút, giờ) thì dùng *retry topic* không chặn (`@RetryableTopic`) hoặc để outbox lo (12.3).

### Cạm bẫy: tên topic DLT

Spring Kafka 4.1 (tài liệu: "dead-letter record is sent to a topic named `<originalTopic>-dlt`") mặc định gửi vào `<topic>-dlt` **(chữ thường, dấu gạch ngang)**, cùng partition với record gốc, nên topic DLT phải có số partition >= topic gốc.

Nếu bạn khai báo bean `NewTopic` tên `<topic>.DLT` (dấu chấm) mà không nói cho recoverer biết, record lỗi sẽ rơi vào `<topic>-dlt`, một topic khác (broker tự tạo nếu cho phép, hoặc lỗi nếu cấm). Dự án đã gặp đúng lỗi này và sửa bằng cách chỉ định hàm chọn topic:

```java
new DefaultErrorHandler(
    new DeadLetterPublishingRecoverer(template,
        (record, ex) -> new TopicPartition(record.topic() + DEAD_LETTER_SUFFIX, record.partition())),
    new FixedBackOff(RETRY_INTERVAL_MS, RETRIES));   // DEAD_LETTER_SUFFIX = ".DLT"
```

Các bean `NewTopic` DLT cùng số partition với topic chính. Bài học: **tên topic được khai báo và tên topic được ghi phải do cùng một hằng số quyết định**; cách khác là đổi hậu tố bean sang `-dlt` cho khớp mặc định.

Một lưu ý nữa (theo tài liệu Spring Kafka): với record bị `ErrorHandlingDeserializer` bắt vì không parse được, `record.value()` là `byte[]` thô; template dùng `JacksonJsonSerializer` sẽ không gửi đúng byte thô đó. Cách khuyến nghị là template dành cho DLT dùng `DelegatingByTypeSerializer` (`byte[]` -> `ByteArraySerializer`, còn lại -> Jackson). Dự án chưa làm điều này và chưa có test cho nhánh đó.

Đây là bài học tổng quát: **mặc định của thư viện đổi theo phiên bản**; khi nâng cấp phải đọc *Change History* và kiểm chứng bằng test/lệnh thật (ví dụ `kafka-topics.sh --list`), không tin riêng comment trong code.

---

## 12.6. Idempotency: chịu được bản trùng

**Idempotent** = làm một lần hay nhiều lần cho cùng kết quả. At-least-once đòi hỏi mọi consumer idempotent, vì bản trùng đến từ nhiều nơi: relay gửi lại, retry của consumer, rebalance, phát lại từ DLT.

### Mẫu 1: ghi theo "khoá tự nhiên" (upsert): **search của dự án**

Chỉ mục ES dùng id xác định `"thread-{id}"`, `"comment-{id}"` ([`SearchDocument`](../../backend/src/main/java/com/forum/search/SearchDocument.java)). `searchDocumentRepository.save(...)` với cùng id là *ghi đè*; lặp 10 lần vẫn một tài liệu. Xoá cũng vậy: xoá thứ không còn tồn tại không lỗi. Thêm nữa, sự kiện chỉ mang `id` và consumer đọc **trạng thái mới nhất từ DB**, nên xử lý một sự kiện cũ muộn cũng ra kết quả đúng hiện tại.

### Mẫu 2: bảng "đã xử lý" hoặc ràng buộc duy nhất

Lưu id sự kiện/khoá nghiệp vụ đã xử lý và bỏ qua nếu đã có; hoặc đặt `UNIQUE` trên khoá nghiệp vụ để DB tự từ chối bản trùng.

### Điểm yếu thật còn lại trong dự án

[`NotificationService.notifyForNewComment`](../../backend/src/main/java/com/forum/notification/NotificationService.java) **không** idempotent: mỗi lần được gọi, nó `INSERT` một dòng `notifications` mới (bảng không có ràng buộc duy nhất theo `(comment_id, recipient_id, kind)`). Nếu `CommentEvent` bị giao lại, người dùng nhận **hai thông báo giống nhau**. Hãy xem đó là bài tập (12.9, bài 3). Đây chính là kiểu lỗi mà bài này muốn bạn tự phát hiện.

---

## 12.7. Tấn công và sự cố hay gặp

| Vấn đề | Triệu chứng | Phòng |
|---|---|---|
| Gửi Kafka ngoài outbox | Bình luận có nhưng không có thông báo/index | Luôn `EventPublisher.publish` trong transaction (`MANDATORY`) |
| Quên `.get()` / không chờ ack | Đánh dấu "đã gửi" khi chưa gửi | Chờ `send(...).get(timeout)` rồi mới `markSent` |
| Poison pill | Consumer kẹt lặp một record hỏng | `ErrorHandlingDeserializer` + DLT |
| Nuốt exception ở listener | Mất sự kiện im lặng | Để exception thoát khỏi listener |
| Deserialization gadget | Header `__TypeId__` ép tạo lớp lạ | `spring.json.trusted.packages` hẹp |
| Retry mãi | Partition đứng, lag tăng | Số lần retry hữu hạn + DLT |
| Consumer không idempotent | Thông báo/đơn hàng trùng | Upsert, ràng buộc duy nhất, bảng đã xử lý |
| Sự kiện chứa dữ liệu nhạy cảm | Lộ qua topic/log | Chỉ mang id, đọc dữ liệu từ nguồn khi cần |
| Thứ tự sai | Xử lý `UPDATED` trước `CREATED` | Cùng key -> cùng partition; consumer đọc trạng thái hiện tại thay vì tin thứ tự |

---

## 12.8. Kiểm thử

[`OutboxTest`](../../backend/src/test/java/com/forum/shared/event/OutboxTest.java) (MySQL thật qua Testcontainers, `KafkaTemplate` là mock) chứng minh cả cơ chế outbox:

| Test | Chứng minh |
|---|---|
| `eventIsStoredInTheCallersTransactionOrNotAtAll` | Rollback -> không có dòng outbox; commit -> có đúng một dòng `PENDING` |
| `publishingWithoutATransactionIsRejected` | `MANDATORY` hoạt động |
| `relaySendsDueEventsAndMarksThemSent` | Gửi đúng topic/key/payload, đánh dấu `SENT` |
| `failedSendIsRetriedLaterNotLost` | Gửi lỗi -> vẫn `PENDING`, `attempts=1`, `next_attempt_at` ở tương lai |
| `eventIsParkedAsFailedAfterTheLastAttempt` | Đủ 10 lần -> `FAILED` |

Trong `application-test.yml`: `spring.kafka.listener.auto-startup: false` và `app.outbox.enabled: false` nên các test khác không cần broker. Hiện chưa có test chạy listener và DLT với Kafka thật; đó là chỗ trống và là bài tập (12.9, bài 4).

---

## 12.9. Bài tập

**Bài 1 (suy luận).** Nếu `OutboxRelay` gửi xong Kafka nhưng tiến trình chết trước khi commit `markSent`, chuyện gì xảy ra khi khởi động lại? Consumer nào chịu được, consumer nào không?

**Bài 2 (so sánh).** Giải thích bằng ví dụ vì sao `@TransactionalEventListener(AFTER_COMMIT)` + `kafka.send` trực tiếp vẫn có thể mất sự kiện, trong khi outbox thì không.

**Bài 3 (sửa lỗi thật).** Làm `NotificationService.notifyForNewComment` idempotent. Gợi ý hai hướng: (a) thêm migration Flyway đặt `UNIQUE (comment_id, recipient_id, kind)` và bắt `DataIntegrityViolationException`; (b) kiểm tra tồn tại trước khi tạo. Hướng nào chống được hai consumer chạy song song? Viết test chứng minh.

**Bài 4 (kiểm chứng DLT).** Viết test (hoặc làm thủ công) làm `SearchIndexer.indexComment` ném lỗi, gửi một `CommentEvent` và xác minh record xuất hiện ở topic DLT. Bạn cần gì để biết đúng *tên* topic? (Xem 12.5.) Sửa `KafkaConfig` theo một trong hai cách.

**Bài 5 (thiết kế).** Thêm sự kiện `UserBanned`. Khai báo `record`, thêm vào `TYPES` của `OutboxRelay`, thêm `publish(...)` ở `EventPublisher`. Vì sao `TYPES` là danh sách tường minh thay vì `Class.forName` theo tên lưu trong DB?

<details>
<summary>Gợi ý đáp án</summary>

- Bài 1: relay gửi lại, consumer nhận bản trùng. Search (upsert) chịu được; thông báo hiện tại thì không.
- Bài 2: nếu app chết sau commit nhưng trước `kafka.send`, sự kiện mất vì không còn dấu vết nào; outbox lưu sự kiện trong chính transaction nên luôn còn bản ghi `PENDING` để gửi lại.
- Bài 3: ràng buộc `UNIQUE` ở DB là hàng rào duy nhất chống được race giữa các consumer song song; kiểm tra tồn tại trước không đủ.
- Bài 5: tránh nạp lớp tuỳ ý theo chuỗi lấy từ DB (an toàn); danh sách tường minh là allow-list.
</details>

---

## 12.10. Liên hệ dự án

| Mục | File |
|---|---|
| Ghi sự kiện cùng transaction | [`EventPublisher`](../../backend/src/main/java/com/forum/shared/event/EventPublisher.java), [`OutboxEvent`](../../backend/src/main/java/com/forum/shared/event/OutboxEvent.java) |
| Chuyển sang Kafka, retry, FAILED | [`OutboxRelay`](../../backend/src/main/java/com/forum/shared/event/OutboxRelay.java), [`OutboxRepository`](../../backend/src/main/java/com/forum/shared/event/OutboxRepository.java) |
| Retry + DLT, topic | [`KafkaConfig`](../../backend/src/main/java/com/forum/shared/config/KafkaConfig.java) |
| Consumer | [`NotificationEventListener`](../../backend/src/main/java/com/forum/notification/NotificationEventListener.java), [`SearchIndexListener`](../../backend/src/main/java/com/forum/search/SearchIndexListener.java) |
| Sự kiện | [`CommentEvent`](../../backend/src/main/java/com/forum/shared/event/CommentEvent.java), [`ThreadEvent`](../../backend/src/main/java/com/forum/shared/event/ThreadEvent.java), [`EventAction`](../../backend/src/main/java/com/forum/shared/event/EventAction.java) |
| Test | [`OutboxTest`](../../backend/src/test/java/com/forum/shared/event/OutboxTest.java) |
| Broker trong Docker | [`docker/compose.yaml`](../../docker/compose.yaml) (service `kafka`, `apache/kafka`, KRaft, listener nội bộ `kafka:9092`) |

Luồng tổng: `CommentService` -> `outbox_events` (cùng transaction) -> `OutboxRelay` -> topic `forum.comment-events` -> `NotificationEventListener` (tạo thông báo + đẩy WebSocket, bài [10](10-websocket.md)) và `SearchIndexListener` (cập nhật Elasticsearch, bài [14](14-elasticsearch-search.md)).

## Nguồn tham khảo

- Spring for Apache Kafka Reference: https://docs.spring.io/spring-kafka/reference/ (mục *Handling Exceptions*, *Serialization, Deserialization, and Message Conversion*, *Change History*)
- Apache Kafka Documentation: https://kafka.apache.org/documentation/
- Chris Richardson, *Transactional outbox pattern*: https://microservices.io/patterns/data/transactional-outbox.html
- Spring Boot Reference, Messaging with Apache Kafka: https://docs.spring.io/spring-boot/reference/messaging/kafka.html
