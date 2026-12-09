# 16. Đa luồng và đồng thời (concurrency) trong Java và Spring

> Nguồn: The Java Tutorials (*Essential Java Classes → Concurrency*), tài liệu Java SE 25
> (`java.util.concurrent`), Spring Framework (*Task Execution and Scheduling*) và Spring Boot
> (*Task Execution and Scheduling*). Code dự án chỉ là ví dụ:
> [`MailDispatcher`](../../backend/src/main/java/com/forum/shared/mail/MailDispatcher.java),
> [`ThreadViewCounter`](../../backend/src/main/java/com/forum/thread/ThreadViewCounter.java),
> [`SearchReindexer`](../../backend/src/main/java/com/forum/search/SearchReindexer.java),
> [`RateLimitingInterceptor`](../../backend/src/main/java/com/forum/shared/web/RateLimitingInterceptor.java),
> [`OutboxRelay`](../../backend/src/main/java/com/forum/shared/event/OutboxRelay.java).

**Sau bài này bạn sẽ:**

1. Phân biệt process, thread, `Runnable`, và biết vì sao một request web vốn đã là đa luồng.
2. Nhận ra **race condition** và sửa bằng `synchronized`, `Atomic*`, `ConcurrentHashMap`.
3. Dùng `ExecutorService`, `CompletableFuture` thay vì tự `new Thread()`.
4. Dùng `@Async` và `@Scheduled` của Spring, biết các cạm bẫy (proxy, exception, executor).
5. Đọc hiểu hai thay đổi trong dự án: gửi mail bất đồng bộ và đếm lượt xem theo lô.

---

## 16.1. Vì sao dự án web luôn là đa luồng

Tomcat nhận mỗi request trên **một thread** lấy từ pool. Nghĩa là code trong controller và service chạy
**đồng thời** trên nhiều thread. Hệ quả quan trọng:

- Bean Spring mặc định là **singleton**: một đối tượng, nhiều thread cùng gọi. Field **có thể thay đổi** trong
  bean (một `HashMap`, một biến đếm) là nơi sinh lỗi đồng thời.
- Bean **không giữ trạng thái** (chỉ có field `final` trỏ tới bean khác) thì an toàn. Đây là lý do nên dùng
  constructor injection và field `final` (xem bài 05).

## 16.2. Thread và Runnable

`Runnable` là "một việc cần làm" (`void run()`); `Thread` là "một luồng thực thi" chạy việc đó.

```java
void main() throws InterruptedException {
    Runnable task = () -> IO.println("chạy trên " + Thread.currentThread().getName());

    Thread t = new Thread(task, "worker-1");
    t.start();      // start(), KHÔNG phải run(): run() sẽ chạy ngay trên thread hiện tại
    t.join();       // chờ t kết thúc
    IO.println("xong");
}
```

Lỗi hay gặp: gọi `t.run()` thay vì `t.start()` (không có thread mới nào được tạo).

**Ngắt (interrupt).** Không có cách "giết" thread an toàn. Ta gọi `t.interrupt()` và code đang chờ
(`sleep`, `join`, `future.get`) ném `InterruptedException`. Khi bắt nó mà không xử lý hết, phải khôi phục cờ:
`Thread.currentThread().interrupt();` (dự án làm đúng điều này trong `OutboxRelay`).

## 16.3. Race condition: vì sao `count++` không an toàn

`count++` gồm ba bước: đọc, cộng, ghi. Hai thread xen kẽ có thể cùng đọc 5 và cùng ghi 6: mất một lần đếm.

```java
void main() throws Exception {
    int[] count = {0};
    Runnable inc = () -> { for (int i = 0; i < 100_000; i++) count[0]++; };
    Thread a = new Thread(inc), b = new Thread(inc);
    a.start(); b.start(); a.join(); b.join();
    IO.println(count[0]);   // thường < 200000, mỗi lần chạy một kết quả khác
}
```

Ba cách sửa, theo mức tăng dần độ phức tạp:

| Cách | Dùng khi | Ví dụ |
|---|---|---|
| **`Atomic*` / `LongAdder`** | một biến đếm hoặc cờ | `AtomicInteger.incrementAndGet()`, `AtomicBoolean.compareAndSet` |
| **Collection đồng thời** | map/queue dùng chung | `ConcurrentHashMap` (`merge`, `compute`, `computeIfAbsent` là nguyên tử theo từng khoá) |
| **Khoá** | bảo vệ nhiều biến cùng lúc | `synchronized`, `ReentrantLock` |

```java
// synchronized: chỉ một thread vào khối tại một thời điểm
private final Object lock = new Object();
void inc() { synchronized (lock) { count++; } }
```

Quy tắc: **dùng cấu trúc có sẵn trước, khoá tự viết sau cùng**; giữ vùng khoá nhỏ; không gọi I/O chậm bên
trong khoá.

### Ví dụ trong dự án

- [`RateLimitingInterceptor`](../../backend/src/main/java/com/forum/shared/web/RateLimitingInterceptor.java): map
  `ConcurrentHashMap<String, Window>` với `AtomicInteger` đếm lượt trong cửa sổ, vì nhiều request cùng ghi.
- [`SearchReindexer`](../../backend/src/main/java/com/forum/search/SearchReindexer.java): `AtomicBoolean.compareAndSet(false, true)`
  bảo đảm chỉ **một** lần reindex chạy tại một thời điểm, không cần khoá.

## 16.4. ExecutorService: đừng tự `new Thread()`

Tạo thread cho mỗi tác vụ vừa tốn vừa khó quản lý. Thay vào đó **nộp việc** cho một `ExecutorService`:

```java
try (ExecutorService pool = Executors.newFixedThreadPool(4)) {     // close() chờ việc đã nộp xong
    Future<Integer> f = pool.submit(() -> 6 * 7);                   // Callable: có kết quả, được ném exception
    pool.execute(() -> IO.println("việc không cần kết quả"));      // Runnable
    IO.println(f.get());                                            // get() chờ kết quả; ném ExecutionException nếu lỗi
}
```

- `execute(Runnable)`: bắn rồi quên; exception trong tác vụ **không** tới được người gọi.
- `submit(Callable)`: trả `Future`; exception nằm trong `Future.get()` (bọc trong `ExecutionException`).
- Luôn **đóng** executor (`close()` từ Java 19, hoặc `shutdown()`), nếu không JVM có thể không thoát.
- `Executors.newVirtualThreadPerTaskExecutor()`: mỗi việc một virtual thread (xem bài 03, mục 3.9). Thích hợp
  cho việc **chờ I/O** (SMTP, HTTP); không cần pool và không nên giới hạn số lượng bằng pool.

## 16.5. CompletableFuture: ghép các việc bất đồng bộ

```java
CompletableFuture<String> user  = CompletableFuture.supplyAsync(() -> "an");
CompletableFuture<Integer> posts = CompletableFuture.supplyAsync(() -> 12);

String text = user.thenCombine(posts, (u, n) -> u + " có " + n + " bài").join();
```

Chạy hai việc **độc lập** song song rồi ghép kết quả. Chú ý:

- `supplyAsync` không truyền executor sẽ dùng `ForkJoinPool.commonPool()`; việc chặn I/O nên truyền executor riêng.
- Xử lý lỗi bằng `exceptionally` / `handle`; nếu bỏ qua, lỗi bị "nuốt" cho tới khi ai đó gọi `join()`.
- Chỉ đáng dùng khi các việc **thực sự chậm và độc lập**. Dự án có cache Redis nên chưa cần.

## 16.6. Spring: `@Async` và `@Scheduled`

### `@Async`

Bật bằng `@EnableAsync`, đánh dấu method; Spring chạy nó trên một `TaskExecutor`.

```java
@Async
public void sendWelcome(String email) { ... }              // void: bắn rồi quên

@Async
public CompletableFuture<Report> build() { ... }           // có kết quả
```

Cạm bẫy (theo tài liệu Spring):

1. **Hoạt động qua proxy**: gọi method `@Async` từ **cùng class** (`this.sendWelcome()`) thì chạy đồng bộ.
2. Method `void` mà ném exception: exception **không tới người gọi**; mặc định chỉ được log. Cần
   `AsyncUncaughtExceptionHandler` hoặc tự `try/catch` và log.
3. **Giao dịch và `SecurityContext` không đi theo sang thread khác.** Việc nền không nằm trong `@Transactional`
   của người gọi; nếu cần dữ liệu, truyền **giá trị** (id, email), đừng truyền entity đang gắn với session.
4. Chọn executor bằng `@Async("tên-bean")`.

### `@Scheduled`

```java
@Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1000}")   // sau khi lần trước XONG, chờ 1 s
@Scheduled(cron = "0 23 3 * * *")                                      // 03:23 mỗi ngày
```

- `fixedDelay`: tính từ **lúc lần trước kết thúc**; `fixedRate`: tính từ lúc **bắt đầu** (có thể chồng nhau).
- Mặc định mọi `@Scheduled` chạy **tuần tự trên một thread**: một tác vụ chậm làm các tác vụ khác trễ.
- Khi chạy **nhiều instance** ứng dụng, mỗi instance đều chạy tác vụ. Vì vậy `OutboxRelay` dùng khoá dòng ở DB
  (`lockDue`) để hai instance không gửi trùng một sự kiện.

### Executor của Spring Boot (đã kiểm tra tài liệu Boot)

Nếu không có bean `Executor`, Boot tự tạo `applicationTaskExecutor` và dùng cho `@Async`, xử lý request bất đồng
bộ của MVC, kênh WebSocket, JPA bootstrap. Khi `spring.threads.virtual.enabled=true`, nó là
`SimpleAsyncTaskExecutor` dùng virtual thread. **Nếu bạn tự khai báo một bean kiểu `Executor`, cấu hình tự động
này lùi lại** và MVC/WebSocket sẽ không còn được `applicationTaskExecutor`. Đó là lý do `MailDispatcher` (mục
16.7) **tự giữ** executor ở trong class thay vì khai báo bean.

## 16.7. Áp dụng 1: gửi mail bất đồng bộ (`MailDispatcher`)

**Vấn đề.** `mailSender.send(...)` chạy đồng bộ trong request đăng ký / quên mật khẩu. SMTP chậm khiến request
treo; lỗi SMTP làm request thất bại; và thời gian phản hồi khác nhau còn có thể lộ "email này có tồn tại không".

**Giải pháp.**

```java
@Component
@ConditionalOnProperty(name = "spring.mail.host")
public class MailDispatcher {
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public void send(String from, String to, String subject, String text) {
        SimpleMailMessage message = ...;               // dựng thư ngay, trên thread của request
        executor.execute(() -> deliver(message));      // gửi trên virtual thread
    }

    private void deliver(SimpleMailMessage message) {
        try { mailSender.send(message); }
        catch (RuntimeException e) { log.error("Could not send mail ...", e); }   // lỗi không còn ai bắt
    }

    @PreDestroy void shutdown() { executor.close(); }    // chờ thư đang gửi dở trước khi tắt
}
```

Các quyết định đáng học:

- **Truyền giá trị, không truyền ngữ cảnh**: thư được dựng xong rồi mới giao cho thread khác.
- **Bắt và log lỗi** trong tác vụ, vì `execute` không đưa lỗi về cho người gọi.
- **Virtual thread** vì việc này là chờ mạng, không tốn CPU.
- **Dọn dẹp** bằng `@PreDestroy` + `close()`.
- **DRY**: hai notifier (xác minh email, đặt lại mật khẩu) trước đây lặp phần dựng `SimpleMailMessage`; giờ chỉ
  còn gọi `mail.send(...)`.
- Đánh đổi: nếu tiến trình chết đúng lúc, thư chưa gửi sẽ mất (không có hàng đợi bền). Muốn bền hơn: ghi vào
  **outbox** như sự kiện Kafka (bài 12) và để một relay gửi.

Test ([`MailDispatcherTest`](../../backend/src/test/java/com/forum/shared/mail/MailDispatcherTest.java)): thư được
gửi trên **virtual thread khác** thread gọi; `send` **trả về ngay** dù SMTP bị chặn (dùng `CountDownLatch`);
lỗi SMTP **không ném** ra người gọi và thư sau vẫn gửi được.

## 16.8. Áp dụng 2: đếm lượt xem theo lô (`ThreadViewCounter`)

**Vấn đề.** Mỗi lần xem một thread làm một câu `UPDATE ... view_count + 1`: ghi DB trên đường **đọc**, và các
bài hot tranh nhau khoá một dòng.

**Giải pháp.** Đếm trong bộ nhớ, định kỳ ghi một lần:

```java
private final ConcurrentHashMap<Long, Long> pending = new ConcurrentHashMap<>();

public void record(Long threadId) {
    pending.merge(threadId, 1L, Long::sum);          // nguyên tử theo khoá
}

@Scheduled(fixedDelayString = "${app.views.flush-interval-ms:5000}")
@PreDestroy
public void flush() {
    for (Long id : new ArrayList<>(pending.keySet())) {
        Long views = pending.remove(id);              // lấy ra VÀ xoá, nguyên tử
        if (views == null) continue;
        try { threads.addViews(id, views); }
        catch (RuntimeException e) { pending.merge(id, views, Long::sum); }   // trả lại để lần sau
    }
}
```

Vì sao đúng: `merge` và `remove` đều **nguyên tử theo từng khoá**, nên một lượt xem hoặc nằm trong lô đang ghi,
hoặc nằm ở lô kế tiếp, **không bao giờ mất**. Cách "dễ sai" là giữ `LongAdder` trong map rồi
`sum()` và `reset()` tách rời: một thread có thể cộng vào adder cũ sau khi ta đã đọc nó, và lượt đếm biến mất.
Bài học: **một thao tác nguyên tử đơn lẻ tốt hơn hai thao tác nguyên tử ghép lại**.

Đánh đổi: số lượt xem trong DB có thể trễ tới `5 s` và mất nhiều nhất một lô nếu tiến trình bị kill (tắt êm thì
`@PreDestroy` ghi nốt). Với bộ đếm lượt xem đó là chấp nhận được; với tiền hay tồn kho thì **không**.

Test ([`ThreadViewCounterTest`](../../backend/src/test/java/com/forum/thread/ThreadViewCounterTest.java)): gộp
đúng theo thread; flush rỗng không ghi gì; không ghi trùng; **giữ lại khi DB lỗi**; và một test 16 thread ghi
80.000 lượt trong lúc một thread liên tục `flush()`: tổng ghi xuống phải đúng 80.000.

## 16.9. Khoá lạc quan `@Version` (chống ghi đè đồng thời)

`ForumThread`, `Comment`, `Topic` có cột `@Version`. Hai người cùng sửa một bài: người lưu sau nhận
`ObjectOptimisticLockingFailureException`, `GlobalExceptionHandler` trả **409** để client tải lại. Không khoá dòng
nào cả: ta "lạc quan" rằng xung đột hiếm, và chỉ phát hiện khi nó xảy ra. Đây là phiên bản "đồng thời ở tầng dữ
liệu" của race condition ở mục 16.3 (xem thêm bài 07).

## 16.10. Lỗi hay gặp

| Triệu chứng | Nguyên nhân |
|---|---|
| Số đếm thấp hơn thực tế | `count++` trên biến dùng chung không đồng bộ |
| `ConcurrentModificationException` | sửa `ArrayList`/`HashMap` khi đang duyệt hoặc từ nhiều thread |
| Method `@Async` chạy đồng bộ | gọi từ cùng class (qua `this`), không đi qua proxy |
| Lỗi trong việc nền "biến mất" | `void` + không `try/catch`, hoặc không bao giờ `get()`/`join()` `Future` |
| Ứng dụng không thoát | executor chưa `close()`/`shutdown()` |
| `@Scheduled` trễ | tất cả chạy trên một thread, một việc chậm chặn các việc khác |
| Việc chạy trùng khi scale ngang | nhiều instance cùng chạy `@Scheduled`, cần khoá phân tán hoặc khoá dòng DB |
| Deadlock | hai thread giữ khoá theo thứ tự ngược nhau; luôn lấy khoá theo cùng một thứ tự |
| MVC/WebSocket đổi hành vi sau khi thêm bean | bean `Executor` tự khai báo làm Boot bỏ `applicationTaskExecutor` |

## Bài tập

1. Chạy ví dụ 16.3 vài lần: số in ra có đổi không? Sửa bằng `AtomicInteger`, rồi bằng `synchronized`.
2. Viết `ExecutorService` cố định 4 thread tính tổng các số 1..1.000.000 bằng cách chia thành 4 phần
   (`Callable<Long>`), gộp kết quả bằng `Future.get()`.
3. Trong `MailDispatcherTest`, bỏ `try/catch` trong `deliver`: test nào đỏ và vì sao?
4. Trong `ThreadViewCounter.flush`, thay `pending.remove(id)` bằng `pending.get(id)` rồi `pending.put(id, 0L)`.
   Hãy chỉ ra kịch bản mất lượt đếm, và chạy lại test 16 thread để thấy nó.
5. (Suy nghĩ) Vì sao `OutboxRelay` dùng `@Scheduled` + khoá dòng DB thay vì `@Async` trên mỗi sự kiện?
6. (Suy nghĩ) Nếu bật `spring.threads.virtual.enabled=true`, ba rủi ro cần đo trước là gì (gợi ý: pool kết nối
   MySQL, pinning, giới hạn tài nguyên khan hiếm), xem bài 03.

---

Trước: [15. Observability](15-observability.md)
