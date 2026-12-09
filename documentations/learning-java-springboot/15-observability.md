# 15. Observability: Actuator, Micrometer, log có cấu trúc (tuỳ chọn)

> Bài tuỳ chọn, đọc sau khi đã chạy được dự án. File tham chiếu:
> [`application.yml`](../../backend/src/main/resources/application.yml) (mục `management`, `logging`),
> [`logback-spring.xml`](../../backend/src/main/resources/logback-spring.xml),
> [`SecurityConfig.java`](../../backend/src/main/java/com/forum/auth/SecurityConfig.java),
> [`docker/backend/Dockerfile`](../../docker/backend/Dockerfile),
> [`docker/k8s/backend-deployment.yaml`](../../docker/k8s/backend-deployment.yaml),
> [`docker/nginx/nginx.conf`](../../docker/nginx/nginx.conf)

**Sau bài này bạn sẽ:**

1. Phân biệt monitoring và observability; biết ba loại tín hiệu: log, metric, trace.
2. Dùng Spring Boot Actuator, hiểu **liveness** khác **readiness** thế nào và vì sao điều đó quan trọng với Kubernetes/Docker.
3. Biết Micrometer đo gì, đặt tên/tag ra sao và cạm bẫy cardinality.
4. Biết cách bật log có cấu trúc (JSON) và viết log hữu ích, không lộ bí mật.

Điều quan trọng cần nói trước: **dự án hiện chỉ làm phần nền** (health probes, log ra console và file xoay vòng). Metrics tuỳ biến, Prometheus và tracing **chưa được cấu hình**; các mục đó trong bài là kiến thức mở rộng, được đánh dấu rõ.

---

## 15.1. Khái niệm: monitoring và observability

- **Monitoring**: theo dõi những câu hỏi **bạn đã biết trước** ("CPU bao nhiêu?", "có lỗi 5xx không?") và báo động khi vượt ngưỡng.
- **Observability**: khả năng trả lời những câu hỏi **chưa biết trước** ("vì sao đúng user này thấy chậm lúc 14:03?") chỉ bằng dữ liệu hệ thống phát ra.

Ba tín hiệu cổ điển:

| Tín hiệu | Là gì | Trả lời | Ví dụ |
|---|---|---|---|
| **Log** | Bản ghi sự kiện rời rạc kèm văn bản | "Chuyện gì đã xảy ra?" | `Refresh token reuse detected for user id=7` |
| **Metric** | Con số theo thời gian, tổng hợp | "Bao nhiêu / nhanh chậm ra sao?" | số request/giây, p95 độ trễ, kích thước pool DB |
| **Trace** | Đường đi của **một** request qua nhiều thành phần | "Chậm ở khâu nào?" | request -> controller -> MySQL -> Redis -> Kafka |

Log trả lời *tại sao*, metric trả lời *có vấn đề không và mức nào*, trace trả lời *ở đâu*. Dự án có nhiều thành phần (MySQL, Redis, Kafka, ES, WebSocket), nên một request người dùng chạm nhiều nơi: chính loại hệ thống cần cả ba tín hiệu.

---

## 15.2. Spring Boot Actuator

Thêm `spring-boot-starter-actuator` (đã có trong `pom.xml`) là có các endpoint vận hành dưới `/actuator`. Không phải endpoint nào cũng được phơi ra HTTP:

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,info
```

Chỉ `health` và `info` được phơi ra web. Đây là nguyên tắc **tối thiểu hoá bề mặt**: `env` (biến môi trường), `heapdump`, `beans`, `mappings`, `loggers`... có thể lộ bí mật hoặc cho phép thay đổi hệ thống. Tài liệu Spring ghi rõ `exposure.include=*` chỉ nên dùng khi endpoint được bảo vệ bằng tường lửa hoặc cách khác.

### `health` và trạng thái

`GET /actuator/health` trả `{"status":"UP"}` khi mọi *health indicator* đều UP; chỉ cần một cái DOWN thì tổng thể DOWN (HTTP 503). Spring tự phát hiện indicator theo thư viện có trên classpath: DB (`db`), `redis`, `elasticsearch`, `diskSpace`, `mail`...

Mức chi tiết do `management.endpoint.health.show-details` quyết định (`never` | `when-authorized` | `always`; mặc định `never`):

```yaml
management:
  endpoint:
    health:
      show-details: when_authorized      # profile mặc định
      probes:
        enabled: true
# profile docker
management:
  endpoint:
    health:
      show-details: never
```

- `never` ở profile Docker: người ngoài chỉ thấy `{"status":"UP"}`, không biết bạn dùng DB/ES nào, phiên bản gì.
- `when-authorized` ở profile mặc định: theo tài liệu, nếu **không cấu hình `roles`**, **mọi user đã đăng nhập** coi là được phép. Vì `SecurityConfig` mở `permitAll()` cho `/actuator/health/**`, nhưng filter JWT vẫn nhận diện người có token, nên trong profile không phải docker, nhiều khả năng một user thường có token cũng xem được chi tiết (suy luận từ tài liệu, chưa chạy thử profile này). Muốn chặt hơn: `management.endpoint.health.roles: ADMIN`.

Ở thực tế dự án (đã chạy thử trong container backend):

```
GET /actuator/health            -> {"groups":["liveness","readiness"],"status":"UP"}
GET /actuator/health/liveness   -> {"status":"UP"}
GET /actuator/health/readiness  -> {"status":"UP"}
```

Trên đường công khai qua nginx thì `/actuator/` trả **404** (xem `location /actuator/` trong `nginx.conf`: "Actuator is for in-network health checks only; never expose it through the public entry point"). Hai lớp phòng thủ: mạng (nginx chặn) và ứng dụng (chỉ phơi `health,info`, ẩn chi tiết).

Một lựa chọn thêm cho môi trường thật: đặt actuator ở **cổng quản trị riêng** (`management.server.port=8081`) không publish ra ngoài, và/hoặc dùng `EndpointRequest` để yêu cầu role riêng cho các endpoint actuator.

---

## 15.3. Liveness và Readiness: khác nhau ở đâu?

Hai câu hỏi khác nhau mà hạ tầng (Kubernetes, Docker) cần hỏi ứng dụng:

| Probe | Câu hỏi | Nếu thất bại | Spring Boot |
|---|---|---|---|
| **Liveness** | "Tiến trình còn **sống** và không bị kẹt không?" | Hạ tầng **khởi động lại** container | `/actuator/health/liveness` |
| **Readiness** | "Đã **sẵn sàng nhận lưu lượng** chưa?" | Hạ tầng **ngừng gửi request** tới nó (không restart) | `/actuator/health/readiness` |
| **Startup** (k8s) | "Đã khởi động xong chưa?" (cho ứng dụng khởi động chậm) | Chưa chạy liveness | dùng chung endpoint liveness |

Spring Boot lấy trạng thái từ `ApplicationAvailability` (`LivenessState`, `ReadinessState`) và công bố chúng thành hai *health group*. Bật bằng `management.endpoint.health.probes.enabled=true` (dự án đã bật và nó cũng tự bật khi phát hiện chạy trên Kubernetes).

### Quy tắc vàng: liveness KHÔNG phụ thuộc dịch vụ ngoài

Tài liệu Spring Boot nêu rõ: *liveness không nên phụ thuộc health check của hệ thống bên ngoài*. Lý do: nếu MySQL sập và liveness phụ thuộc MySQL, Kubernetes sẽ **restart toàn bộ các pod backend**, tạo thảm hoạ dây chuyền (restart cũng không chữa được MySQL, lại còn làm mất cache và kết nối). Liveness chỉ nên phản ánh "tiến trình tự nó có hỏng không" (deadlock, mất trạng thái nội bộ).

Readiness thì tuỳ: mặc định Spring Boot **không** thêm indicator ngoài vào readiness; bạn có thể thêm (`management.endpoint.health.group.readiness.include=readinessState,db`) nếu muốn "DB chết thì ngừng nhận traffic". Cân nhắc: nếu DB chung cho mọi pod, loại tất cả pod khỏi cân bằng tải cũng không giúp gì; còn nếu một pod tự mất kết nối riêng thì loại nó là hợp lý.

### Dự án dùng thế nào

Kubernetes ([`backend-deployment.yaml`](../../docker/k8s/backend-deployment.yaml)):

```yaml
# startupProbe gives a slow start (Flyway, ES) room without loosening the liveness probe.
startupProbe:
  httpGet: {path: /actuator/health/liveness, port: 8080}
  periodSeconds: 5
  failureThreshold: 36
livenessProbe:
  httpGet: {path: /actuator/health/liveness, port: 8080}
  periodSeconds: 30
readinessProbe:
  httpGet: {path: /actuator/health/readiness, port: 8080}
  periodSeconds: 10
```

- `startupProbe` cho phép khởi động chậm (Flyway migrate, kết nối ES) tối đa `5s x 36 = 180s` mà không cần nới lỏng liveness.
- Liveness mỗi 30 giây; readiness mỗi 10 giây.

Docker Compose và Dockerfile dùng `GET /actuator/health` (tổng hợp) cho `HEALTHCHECK`; `depends_on` với `condition: service_healthy` để backend chỉ khởi động sau khi MySQL/ES/Kafka/Redis khoẻ. Nghĩa là health tổng hợp của backend phụ thuộc cả ES, Redis...: đúng cho "compose có chạy được không" nhưng **khác** mục đích của liveness trên Kubernetes. Hai tình huống, hai endpoint khác nhau.

---

## 15.4. Micrometer: đo đạc

**Micrometer** là "SLF4J của metrics": một API chung để ghi metric, và các *registry* đẩy chúng tới hệ thống giám sát cụ thể (Prometheus, Datadog, CloudWatch, OpenTelemetry...). Spring Boot Actuator tích hợp sẵn: thêm một registry vào classpath là có metrics.

### Các loại meter

| Meter | Ý nghĩa | Ví dụ |
|---|---|---|
| **Counter** | Chỉ tăng | số request, số lần phát hiện reuse refresh token |
| **Gauge** | Giá trị tức thời lên/xuống | kích thước hàng đợi, số kết nối đang mở |
| **Timer** | Số lần + tổng thời gian + phân phối (percentile) | thời gian xử lý một request |
| **DistributionSummary** | Như Timer nhưng cho đại lượng không phải thời gian | kích thước payload |

### Metric có sẵn không cần viết code

Với Actuator + registry, Boot tự đo: JVM (bộ nhớ, GC, thread), `http.server.requests` (mỗi endpoint, status, độ trễ), pool kết nối HikariCP, Lettuce (Redis), và client/consumer Kafka. Chỉ cần phơi chúng ra.

### Phơi ra cho Prometheus (kiến thức mở rộng, dự án CHƯA có)

Thêm `micrometer-registry-prometheus` và đưa `prometheus` vào danh sách `exposure.include`:

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,info,prometheus
```

`GET /actuator/prometheus` trả văn bản định dạng Prometheus; Prometheus **kéo (scrape)** định kỳ. Endpoint này **phải** nằm trong mạng nội bộ hoặc có xác thực: nó lộ cấu trúc nội bộ của ứng dụng.

### Ví dụ tự đo (minh hoạ, KHÔNG có trong mã nguồn)

Giả sử muốn đếm số lần phát hiện dùng lại refresh token (dấu hiệu bị trộm). Trong `RefreshTokenService` có thể thêm:

```java
private final Counter reuseDetected;

public RefreshTokenService(RefreshTokenRepository repository, JwtProperties properties, MeterRegistry registry) {
    this.repository = repository;
    this.lifetimeMs = properties.refreshExpirationMs();
    this.reuseDetected = Counter.builder("auth.refresh.reuse.detected")
        .description("Refresh token reuse attempts (family revoked)")
        .register(registry);
}
...
if (current.getStatus() != RefreshTokenStatus.ACTIVE) {
    repository.updateStatusByFamilyId(current.getFamilyId(), RefreshTokenStatus.REVOKED);
    reuseDetected.increment();
    ...
}
```

Và gauge cho số sự kiện outbox đang chờ (bài [12](12-kafka-events.md)): nếu con số này tăng mãi, Kafka hoặc relay đang có vấn đề, một cảnh báo rất đáng giá.

### Tên và tag

Micrometer dùng quy ước **chữ thường, ngăn cách bằng dấu chấm** (`auth.refresh.reuse.detected`); mỗi registry tự đổi sang dạng hợp với hệ của nó (Prometheus: `auth_refresh_reuse_detected_total`). **Tag** (nhãn) cho phép cắt lát: `http.server.requests{uri="/api/threads", status="200"}`.

**Cạm bẫy cardinality**: mỗi tổ hợp giá trị tag tạo một time series riêng. **Không bao giờ** dùng giá trị không giới hạn làm tag (`userId`, email, URL có id, nội dung lỗi): hàng triệu series làm hệ giám sát chết và hoá đơn tăng vọt. Tag chỉ nên có tập giá trị nhỏ, cố định (status, loại sự kiện, tên cache). Spring Boot dùng *template* URI (`/api/threads/{id}`) chứ không phải URI thật cho `http.server.requests` vì lý do này.

---

## 15.5. Log: viết sao cho hữu ích

### Cấu hình hiện tại

[`logback-spring.xml`](../../backend/src/main/resources/logback-spring.xml) khai báo ba appender: console, file `application.log` (xoay vòng theo kích thước 10MB và ngày, giữ 10 file, tối đa 100MB) và file `error.log` (chỉ mức ERROR). Thư mục log lấy từ `logging.file.path` (docker: `/app/logs`, volume `backend_logs`). Mức log: `com.forum` = INFO (DEBUG ở profile `dev`), `org.springframework.security` = WARN (profile docker).

### Mức log

| Mức | Dùng cho |
|---|---|
| `ERROR` | Lỗi cần người xem: một thao tác thất bại ngoài ý muốn |
| `WARN` | Bất thường nhưng đã xử lý được; **sự kiện bảo mật** (reuse token, đăng nhập Google bị từ chối) |
| `INFO` | Mốc nghiệp vụ quan trọng, không lặp theo từng request |
| `DEBUG`/`TRACE` | Chẩn đoán chi tiết; tắt ở môi trường thật |

Ví dụ thật trong dự án: `log.warn("Refresh token reuse detected for user id={}; family revoked", current.getUserId())` ([`RefreshTokenService`](../../backend/src/main/java/com/forum/auth/RefreshTokenService.java)). Nó có ngữ cảnh (id user), mức hợp lý (WARN), và tham số hoá.

### Quy tắc

1. **Log tham số hoá** (`log.info("Created thread id={}", id)`), không nối chuỗi: tránh tốn công tạo chuỗi khi mức bị tắt.
2. **Không bao giờ log bí mật**: mật khẩu, access/refresh token, header `Authorization`, cookie, số thẻ, JWT secret. Log `userId`, không log token. Đây là nguồn rò rỉ phổ biến vì log thường được sao chép sang hệ thống khác với kiểm soát truy cập lỏng hơn.
3. **Không log dữ liệu cá nhân** không cần thiết (email, số điện thoại). Dự án log `user id`.
4. **Ghi cả ngữ cảnh khi bắt lỗi**: `log.error("... {}", id, exception)` để có stacktrace; đừng nuốt exception chỉ để log một dòng.
5. **Một sự kiện, một dòng** (dễ grep); tránh log trong vòng lặp nóng.
6. Log để **ai đó hành động được**: nếu không ai đọc và không ai hành động, đừng log ERROR.

### Log có cấu trúc (JSON), tuỳ chọn

Log văn bản khó truy vấn ("tìm mọi lỗi của user 7 trong 1 giờ"). **Log có cấu trúc** xuất mỗi dòng là một JSON; công cụ log tập trung (Elasticsearch/Loki...) lập chỉ mục từng trường. Spring Boot (từ 3.4) hỗ trợ sẵn:

```yaml
logging:
  structured:
    format:
      console: ecs        # hoặc logstash, gelf
```

Mỗi dòng log thành JSON có `@timestamp`, `log.level`, `message`, `service.name`...; mọi cặp trong **MDC** cũng được thêm vào. (Định dạng `ecs` là Elastic Common Schema.)

Chú ý với dự án: vì `logback-spring.xml` **tự khai báo** appender với `PatternLayout` văn bản, thuộc tính trên **không có tác dụng** nếu bạn không đổi cấu hình tự viết. Theo tài liệu Spring Boot, khi dùng cấu hình log tuỳ biến, bạn thay encoder bằng `StructuredLogEncoder`:

```xml
<encoder class="org.springframework.boot.logging.logback.StructuredLogEncoder">
    <format>${CONSOLE_LOG_STRUCTURED_FORMAT}</format>
    <charset>${CONSOLE_LOG_CHARSET}</charset>
</encoder>
```

(Mục này **chưa được chạy thử** trong dự án.)

### Correlation ID (mã tương quan)

Một request đi qua nhiều lớp; để gom mọi dòng log của **một** request, gắn một mã (MDC) vào mỗi dòng. Khi có Micrometer Tracing, `traceId`/`spanId` tự vào MDC và bạn dùng `logging.pattern.correlation` để in ra. Không có tracing, bạn có thể tự thêm một `OncePerRequestFilter` sinh `requestId`, đặt `MDC.put("requestId", ...)` và trả nó trong header phản hồi để người dùng báo lỗi kèm mã. (Dự án chưa có.)

---

## 15.6. Trace (kiến thức mở rộng)

**Distributed tracing**: mỗi request nhận một `traceId`; mỗi bước (gọi DB, gọi Redis, gửi Kafka) là một *span* con. Công cụ vẽ ra "biểu đồ thác" cho biết 300ms của request này nằm ở đâu. Trong hệ sinh thái Spring: **Micrometer Tracing** + cầu nối **OpenTelemetry** + một backend (Tempo, Jaeger, Zipkin). Hệ thống chỉ có một backend nguyên khối như dự án này thì giá trị lớn nhất của trace là nhìn xuyên qua DB, Redis, Kafka; chưa cần nếu log và metric đã đủ. Dự án chưa dùng.

---

## 15.7. Cảnh báo (alert) và SLO: ý tưởng

Dữ liệu chỉ có ích khi dẫn tới hành động. Vài cảnh báo đáng giá cho dự án này (đều **chưa có**, là gợi ý):

| Tín hiệu | Ngưỡng ví dụ | Ý nghĩa |
|---|---|---|
| Tỷ lệ 5xx của `http.server.requests` | > 1% trong 5 phút | lỗi phía server |
| p95 độ trễ `/api/threads` | > 500 ms | chậm, kiểm cache/DB |
| Số `outbox_events` PENDING / FAILED | tăng liên tục / > 0 | Kafka hoặc relay có vấn đề |
| Lag consumer Kafka, số bản ghi vào `*-dlt` | > 0 | listener đang lỗi |
| Reuse refresh token tăng đột biến | tăng bất thường | có thể đang bị tấn công |
| Redis hit ratio thấp | thấp kéo dài | cache vô dụng |

**SLO** (Service Level Objective) là mục tiêu đo được, ví dụ "99,5% request thành công trong 30 ngày". Cảnh báo tốt gắn với SLO (người dùng bị ảnh hưởng), không gắn với mọi chỉ số kỹ thuật (CPU 80% có thể hoàn toàn bình thường).

---

## 15.8. Bài tập

**Bài 1 (quan sát).** Với stack đang chạy:
```bash
docker exec forum-backend wget -qO- http://localhost:8080/actuator/health
docker exec forum-backend wget -qO- http://localhost:8080/actuator/health/liveness
docker exec forum-backend wget -qO- http://localhost:8080/actuator/health/readiness
curl -i http://localhost:8888/actuator/health
```
Giải thích vì sao lệnh cuối trả 404 trong khi ba lệnh đầu trả `UP`.

**Bài 2 (suy luận).** Nếu đưa kiểm tra MySQL vào *liveness* và MySQL sập 2 phút, điều gì xảy ra với các pod backend trên Kubernetes? Vì sao tệ?

**Bài 3 (phân biệt).** Với mỗi trường hợp, probe nào nên thất bại: (a) ứng dụng đang chạy Flyway migration 60 giây; (b) deadlock làm mọi thread HTTP kẹt; (c) Elasticsearch tạm sập nhưng đăng bài và đọc bài vẫn chạy (search thì không).

**Bài 4 (code).** Thêm Counter `auth.refresh.reuse.detected` như 15.4 và viết test kiểm đếm tăng 1 sau khi dùng lại token đã `ROTATED` (gợi ý: `SimpleMeterRegistry` trong unit test).

**Bài 5 (cấu hình).** Thêm `management.endpoint.health.roles: ADMIN` và `show-details: when_authorized` ở profile mặc định. Viết test (xem bài [11](11-testing.md)) chứng minh user thường gọi `/actuator/health` không thấy trường `components`, admin thì thấy.

**Bài 6 (an toàn).** Liệt kê các endpoint Actuator nguy hiểm nếu lỡ phơi ra Internet và nói vì sao: `env`, `heapdump`, `loggers` (POST), `mappings`.

<details>
<summary>Gợi ý đáp án</summary>

- Bài 1: nginx chặn `/actuator/` (trả 404) ở lối công khai; trong container thì gọi thẳng cổng 8080.
- Bài 2: liveness thất bại -> k8s restart pod; restart không chữa được MySQL, tất cả pod cùng restart, mất cache/kết nối, khi MySQL sống lại còn bị dồn tải.
- Bài 3: (a) chưa ready; startupProbe cho thời gian chờ, **không** restart; (b) liveness thất bại để restart; (c) cả hai vẫn UP (không nên kéo cả ứng dụng xuống vì tính năng phụ); nếu muốn nhìn thấy sự cố thì dùng metric/cảnh báo riêng cho ES.
- Bài 6: `env` lộ cấu hình/biến môi trường (có thể cả mật khẩu); `heapdump` lộ toàn bộ bộ nhớ gồm token, mật khẩu; `loggers` cho phép đổi mức log từ xa; `mappings` vẽ bản đồ API cho kẻ tấn công.
</details>

---

## 15.9. Liên hệ dự án

| Mục | File |
|---|---|
| Cấu hình endpoint, probes, show-details | [`application.yml`](../../backend/src/main/resources/application.yml) (`management`) |
| `/actuator/health` công khai cho healthcheck | [`SecurityConfig`](../../backend/src/main/java/com/forum/auth/SecurityConfig.java) |
| Chặn actuator ở lối công khai | [`docker/nginx/nginx.conf`](../../docker/nginx/nginx.conf) |
| Healthcheck container, depends_on | [`docker/backend/Dockerfile`](../../docker/backend/Dockerfile), [`docker/compose.yaml`](../../docker/compose.yaml) |
| Startup/liveness/readiness trên k8s | [`docker/k8s/backend-deployment.yaml`](../../docker/k8s/backend-deployment.yaml) |
| Log | [`logback-spring.xml`](../../backend/src/main/resources/logback-spring.xml) |
| Test health | [`ApplicationStartupTest.healthEndpointIsPublic`](../../backend/src/test/java/com/forum/ApplicationStartupTest.java) |

## Nguồn tham khảo

- Spring Boot Reference, Actuator: Endpoints (Health, Kubernetes Probes): https://docs.spring.io/spring-boot/reference/actuator/endpoints.html
- Spring Boot Reference, Metrics (Prometheus) và Tracing: https://docs.spring.io/spring-boot/reference/actuator/metrics.html
- Spring Boot Reference, Logging (Structured Logging, Correlation IDs): https://docs.spring.io/spring-boot/reference/features/logging.html
- Micrometer Concepts (Counter, Gauge, Timer, Naming, Tags): https://docs.micrometer.io/micrometer/reference/concepts.html
- Kubernetes, Liveness, Readiness and Startup Probes: https://kubernetes.io/docs/concepts/configuration/liveness-readiness-startup-probes/
- Google SRE Book, chương Monitoring Distributed Systems: https://sre.google/sre-book/monitoring-distributed-systems/

Tiếp: [16. Đa luồng và đồng thời](16-concurrency.md)
