# 03. Java nâng cao: Generics, Collections, Optional, Stream, pattern matching, Exception, virtual threads

> Mục tiêu: đọc hiểu code kiểu `repository.findById(id).orElseThrow(...)`, `stream().map(...).toList()`,
> `switch` khớp kiểu, và biết khi nào virtual threads có ích. Mọi ví dụ trong bài chạy được trên Java 25 (xem README
> cách chạy bằng Docker, không cần cờ `--enable-preview`).

## 3.1. Generics: tham số hoá kiểu

### Khái niệm và vì sao

**Generics** cho phép viết một lần, dùng với nhiều kiểu, mà vẫn được compiler kiểm tra. Không có generics bạn phải dùng
`Object` và ép kiểu lúc chạy (dễ `ClassCastException`).

```java
List<String> names = new ArrayList<>();
names.add("an");
// names.add(5);          // lỗi compile
String first = names.get(0);   // không cần ép kiểu
```

### Ví dụ thật: `PageResponse<T>`

[`PageResponse.java`](../../backend/src/main/java/com/forum/shared/web/PageResponse.java): `T` là kiểu phần tử
(`ThreadResponse`, `CommentResponse`...). Cùng một record phục vụ mọi danh sách phân trang.

Ví dụ nhỏ tự dựng, có method generic `map` (giống `Page.map` của Spring Data):

```java
record Page<T>(List<T> content, long total) {
    <R> Page<R> map(Function<? super T, ? extends R> f) {
        return new Page<>(content.stream().<R>map(f).toList(), total);
    }
}

var p = new Page<>(List.of(1, 2, 3), 3).map(i -> "#" + i);   // Page[content=[#1, #2, #3], total=3]
```

Trong dự án: `Page<ForumThread> threads = ...; return threads.map(threadMapper::toResponse);` biến entity thành DTO mà không viết vòng lặp.

### Wildcard

- `List<? extends Number>`: đọc được (mỗi phần tử là `Number`), **không** thêm được. Dùng cho tham số chỉ để đọc.
- `List<? super Integer>`: thêm được `Integer`, đọc ra chỉ là `Object`.
- Nhớ: **PECS** (Producer Extends, Consumer Super).

### Lỗi hay gặp

- `List<Object> x = new ArrayList<String>();` lỗi compile: `List<String>` **không** là `List<Object>` (generics bất biến).
- Kiểu generic bị **xoá** lúc chạy (type erasure): không viết được `new T()` hay `instanceof List<String>`.
  Đây cũng là lý do bài Redis/Jackson phải truyền thêm `Class<T>` khi giải mã (bài 13).

## 3.2. Collections

| Interface | Đặc điểm | Cài đặt hay dùng |
|---|---|---|
| `List<E>` | có thứ tự, cho phép trùng | `ArrayList`, `List.of(...)` (bất biến) |
| `Set<E>` | không trùng | `HashSet`, `Set.of(...)` |
| `Map<K,V>` | cặp khoá → giá trị | `HashMap`, `ConcurrentHashMap`, `Map.of(...)` |

```java
List<Integer> im = List.of(1, 2);
im.add(3);   // UnsupportedOperationException: List.of là bất biến

Map<String,Integer> m = new HashMap<>();
m.merge("a", 1, Integer::sum);       // đếm
m.getOrDefault("z", 0);              // 0
```

Từ Java 21, collection có thứ tự có thêm `getFirst()`, `getLast()`, `reversed()` (**SequencedCollection**):

```java
var seq = new ArrayList<>(List.of(1, 2, 3));
seq.getFirst();     // 1
seq.reversed();     // [3, 2, 1]
```

Trong dự án:

- [`ThreadStatus.LISTED = Set.of(ACTIVE, LOCKED)`](../../backend/src/main/java/com/forum/thread/ThreadStatus.java): tập hằng bất biến.
- [`RateLimitingInterceptor`](../../backend/src/main/java/com/forum/shared/web/RateLimitingInterceptor.java) dùng
  `ConcurrentHashMap` vì nhiều request (nhiều luồng) cùng ghi: `HashMap` thường **không an toàn đa luồng**.
- [`AppProperties.Cors`](../../backend/src/main/java/com/forum/shared/config/AppProperties.java) copy danh sách đầu vào bằng
  `List.copyOf(allowedOrigins)` để record thật sự bất biến.

Lỗi hay gặp: sửa collection **trong khi duyệt** (`ConcurrentModificationException`); dùng `HashMap` chung giữa các luồng; tưởng `List.of` sửa được.

## 3.3. Optional: xử lý "không có giá trị" có kỷ luật

### Khái niệm và vì sao

`Optional<T>` là hộp chứa 0 hoặc 1 giá trị. Kiểu trả về `Optional<User>` **nói thẳng trong chữ ký** rằng kết quả có thể vắng mặt,
buộc người gọi xử lý, thay vì trả `null` rồi quên kiểm tra.

```java
Optional<String> name = Optional.of("  an ");
name.map(String::trim).filter(s -> !s.isEmpty()).orElse("ẩn danh");   // "an"

Optional.empty().orElseThrow(() -> new NoSuchElementException("Thread not found"));
```

Ví dụ thật từ `ThreadService`:

```java
User user = userRepository.findById(userId)
    .orElseThrow(() -> new ResourceNotFoundException("User not found"));
```

Các method hay dùng: `map`, `flatMap`, `filter`, `orElse(giaTri)`, `orElseGet(supplier)`, `orElseThrow(...)`, `ifPresent(...)`, `isPresent()`.

### Quy tắc dùng

- Dùng làm **kiểu trả về** của method; **không** dùng làm field, tham số, hay phần tử collection.
- Không gọi `.get()` trần: có thể ném `NoSuchElementException`. Dùng `orElseThrow` kèm exception có nghĩa.
- `orElse(expensive())` luôn tính `expensive()`; dùng `orElseGet(() -> expensive())` khi vế phải tốn kém.

## 3.4. Lambda và functional interface

**Functional interface** là interface có đúng một method trừu tượng. **Lambda** là cách viết ngắn một object như vậy.

```java
Function<Integer,Integer> twice = x -> x * 2;     // nhận 1 giá trị, trả 1 giá trị
Supplier<String> sup = () -> "hi";                 // không nhận, trả giá trị
Predicate<String> empty = String::isEmpty;         // nhận giá trị, trả boolean
```

Bốn interface cốt lõi trong `java.util.function`: `Function<T,R>`, `Predicate<T>`, `Consumer<T>`, `Supplier<T>`.
**Method reference** (`String::isEmpty`, `threadMapper::toResponse`, `Comment::getId`) là cách viết gọn của lambda chỉ gọi một method.

Lambda bắt được biến cục bộ bên ngoài, nhưng biến đó phải **effectively final** (không bị gán lại).

## 3.5. Stream API

### Khái niệm

Stream là **đường ống xử lý dữ liệu**: nguồn → các bước trung gian (`filter`, `map`, `sorted`...) → bước kết thúc (`toList`, `collect`,
`count`, `anyMatch`...). Không sửa collection gốc, và **lười**: không có bước kết thúc thì chưa chạy gì.

```java
record Thr(String title, int views) {}
var ts = List.of(new Thr("a", 5), new Thr("b", 50), new Thr("c", 500));

ts.stream().filter(t -> t.views() > 10).map(Thr::title).toList();          // [b, c]
ts.stream().collect(Collectors.groupingBy(t -> t.views() > 10, Collectors.counting()));  // {false=1, true=2}
```

### Ví dụ thật

[`CommentService.java`](../../backend/src/main/java/com/forum/comment/CommentService.java): lấy các comment gốc của một trang, rồi
gom toàn bộ reply theo comment cha bằng **một** truy vấn (tránh N+1, bài 07):

```java
List<Long> parentIds = comments.getContent().stream()
    .map(Comment::getId)
    .toList();

Map<Long, List<Comment>> repliesByParent = parentIds.isEmpty()
    ? Map.of()
    : commentRepository.findVisibleRepliesByParentCommentIds(parentIds, userId, isStaff)
        .stream()
        .collect(Collectors.groupingBy(c -> c.getParentComment().getId()));
```

`Stream.toList()` (Java 16) trả danh sách **bất biến**, gọn hơn `collect(Collectors.toList())`.

### Khi nào KHÔNG dùng stream

Vòng lặp có nhiều trạng thái, ngoại lệ checked, hoặc gọi I/O trong lambda: dùng `for` cho dễ đọc. Đừng dùng `parallelStream()` trong code web (nó chiếm pool chung của JVM).

## 3.6. Pattern matching: `instanceof` và `switch` khớp kiểu

### Khái niệm

Pattern matching cho phép **kiểm tra kiểu và bóc dữ liệu cùng lúc**. Các bước tiến hoá:

| Java | Tính năng |
|---|---|
| 16 | `if (o instanceof Foo f)`: pattern cho `instanceof` |
| 17 | `sealed` (bài 02) |
| 21 | **pattern matching cho `switch`** và **record pattern** (chính thức) |
| 22 | biến không tên `_` (`case Created _ ->`) |

### `instanceof` pattern (đã gặp ở dự án)

[`UserDetailsServiceImpl.java`](../../backend/src/main/java/com/forum/auth/UserDetailsServiceImpl.java):

```java
if (authentication == null || !(authentication.getPrincipal() instanceof CustomUserDetails details)) {
    return false;
}
return details.getId().equals(userId) && UserRole.ADMIN.name().equals(details.getRole());
```

`details` được khai báo ngay trong điều kiện và dùng được ở phía sau (compiler biết nó đã khớp).

### `switch` khớp kiểu, record pattern, guard, `null`

```java
sealed interface Event permits Created, Deleted, Updated {}
record Created(long id) implements Event {}
record Deleted(long id) implements Event {}
record Updated(long id, String field) implements Event {}

String describe(Object o) {
    return switch (o) {
        case null -> "null!";
        case Created(long id) -> "tạo " + id;                               // record pattern
        case Updated(long id, String f) when f.equals("title") -> "đổi tiêu đề " + id;   // guard
        case Updated u -> "sửa " + u.field();
        case Deleted d -> "xoá " + d.id();
        case Integer i when i > 10 -> "số lớn";
        case Integer i -> "số nhỏ";
        case String s -> "chuỗi " + s.length();
        default -> "khác";
    };
}
```

Quy tắc cần nhớ:

- Thứ tự `case` **quan trọng**: case cụ thể (có `when`) phải đứng **trước** case tổng quát hơn, nếu không compiler báo "dominated".
- `switch` pattern **không** tự nhận `null`: nếu không có `case null`, `null` ném `NullPointerException`.
- Trên `sealed` hierarchy hoặc `enum`, `switch` expression phải **phủ hết**: thiếu thì lỗi biên dịch
  (`the switch expression does not cover all possible input values`). Không cần `default`, và nhờ vậy thêm kiểu con mới
  sẽ "tố cáo" mọi `switch` chưa cập nhật.
- Hiếm khi có `MatchException` lúc chạy: xảy ra khi hierarchy đổi giữa lúc biên dịch và lúc chạy (biên dịch riêng lẻ).

### Dự án dùng ở đâu, và hợp với đâu?

`switch` trên enum ở `AdminModerationService` (bài 01), `instanceof` pattern ở `UserDetailsServiceImpl`,
`GlobalExceptionHandler.handleExceptionInternal` (`response.getBody() instanceof ProblemDetail problem`).
Pattern `switch` đặc biệt hợp khi **xử lý một sự kiện domain** (`ThreadEvent`, `CommentEvent`...) hoặc map exception sang kết quả. Nó thay chuỗi `if/else if (x instanceof ...)`.

### Lỗi hay gặp

- Dùng `default` trên `sealed`/enum "cho chắc": mất khả năng compiler nhắc bạn khi thêm kiểu mới. Chỉ thêm `default` khi thật sự muốn "mọi thứ khác".
- Quên `case null` khi giá trị có thể `null`.
- Đặt `case Updated u` trước `case Updated(...) when ...`: case sau không bao giờ chạy, compiler từ chối.

## 3.7. Exception

### Cây phân cấp

```
Throwable
├── Error                     (JVM hỏng: OutOfMemoryError... không bắt)
└── Exception
    ├── (checked)  IOException, SQLException...   ← compiler BẮT BUỘC bắt hoặc khai báo `throws`
    └── RuntimeException (unchecked)             ← không bắt buộc
        ├── NullPointerException, IllegalArgumentException, IllegalStateException
        └── DomainException ...                  ← exception nghiệp vụ của dự án (bài 08)
```

Quy ước trong Spring: **dùng unchecked** cho lỗi nghiệp vụ. Lý do: `@Transactional` mặc định **chỉ rollback với unchecked**,
và checked exception làm chữ ký mọi method phía trên phình ra.

### `try` / `catch` / `finally`, multi-catch

```java
try {
    ...
} catch (NotFound | IllegalStateException e) {   // multi-catch
    ...
} finally {
    ...    // luôn chạy
}
```

### try-with-resources

Tài nguyên `AutoCloseable` (file, stream, kết nối) được **đóng tự động**, theo thứ tự ngược lại với lúc mở:

```java
class Resource implements AutoCloseable {
    final String name;
    Resource(String n) { name = n; IO.println("mở " + n); }
    @Override public void close() { IO.println("đóng " + name); }
}

try (var a = new Resource("A"); var b = new Resource("B")) {
    IO.println("làm việc");
    throw new RuntimeException("x");
} catch (RuntimeException e) {
    IO.println("bắt " + e.getMessage());
}
// mở A, mở B, làm việc, đóng B, đóng A, bắt x
```

Ví dụ thật: `CommonPasswordValidator.load()` mở file bằng `try (InputStream in = ...)`; `FileUploadService` xử lý ảnh.

### Quy tắc

- **Đừng nuốt exception** (`catch (Exception e) {}`): lỗi biến mất không dấu vết.
- Bắt exception **cụ thể** nhất có thể; đừng `catch (Exception)` ở tầng thấp.
- Khi ném lại, giữ **nguyên nhân gốc**: `throw new XyzException("msg", cause)`.
- Nhớ `InterruptedException`: bắt xong phải `Thread.currentThread().interrupt()` (xem `OutboxRelay`).
- Chuyển lỗi sang HTTP **ở một chỗ duy nhất** (`GlobalExceptionHandler`): bài 08.

## 3.8. Ghi log

Dự án dùng **SLF4J** (API) với Logback (cài đặt mặc định của Spring Boot). Hai cách lấy logger: `LoggerFactory.getLogger(X.class)`
(ví dụ `GlobalExceptionHandler`) hoặc `@Slf4j` của Lombok (ví dụ `ThreadService`).

```java
log.info("Thread created successfully: id={}", saved.getId());     // {} là chỗ điền tham số, KHÔNG nối chuỗi
log.error("Unexpected error", e);                                  // exception đứng CUỐI để in stack trace
```

Mức log: `ERROR` > `WARN` > `INFO` > `DEBUG` > `TRACE`. Chỉnh trong `application.yml` (`logging.level.com.forum`).
**Đừng log thông tin nhạy cảm** (mật khẩu, token). Dự án cố tình chỉ log link xác minh email ở mức `DEBUG`
([`LoggingEmailVerificationNotifier`](../../backend/src/main/java/com/forum/auth/LoggingEmailVerificationNotifier.java)).

## 3.9. Virtual threads (Java 21+, dùng được trọn vẹn ở Java 25)

### Khái niệm

**Platform thread** (thread truyền thống) ánh xạ 1:1 với thread của hệ điều hành: nặng (vài trăm KB tới MB stack), chỉ có thể có vài nghìn.
**Virtual thread** do JVM quản lý, rất nhẹ: có thể tạo **hàng triệu**. Khi virtual thread gặp thao tác chặn (ngủ, đợi I/O mạng, đợi database),
JVM "nhả" thread hệ điều hành bên dưới (*carrier thread*) cho việc khác.

### Vì sao cần?

Server web truyền thống dùng mô hình "một request = một thread" cho code **đồng bộ, dễ đọc**. Nhưng pool thread hữu hạn (ví dụ 200)
nên khi nhiều request cùng chờ I/O, thread cạn kiệt. Virtual thread giữ nguyên cách viết đồng bộ mà vẫn mở rộng được số request đồng thời lớn,
không phải chuyển sang lập trình reactive.

### Ví dụ chạy được: 10.000 tác vụ chờ 1 giây

```java
long t0 = System.nanoTime();
try (var ex = Executors.newVirtualThreadPerTaskExecutor()) {
    List<Future<Integer>> fs = new ArrayList<>();
    for (int i = 0; i < 10_000; i++) {
        int n = i;
        fs.add(ex.submit(() -> { Thread.sleep(1000); return n; }));
    }
    long sum = 0;
    for (var f : fs) sum += f.get();
    IO.println("tổng = " + sum + " sau " + (System.nanoTime() - t0) / 1_000_000 + " ms");
}
```

Kết quả khi chạy thử (Java 25): `tổng = 49995000 sau ~1060 ms`: 10.000 tác vụ "ngủ" song song, tổng thời gian chỉ hơn 1 giây.
Với pool 200 platform thread, cùng việc này mất cỡ 50 giây (10.000 / 200 × 1 giây).

Tạo trực tiếp một virtual thread:

```java
Thread vt = Thread.ofVirtual().name("vt-1").start(() ->
    IO.println("isVirtual=" + Thread.currentThread().isVirtual()));   // true
vt.join();
```

### Quy tắc dùng

- Dùng cho tác vụ **chủ yếu chờ** (I/O: HTTP, database, file). Không giúp gì cho tác vụ **tính toán nặng CPU**.
- **Không pool virtual thread**: tạo mới cho mỗi tác vụ (`newVirtualThreadPerTaskExecutor`). Chúng rẻ.
- Giới hạn **tài nguyên khan hiếm** bằng cách khác: nếu 10.000 virtual thread cùng xin kết nối database, connection pool (Hikari, mặc định 10 kết nối)
  vẫn là nút cổ chai. Dùng semaphore hoặc để chính pool xếp hàng.
- **Pinning**: virtual thread có thể bị "ghim" vào carrier khi đang trong khối `synchronized` mà chặn. Từ Java 24 hạn chế này gần như được
  gỡ cho `synchronized`; vẫn còn ở một số trường hợp (ví dụ gọi code native). Quan sát bằng JDK Flight Recorder.
- `ThreadLocal` vẫn dùng được, nhưng đừng nhét dữ liệu lớn khi có hàng triệu thread. Java 25 chốt **`ScopedValue`** như giải pháp thay thế gọn hơn:

```java
static final ScopedValue<String> USER = ScopedValue.newInstance();

ScopedValue.where(USER, "an").run(() -> IO.println("user=" + USER.get()));
```

### Bật trong Spring Boot

Một dòng cấu hình (theo tài liệu Spring Boot, cần Java 21+, khuyến nghị Java 24+):

```yaml
spring:
  threads:
    virtual:
      enabled: true
```

Khi bật, Tomcat xử lý request bằng virtual thread, `@Async`, `@Scheduled` cũng dùng virtual thread, và các cấu hình pool thread
bị bỏ qua. Lưu ý trong tài liệu: bảo đảm không có "pinned thread" kéo throughput xuống, và scheduled task có thể không giữ JVM sống.

**Dự án này hiện chưa bật** `spring.threads.virtual.enabled` (không có trong `application.yml`). Muốn bật, hãy đo trước và sau. Với lưu lượng
của một diễn đàn nhỏ, pool mặc định thường đủ; ích lợi lớn nhất khi có nhiều lời gọi chờ (Elasticsearch, Kafka, mail).

### Structured concurrency

`StructuredTaskScope` (chạy nhiều tác vụ con như một đơn vị, huỷ hết khi một cái lỗi) vẫn là **API preview** ở Java 25
(cần `--enable-preview`). Biết để đọc tài liệu, **chưa dùng trong code sản xuất**.

## 3.10. Vài tính năng Java 25 đáng biết

Java 25 là bản **LTS**. Những thứ chính thức (không cần preview) bạn đã gặp hoặc sẽ gặp:

| Tính năng | Ví dụ |
|---|---|
| Compact source file, instance `main` (JEP 512) | `void main() { ... }` trong `Hello.java` |
| `ScopedValue` (JEP 506) | `ScopedValue.where(USER, "an").run(...)` |
| Flexible constructor bodies (JEP 513) | code *trước* `super(...)`, miễn là không dùng `this` |
| Module import (JEP 511) | `import module java.base;` |

Ví dụ flexible constructor body (đã chạy):

```java
class Base {
    Base(String v) { IO.println("Base " + v); }
}
class Child extends Base {
    Child(String raw) {
        String v = raw.trim().toUpperCase();   // chuẩn hoá TRƯỚC khi gọi super
        super(v);
    }
}
new Child("  hi ");   // Base HI
```

Trước đây phải viết hàm `static` phụ để chuẩn hoá tham số trước `super(...)`.

## Lỗi hay gặp (tổng hợp)

| Triệu chứng | Nguyên nhân | Cách sửa |
|---|---|---|
| `UnsupportedOperationException` khi `list.add` | list từ `List.of`/`Stream.toList()` bất biến | copy: `new ArrayList<>(list)` |
| `NoSuchElementException: No value present` | gọi `Optional.get()` trên rỗng | `orElseThrow(...)` có thông điệp |
| `NullPointerException` ở `switch` | `switch` pattern không có `case null` | thêm `case null` hoặc kiểm tra trước |
| Transaction không rollback | ném checked exception | dùng unchecked, hoặc `rollbackFor` |
| `ConcurrentModificationException` | sửa collection khi duyệt | duyệt bản copy, hoặc `removeIf` |
| Throughput không tăng sau khi bật virtual thread | nút cổ chai ở connection pool / CPU | đo, tăng pool hợp lý, không bật vô ích |

## Bài tập / Tự kiểm tra

1. Mở `ThreadService.createThread`. Chỉ ra dòng dùng `Optional` và dòng ném exception khi vắng mặt. Vì sao nên là `orElseThrow` thay vì `get()`?
2. Viết `record Point(int x, int y)` và `sealed interface Shape` (như mục 3.6), rồi method `String describe(Object)` dùng `switch` khớp kiểu có `case null`. Thử đảo thứ tự hai case `Updated`, quan sát lỗi.
3. Dùng stream đếm số thread có `views > 100` trong `List<Thr>`; sau đó dùng `Collectors.groupingBy` gom theo `title.charAt(0)`.
4. Giải thích: vì sao `@Transactional` mặc định không rollback khi ném `IOException`, và dự án tránh vấn đề đó bằng cách nào?
   *Gợi ý: `DomainException extends RuntimeException`.*
5. Chạy ví dụ 10.000 virtual thread. Thay `newVirtualThreadPerTaskExecutor()` bằng `Executors.newFixedThreadPool(200)` và so thời gian.
6. (Suy nghĩ) Nếu bật `spring.threads.virtual.enabled=true` cho dự án, những tài nguyên nào vẫn giới hạn số request thực sự xử lý đồng thời? Gợi ý: kết nối MySQL, Redis, Elasticsearch.

## Liên hệ dự án

- `comment/CommentService`, `topic/TopicService`: stream, `Collectors.groupingBy`.
- `shared/web/PageResponse`: generics. `ThreadStatus.LISTED`: `Set.of`.
- `auth/UserDetailsServiceImpl`: `instanceof` pattern.
- `shared/error/*`: cây exception unchecked, xử lý tập trung.
- `shared/event/OutboxRelay`: `@Scheduled`, xử lý `InterruptedException`.

---

Trước: [02. OOP trong Java](02-java-oop.md) | Tiếp theo: [04. Maven và cấu trúc dự án](04-maven-project-structure.md)
