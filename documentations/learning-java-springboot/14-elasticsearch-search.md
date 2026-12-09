# 14. Elasticsearch và tìm kiếm toàn văn

> File tham chiếu (thư mục [`search/`](../../backend/src/main/java/com/forum/search/)):
> [`SearchDocument.java`](../../backend/src/main/java/com/forum/search/SearchDocument.java),
> [`SearchService.java`](../../backend/src/main/java/com/forum/search/SearchService.java) (truy vấn),
> [`SearchIndexer.java`](../../backend/src/main/java/com/forum/search/SearchIndexer.java) (ghi chỉ mục),
> [`SearchIndexListener.java`](../../backend/src/main/java/com/forum/search/SearchIndexListener.java),
> [`SearchReindexer.java`](../../backend/src/main/java/com/forum/search/SearchReindexer.java),
> [`SearchAdminController.java`](../../backend/src/main/java/com/forum/search/SearchAdminController.java),
> [`SearchController.java`](../../backend/src/main/java/com/forum/search/SearchController.java)

**Sau bài này bạn sẽ:**

1. Hiểu vì sao `LIKE '%từ%'` của SQL không đủ và Elasticsearch giải quyết thế nào (inverted index, analyzer, relevance).
2. Phân biệt `text` và `keyword`, `query` và `filter`.
3. Dùng Spring Data Elasticsearch (`@Document`, repository, `NativeQuery`).
4. Giữ chỉ mục đồng bộ với DB (qua sự kiện) và **dựng lại chỉ mục theo yêu cầu** an toàn.
5. Nhận ra lỗi bảo mật điển hình của search: lộ nội dung riêng tư.

---

## 14.1. Vì sao cần search engine

Tìm bài chứa "spring boot" bằng SQL: `WHERE body LIKE '%spring boot%'`.

- **Chậm**: `LIKE '%...%'` không dùng được index B-tree, quét toàn bảng.
- **Cứng**: không bỏ dấu, không biết "run" và "running" cùng gốc, không xếp hạng "bài khớp nhất".
- Không chịu được tìm theo nhiều trường kèm trọng số (tiêu đề quan trọng hơn thân bài).

**Elasticsearch** (ES) là công cụ tìm kiếm phân tán dựa trên **Apache Lucene**, tối ưu cho tìm toàn văn và xếp hạng.

### Inverted index (chỉ mục đảo)

Thay vì "bài viết -> các từ", ES lưu "từ -> các bài viết chứa nó":

```
Doc1: "Spring Boot là framework"
Doc2: "Học Spring Security"

spring    -> [Doc1, Doc2]
boot      -> [Doc1]
security  -> [Doc2]
```

Tìm "spring" là tra thẳng một mục, rất nhanh. Quá trình biến văn bản thành các "từ" gọi là **phân tích (analysis)**: tách từ (tokenizer), chuyển chữ thường, bỏ từ dừng, gốc từ... bởi một **analyzer**. Dự án dùng `standard` analyzer cho `title` và `body`.

### Relevance

Kết quả được **chấm điểm** (BM25 mặc định): từ hiếm trong cả kho nhưng xuất hiện nhiều trong một bài -> điểm cao. Có thể tăng trọng số một trường: `title^2` trong dự án nghĩa là khớp ở tiêu đề có giá trị gấp đôi khớp ở thân bài.

### `text` hay `keyword`?

| Kiểu | Phân tích? | Dùng để |
|---|---|---|
| `text` | Có (tách từ) | Tìm toàn văn: `title`, `body` |
| `keyword` | **Không**, giữ nguyên cả chuỗi | Lọc chính xác, sắp xếp, gom nhóm: `type`, `visibility`, `status`, `topicName` |

Nhầm kiểu là lỗi hay gặp: lọc `term` trên trường `text` thường không khớp vì giá trị đã bị tách và hạ chữ thường.

### Query và filter

Trong truy vấn `bool`:

- `must` / `should`: **tham gia chấm điểm**.
- `filter`: chỉ lọc có/không, **không tính điểm** (và được cache, nhanh hơn). Điều kiện kiểu "chỉ bài công khai", "trạng thái hợp lệ" nên ở `filter`.

### Near real-time

ES không tìm thấy tài liệu ngay lúc ghi mà sau một chu kỳ *refresh* (mặc định ~1 giây). Hệ quả: vừa đăng bài, tìm kiếm có thể chưa thấy trong giây đầu. Kết hợp với việc đồng bộ qua Kafka (bài [12](12-kafka-events.md)), độ trễ cỡ giây là bình thường.

---

## 14.2. Spring Data Elasticsearch

### Mô hình tài liệu: `@Document`

[`SearchDocument`](../../backend/src/main/java/com/forum/search/SearchDocument.java) là một "dòng" của chỉ mục `forum_search`, gộp cả thread và comment:

```java
@Document(indexName = "forum_search")
public class SearchDocument {

    @Id
    private String id; // "thread-{id}" or "comment-{id}"

    @Field(type = FieldType.Keyword)
    private String type; // THREAD or COMMENT

    @Field(type = FieldType.Text, analyzer = "standard")
    private String title; // Only for threads

    @Field(type = FieldType.Text, analyzer = "standard")
    private String body; // Plain text, HTML stripped

    @Field(type = FieldType.Keyword)
    private String visibility; // PUBLIC or PRIVATE

    @Field(type = FieldType.Long)
    private Long ownerId;
    ...
}
```

Các ý tưởng:

- **Tài liệu "phẳng" (denormalized)**: mỗi tài liệu chứa luôn `authorUsername`, `topicName`, `visibility`... để lọc/hiển thị mà không phải "join" như SQL. ES không giỏi join; ta sao chép dữ liệu vào đó. Cái giá: dữ liệu bị trùng lặp, phải **đồng bộ** khi nguồn đổi (14.4).
- **`id` xác định** (`thread-12`, `comment-90`): ghi cùng id nhiều lần chỉ **ghi đè**, nền tảng cho tính **idempotent** (bài 12).
- **Nội dung HTML đã bị tước thẻ** (`Jsoup.parse(html).text()`): ta tìm trên chữ, không tìm trên thẻ `<p>`.
- Mặc định `createIndex = true`: lúc khởi động, nếu chỉ mục chưa có, Spring tạo nó và ghi **mapping** suy ra từ annotation. Mapping của một trường **không sửa được tại chỗ**: đổi kiểu trường nghĩa là tạo chỉ mục mới và **reindex**. Vì thế comment ở trường `createdAt` ghi rõ giữ `LocalDateTime` "để mapping hiện có không đổi".

### Repository

```java
public interface SearchDocumentRepository extends ElasticsearchRepository<SearchDocument, String> {
    List<SearchDocument> findByThreadId(Long threadId);
    void deleteByThreadId(Long threadId);
}
```

Giống Spring Data JPA (bài [07](07-spring-data-jpa.md)): `save`, `saveAll` (ghi hàng loạt qua *bulk API*), `deleteById`, và các method sinh query từ tên.

### Truy vấn phức tạp: `NativeQuery` + `ElasticsearchOperations`

Khi cần `bool`, trọng số, filter, dùng `NativeQuery` với API của client Elasticsearch chính thức ([`SearchService.search`](../../backend/src/main/java/com/forum/search/SearchService.java), rút gọn):

```java
Query multiMatch = Query.of(q -> q
    .multiMatch(m -> m
        .query(query.trim())
        .fields("title^2", "body")));

NativeQuery searchQuery = NativeQuery.builder()
    .withQuery(Query.of(q -> q.bool(boolBuilder.build())))
    .withPageable(pageable)
    .build();

SearchHits<SearchDocument> hits = elasticsearchOperations.search(searchQuery, SearchDocument.class);
```

---

## 14.3. Quyền riêng tư trong tìm kiếm: lỗi nghiêm trọng nhất

Chỉ mục chứa cả bài **PRIVATE**. Nếu truy vấn chỉ có `multi_match`, mọi user tìm "mật khẩu wifi" sẽ thấy nội dung bài riêng tư của người khác. Search là một **đường rò rỉ dữ liệu** hay bị quên vì kiểm quyền thường chỉ viết cho endpoint REST.

Dự án đặt quyền **vào chính truy vấn** (trong `SearchService.search`):

1. **Người xem không phải staff**: `bool.should` = (`visibility == PUBLIC`) **hoặc** (`ownerId == viewerId`), với `minimum_should_match = 1`. Thấy bài công khai và bài của chính mình.
2. **Mọi người**: `filter status IN ThreadStatus.LISTED` (thread đã xoá/ẩn không xuất hiện).
3. **Không phải staff**: comment chỉ hiện khi `visible = true` và `deleted = false`.
4. **Staff** (`ADMIN`/`MODERATOR`) bỏ qua giới hạn riêng tư.
5. `SearchController.search` yêu cầu đã đăng nhập (`@PreAuthorize("isAuthenticated()")`) và truyền `userId`, `isStaff` từ `SecurityContext`, **không bao giờ lấy từ tham số request**.

Từ đây có hệ quả cho việc đồng bộ: comment copy `visibility`, `ownerId`, `status` **của thread** để lọc được. Khi thread đổi (ẩn, khoá, chuyển riêng tư), tất cả comment của nó phải được cập nhật. Vì thế `indexThread` làm cả hai việc:

```java
searchDocumentRepository.save(toThreadDocument(thread));

// Comment documents copy the thread's visibility/status for search filtering,
// so they must be refreshed whenever the thread changes (hide, lock, archive...).
List<SearchDocument> commentDocs = commentDocumentsOf(thread);
if (!commentDocs.isEmpty()) {
    searchDocumentRepository.saveAll(commentDocs);
}
```

Bài học tổng quát: **mỗi bản sao dữ liệu là một chỗ phải bảo vệ và đồng bộ**.

Test: [`SearchIndexerTest`](../../backend/src/test/java/com/forum/search/SearchIndexerTest.java) (đơn vị, mock ES). Chưa có test dựng ES thật để chứng minh bộ lọc riêng tư hoạt động ở mức truy vấn; đó là chỗ trống nên bổ sung (bài tập 5).

---

## 14.4. Giữ chỉ mục đồng bộ: qua sự kiện

Dữ liệu gốc ở MySQL; ES chỉ là bản sao phục vụ tìm kiếm. Dự án không ghi ES trong request mà đi qua sự kiện (bài [12](12-kafka-events.md)):

```
ThreadService/CommentService --(cùng transaction)--> outbox_events
   --> OutboxRelay --> Kafka (forum.thread-events / forum.comment-events)
   --> SearchIndexListener (group "search-index-group") --> SearchIndexer.indexThread / indexComment / delete...
```

[`SearchIndexListener`](../../backend/src/main/java/com/forum/search/SearchIndexListener.java): sự kiện `CREATED/UPDATED/HIDDEN/UNHIDDEN` -> `isUpsert()` = ghi lại; `DELETED` -> xoá. Vì sự kiện chỉ mang `id`, `indexThread(id)` **đọc lại thread mới nhất** (`findByIdWithDetails`) rồi ghi; chạy lại bao nhiêu lần cũng ra cùng kết quả (idempotent). Nếu thread đã `DELETED` trong DB thì `indexThread` tự chuyển sang xoá khỏi chỉ mục.

Nếu ES sập, listener ném exception -> retry -> DLT (bài 12), và outbox/Kafka giữ sự kiện. Khi ES sống lại, chỉ mục bắt kịp. Nhưng nếu có thứ gì đó **sai/lệch** (mất sự kiện, đổi mapping, sửa trực tiếp DB), cách chữa tận gốc là **dựng lại toàn bộ chỉ mục** từ DB.

---

## 14.5. Reindex theo yêu cầu

Chỉ mục luôn có thể bỏ đi và dựng lại từ DB: đó là lý do ES không phải nguồn sự thật. Dự án **không** tự reindex mỗi lần khởi động (tốn tài nguyên, nhân bản N lần khi chạy nhiều instance). Thay vào đó là một endpoint dành cho admin:

```
POST /api/admin/search/reindex          (chỉ ADMIN)
  -> 202 Accepted  (chạy nền)
  -> 409 Conflict  nếu một lần reindex đang chạy
```

[`SearchAdminController`](../../backend/src/main/java/com/forum/search/SearchAdminController.java):

```java
@PostMapping("/reindex")
@PreAuthorize("hasRole('ADMIN')")
public ResponseEntity<ApiResponse> reindex() {
    if (!reindexer.start()) {
        throw new DuplicateResourceException("search.reindex.running");
    }
    return ResponseEntity.status(HttpStatus.ACCEPTED)
        .body(ApiResponse.success(messageUtil.getMessage("search.reindex.started", null)));
}
```

Vì sao `202` chứ không `200`? Việc có thể kéo dài; endpoint chỉ **nhận** yêu cầu rồi trả lời ngay. Test ma trận quyền ([`AccessControlMatrixTest`](../../backend/src/test/java/com/forum/AccessControlMatrixTest.java)) kiểm: moderator -> 403, admin -> 202.

### Chạy nền, không chạy song song: `SearchReindexer`

```java
private final AtomicBoolean running = new AtomicBoolean();

public boolean start() {
    if (!running.compareAndSet(false, true)) {
        return false;
    }
    Thread.ofVirtual().name("search-reindex").start(() -> {
        try {
            searchService.reindexAll();
        } catch (Exception e) {
            log.error("Reindex failed", e);
        } finally {
            running.set(false);
        }
    });
    return true;
}
```

- `AtomicBoolean.compareAndSet(false, true)`: thao tác nguyên tử "nếu đang rảnh thì chiếm"; hai admin bấm cùng lúc chỉ một người thắng.
- `Thread.ofVirtual()`: **virtual thread** của Java 21+ (bài [03](03-java-advanced.md)): tác vụ chủ yếu chờ I/O (DB, ES) nên rất hợp, không chặn thread của Tomcat.
- `finally { running.set(false) }`: dù lỗi cũng nhả khoá, nếu không sẽ không bao giờ reindex lại được.
- Giới hạn: "một lần mỗi instance". Nhiều instance cần khoá phân tán.

### Thuật toán: theo trang, ghi hàng loạt

[`SearchIndexer.reindexAll`](../../backend/src/main/java/com/forum/search/SearchIndexer.java):

```java
Pageable page = PageRequest.of(0, REINDEX_PAGE_SIZE, Sort.by("id"));   // 200
Page<ForumThread> threads;
do {
    threads = threadRepository.findByStatusNot(ThreadStatus.DELETED, page);
    try {
        List<SearchDocument> docs = new ArrayList<>();
        for (ForumThread thread : threads) {
            docs.add(toThreadDocument(thread));
            docs.addAll(commentDocumentsOf(thread));
        }
        searchDocumentRepository.saveAll(docs);                         // một lần bulk cho cả trang
        docs.forEach(doc -> indexedIds.add(doc.getId()));
    } catch (Exception e) {
        complete = false;
        log.error("Failed to index threads page {}: {}", page.getPageNumber(), e.getMessage(), e);
    }
    page = threads.nextPageable();
} while (threads.hasNext());

if (complete) {
    pruneStaleDocuments(indexedIds);
} else {
    log.warn("Reindex incomplete; skipping prune so existing documents stay searchable");
}
```

Ba quyết định đáng học:

1. **Chia trang (200 thread) + `saveAll` (bulk)**: không nạp cả DB vào RAM, và mỗi trang là **một** request bulk tới ES thay vì hàng trăm request lẻ. Chạy theo thứ tự `id` để trang ổn định.
2. **`@EntityGraph(attributePaths = {"createdBy", "topic"})`** trên `findByStatusNot`: nạp luôn tác giả và topic bằng join, tránh **N+1** (một query cho thread rồi N query cho mỗi `createdBy`/`topic`, bài [07](07-spring-data-jpa.md)). `findActiveByThreadIdForSearch` cũng `@EntityGraph("createdBy")` cho comment.
3. **Chỉ xoá bản ghi thừa ("prune") khi toàn bộ chạy thành công.** Sau khi ghi hết, tài liệu nào trong ES **không** còn nguồn trong DB (thread bị xoá) thì bị xoá. Nhưng nếu một trang lỗi, ta *không* prune: nếu prune khi dữ liệu chưa đủ, chỉ mục sẽ **bị thu hẹp sai**, tìm kiếm mất bài hợp lệ. "Thà dư còn hơn thiếu" khi thất bại giữa chừng.

### Điểm còn có thể cải thiện (đọc kỹ code, thử sức)

- `commentDocumentsOf(thread)` gọi một truy vấn comment **cho mỗi thread** (1 + 200 truy vấn mỗi trang). Có thể gom bằng một truy vấn `WHERE thread.id IN (:ids)` cho cả trang.
- `reindexAll` được đánh dấu `@Transactional(readOnly = true)`: một transaction/kết nối DB giữ suốt thời gian reindex.
- `pruneStaleDocuments` đọc tối đa **10.000** tài liệu (`PageRequest.of(0, 10_000)`, đúng giới hạn `max_result_window` mặc định của ES); chỉ mục lớn hơn thì phần vượt không được dọn. Cách đúng cho quy mô lớn: đánh dấu `reindexVersion` rồi `delete by query`, hoặc dựng **chỉ mục mới + alias** rồi đổi alias (zero-downtime).
- Trong lúc reindex, sự kiện mới vẫn chạy song song và có thể ghi đè bằng dữ liệu cũ hơn một chút; vì đều đọc lại DB nên thường tự hội tụ.

---

## 14.6. Sự cố và lỗi hay gặp

| Vấn đề | Triệu chứng | Cách xử lý |
|---|---|---|
| Lộ nội dung riêng tư | Search trả bài PRIVATE của người khác | Quyền nằm trong truy vấn, test với nhiều vai trò |
| Dùng `term` trên trường `text` | Không ra kết quả dù có dữ liệu | Lọc trên `keyword`; tìm trên `text` bằng `match` |
| Đổi mapping tại chỗ | Lỗi khi ghi hoặc dữ liệu lạ | Tạo chỉ mục mới + reindex (+ alias) |
| ES chậm/sập làm hỏng request | Đăng bài lỗi vì không index được | Index bất đồng bộ qua sự kiện (không trong request) |
| Chỉ mục lệch DB | Bài đã xoá vẫn hiện, bài mới không hiện | Reindex theo yêu cầu, prune an toàn |
| `from + size` quá 10.000 | Lỗi `max_result_window` | Giới hạn phân trang; dùng `search_after` nếu cần sâu |
| ES không bảo mật | Ai vào được cổng 9200 cũng đọc/xoá chỉ mục | Không publish ra Internet; bật security ở môi trường thật |

Trong [`compose.yaml`](../../docker/compose.yaml) ES chạy `xpack.security.enabled=false` và chỉ bind `127.0.0.1:9200`: ổn cho môi trường phát triển. Môi trường thật phải bật xác thực/TLS hoặc đặt trong mạng nội bộ kín.

---

## 14.7. Bài tập

**Bài 1 (quan sát).** Với stack đang chạy:
```bash
curl -s 'http://localhost:9200/forum_search/_count'
curl -s 'http://localhost:9200/forum_search/_mapping?pretty'
```
Đối chiếu mapping với `@Field` trong `SearchDocument`: trường nào là `keyword`, trường nào là `text`?

**Bài 2 (suy luận).** Query `term` trên `topicName` với giá trị `general discussion` (chữ thường) có khớp topic "General Discussion" không? Với `match` trên `title` thì sao? Vì sao?

**Bài 3 (bảo mật).** Admin chuyển thread từ PUBLIC sang PRIVATE. Liệt kê chuỗi bước làm cho kết quả search của user khác không còn thấy thread **và các comment** của nó. Bước nào dễ bị bỏ sót nhất?

**Bài 4 (hiệu năng).** Viết lại `commentDocumentsOf` để lấy comment của cả một trang thread bằng đúng **một** truy vấn (`IN`), rồi nhóm theo thread. Dùng log SQL để so sánh số truy vấn trước/sau.

**Bài 5 (kiểm thử).** Thiết kế test tích hợp dùng Elasticsearch container thật (Testcontainers) chứng minh: user B không tìm thấy bài PRIVATE của user A, nhưng A thì thấy; staff thì thấy. Test này cần thêm gì ở `IntegrationTestBase` (bài [11](11-testing.md)), vì hiện tại `SearchService` đang bị `@MockitoBean`?

<details>
<summary>Gợi ý đáp án</summary>

- Bài 2: `term` không phân tích đầu vào và `keyword` giữ nguyên chữ hoa/thường -> `general discussion` không khớp "General Discussion". `match` trên trường `text` thì phân tích cả đầu vào lẫn dữ liệu (chữ thường, tách từ), nên khớp.
- Bài 3: cập nhật DB -> sự kiện `UPDATED` -> `indexThread` ghi lại thread **và** `saveAll` comment (copy `visibility`); dễ sót là việc cập nhật comment (đã được xử lý trong `indexThread`); nếu chỉ ghi thread thì comment vẫn lộ.
- Bài 5: container `elasticsearch` (`xpack.security.enabled=false`, single-node), property `spring.elasticsearch.uris`, bỏ `@MockitoBean` cho `SearchService` ở lớp test mới (khác context), tự gọi `indexThread`.
</details>

---

## 14.8. Liên hệ dự án

| Mục | File |
|---|---|
| Mô hình chỉ mục | [`SearchDocument`](../../backend/src/main/java/com/forum/search/SearchDocument.java), [`SearchDocumentRepository`](../../backend/src/main/java/com/forum/search/SearchDocumentRepository.java) |
| Truy vấn, quyền riêng tư | [`SearchService`](../../backend/src/main/java/com/forum/search/SearchService.java) |
| Index, xoá, reindex | [`SearchIndexer`](../../backend/src/main/java/com/forum/search/SearchIndexer.java) |
| Endpoint | [`SearchController`](../../backend/src/main/java/com/forum/search/SearchController.java) (`GET /api/search`), [`SearchAdminController`](../../backend/src/main/java/com/forum/search/SearchAdminController.java) (`POST /api/admin/search/reindex`) |
| Chạy nền, chống song song | [`SearchReindexer`](../../backend/src/main/java/com/forum/search/SearchReindexer.java) |
| Đồng bộ từ Kafka | [`SearchIndexListener`](../../backend/src/main/java/com/forum/search/SearchIndexListener.java) |
| Truy vấn chống N+1 | [`ThreadRepository`](../../backend/src/main/java/com/forum/thread/ThreadRepository.java), [`CommentRepository`](../../backend/src/main/java/com/forum/comment/CommentRepository.java) |
| Cấu hình | [`application.yml`](../../backend/src/main/resources/application.yml) (`spring.elasticsearch.uris`), [`compose.yaml`](../../docker/compose.yaml) |

## Nguồn tham khảo

- Spring Data Elasticsearch Reference: https://docs.spring.io/spring-data/elasticsearch/reference/ (mục *Elasticsearch Object Mapping*, *Elasticsearch Operations*, *Elasticsearch Repositories*)
- Elasticsearch Guide: Text analysis, Mapping, Query DSL (`bool`, `multi_match`): https://www.elastic.co/docs/
- Elasticsearch Guide, Reindex API và alias: https://www.elastic.co/docs/api/doc/elasticsearch/
- Bài [12](12-kafka-events.md) (sự kiện, idempotency) và [09](09-spring-security-jwt.md) (xác thực) trong lộ trình này.
