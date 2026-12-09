# 01. Java cơ bản

> Mục tiêu: đọc hiểu được cú pháp Java trong bất kỳ file nào của `backend/src/main/java/com/forum/`,
> và tự viết, chạy được những chương trình nhỏ bằng Java 25.

## 1.1. Chạy chương trình Java đầu tiên

### Khái niệm

Java là ngôn ngữ **biên dịch sang bytecode** rồi chạy trên **JVM** (Java Virtual Machine). Bạn viết
`.java` → `javac` biên dịch ra `.class` → `java` chạy `.class`. Từ Java 11, lệnh `java File.java` gộp hai bước
(chế độ *source launcher*) — rất tiện để thử ví dụ.

### Vì sao Java 25 viết gọn hơn?

Trước đây chương trình "Hello" bắt người mới học `public class`, `public static void main(String[] args)`,
`System.out.println` ngay dòng đầu tiên. Java 25 (LTS) chốt tính năng **compact source file và instance main
method** (JEP 512): file nguồn có thể chỉ chứa method, và `main` không cần `public static`.

### Ví dụ nhỏ chạy được

Lưu thành `Hello.java`:

```java
void main() {
    IO.println("Xin chào Java 25");
}
```

Chạy (không cần cài JDK, chỉ cần Docker):

```bash
docker run --rm -v "$PWD":/w -w /w maven:3-eclipse-temurin-25 java Hello.java
```

`IO` là class nhỏ trong `java.lang` (Java 25) để in/đọc console: `IO.println(...)`, `IO.print(...)`,
`IO.readln("...")`. Trong code sản xuất người ta dùng logger (bài 03), không dùng `IO`/`System.out`.

### Dạng "đầy đủ" mà mọi dự án thật vẫn dùng

File thật: [`ForumApplication.java`](../../backend/src/main/java/com/forum/ForumApplication.java)

```java
package com.forum;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class ForumApplication {

	public static void main(String[] args) {
		SpringApplication.run(ForumApplication.class, args);
	}

}
```

Quy tắc của dạng đầy đủ:

- **Tên file phải trùng tên class `public`**: `ForumApplication.java` ↔ `class ForumApplication`.
- **`package` phải khớp đường dẫn thư mục**: `com.forum` ↔ `src/main/java/com/forum/`.
- `main` là điểm vào của JVM. Spring Boot cần dạng quen thuộc `public static void main(String[] args)`
  vì được đóng gói thành file JAR chạy bằng `java -jar`. Compact source file dành cho script, bài học, thử nghiệm.

### Lỗi hay gặp

- `error: class X is public, should be declared in a file named X.java`: tên file và tên class lệch nhau.
- `package com.forum does not exist` / không tìm thấy class: file nằm sai thư mục so với khai báo `package`.
- Chạy `java Hello.java` báo `no main method`: quên đặt `void main()` hoặc gõ sai chữ hoa/thường.

## 1.2. Kiểu dữ liệu

### Khái niệm

Java là ngôn ngữ **static typing**: mỗi biến có kiểu cố định, xác định lúc biên dịch; sai kiểu là lỗi compile.
Có hai nhóm kiểu: **primitive** (giá trị trực tiếp) và **reference** (địa chỉ của đối tượng, có thể `null`).

### 8 kiểu nguyên thủy

| Kiểu | Kích thước | Phạm vi | Ví dụ | Mặc định (field) |
|---|---|---|---|---|
| `boolean` | không quy định | `true` / `false` | `true` | `false` |
| `byte` | 8 bit | −128 … 127 | `(byte) 42` | `0` |
| `short` | 16 bit | −32768 … 32767 | `(short) 42` | `0` |
| `int` | 32 bit | −2³¹ … 2³¹−1 | `42` | `0` |
| `long` | 64 bit | −2⁶³ … 2⁶³−1 | `42L` | `0L` |
| `float` | 32 bit | IEEE 754 | `3.14f` | `0.0f` |
| `double` | 64 bit | IEEE 754 | `3.14` | `0.0` |
| `char` | 16 bit | `'\u0000'` … `'￿'` (không dấu) | `'A'` | `'\u0000'` |

- `boolean` chỉ có hai giá trị; nó chiếm bao nhiêu bộ nhớ là do JVM quyết định. Nói "1 bit" là sai.
- `char` là kiểu nguyên thủy duy nhất không có giá trị âm.
- `String` **không phải** primitive: nó là class (kiểu tham chiếu), chỉ có cú pháp viết tắt `"..."`.

### Wrapper và vì sao entity dùng `Long`

Mỗi primitive có một **wrapper** (`int` ↔ `Integer`, `long` ↔ `Long`, `boolean` ↔ `Boolean`). Wrapper là
đối tượng nên **có thể `null`**. Trong [`ForumThread.java`](../../backend/src/main/java/com/forum/thread/ForumThread.java):

```java
@Id
@GeneratedValue(strategy = GenerationType.IDENTITY)
private Long id;

@Version
private Long version;
```

Trước khi lưu vào database, `id` **chưa tồn tại**. `Long` biểu diễn "chưa có" bằng `null`; `long` thì luôn
là `0` nên Hibernate không phân biệt được "đối tượng mới" với "đối tượng có id = 0".

Quy tắc thực dụng: **field của entity dùng wrapper (`Long`, `Boolean`), biến đếm cục bộ dùng primitive (`int`)**.

### Cái bẫy `==` giữa các wrapper

```java
Long a = 1000L;
Long b = 1000L;
IO.println(a == b);       // false: so sánh địa chỉ hai đối tượng
IO.println(a.equals(b));  // true:  so sánh giá trị
```

(Đã chạy trên Java 25.) Với `String` cũng vậy: luôn dùng `.equals()`. Vì thế trong
[`ThreadPolicy.java`](../../backend/src/main/java/com/forum/thread/ThreadPolicy.java) bạn thấy
`thread.getCreatedBy().getId().equals(userId)` thay vì `==`.

Cái bẫy thứ hai: **unboxing `null`**. `long x = someLongThatIsNull;` ném `NullPointerException`.

### `var`: để compiler suy ra kiểu

```java
var names = List.of("an", "binh");   // List<String>
```

`var` chỉ dùng cho **biến cục bộ**, và kiểu vẫn cố định lúc compile (không phải kiểu động như JavaScript).
Dùng khi vế phải đã nói rõ kiểu; tránh khi nó làm người đọc phải đoán.

## 1.3. Biến, `final`, `static`

```java
int page = 0;                // biến thường, gán lại được
final int max = 100;         // gán lại là lỗi compile
```

`final` xuất hiện khắp nơi trong dự án, ví dụ ở
[`AppProperties`](../../backend/src/main/java/com/forum/shared/config/AppProperties.java) và các service:
field `private final ThreadRepository threadRepository;` nghĩa là sau khi constructor gán xong, dependency
**không bao giờ bị thay**. Đây là nền tảng của constructor injection (bài 05) và giúp class an toàn khi nhiều
luồng cùng dùng.

`static` = thuộc về **class**, không thuộc về từng đối tượng. Xem
[`PaginationConstants.java`](../../backend/src/main/java/com/forum/shared/web/PaginationConstants.java):

```java
public final class PaginationConstants {

    private PaginationConstants() {
        throw new AssertionError("Utility class");
    }

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_PAGE_SIZE = 10;
    public static final int MAX_PAGE_SIZE = 50;
}
```

Hằng số dùng `static final`, tên IN_HOA. Constructor `private` ném lỗi để không ai `new` được: đây là
mẫu **utility class** (chỉ chứa thành viên `static`).

## 1.4. Toán tử

```java
int a = 7, b = 2;
a + b;            // 9
a / b;            // 3    <- CHIA NGUYÊN vì cả hai là int
a % b;            // 1
(double) a / b;   // 3.5  <- ép kiểu trước khi chia
```

`&&` và `||` là **short-circuit**: vế phải chỉ chạy khi cần. Nhờ đó chống được `NullPointerException`:

```java
if (user != null && user.getRole() == UserRole.ADMIN) { ... }
```

Java **không có** `?.` như JavaScript. Muốn an toàn với null: viết `if`, hoặc dùng `Optional` (bài 03).
Toán tử ba ngôi: `String name = (user != null) ? user.getUsername() : "anonymous";`.

## 1.5. Điều khiển luồng

### `if` / `else`

Từ [`SecurityUtils.java`](../../backend/src/main/java/com/forum/shared/security/SecurityUtils.java):

```java
if (authentication == null || !authentication.isAuthenticated()) {
    throw new AuthException("auth.notAuthenticated");
}
```

Kiểu viết này gọi là **guard clause**: kiểm tra điều kiện lỗi trước, thoát sớm, phần còn lại của method
không bị lồng sâu.

### `switch` expression

Từ Java 14, `switch` là **biểu thức** có giá trị, dùng mũi tên, không cần `break`, không "rơi" qua case kế tiếp:

```java
enum ThreadStatus { ACTIVE, LOCKED, ARCHIVED, DELETED }

String label = switch (status) {
    case ACTIVE   -> "đang hoạt động";
    case LOCKED   -> "đã khoá";
    case ARCHIVED -> "lưu trữ";
    case DELETED  -> "đã xoá";
};
```

Với `enum`, compiler kiểm tra **đã phủ hết case chưa**: thêm giá trị mới vào enum mà quên `case` là lỗi biên
dịch (không cần `default`). Dự án dùng đúng mẫu này trong
[`AdminModerationService.java`](../../backend/src/main/java/com/forum/admin/AdminModerationService.java):

```java
ModerationAction action = switch (newStatus) {
    case LOCKED -> ModerationAction.LOCK_THREAD;
    case ACTIVE -> previous == ThreadStatus.LOCKED
        ? ModerationAction.UNLOCK_THREAD
        : ModerationAction.SHOW_THREAD;
    case ARCHIVED -> ModerationAction.ARCHIVE_THREAD;
    case DELETED -> ModerationAction.DELETE_THREAD;
};
```

Và khi giá trị là chuỗi nhập từ người dùng, `default` là chỗ từ chối giá trị lạ
([`ThreadSortFields.java`](../../backend/src/main/java/com/forum/thread/ThreadSortFields.java)):

```java
return switch (sortDir.toUpperCase()) {
    case "ASC" -> Sort.Direction.ASC;
    case "DESC" -> Sort.Direction.DESC;
    default -> throw new ValidationException("thread.sort.invalid");
};
```

`switch` còn có thể khớp **kiểu** và **record** (pattern matching), xem bài 03.

### Vòng lặp

```java
for (int i = 0; i < 10; i++) { ... }          // đếm
for (ForumThread t : threads) { ... }         // for-each: dùng nhiều nhất
while (hasMore) { ... }
```

Phần lớn vòng lặp xử lý danh sách trong dự án được thay bằng **Stream API** (bài 03).

## 1.6. Method

```java
//  modifier | kiểu trả về                | tên              | tham số
    public     ResponseEntity<ApiResponse>  getThreadById(@PathVariable Long id) { ... }
```

`void` = không trả gì. **Nạp chồng (overloading)**: cùng tên, khác danh sách tham số.
[`PageableFactory.java`](../../backend/src/main/java/com/forum/shared/web/PageableFactory.java):

```java
public static Pageable of(int page, int size) {
    return PageRequest.of(page, cappedSize(size));
}

public static Pageable of(int page, int size, Sort sort) {
    return PageRequest.of(page, cappedSize(size), sort);
}

private static int cappedSize(int size) {
    return Math.min(size, PaginationConstants.MAX_PAGE_SIZE);
}
```

Chú ý `cappedSize`: client xin `size=100000` vẫn chỉ nhận tối đa 50 phần tử. Đây là phòng thủ chống người dùng
(hoặc kẻ xấu) làm quá tải server.

## 1.7. Chuỗi (`String`)

`String` là **immutable**: mọi method trả về chuỗi MỚI, không sửa chuỗi cũ.

```java
String s = "abc";
s.toUpperCase();        // trả về "ABC" nhưng s VẪN là "abc"
s = s.toUpperCase();    // phải gán lại
```

Method hay dùng: `length()`, `isEmpty()`, `isBlank()` (coi khoảng trắng là rỗng), `trim()`, `strip()`,
`equals()`, `equalsIgnoreCase()`, `contains()`, `split()`.

### Text block

Ba dấu nháy kép cho phép viết chuỗi nhiều dòng, không cần `+` hay `\n`. Dự án dùng rất nhiều cho JPQL
([`ThreadRepository.java`](../../backend/src/main/java/com/forum/thread/ThreadRepository.java)):

```java
@Query("""
    SELECT t FROM ForumThread t
    WHERE t.status IN :statuses
      AND (t.visibility = :publicVisibility OR t.createdBy.id = :userId OR :isAdmin = true)
    """)
```

Thụt lề được tính theo dòng thụt ít nhất (kể cả dòng đóng `"""`), nên text block không bị dính khoảng trắng thừa.

## 1.8. Comment và Javadoc

```java
// comment một dòng
/* comment nhiều dòng */
/** Javadoc: sinh được tài liệu API, hiện trong IDE khi rê chuột. */
```

Dự án dùng Javadoc ngắn để giải thích **vì sao** (không phải **cái gì**), ví dụ
`/** Identity equality: two instances are the same row when they share a non-null id. */`.

## 1.9. Mẹo tự thử nhanh: một file đầy đủ

Dán đoạn sau vào `Basics.java` và chạy bằng lệnh Docker ở mục 1.1. Nó gom các ý chính của bài:

```java
enum ThreadStatus { ACTIVE, LOCKED, ARCHIVED, DELETED }

void main() {
    Long a = 1000L, b = 1000L;
    IO.println("a == b      : " + (a == b));        // false
    IO.println("a.equals(b) : " + a.equals(b));     // true

    int x = 7, y = 2;
    IO.println("7 / 2 = " + (x / y) + ", (double) 7 / 2 = " + ((double) x / y));

    for (ThreadStatus s : ThreadStatus.values()) {
        String label = switch (s) {
            case ACTIVE   -> "đang hoạt động";
            case LOCKED   -> "đã khoá";
            case ARCHIVED -> "lưu trữ";
            case DELETED  -> "đã xoá";
        };
        IO.println(s + " -> " + label);
    }

    String s1 = "abc";
    s1.toUpperCase();
    IO.println("không gán lại: " + s1);              // abc

    String jpql = """
        SELECT t FROM ForumThread t
        WHERE t.status IN :statuses
        """;
    IO.print(jpql);
}
```

## Lỗi hay gặp (tổng hợp)

| Triệu chứng | Nguyên nhân | Cách sửa |
|---|---|---|
| `a == b` cho `Long` ra `false` dù cùng giá trị | `==` so sánh địa chỉ | dùng `.equals()` |
| `7 / 2` ra `3` | cả hai là `int` | ép kiểu: `(double) 7 / 2` |
| `NullPointerException` khi gán `Long` null cho `long` | unboxing `null` | dùng wrapper hoặc kiểm tra null |
| Gọi `s.trim()` mà `s` không đổi | `String` immutable | gán lại: `s = s.trim()` |
| `switch` báo "does not cover all possible input values" | thiếu `case` (hoặc `default`) | thêm case cho giá trị mới |

## Bài tập / Tự kiểm tra

1. Mở [`ThreadSortFields.java`](../../backend/src/main/java/com/forum/thread/ThreadSortFields.java). Chỉ ra đâu là
   `static final`, `resolve()` trả về kiểu gì, và **vì sao** nó lọc tên cột thay vì nhận thẳng chuỗi từ client.
   *Gợi ý: tên cột đi vào `Sort.by(...)`; nếu không lọc, client chọn được cột bất kỳ (kể cả cột nhạy cảm) hoặc làm sinh lỗi 500.*
2. Viết method `String formatCount(long n)` trả `"999+"` nếu `n > 999`, ngược lại trả `n` dạng chuỗi. Chạy thử bằng Docker.
3. Giải thích vì sao `ForumThread` khai báo `private Long commentCount = 0L;` mà không phải `private long commentCount;`.
   *Gợi ý: nghĩ về cột `NOT NULL` và khi nào Hibernate cần phân biệt "chưa gán" với `0`.*
4. Thêm một giá trị `PINNED` vào enum `ThreadStatus` trong file thử của bạn. Compiler báo gì ở `switch`? Vì sao đó là tính năng, không phải phiền toái?
5. Tại sao `PaginationConstants` có constructor `private` ném `AssertionError`?

## Liên hệ dự án

- `shared/web/PaginationConstants`, `PageableFactory`: hằng số, overloading, phòng thủ đầu vào.
- `thread/ThreadSortFields`, `admin/AdminModerationService`: `switch` expression.
- `thread/ForumThread`: wrapper `Long` và primitive.
- `ForumApplication`: điểm vào của ứng dụng Spring Boot.

---

Tiếp theo: [02. OOP trong Java](02-java-oop.md)
