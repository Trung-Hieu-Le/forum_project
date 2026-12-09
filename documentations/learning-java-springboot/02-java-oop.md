# 02. Lập trình hướng đối tượng (OOP) trong Java

> Mục tiêu: hiểu class, interface, enum, **record**, **sealed** và vì sao dự án chọn mỗi thứ cho đúng chỗ.
> Sau bài này bạn đọc được `ForumThread`, các `*Request`/`*Response` và cây exception.

## 2.1. Class và object

### Khái niệm

**Class** là bản thiết kế: nó gom **dữ liệu** (field) và **hành vi** (method). **Object** là một thể hiện
(instance) tạo ra từ class bằng `new`.

```java
class Counter {
    private int value;                 // field (trạng thái)
    void increment() { value++; }      // method (hành vi)
    int value() { return value; }
}

Counter c = new Counter();
c.increment();
```

### Vì sao cần?

Để dữ liệu và code thao tác dữ liệu đó đi cùng nhau, và để che giấu cách làm bên trong (xem 2.2).

## 2.2. Bốn tính chất của OOP

1. **Đóng gói (encapsulation)**: field `private`, chỉ mở những method cần thiết. Đổi cách lưu bên trong mà không làm vỡ code bên ngoài.
2. **Kế thừa (inheritance)**: `class B extends A` thừa hưởng field/method của `A`. Trong dự án:
   `DuplicateResourceException extends DomainException` (xem bài 08), `CustomUserDetails extends User` của Spring Security.
3. **Đa hình (polymorphism)**: code làm việc với kiểu cha/interface, chạy hành vi của kiểu con thật. Ví dụ `catch (DomainException e)` bắt được mọi exception con.
4. **Trừu tượng (abstraction)**: chỉ nêu "làm gì" (interface, `abstract class`), không nêu "làm thế nào".

Quy tắc thực dụng hiện nay: **ưu tiên composition hơn inheritance**. Một service chứa repository làm field thay vì kế thừa từ nó.

### Ví dụ thật: `DomainException`

[`DomainException.java`](../../backend/src/main/java/com/forum/shared/error/DomainException.java):

```java
public abstract class DomainException extends RuntimeException {

    private final HttpStatus status;

    protected DomainException(HttpStatus status, String messageKey) {
        super(messageKey);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
```

- `abstract`: không `new DomainException(...)` trực tiếp được, chỉ `new` các lớp con.
- `protected` constructor: chỉ lớp con gọi được `super(...)`.
- `private final status` + `status()`: đóng gói.

Một lớp con:

```java
public class ResourceNotFoundException extends DomainException {
    public ResourceNotFoundException(String messageKey) {
        super(HttpStatus.NOT_FOUND, messageKey);
    }
}
```

## 2.3. Access modifier

| Modifier | Ai truy cập được |
|---|---|
| `public` | mọi nơi |
| `protected` | cùng package + lớp con |
| (không ghi) *package-private* | cùng package |
| `private` | chỉ trong chính class |

Package-private đáng chú ý: trong
[`GlobalExceptionHandler.java`](../../backend/src/main/java/com/forum/shared/error/GlobalExceptionHandler.java) các
method `@ExceptionHandler` không `public` vì chỉ Spring (qua reflection) gọi chúng. Nguyên tắc: **mở ít nhất có thể**.

## 2.4. Interface

### Khái niệm

**Interface** là một "hợp đồng": liệt kê method mà class phải có. Một class có thể `implements` nhiều interface.

```java
public interface EmailVerificationNotifier {
    void sendVerificationLink(String email, String rawToken);
}
```

### Vì sao và khi nào dùng?

Interface có giá trị khi có **từ hai cách làm trở lên** cho cùng một hợp đồng, hoặc khi bạn muốn người khác
(thư viện, plugin) cắm vào. Trong dự án, `EmailVerificationNotifier` có **hai** implementation, chọn theo cấu hình:

- [`MailEmailVerificationNotifier`](../../backend/src/main/java/com/forum/auth/MailEmailVerificationNotifier.java): gửi mail thật khi có `spring.mail.host`.
- [`LoggingEmailVerificationNotifier`](../../backend/src/main/java/com/forum/auth/LoggingEmailVerificationNotifier.java): chỉ ghi log khi chưa cấu hình mail.

Code gọi (`EmailVerificationService`) chỉ biết interface, không quan tâm bên dưới là gì.

### Khi KHÔNG nên tạo interface

Pattern cũ "mỗi service có một `XxxService` interface và một `XxxServiceImpl`" chỉ để "phòng khi sau này cần" là
thói quen từ thời chưa có công cụ refactor và mock hiện đại. Nếu chỉ có **một** implementation:

- interface chỉ nhân đôi số file, mỗi lần sửa chữ ký method phải sửa hai nơi;
- Mockito mock được class cụ thể, Spring không cần interface để tạo proxy cho `@Transactional` (dùng CGLIB);
- khi thật sự có implementation thứ hai, tách interface lúc đó chỉ mất vài phút bằng IDE.

Vì vậy `ThreadService`, `CommentService`, `UserService`... trong dự án là **class cụ thể**. Chi tiết vì sao và
các ngoại lệ: bài [04](04-maven-project-structure.md#44-vì-sao-bỏ-interface--impl).

### Lỗi hay gặp

- Quên `implements` nhưng vẫn viết `@Override`: compiler báo "method does not override".
- Có hai bean cùng implement một interface và inject theo interface: Spring báo `NoUniqueBeanDefinitionException` (bài 05).

## 2.5. Enum

### Khái niệm

**Enum** là tập giá trị cố định, an toàn kiểu. Nó là class đặc biệt: có field, method, constructor.

[`ThreadStatus.java`](../../backend/src/main/java/com/forum/thread/ThreadStatus.java):

```java
public enum ThreadStatus {
    ACTIVE,
    LOCKED,
    ARCHIVED,
    DELETED;

    /** Statuses shown in feeds, topic pages and search. A locked thread stays readable, only closed to writes. */
    public static final Set<ThreadStatus> LISTED = Set.of(ACTIVE, LOCKED);

    public boolean isListed() {
        return LISTED.contains(this);
    }
}
```

### Vì sao không dùng `String`/`int` cho trạng thái?

`"ACTVE"` (gõ sai) vẫn biên dịch được; `ThreadStatus.ACTVE` thì không. Enum cũng cho `switch` kiểm tra phủ hết case
(bài 01). Quy tắc nghiệp vụ "thread nào được liệt kê" nằm ở **một chỗ** (`LISTED`) thay vì rải rác khắp nơi.

### Lưu enum xuống database

Luôn dùng `@Enumerated(EnumType.STRING)` (bài 07). `ORDINAL` lưu số thứ tự: chèn thêm một giá trị vào giữa là
dữ liệu cũ đọc lên sai nghĩa.

## 2.6. Record: kiểu dữ liệu bất biến cho DTO

### Khái niệm

**Record** (chính thức từ Java 16) là cú pháp ngắn cho class **bất biến chỉ để mang dữ liệu**. Một dòng khai báo
sinh ra: field `private final`, constructor đầy đủ, accessor (`title()` không phải `getTitle()`), `equals`,
`hashCode`, `toString`.

```java
record Point(int x, int y) {}

var p = new Point(1, 2);
p.x();                              // 1
p.equals(new Point(1, 2));          // true
IO.println(p);                      // Point[x=1, y=2]
```

### Vì sao DTO là record?

DTO (Data Transfer Object: gói dữ liệu vào/ra API) có đúng bản chất của record: tạo một lần, không đổi, so sánh theo giá trị.
So với class Lombok `@Data` cũ: ít code hơn, **không có setter** nên không ai vô tình sửa DTO giữa chừng, và không phụ thuộc Lombok.

### Compact constructor: kiểm tra / chuẩn hoá

[`ThreadCreateRequest.java`](../../backend/src/main/java/com/forum/thread/ThreadCreateRequest.java):

```java
public record ThreadCreateRequest(
    @NotBlank(message = "{thread.title.notBlank}")
    @Size(min = 3, max = 255, message = "{thread.title.size}")
    String title,
    @NotBlank(message = "{thread.body.notBlank}")
    @Size(min = 10, max = 50000, message = "{thread.body.size}")
    String body,
    @NotNull(message = "{thread.topicId.notNull}")
    Long topicId,
    Visibility visibility
) {
    public ThreadCreateRequest {
        if (visibility == null) {
            visibility = Visibility.PUBLIC;
        }
    }
}
```

Khối `public ThreadCreateRequest { ... }` (không có danh sách tham số) là **compact canonical constructor**: chạy
trước khi field được gán. Bạn có thể kiểm tra, hoặc gán lại tham số (ở đây: mặc định `visibility` là `PUBLIC`).
Annotation validation đặt thẳng trên **thành phần** của record (bài 08).

### Ví dụ chạy được

```java
enum Visibility { PUBLIC, PRIVATE }

record ThreadCreateRequest(String title, Visibility visibility) {
    ThreadCreateRequest {
        if (title == null || title.isBlank()) throw new IllegalArgumentException("title");
        if (visibility == null) visibility = Visibility.PUBLIC;
    }
}

void main() {
    var req = new ThreadCreateRequest("Xin chào", null);
    IO.println(req);                                                    // visibility=PUBLIC
    IO.println(req.equals(new ThreadCreateRequest("Xin chào", Visibility.PUBLIC)));   // true
    try { new ThreadCreateRequest(" ", null); }
    catch (IllegalArgumentException e) { IO.println("lỗi: " + e.getMessage()); }
}
```

### Record khác gì class thường?

- Field luôn `final`: `this.x = 1` trong record là lỗi compile (đã thử: `cannot assign a value to final variable x`).
- Không `extends` class khác được (record tự kế thừa `java.lang.Record`), nhưng `implements` interface được.
- Record **không dùng cho entity JPA**: Hibernate cần class có constructor rỗng và field thay đổi được.

### Lỗi hay gặp

- Gọi `request.getTitle()`: không tồn tại, dùng `request.title()`.
- Nhét `List` có thể sửa vào record rồi tưởng nó bất biến: record chỉ làm field `final`, không làm sâu nội dung. Dùng `List.copyOf(...)`
  trong compact constructor (như `AppProperties.Cors` ở bài 05).
- Quên rằng Jackson cần nhận ra record: Jackson 3 đọc record bình thường qua constructor, không cần annotation thêm (bài 06).

## 2.7. Sealed: giới hạn ai được kế thừa

### Khái niệm

`sealed` (chính thức từ Java 17) khoá danh sách các kiểu con được phép (`permits`). Mỗi kiểu con phải là
`final`, `sealed` hoặc `non-sealed`. Record ngầm là `final` nên rất hợp.

```java
sealed interface Shape permits Circle, Rect {}
record Circle(double r) implements Shape {}
record Rect(double w, double h) implements Shape {}
```

### Vì sao cần?

Compiler **biết trọn bộ** các kiểu con, nên `switch` trên `Shape` được kiểm tra phủ hết, không cần `default` (bài 03):

```java
double area(Shape s) {
    return switch (s) {
        case Circle c -> Math.PI * c.r() * c.r();
        case Rect(double w, double h) -> w * h;     // record pattern: bóc luôn thành phần
    };
}
```

Thử xoá dòng `Rect`: `error: the switch expression does not cover all possible input values`. Thêm kiểu con mới
vào `permits` mà chưa xử lý ở đâu đó: lỗi biên dịch chỉ ra đúng chỗ cần sửa. Đây là mô hình hoá "một trong các trường hợp
sau" (sum type) rất gọn: kết quả thành công/thất bại, sự kiện domain, cây biểu thức.

### Dự án dùng sealed ở đâu?

Hiện chưa: các sự kiện (`ThreadEvent`, `CommentEvent`) là record riêng lẻ, enum phục vụ các tập giá trị cố định. Sealed hợp khi bạn có
nhiều kiểu cùng một "họ" mà mỗi kiểu mang dữ liệu khác nhau. Gợi ý ở bài tập 5.

## 2.8. `equals` / `hashCode` cho entity

Record tự có `equals` theo **toàn bộ** field. Entity thì khác: hai đối tượng là "cùng một dòng" khi **cùng id**.
[`ForumThread.java`](../../backend/src/main/java/com/forum/thread/ForumThread.java):

```java
/** Identity equality: two instances are the same row when they share a non-null id. */
@Override
public boolean equals(Object other) {
    return this == other || (other instanceof ForumThread that && id != null && id.equals(that.getId()));
}

@Override
public int hashCode() {
    return ForumThread.class.hashCode();
}
```

- `other instanceof ForumThread that`: **pattern matching cho `instanceof`**: kiểm tra kiểu và ép kiểu trong một bước (biến `that` chỉ dùng được khi điều kiện đúng).
- `id != null`: entity **chưa lưu** (id còn `null`) chỉ bằng chính nó, không bằng entity "mới" khác.
- `hashCode` trả hằng số của class: id đổi từ `null` sang có giá trị sau `save()`, nếu `hashCode` phụ thuộc id thì đối tượng "lạc" khỏi `HashSet`.
  Hằng số vẫn đúng hợp đồng (hai object `equals` thì cùng `hashCode`), chấp nhận hiệu năng hơi giảm khi nhét hàng ngàn entity vào một `HashSet`.
- Không dùng Lombok `@Data`/`@EqualsAndHashCode` trên entity: nó sinh `equals/hashCode` theo mọi field, kéo cả quan hệ LAZY và gây vòng lặp vô hạn.

Thử nghiệm nhanh (đã chạy trên Java 25):

```java
class Item {
    Long id;
    @Override public boolean equals(Object o) {
        return this == o || (o instanceof Item that && id != null && id.equals(that.id));
    }
    @Override public int hashCode() { return Item.class.hashCode(); }
}

void main() {
    Item a = new Item(), b = new Item();
    IO.println(a.equals(b));      // false: chưa có id
    a.id = 1L; b.id = 1L;
    IO.println(a.equals(b));      // true: cùng id
}
```

## 2.9. Lombok: bớt code lặp (dùng có chừng mực)

Lombok sinh code lúc biên dịch. Dự án giữ lại ba thứ:

| Annotation | Sinh ra | Dùng ở |
|---|---|---|
| `@Getter` / `@Setter` | getter, setter cho mọi field | entity (`ForumThread`, `User`...) |
| `@NoArgsConstructor` | constructor rỗng (JPA bắt buộc) | entity |
| `@RequiredArgsConstructor` | constructor cho các field `final` | controller, service |
| `@Builder(toBuilder = true)` | builder để dựng object | một số record `*Response` |

Không dùng `@Data` trên entity (lý do ở 2.8). Với DTO, **ưu tiên record** thay vì class Lombok.

Lưu ý build: Lombok phải được khai báo tường minh trong `maven-compiler-plugin` (`annotationProcessorPaths`) vì JDK 23 trở đi không còn tự chạy
annotation processor tìm thấy trên classpath (xem bài 04).

## 2.10. Static factory method

Thay vì `new`, một method `static` tạo đối tượng và đặt tên có nghĩa.
[`PageResponse.java`](../../backend/src/main/java/com/forum/shared/web/PageResponse.java):

```java
public record PageResponse<T>(
    List<T> content, int number, int size, long totalElements,
    int totalPages, boolean first, boolean last
) {
    public static <T> PageResponse<T> of(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
            page.getTotalElements(), page.getTotalPages(), page.isFirst(), page.isLast());
    }
}
```

Lợi ích: tên rõ nghĩa (`PageResponse.of(page)`, `List.of(...)`, `Optional.of(...)`), có thể chuyển đổi kiểu, cache, hoặc trả kiểu con.

## Lỗi hay gặp (tổng hợp)

| Triệu chứng | Nguyên nhân | Cách sửa |
|---|---|---|
| `StackOverflowError` khi `toString`/`hashCode` entity | Lombok `@Data` trên entity có quan hệ hai chiều | `@Getter/@Setter` + `equals/hashCode` theo id |
| `LazyInitializationException` khi gọi `getXxx()` ngoài transaction | truy cập quan hệ LAZY sau khi session đóng | `@EntityGraph`, hoặc map sang DTO trong service (bài 07) |
| Record không tạo được bằng Hibernate | entity phải là class có constructor rỗng | record chỉ dành cho DTO |
| Thêm enum value, dữ liệu cũ sai nghĩa | dùng `EnumType.ORDINAL` | dùng `EnumType.STRING` |

## Bài tập / Tự kiểm tra

1. Mở [`ThreadResponse.java`](../../backend/src/main/java/com/forum/thread/ThreadResponse.java) và
   [`ThreadUpdateRequest.java`](../../backend/src/main/java/com/forum/thread/ThreadUpdateRequest.java). Cái nào có compact constructor, và nó làm gì?
2. Vì sao `hashCode()` của `ForumThread` trả `ForumThread.class.hashCode()`? Điều gì xảy ra nếu dùng `Objects.hash(id)`?
   *Gợi ý: `id` là `null` lúc `new`, có giá trị sau `save()`; object đang nằm trong `HashSet` thì sao?*
3. Viết `record Money(long amount, String currency)` với compact constructor từ chối `amount < 0`. Viết hai object bằng nhau và chứng minh bằng `equals`.
4. `EmailVerificationNotifier` có hai implementation, còn `ThreadService` thì không có interface. Giải thích sự khác biệt bằng hai câu.
5. (Sealed) Thiết kế `sealed interface Result<T> permits Ok, Err` với hai record. Viết method `describe(Result<?>)` dùng `switch` không cần `default`.
   Sau đó thử thêm kiểu thứ ba vào `permits`, compiler báo gì?

## Liên hệ dự án

- `shared/error/DomainException` và các lớp con: kế thừa, `abstract`, `protected`.
- `thread/ThreadStatus`, `thread/Visibility`: enum có hành vi.
- `thread/ThreadCreateRequest`, `ThreadResponse`: record DTO, compact constructor.
- `thread/ForumThread`, `user/User`: entity, `equals` theo id.
- `auth/EmailVerificationNotifier` + hai implementation: nơi duy nhất còn dùng interface cho service, vì có nhiều cách làm.

---

Trước: [01. Java cơ bản](01-java-basics.md) | Tiếp theo: [03. Java nâng cao](03-java-advanced.md)
