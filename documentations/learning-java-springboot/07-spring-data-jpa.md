# 07. Spring Data JPA, vệ sinh entity, `@Version`, `Instant` và Flyway

> Mục tiêu: ánh xạ class sang bảng đúng cách, tránh N+1, hiểu **optimistic locking (`@Version`)**, lưu thời gian bằng **`Instant`**,
> và để **Flyway** (không phải Hibernate) sở hữu schema.

## 7.1. Các khái niệm

| Khái niệm | Là gì |
|---|---|
| **JPA** (Jakarta Persistence) | Đặc tả chuẩn: annotation `@Entity`, `@Id`, `@ManyToOne`... (package `jakarta.persistence`) |
| **Hibernate** | Cài đặt JPA phổ biến nhất, thực sự sinh SQL |
| **Spring Data JPA** | Lớp phía trên: bạn khai báo `interface Repository`, Spring **sinh** cài đặt |
| **Entity** | Class ánh xạ một bảng; mỗi instance là một dòng |
| **Persistence context** | "Bộ nhớ đệm phiên" của Hibernate trong một transaction: nó theo dõi entity đã nạp, và **tự ghi các thay đổi khi commit** (*dirty checking*) |

Điều cần nhớ từ đầu: trong transaction, `thread.setTitle("x")` mà không gọi `save()` vẫn được ghi vào DB lúc commit, vì entity đang được Hibernate quản lý.

## 7.2. Entity: ánh xạ class sang bảng

File thật: [`ForumThread.java`](../../backend/src/main/java/com/forum/thread/ForumThread.java) (rút gọn):

```java
@Entity
@Table(name = "threads")
@Getter
@Setter
@NoArgsConstructor
public class ForumThread {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    private Long version;

    @Column(nullable = false, length = 255)
    private String title;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User createdBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ThreadStatus status = ThreadStatus.ACTIVE;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
    ...
}
```

Đọc từng phần:

- `@Id` + `@GeneratedValue(IDENTITY)`: khoá chính do cột `AUTO_INCREMENT` của MySQL sinh. `Long` (wrapper) để biểu diễn "chưa lưu" bằng `null` (bài 01).
- `@Column(nullable = false, length = 255)`: mô tả cột. **Lưu ý**: khi Flyway sở hữu schema (7.7), các giá trị này không tạo bảng nữa mà chỉ để Hibernate **đối chiếu** lúc `validate`.
- `@Enumerated(EnumType.STRING)`: lưu tên enum (`'ACTIVE'`), không lưu số thứ tự. Luôn `STRING`.
- `@PreUpdate`: callback chạy ngay trước câu `UPDATE`, đặt lại `updatedAt`.

### Danh sách "vệ sinh entity" của dự án

| Quy tắc | Vì sao |
|---|---|
| `@Getter` + `@Setter` + `@NoArgsConstructor`, **không** `@Data` | `@Data` sinh `equals/hashCode/toString` theo mọi field, kéo quan hệ LAZY (nạp thêm query) và gây vòng lặp vô hạn với quan hệ hai chiều |
| `equals`/`hashCode` **theo id** (bài 02) | hai instance là "cùng dòng" khi cùng id; `hashCode` hằng số để không đổi khi id được gán sau `save()` |
| `id` và field có thể vắng là **wrapper** (`Long`, `Boolean`) | phân biệt "chưa có" với `0`/`false` |
| `@Enumerated(EnumType.STRING)` | `ORDINAL` vỡ khi chèn giá trị enum ở giữa |
| `fetch = LAZY` cho mọi `@ManyToOne` | mặc định của `@ManyToOne` là EAGER (xem 7.5) |
| **`@Version`** trên entity có nhiều người sửa | chống ghi đè mất dữ liệu (7.4) |
| Thời gian là **`Instant`** | không phụ thuộc múi giờ (7.3) |
| Không bao giờ trả entity thẳng ra JSON | dùng DTO (7.9) |
| Không viết logic nghiệp vụ nặng trong entity; không inject service vào entity | entity là dữ liệu, không phải bean Spring |

Kế hoạch refactor có nhắc tới `BaseEntity` chung (id, version, thời gian); hiện mỗi entity tự khai báo các field này (`ForumThread`, `Comment`, `Topic`).
Gom vào `@MappedSuperclass` là bước cải tiến hợp lý khi lặp lại nhiều.

## 7.3. Thời gian: dùng `Instant`, lưu UTC

### Khái niệm

- **`Instant`**: một **thời điểm tuyệt đối** trên trục thời gian (đếm từ 1970-01-01T00:00:00Z). Không có múi giờ.
- **`LocalDateTime`**: ngày giờ "treo", không biết múi giờ nào, nên không xác định được là thời điểm nào. Nguy hiểm khi server, DB và người dùng ở múi giờ khác nhau.
- **`ZonedDateTime`/`OffsetDateTime`**: thời điểm kèm múi giờ/offset (dùng khi cần hiển thị theo múi giờ cụ thể).

### Quy tắc của dự án

> Lưu và truyền **`Instant` (UTC)**. Chỉ đổi sang múi giờ người dùng ở **giao diện**.

```yaml
spring:
  jpa:
    properties:
      hibernate:
        # Instants are stored as UTC; the JVM/server time zone must not change what is in the database.
        jdbc:
          time_zone: UTC
```

- Cột trong DB là `datetime(6)` (microsecond). `hibernate.jdbc.time_zone: UTC` bảo Hibernate đọc/ghi `Instant` theo UTC, bất kể múi giờ của JVM hay MySQL.
- JSON ra là chuỗi ISO-8601 có `Z`: `"2026-12-02T03:04:05.123456Z"`. Trình duyệt dựng `new Date(...)` đúng ở bất kỳ múi giờ nào.
- Trong test dùng `Clock`/`Instant.now()` hoặc so sánh theo khoảng, đừng so sánh với giá trị cứng theo giờ địa phương.

Cái bẫy: URL JDBC của dự án có `serverTimezone=Asia/Ho_Chi_Minh` (tham số cho driver). Đó là múi giờ phiên làm việc của kết nối; nhờ `hibernate.jdbc.time_zone=UTC`,
giá trị `Instant` lưu ra **vẫn là UTC**. Nếu sau này bạn chuyển sang kiểu `LocalDateTime` thì sự cố lệch giờ xuất hiện ngay.

### Lỗi hay gặp

- Dữ liệu cũ lệch 7 giờ sau khi đổi kiểu cột: từng lưu `LocalDateTime` theo giờ VN, giờ đọc như UTC. Phải **migration** dữ liệu (7.7), không sửa tay.
- `createdAt` thay đổi mỗi lần sửa: thiếu `updatable = false`.

## 7.4. Optimistic locking với `@Version`

### Vấn đề: ghi đè mất dữ liệu (*lost update*)

Hai người cùng mở trang sửa thread. A sửa tiêu đề và lưu. B (vẫn đang giữ bản cũ) sửa nội dung và lưu: nếu không có cơ chế gì, bản của B **ghi đè** và xoá mất thay đổi của A.

### Cách làm: thêm số phiên bản

Thêm cột `version` và `@Version`. Mỗi lần `UPDATE`, Hibernate:

1. thêm điều kiện `WHERE id = ? AND version = ?` (version lúc đọc);
2. tăng `version` lên 1 trong cùng câu lệnh;
3. nếu **không dòng nào bị cập nhật** (ai đó đã đổi `version`), ném `ObjectOptimisticLockingFailureException`.

Gọi là **optimistic** (lạc quan) vì không khoá dòng lúc đọc; chỉ kiểm tra khi ghi, và giả định xung đột hiếm.

### Ví dụ nhỏ chạy được

(Bản demo riêng với H2 trong bộ nhớ, Spring Boot 4.1.0; hai transaction độc lập cùng đọc một dòng.)

```java
@Entity @Table(name = "notes")
public static class Note {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    @Version Long version;
    @Column(nullable = false) String title;
    @Column(nullable = false, updatable = false) Instant createdAt = Instant.now();
}

Note a = tx.execute(s -> repo.findById(id).get());   // version = 0
Note b = tx.execute(s -> repo.findById(id).get());   // version = 0
a.title = "A sửa"; tx.executeWithoutResult(s -> repo.save(a));   // OK, version -> 1
b.title = "B sửa"; tx.executeWithoutResult(s -> repo.save(b));   // ObjectOptimisticLockingFailureException
```

SQL thật Hibernate sinh ra (đã chạy):

```
update notes set title=?,version=? where id=? and version=?
```

Kết quả cuối: `A sửa`, `version = 1`, và B bị từ chối.

### Trong dự án

- `ForumThread`, `Comment`, `Topic` có `@Version private Long version;` (những thứ người dùng sửa đồng thời). Cột được thêm bằng migration
  [`V4__optimistic_locking.sql`](../../backend/src/main/resources/db/migration/V4__optimistic_locking.sql):

```sql
-- Optimistic locking for rows that users edit concurrently (@Version). Bulk counter updates do not touch it.
ALTER TABLE threads  ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE comments ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE topics   ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
```

- Xung đột được `GlobalExceptionHandler` đổi thành **409 Conflict** (bài 08):

```java
/** Someone else changed the same row between our read and write; the client should reload and retry. */
@ExceptionHandler(ObjectOptimisticLockingFailureException.class)
ResponseEntity<ProblemDetail> handleOptimisticLock() {
    return respond(HttpStatus.CONFLICT, problems.text("error.conflict"), Map.of());
}
```

- **Câu lệnh `@Modifying` hàng loạt không tăng `version`**: `incrementViewCount`, `incrementCommentCount`... là `UPDATE ... SET viewCount = viewCount + 1` đi thẳng vào DB.
  Đó là chủ ý: tăng bộ đếm là phép **cộng nguyên tử** ở phía DB, không cần khoá lạc quan, và nếu mỗi lượt xem làm tăng `version` thì người đang sửa bài sẽ liên tục bị xung đột oan.
  Bù lại, khi cần cộng/trừ bộ đếm **luôn** dùng câu `UPDATE` kiểu này, đừng đọc-sửa-ghi qua entity.

### Lỗi hay gặp

- Client gửi lại đúng body cũ mà không tải lại: sẽ lại 409. Frontend phải **tải lại dữ liệu** rồi cho người dùng sửa tiếp.
- Cột `version` là `NULL` ở dòng cũ: thêm cột phải có `NOT NULL DEFAULT 0` (như V4) nếu không Hibernate coi các dòng đó là chưa lưu.
- Muốn ngăn xung đột tuyệt đối (ví dụ trừ tồn kho): dùng `@Lock(PESSIMISTIC_WRITE)` hoặc `UPDATE` có điều kiện, không dựa vào `@Version` với retry vô hạn.

## 7.5. Quan hệ, LAZY/EAGER, N+1 và `@EntityGraph`

```java
@ManyToOne(fetch = FetchType.LAZY)
@JoinColumn(name = "user_id", nullable = false)
private User createdBy;
```

- **LAZY**: chỉ nạp `User` khi bạn thực sự gọi `thread.getCreatedBy().getUsername()`; đến lúc đó Hibernate chạy thêm một câu `SELECT`.
- **EAGER**: nạp ngay cùng entity cha (luôn thêm `JOIN` hoặc câu `SELECT`, kể cả khi không cần).
- **Mặc định của JPA**: `@ManyToOne` và `@OneToOne` là **EAGER**, `@OneToMany` và `@ManyToMany` là LAZY. Vì thế dự án **ghi tường minh `LAZY`** cho `@ManyToOne`.

### Bài toán N+1

Lấy 10 thread rồi duyệt `thread.getCreatedBy()` ở từng thread:

```
SELECT * FROM threads LIMIT 10;        -- 1 câu
SELECT * FROM users WHERE id = ?;      -- lặp 10 lần (mỗi thread một câu)
```

Gọi là **N+1** (1 câu lấy danh sách + N câu lấy quan hệ). Với trang 50 phần tử là 51 truy vấn.

### Cách chữa: `@EntityGraph`

Chỉ định quan hệ nào nạp **cùng lúc** (một câu JOIN) cho **từng truy vấn**, trong khi mặc định vẫn LAZY. Từ
[`ThreadRepository`](../../backend/src/main/java/com/forum/thread/ThreadRepository.java):

```java
@EntityGraph(attributePaths = {"createdBy", "topic"})
@Query("""
    SELECT t FROM ForumThread t
    WHERE t.status IN :statuses
      AND (t.visibility = :publicVisibility OR t.createdBy.id = :userId OR :isAdmin = true)
    """)
Page<ForumThread> findVisibleThreads(
    @Param("statuses") Collection<ThreadStatus> statuses,
    @Param("publicVisibility") Visibility publicVisibility,
    @Param("userId") Long userId,
    @Param("isAdmin") boolean isAdmin,
    Pageable pageable
);
```

`attributePaths` khai báo thuộc tính (và cả đường lồng nhau dạng `thread.createdBy`) cần nạp ngay; tài liệu Spring Data nêu rõ khi có `attributePaths` thì tên graph bị bỏ qua và nó là graph động.
Các lựa chọn khác: `JOIN FETCH` trong JPQL, hoặc DTO projection chỉ lấy cột cần.

Cạm bẫy: `@EntityGraph` vào **collection** (`@OneToMany`) kết hợp phân trang khiến Hibernate phân trang **trong bộ nhớ** (có cảnh báo `HHH000104`); với collection hãy
lấy bằng truy vấn thứ hai theo danh sách id, đúng như `CommentService` làm: một câu lấy comment gốc theo trang, một câu lấy toàn bộ reply cho cả trang bằng `IN :parentIds`.

### `open-in-view: false`

```yaml
spring:
  jpa:
    open-in-view: false
```

Mặc định Spring Boot bật *Open Session In View*: giữ session mở suốt request để template/JSON còn lazy-load được, nghĩa là
**truy vấn SQL có thể xảy ra ở tầng view**, rất khó thấy. Dự án tắt nó. Hậu quả có lợi: truy cập quan hệ LAZY **ngoài transaction** ném
`LazyInitializationException` ngay, buộc bạn nạp dữ liệu bằng `@EntityGraph` hoặc map sang DTO **trong service** (đúng nơi có transaction).

## 7.6. Repository

```java
@Repository
public interface ThreadRepository extends JpaRepository<ForumThread, Long> { ... }
```

Chỉ khai báo `interface`; Spring sinh cài đặt lúc khởi động. `JpaRepository<Entity, KiểuId>` có sẵn `save`, `findById`, `findAll(Pageable)`, `deleteById`, `count`, `existsById`...
(Đây là lý do ở bài 04: repository là interface, khác với service.)

### Query method: đặt tên đúng quy ước là có truy vấn

```java
Optional<User> findByEmail(String email);
boolean existsByUsername(String username);
Long countByStatus(ThreadStatus status);
Page<ForumThread> findByStatusNot(ThreadStatus status, Pageable pageable);
```

Tiền tố `findBy`/`existsBy`/`countBy`/`deleteBy` + tên thuộc tính + từ khoá (`And`, `Or`, `IsNull`, `Like`, `OrderBy...`). Sai tên thuộc tính thì **ứng dụng không khởi động**: lỗi sớm, rõ ràng.

### `@Query` với JPQL (text block, bài 01)

Khi tên method quá dài hay điều kiện phức tạp. **JPQL** viết trên **tên entity và field Java** (`ForumThread`, `t.createdBy.id`), không phải tên bảng/cột.

**Tham số có tên** (`:statuses`, `@Param("statuses")`) luôn được gửi kèm dạng *bind parameter*, **không** nối chuỗi: đây là biện pháp chống **SQL injection**. Không bao giờ ghép chuỗi người dùng vào câu truy vấn.

### `@Modifying` cho UPDATE/DELETE

```java
@Modifying
@Query("UPDATE ForumThread t SET t.viewCount = t.viewCount + 1 WHERE t.id = :id")
void incrementViewCount(@Param("id") Long id);
```

- Chạy thẳng `UPDATE` trong DB, **bỏ qua** persistence context: entity đã nạp trong cùng transaction có thể **cũ** (tài liệu Spring Data nói `EntityManager` không tự bị clear; đặt `clearAutomatically = true` nếu cần).
- Không tăng `@Version` (xem 7.4).
- Phải chạy trong transaction (service có `@Transactional`).
- `GREATEST(t.commentCount - 1, 0)` ở `decrementCommentCount` đảm bảo bộ đếm không âm.

### DTO projection

Khi chỉ cần vài cột, không cần nạp cả entity: Spring Data cho phép trả thẳng `record` (constructor expression):

```java
record ThreadSummary(Long id, String title) {}

@Query("SELECT t.id, t.title FROM ForumThread t WHERE t.status = :status")
List<ThreadSummary> findSummaries(@Param("status") ThreadStatus status);
```

(Ví dụ minh hoạ theo tài liệu Spring Data JPA, chưa dùng trong dự án; dự án map entity → DTO bằng mapper sau khi dùng `@EntityGraph`.)

### Phân trang

Truyền `Pageable` vào, nhận `Page<T>`: Spring chạy thêm một câu `COUNT`. Sắp xếp từ client phải qua **danh sách trắng** (`ThreadSortFields`, bài 06) vì `Sort` đi vào câu truy vấn.

## 7.7. Flyway: schema là code có phiên bản

### Vấn đề với `ddl-auto=update`

Để Hibernate tự sửa schema (`update`) tiện khi học nhưng ở môi trường thật thì:

- Không biết **ai đã đổi gì, khi nào** (không có lịch sử).
- Chỉ **thêm** cột/bảng, không bao giờ đổi tên/xoá; không sửa được dữ liệu cũ.
- Mỗi môi trường (dev, staging, prod) có thể ra schema **khác nhau**.

### Flyway làm gì

**Flyway** theo dõi các file migration đánh phiên bản trong thư mục `db/migration`, chạy file nào **chưa chạy** theo thứ tự, và ghi lại vào bảng `flyway_schema_history`
(version, mô tả, **checksum**, thời điểm). Schema trở thành **code có phiên bản**, nằm cùng repository, review được, chạy lặp lại được trên mọi môi trường.

Cấu hình dự án (`application.yml`) và dependency (`spring-boot-starter-flyway` + `flyway-mysql`, bài 04):

```yaml
spring:
  jpa:
    hibernate:
      # The schema is owned by Flyway (db/migration); Hibernate only checks that entities match it.
      ddl-auto: validate
  flyway:
    enabled: true
    locations: classpath:db/migration
    # Databases created by the old ddl-auto=update already contain the V1 schema: adopt them as-is.
    baseline-on-migrate: true
    baseline-version: 1
```

Các file hiện có trong [`db/migration/`](../../backend/src/main/resources/db/migration/):

| File | Nội dung |
|---|---|
| `V1__baseline.sql` | schema gốc do entity sinh trước khi có Flyway |
| `V2__refresh_tokens.sql` | bảng `refresh_tokens` |
| `V3__outbox_events.sql` | bảng outbox (bài 12) |
| `V4__optimistic_locking.sql` | cột `version` cho `@Version` |

### Quy ước đặt tên

`V<phiên bản>__<mô tả>.sql`: chữ `V` hoa, số phiên bản, **hai** dấu gạch dưới, mô tả (tuỳ ý, dùng `_` thay khoảng trắng). Ví dụ `V5__add_thread_slug.sql`.
(Tài liệu Spring Boot: phiên bản là số cách nhau bằng dấu gạch dưới như `1` hoặc `2_1`.) Còn có *repeatable migration* `R__ten.sql` chạy lại mỗi khi checksum đổi, dùng cho view/procedure.

### Quy tắc vàng

1. **Không bao giờ sửa một migration đã chạy** (ở bất kỳ môi trường nào). Flyway lưu checksum; sửa file sẽ làm khởi động thất bại với lỗi `CHECKSUM_MISMATCH` (cách cứu: hoàn tác thay đổi, hoặc `repair`, chỉ khi bạn hiểu mình đang làm gì). **Muốn đổi, viết migration mới.**
2. **Chỉ đi tới** (forward-only): sai lầm được sửa bằng migration tiếp theo, không "undo".
3. **Mỗi thay đổi entity kèm một migration**. Thêm field vào entity mà không có migration → `validate` làm ứng dụng không chạy.
4. Migration phải **chạy được trên DB đã có dữ liệu**: thêm cột `NOT NULL` cần `DEFAULT` hoặc điền dữ liệu trước (như `version BIGINT NOT NULL DEFAULT 0`).
5. Đổi cột phức tạp: tách thành nhiều bước nhỏ, an toàn khi triển khai dần (thêm cột mới → ghi cả hai → chuyển đọc → xoá cột cũ).

### `ddl-auto: validate`: lưới an toàn

Hibernate không sửa gì, chỉ **kiểm tra** entity khớp schema. Thí nghiệm trên demo: thêm field `slug` vào entity mà quên viết migration, ứng dụng dừng với:

```
Schema validation: missing column [slug] in table [notes]
```

Nghĩa là lỗi lệch giữa code và DB lộ ra ngay lúc khởi động (và trong CI), không phải khi khách hàng bấm nút.

### `baseline-on-migrate` và `baseline-version`

Cơ sở dữ liệu **đã tồn tại** (do `ddl-auto=update` cũ tạo ra) không có bảng `flyway_schema_history`. `baseline-on-migrate: true` bảo Flyway: "gặp schema không rỗng mà chưa có lịch sử thì
**đánh dấu** nó là phiên bản `baseline-version` (ở đây 1) rồi chỉ chạy các migration **lớn hơn** 1". Nhờ vậy `V1__baseline.sql` bị bỏ qua trên DB cũ, còn trên DB **mới tinh** thì V1 chạy bình thường.
Tài liệu Flyway cảnh báo: bật tuỳ chọn này mất lưới an toàn "đừng migrate nhầm database" nên chỉ dùng khi chuyển dự án cũ sang Flyway; sau khi mọi môi trường đã có lịch sử thì có thể tắt.

### Thêm một migration: ví dụ

Muốn thêm cột `pinned` cho thread:

```sql
-- V5__thread_pinned.sql
ALTER TABLE threads ADD COLUMN pinned BIT NOT NULL DEFAULT 0;
```

```java
// trong ForumThread
@Column(nullable = false)
private Boolean pinned = false;
```

Khởi động lại: Flyway chạy `V5`, rồi Hibernate `validate` thấy khớp. (Kiểu `bit` đồng bộ với cách `V1__baseline.sql` ánh xạ `Boolean`.)

### Test migration

[`IntegrationTestBase`](../../backend/src/test/java/com/forum/support/IntegrationTestBase.java) khởi động **MySQL 8.4 thật** bằng Testcontainers: toàn bộ migration chạy từ V1 và
`validate` kiểm tra mọi entity, nên một migration hỏng hay entity lệch schema làm hàng loạt test đỏ. Đây là lý do dự án không dùng H2 cho test tích hợp: SQL và kiểu dữ liệu MySQL khác H2.

### Lỗi hay gặp

| Triệu chứng | Nguyên nhân | Cách sửa |
|---|---|---|
| `Validate failed: Migration checksum mismatch` | sửa file migration đã chạy | hoàn tác file; viết migration mới |
| `Schema validation: missing column [x]` | thêm field mà thiếu migration | thêm `Vn__...sql` |
| `Found non-empty schema(s) without schema history table` | DB cũ chưa baseline | bật `baseline-on-migrate` (đã bật trong dự án) |
| `Detected resolved migration not applied to database` | file migration có version thấp hơn bản đã chạy | đánh lại số phiên bản (lớn hơn bản cao nhất) |
| `Unsupported Database: MySQL 8.x` | thiếu module riêng của DB | thêm `flyway-mysql` |
| Hai người cùng thêm `V5__...` | trùng version giữa các nhánh | đổi số khi merge |

## 7.8. Transaction

`@Transactional` (bài 05) gói method trong một transaction: **tất cả thành công cùng commit, hoặc cùng rollback**.

```java
@Service
@Transactional                       // mặc định cho mọi method của class
public class ThreadService {

    @Transactional(readOnly = true)  // method chỉ đọc
    public Page<ThreadResponse> getThreads(...) { ... }
```

- `readOnly = true`: gợi ý cho Hibernate bỏ dirty checking (nhanh hơn) và tránh ghi nhầm.
- Rollback mặc định chỉ với **unchecked** exception (bài 03). Vì vậy `DomainException extends RuntimeException`: ném lỗi nghiệp vụ là rollback.
- Ghi nhiều bảng **trong một method**: ví dụ `createThread` lưu thread, tăng `threadCount` của topic và ghi sự kiện outbox: hoặc cả ba, hoặc không cái nào.
- Sự kiện gửi Kafka ghi vào bảng outbox **cùng transaction** (`Propagation.MANDATORY` ở `EventPublisher`), nhờ vậy "đã lưu thay đổi" và "đã có sự kiện" luôn đi cùng nhau (bài 12).
- Cache xoá **sau commit** (`ThreadDetailCache.evictAfterCommit`): xoá trước commit thì request khác có thể đọc bản cũ rồi nạp lại vào cache (bài 13).
- Giữ transaction **ngắn**: đừng gọi dịch vụ ngoài chậm (gửi mail, HTTP) khi đang cầm kết nối DB.

## 7.9. Không trả entity ra ngoài

```java
// KHÔNG
return ResponseEntity.ok(threadRepository.findById(id).get());
// ĐÚNG
return threadMapper.toResponse(thread);          // → ThreadResponse (record)
```

Entity có quan hệ LAZY (JSON hoá nó kích hoạt lazy loading hoặc `LazyInitializationException`), có trường nhạy cảm (`User.password`), và gắn chặt API với schema.
Luôn map sang record response **trong service/transaction** (xem bài 06).

## 7.10. Vòng đời entity

```
new ForumThread()  ──save()──▶  managed (đang được quản lý)  ──commit──▶  ghi DB
 (transient)                    │  mọi thay đổi tự ghi (dirty checking)
                                └─ ngoài transaction ──▶ detached (không còn theo dõi)
```

`@PrePersist`/`@PreUpdate` chạy trước lúc `INSERT`/`UPDATE`. Entity **detached** (ví dụ lấy ra khỏi transaction, như `a` và `b` trong ví dụ 7.4)
có thể được `save()` lại: Hibernate `merge` nó, và đó chính là lúc `@Version` so khớp.

## Bài tập / Tự kiểm tra

1. Mở `ForumThread`. Liệt kê field có `@Version`, field nào là `Instant`, field nào là quan hệ LAZY. Vì sao `createdAt` có `updatable = false`?
2. Hai moderator cùng sửa tiêu đề một thread. Mô tả từng bước vì sao người thứ hai nhận 409. Client nên làm gì tiếp?
3. Vì sao `incrementViewCount` dùng `@Modifying @Query` thay vì `thread.setViewCount(thread.getViewCount() + 1)`? Điều gì xảy ra với `version` và với hai request đồng thời?
4. Đếm số câu SQL khi gọi `findVisibleThreads` cho 10 thread có và không có `@EntityGraph`. Bật `spring.jpa.show-sql=true` (hoặc profile `dev`) để quan sát.
5. Thêm field `pinned` như mục 7.7 vào bản **sao** dự án, **không** viết migration rồi khởi động. Thông báo lỗi là gì? Sau đó viết `V5` và chạy lại.
6. Vì sao `V1__baseline.sql` có thể bị bỏ qua trên DB cũ nhưng vẫn chạy trên DB mới? Điều gì xảy ra nếu bạn tắt `baseline-on-migrate` mà chạy trên DB cũ?
7. Giải thích bằng ví dụ tại sao `LocalDateTime` có thể gây lỗi khi server chuyển từ múi giờ này sang múi giờ khác, còn `Instant` thì không.
8. `open-in-view: false` làm lộ ra loại lỗi nào, và bạn sửa nó ở đâu (controller hay service)?

## Liên hệ dự án

- `thread/ForumThread.java`, `comment/Comment.java`, `topic/Topic.java`: entity với `@Version`, `Instant`, `equals` theo id.
- `thread/ThreadRepository.java`: `@EntityGraph`, `@Query` JPQL, `@Modifying`.
- `src/main/resources/db/migration/`: V1 đến V4.
- `application.yml`: `ddl-auto: validate`, `flyway.*`, `open-in-view: false`, `hibernate.jdbc.time_zone: UTC`.
- `shared/error/GlobalExceptionHandler.java`: `ObjectOptimisticLockingFailureException` → 409.
- `src/test/java/com/forum/support/IntegrationTestBase.java`: migration chạy thật trên MySQL.

---

Trước: [06. Spring Boot và REST API](06-spring-boot-rest.md) | Tiếp theo: [08. Validation và Exception](08-validation-exception.md)
