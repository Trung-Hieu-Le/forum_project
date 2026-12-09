# 13. Redis và cache trong Spring

> File tham chiếu:
> [`RedisConfig.java`](../../backend/src/main/java/com/forum/shared/config/RedisConfig.java),
> [`ThreadQueryService.java`](../../backend/src/main/java/com/forum/thread/ThreadQueryService.java),
> [`ThreadService.java`](../../backend/src/main/java/com/forum/thread/ThreadService.java),
> [`ThreadDetailCache.java`](../../backend/src/main/java/com/forum/thread/ThreadDetailCache.java),
> [`TopicService.java`](../../backend/src/main/java/com/forum/topic/TopicService.java),
> [`NotificationService.java`](../../backend/src/main/java/com/forum/notification/NotificationService.java)

**Sau bài này bạn sẽ:**

1. Hiểu cache là gì, khi nào nên và không nên dùng.
2. Dùng `@Cacheable` / `@CacheEvict` và API `CacheManager` / `Cache` của Spring.
3. Cấu hình `RedisCacheManager` đúng cách: TTL từng cache, prefix, serializer JSON an toàn (Jackson 3).
4. Nhận diện các lỗi cache kinh điển: dữ liệu cũ, rò rỉ dữ liệu giữa người dùng, đua khi evict, cache stampede.

---

## 13.1. Cache là gì và vì sao cần

**Cache** là bản sao tạm thời của dữ liệu đắt tính toán/đắt truy vấn, đặt ở nơi truy cập nhanh. Trong dự án: danh sách topic được đọc ở gần như mọi trang nhưng hiếm khi đổi; số thông báo chưa đọc được gọi liên tục để vẽ chuông.

```
Không cache:  request -> MySQL (vài ms đến hàng chục ms) -> response
Có cache:     request -> Redis (dưới 1 ms) -> response   (trượt cache mới xuống MySQL)
```

**Redis** là kho dữ liệu key-value **trong bộ nhớ**, nhanh, hỗ trợ **TTL** (tự hết hạn) và chia sẻ giữa nhiều instance backend, khác với cache cục bộ trong JVM (mỗi instance một bản, lệch nhau).

### Nhưng cache có giá

> "Chỉ có hai việc khó trong khoa học máy tính: vô hiệu hoá cache và đặt tên." (câu đùa quen thuộc)

Thêm cache nghĩa là thêm khả năng đọc **dữ liệu cũ** (stale). Trước khi cache hãy tự hỏi:

1. Dữ liệu này có đọc nhiều hơn ghi rất nhiều không?
2. Chịu được cũ bao lâu? (đặt TTL theo đó)
3. Khi dữ liệu đổi, ai chịu trách nhiệm xoá cache? (đây là chỗ sinh lỗi)
4. Kết quả có phụ thuộc **người xem** không? (nếu có, khoá cache phải chứa người xem)

---

## 13.2. Cache-aside và Spring Cache abstraction

Mẫu phổ biến nhất là **cache-aside**:

```
đọc:   hỏi cache -> có (hit) thì trả luôn
                 -> không (miss) thì đọc DB -> ghi vào cache -> trả
ghi:   sửa DB -> xoá (evict) mục cache liên quan
```

Spring gói mẫu này trong **Cache abstraction**: bạn khai báo bằng annotation, `CacheManager` quyết định lưu ở đâu (Redis, Caffeine, ...). Bật bằng `@EnableCaching` (có trong [`RedisConfig`](../../backend/src/main/java/com/forum/shared/config/RedisConfig.java)).

| Annotation | Tác dụng |
|---|---|
| `@Cacheable("tên")` | Có trong cache -> trả luôn, **không chạy** method; không có -> chạy method rồi lưu kết quả |
| `@CacheEvict("tên")` | Xoá mục (hoặc `allEntries = true`: xoá cả cache) |
| `@CachePut("tên")` | Luôn chạy method và cập nhật cache |

Ví dụ thật trong [`TopicService`](../../backend/src/main/java/com/forum/topic/TopicService.java):

```java
@Transactional(readOnly = true)
@Cacheable(value = "topicsList")
public List<TopicResponse> getAllTopics() { ... }
```

và nơi vô hiệu hoá khi topic đổi ([`AdminTopicService`](../../backend/src/main/java/com/forum/admin/AdminTopicService.java)):

```java
@CacheEvict(value = "topicsList", allEntries = true)
```

Khoá cache mặc định được dựng từ tham số method. Method không tham số (như `getAllTopics`) có khoá `SimpleKey []`; với `unreadCount` ta chỉ định `key = "#recipientId"`:

```java
@Transactional(readOnly = true)
@Cacheable(value = "unreadCount", key = "#recipientId")
public long unreadCount(Long recipientId) { ... }

@CacheEvict(value = "unreadCount", key = "#recipientId")
public int markAllRead(Long recipientId) { ... }
```

### Cạm bẫy của annotation: proxy

`@Cacheable`, `@Transactional`, `@Async`... đều hoạt động qua **proxy** bao quanh bean (bài [05](05-spring-core-di.md)). Hệ quả: nếu một method trong **cùng class** gọi method khác có `@Cacheable` bằng `this.xxx()`, lời gọi đó **không đi qua proxy** nên cache bị bỏ qua. Đây là lý do `ThreadService` dùng API `Cache` thủ công (13.4) và tách `ThreadDetailCache` thành bean riêng.

### API `CacheManager` / `Cache`: khi annotation không đủ

Khi cần kiểm soát khoá, thời điểm, hoặc kiểu trả về, dùng API trực tiếp. Dự án dùng cho feed và chi tiết thread ([`ThreadQueryService.getThreads`](../../backend/src/main/java/com/forum/thread/ThreadQueryService.java)):

```java
Cache cache = cacheManager.getCache("threadFeed");
if (cache != null) {
    ThreadFeedCacheValue hit = cache.get(cacheKey, ThreadFeedCacheValue.class);
    if (hit != null && hit.content() != null) {
        return new PageImpl<>(hit.content(), pageable, hit.totalElements());
    }
}
... // đọc DB
if (cache != null) {
    cache.put(cacheKey, new ThreadFeedCacheValue(page.getContent(), page.getTotalElements()));
}
```

`cache.get(key, Type.class)` trả `null` khi miss, và **ép kiểu** an toàn. Vì sao có `ThreadFeedCacheValue` (một `record` bọc nội dung + tổng số)? Vì `Page<T>` của Spring Data là kiểu phức tạp, khó (de)serialize JSON; ta lưu một DTO đơn giản rồi dựng lại `PageImpl`.

---

## 13.3. Cấu hình `RedisCacheManager` thật của dự án

[`RedisConfig`](../../backend/src/main/java/com/forum/shared/config/RedisConfig.java):

```java
private static final Duration DEFAULT_TTL = Duration.ofMinutes(10);

private static final Map<String, Duration> TTL_BY_CACHE = Map.of(
    "threadFeed", Duration.ofMinutes(5),
    "threadDetail", Duration.ofMinutes(10),
    "topicsList", Duration.ofHours(1),
    "unreadCount", Duration.ofHours(2)
);

@Bean
public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {
    RedisCacheConfiguration defaults = RedisCacheConfiguration.defaultCacheConfig()
        .serializeKeysWith(SerializationPair.fromSerializer(new StringRedisSerializer()))
        .serializeValuesWith(SerializationPair.fromSerializer(valueSerializer()))
        .prefixCacheNameWith("v2::")
        .entryTtl(DEFAULT_TTL);

    RedisCacheManager.RedisCacheManagerBuilder builder =
        RedisCacheManager.builder(connectionFactory).cacheDefaults(defaults);
    TTL_BY_CACHE.forEach((name, ttl) -> builder.withCacheConfiguration(name, defaults.entryTtl(ttl)));
    return builder.build();
}
```

### TTL theo từng cache

TTL = "tối đa cũ bao lâu". Chọn theo bản chất dữ liệu:

| Cache | TTL | Lý do |
|---|---|---|
| `threadFeed` | 5 phút | Đổi liên tục; chấp nhận cũ ngắn, khỏi phải evict mỗi bình luận |
| `threadDetail` | 10 phút | Đổi khi sửa bài/bình luận (có evict chủ động) |
| `topicsList` | 1 giờ | Hiếm khi đổi; có `@CacheEvict` khi admin sửa |
| `unreadCount` | 2 giờ | Có evict khi có thông báo mới hoặc đọc |

TTL còn là **lưới an toàn**: nếu quên evict ở đâu đó, dữ liệu cũ cũng tự hết sau TTL. Đó là lý do dự án không cố evict mọi thứ (xem chú thích ở `CommentService.createComment`: feed "tự lành trong TTL 5 phút", evict mỗi bình luận làm cache vô dụng).

Spring Boot cũng có sẵn cấu hình đơn giản qua `spring.cache.redis.time-to-live`; dự án tự định nghĩa `RedisCacheManager` vì cần TTL **khác nhau** và serializer riêng. (Một cách khác là `RedisCacheManagerBuilderCustomizer`.)

### Key trong Redis trông thế nào

Một bản chụp thật khi chạy stack (đọc bằng `redis-cli`):

```
v2::topicsList::SimpleKey []
v2::unreadCount::15
```

Mẫu: `<prefix><tên cache>::<khoá>`. `prefixCacheNameWith("v2::")` thêm phiên bản vào đầu khoá. Giá trị đọc ra là JSON:

```json
["java.util.ArrayList",[{"@class":"com.forum.topic.TopicResponse","id":4,"name":"Announcements", ...}]]
```

Chú ý `@class`: **đây là JSON kèm tên lớp** (xem tiếp).

### Prefix phiên bản: `v2::`

Giá trị cache chứa **tên lớp Java và định dạng JSON**. Khi bạn đổi hình dạng DTO (đổi tên field, đổi kiểu) mà Redis còn mục cũ, `deserialize` sẽ lỗi sau lần triển khai. Cách rẻ nhất: tăng prefix (`v2::` -> `v3::`) mỗi khi DTO đổi, mục cũ bị bỏ qua và tự hết hạn. Comment trong `RedisConfig` nói đúng điều đó. Đây cũng chính là tình huống khi chuyển Jackson 2 sang Jackson 3: định dạng có thể khác nhau, nên cần prefix mới. (Tài liệu Spring Data Redis 4 cũng nêu serializer Jackson 3 có thể cho JSON khác Jackson 2.)

---

## 13.4. Serializer JSON an toàn với Jackson 3

Redis lưu `byte[]`; cần *serializer* chuyển đối tượng Java <-> byte. Lựa chọn:

| Serializer | Nhận xét |
|---|---|
| JDK serialization (mặc định cũ của vài cấu hình) | Nhị phân, không đọc được, dính lỗ hổng deserialization |
| JSON không kèm kiểu | Đọc lại thành `Map`, mất kiểu |
| **JSON kèm tên lớp (default typing)** | Đọc lại đúng kiểu, **nhưng nguy hiểm nếu không giới hạn** |

Spring Data Redis 4 dùng **Jackson 3**: lớp mới là **`GenericJacksonJsonRedisSerializer`** (thay `GenericJackson2JsonRedisSerializer`). Thay đổi quan trọng theo tài liệu: bản Jackson 3 **không còn bật default typing mặc định**; muốn có phải bật tường minh qua `builder().enableDefaultTyping(...)`, và bắt buộc đưa vào một **`PolymorphicTypeValidator`**.

[Đoạn của dự án](../../backend/src/main/java/com/forum/shared/config/RedisConfig.java):

```java
private static GenericJacksonJsonRedisSerializer valueSerializer() {
    return GenericJacksonJsonRedisSerializer.builder()
        .enableDefaultTyping(BasicPolymorphicTypeValidator.builder()
            .allowIfSubType("com.forum.")
            .allowIfSubType("java.util.")
            .allowIfSubType("java.time.")
            .allowIfSubType("java.lang.")
            .build())
        .build();
}
```

### Vì sao phải có allow-list (danh sách cho phép)

Với default typing, JSON trong Redis ghi `"@class": "ten.lop.Nao.Do"`, và lúc đọc Jackson **tạo đối tượng của lớp đó**. Nếu kẻ tấn công ghi được vào Redis (Redis không đặt mật khẩu, mở ra mạng ngoài) và có "gadget class" nguy hiểm trên classpath, việc đọc cache có thể thành **thực thi mã từ xa**. Cấu hình tệ nhất là cho phép *mọi* lớp (`Object`) kết hợp với Redis không mật khẩu: đó là hai lỗ hổng cộng lại.

`BasicPolymorphicTypeValidator` chỉ cho phép lớp thuộc `com.forum.`, và vài package an toàn (`java.util`, `java.time`, `java.lang`). Lớp khác -> từ chối. Cộng thêm: Redis đặt `--requirepass` và chỉ bind `127.0.0.1` trong compose; backend nhận `REDIS_PASSWORD` (từ `docker/.env`, `application.yml` ánh xạ vào `spring.data.redis.password`) ([`compose.yaml`](../../docker/compose.yaml)). **Phòng thủ nhiều lớp** (bài [09](09-spring-security-jwt.md)): cả hai chặn.

### Chú ý khi chọn cái để cache

- **DTO/record** (như `TopicResponse`, `ThreadResponse`): ổn định, không phải entity JPA. **Không cache entity**: dính lazy loading (`LazyInitializationException` khi đọc ra), quan hệ vòng, và trạng thái persistence context.
- Giá trị `null`: Spring Cache bọc `NullValue`; dự án không cố cache `null`.

---

## 13.5. Khoá cache phụ thuộc người xem: lỗi rò rỉ dữ liệu

Danh sách thread phụ thuộc vào **ai đang xem**: thread `PRIVATE` chỉ chủ bài và staff thấy. Nếu khoá cache chỉ là `page:size:sort`, user A xem trang 0 rồi lưu cache, user B xem **cùng khoá** sẽ nhận danh sách của A (có thể gồm bài riêng tư): **rò rỉ dữ liệu** do cache.

Dự án xử lý trong [`ThreadQueryService.feedCacheKey`](../../backend/src/main/java/com/forum/thread/ThreadQueryService.java):

```java
String viewer = threadPolicy.isStaff(userId) ? "staff" : String.valueOf(userId);
...
return viewer + ":" + pageable.getPageNumber() + ":" + pageable.getPageSize() + ":" + sort;
```

Khoá có **id người xem** (hoặc nhóm "staff" dùng chung vì staff thấy như nhau). Quy tắc: *mọi biến số làm thay đổi kết quả phải nằm trong khoá*: người xem, trang, kích thước trang, sắp xếp, ngôn ngữ (nếu trả text đã dịch)...

Ngược lại, `threadDetail` chỉ cache **sau** khi `threadPolicy.requireReadableThread(id, userId)` đã kiểm quyền cho **người đang gọi** (xem `getThreadById`), nên bản cache thread dùng chung nhưng quyền vẫn kiểm mỗi lần. Đây là cách tách "kiểm quyền (mỗi request)" khỏi "dữ liệu (cache)".

---

## 13.6. Vô hiệu hoá (invalidation) đúng lúc

### Evict đồng loạt và evict từng mục

- `@CacheEvict(allEntries = true)`: đơn giản, đúng, nhưng xoá hết. Dùng cho dữ liệu nhỏ, đổi hiếm (`topicsList`).
- `cache.evict(key)`: chính xác từng mục. Dùng khi thêm bình luận vào một thread (`ThreadDetailCache` chỉ xoá `threadDetail` của thread đó) hoặc khi thông báo của một user đổi (`unreadCount`).

Ma trận của dự án (rút gọn):

| Sự kiện | Cache bị xoá |
|---|---|
| Tạo thread | `threadFeed`, `topicsList` (toàn bộ) |
| Sửa thread, đổi chế độ hiển thị | `threadFeed`, `threadDetail` (toàn bộ) |
| Xoá thread, admin đổi trạng thái thread | `threadFeed`, `threadDetail`, `topicsList` (toàn bộ) |
| Thêm bình luận | `topicsList` (đếm bình luận); `threadDetail` của thread đó (qua `ThreadDetailCache`); feed **không** xoá (tự lành trong 5 phút) |
| Admin sửa topic | `topicsList` |
| Thông báo mới / đã đọc | `unreadCount` của user đó |

### Lỗi đua: xoá cache **trước** khi commit

[`ThreadDetailCache`](../../backend/src/main/java/com/forum/thread/ThreadDetailCache.java) có dòng comment đáng đọc kỹ:

```java
/**
 * Evicts one thread's cached detail. Done after commit: evicting earlier lets a concurrent reader
 * re-cache the old row before the change is visible.
 */
public void evictAfterCommit(Long threadId) {
    if (!TransactionSynchronizationManager.isSynchronizationActive()) {
        evict(threadId);
        return;
    }
    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override
        public void afterCommit() {
            evict(threadId);
        }
    });
}
```

Kịch bản lỗi nếu evict *trong* transaction, trước commit:

```
T1 (ghi):  sửa thread -> evict cache ........................ commit
T2 (đọc):                      cache miss -> đọc DB (CHƯA thấy sửa) -> ghi cache
Kết quả: cache giữ bản CŨ sau khi T1 commit, đến khi TTL hết.
```

Evict **sau commit** (`afterCommit`) loại bỏ khoảng trống đó. `NotificationService.pushAfterCommit` cũng làm tương tự khi xoá `unreadCount` và đẩy WebSocket.

Lưu ý: `@CacheEvict` mặc định chạy **sau khi method trả về**, nhưng chưa chắc **sau khi transaction commit** (phụ thuộc thứ tự proxy và nơi transaction bắt đầu). Với dữ liệu cần chính xác, dùng cách `afterCommit` như trên.

### Cache stampede (bầy đàn)

Khi một mục nóng hết TTL, hàng trăm request cùng miss và cùng lao xuống DB. Giảm nhẹ: TTL có ngẫu nhiên (jitter), `@Cacheable(sync = true)` (chỉ một luồng nạp, mỗi instance), hoặc khoá phân tán. Dự án chưa xử lý; với quy mô hiện tại chấp nhận được và đáng biết để mở rộng.

---

## 13.7. Cache **không** phải nguồn sự thật

- Redis có thể mất dữ liệu (restart không AOF, đầy bộ nhớ). Dự án dùng `--appendonly yes` nhưng vẫn coi cache là *bỏ đi được*: mất cache chỉ làm chậm, không làm sai.
- Đừng lưu thứ **không thể dựng lại** chỉ trong Redis (ví dụ phiên đăng nhập, bài viết). Refresh token ở dự án nằm trong **MySQL** (bài [09](09-spring-security-jwt.md)).
- Rate limit của dự án nằm trong bộ nhớ từng instance ([`RateLimitingInterceptor`](../../backend/src/main/java/com/forum/shared/web/RateLimitingInterceptor.java)), không dùng Redis: đơn giản nhưng số đếm không chia sẻ giữa các instance. Hướng mở rộng: đếm bằng Redis `INCR` + `EXPIRE`.
- Theo dõi **tỷ lệ hit/miss**; cache hit thấp thì không đáng giữ. Spring Data Redis mặc định tắt thống kê (`enableStatistics()` để bật); metrics qua Micrometer ở bài [15](15-observability.md).

---

## 13.8. Kiểm thử cache

- [`ForumFlowTest`](../../backend/src/test/java/com/forum/ForumFlowTest.java) gọi `GET /api/threads` **hai lần**: lần đầu nạp cache Redis, lần hai đọc từ cache, trên **Redis thật** qua Testcontainers. Test này bắt đúng loại lỗi mà mock không thấy được: serializer không đọc lại được JSON, thiếu `@class`, lớp bị allow-list chặn.
- Một unit test với `CacheManager` giả không chứng minh được gì về serializer. Quy tắc: *kiểm cache bằng Redis thật ở mức tích hợp*.

---

## 13.9. Bài tập

**Bài 1 (quan sát).** Chạy stack, mở vài trang, rồi:
```bash
docker exec forum-redis sh -c 'redis-cli -a "$REDIS_PASSWORD" --no-auth-warning --scan'
docker exec forum-redis sh -c 'redis-cli -a "$REDIS_PASSWORD" --no-auth-warning ttl "v2::topicsList::SimpleKey []"'
```
Ghi lại tên khoá, TTL. Admin sửa một topic: khoá `topicsList` còn không?

**Bài 2 (sửa lỗi).** Một đồng nghiệp đổi khoá `threadFeed` thành `pageNumber:pageSize` để "cho gọn". Mô tả chính xác kịch bản rò rỉ dữ liệu.

**Bài 3 (thiết kế).** Thêm cache cho "top 10 thread nhiều bình luận nhất": chọn tên cache, TTL, khoá, và khi nào evict. Có cần `allEntries` không?

**Bài 4 (an toàn).** Đổi `allowIfSubType("com.forum.")` thành `allowIfSubType("")`/bỏ allow-list. Vì sao nguy hiểm khi Redis không mật khẩu? Nêu hai biện pháp khác ngoài allow-list.

**Bài 5 (đổi DTO).** Thêm field `slug` vào `TopicResponse`. Nếu không tăng prefix `v2::`, điều gì xảy ra với mục cũ khi triển khai? Làm cách nào chứng minh bằng test?

<details>
<summary>Gợi ý đáp án</summary>

- Bài 2: A (thường) xem trang 0 -> lưu cache gồm thread PUBLIC. Nếu staff/chủ bài xem trước, cache chứa cả thread PRIVATE của họ; user khác trùng khoá nhận danh sách đó.
- Bài 4: ai ghi được vào Redis có thể chỉ định `@class` tuỳ ý. Biện pháp khác: mật khẩu và bind localhost/mạng nội bộ; không cho Redis ra Internet; TLS; dùng kiểu cụ thể thay vì default typing (`JacksonJsonRedisSerializer<TopicResponse>` cho từng cache).
- Bài 5: tuỳ cấu hình Jackson mà lỗi "unknown property" hoặc mất field; luôn rủi ro khi nâng cấp theo từng instance (rolling deploy: bản cũ và mới cùng dùng Redis). Prefix mới tách hai thế hệ.
</details>

---

## 13.10. Liên hệ dự án

| Mục | File |
|---|---|
| `CacheManager`, TTL, serializer | [`RedisConfig`](../../backend/src/main/java/com/forum/shared/config/RedisConfig.java) |
| Cache feed và chi tiết bằng API `Cache` | [`ThreadQueryService`](../../backend/src/main/java/com/forum/thread/ThreadQueryService.java), [`ThreadFeedCacheValue`](../../backend/src/main/java/com/forum/thread/ThreadFeedCacheValue.java) |
| Evict sau commit | [`ThreadDetailCache`](../../backend/src/main/java/com/forum/thread/ThreadDetailCache.java) |
| `@Cacheable` / `@CacheEvict` | [`TopicService`](../../backend/src/main/java/com/forum/topic/TopicService.java), [`AdminTopicService`](../../backend/src/main/java/com/forum/admin/AdminTopicService.java), [`NotificationService`](../../backend/src/main/java/com/forum/notification/NotificationService.java), [`CommentService`](../../backend/src/main/java/com/forum/comment/CommentService.java) |
| Cấu hình kết nối | [`application.yml`](../../backend/src/main/resources/application.yml) (`spring.data.redis`, `spring.cache.type: redis`), [`compose.yaml`](../../docker/compose.yaml) |
| Test | [`ForumFlowTest`](../../backend/src/test/java/com/forum/ForumFlowTest.java) |

## Nguồn tham khảo

- Spring Boot Reference, Caching: https://docs.spring.io/spring-boot/reference/io/caching.html
- Spring Framework, Cache Abstraction: https://docs.spring.io/spring-framework/reference/integration/cache.html
- Spring Data Redis, Redis Cache và hướng dẫn nâng cấp 3.x lên 4.x (Jackson 3): https://docs.spring.io/spring-data/redis/reference/
- Redis, Key eviction và `EXPIRE`: https://redis.io/docs/latest/develop/use/keyspace/
