# 02. Dockerfile

> Mục tiêu: đọc và viết được Dockerfile cho một ứng dụng thật: dùng `# syntax`, chạy bằng user
> non-root, có `HEALTHCHECK`, `ENTRYPOINT` dạng exec, và hiểu vì sao dự án **không** dùng
> entrypoint script nữa.

## 2.1. Dockerfile là gì

Một file văn bản, mỗi dòng là một **chỉ thị** (instruction); `docker build` đọc từ trên xuống và mỗi
chỉ thị tạo một layer (bài [01](01-docker-basics.md)). Các chỉ thị bạn gặp nhiều nhất:

| Chỉ thị | Việc | Lưu ý |
|---|---|---|
| `FROM` | chọn image nền; mở một stage mới | stage đầu tiên bắt đầu bằng `FROM` |
| `WORKDIR` | đặt thư mục làm việc | tự tạo thư mục nếu chưa có |
| `COPY` | chép file từ build context (hoặc từ stage khác) vào image | tạo layer |
| `RUN` | chạy lệnh **lúc build** | kết quả được ghi vào layer |
| `ENV` | đặt biến môi trường | có hiệu lực cả lúc chạy |
| `USER` | từ chỉ thị này trở đi dùng user/uid này | áp dụng cho `RUN`, `CMD`, `ENTRYPOINT` sau nó |
| `EXPOSE` | ghi chú cổng ứng dụng nghe | **chỉ là tài liệu**, không mở cổng ra host |
| `HEALTHCHECK` | lệnh Docker chạy định kỳ để biết container có khoẻ không | xem 2.5 |
| `ENTRYPOINT` / `CMD` | lệnh chạy khi container khởi động | xem 2.6 |

**Build context** là thư mục bạn đưa cho `docker build` (dấu `.` ở cuối lệnh). `COPY` chỉ lấy được
file nằm trong context. Dự án đặt context ở **thư mục gốc repo** (`context: ..` trong Compose) để một
Dockerfile trong `docker/backend/` vẫn `COPY backend/...` được.

## 2.2. Ví dụ nhỏ: một image nginx của riêng bạn

Tạo thư mục thử nghiệm với hai file:

```text
index.html     (nội dung: hello from container)
Dockerfile
```

```dockerfile
# syntax=docker/dockerfile:1
FROM nginxinc/nginx-unprivileged:1.27-alpine
COPY index.html /usr/share/nginx/html/index.html
HEALTHCHECK --interval=5s --timeout=2s --start-period=2s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/ || exit 1
```

```bash
docker build -t hello-nginx .
docker run -d --name hello -p 127.0.0.1:18080:8080 hello-nginx
sleep 8
docker inspect -f '{{.State.Health.Status}}' hello   # healthy
docker exec hello id                                 # uid=101(nginx) gid=101(nginx)
curl http://127.0.0.1:18080/                         # hello from container
docker exec hello touch /usr/share/nginx/html/x      # Permission denied (user nginx, thư mục thuộc root)
docker stop hello && docker rm hello
```

Kết quả trên đã được chạy thử: container báo `healthy`, tiến trình chạy bằng user `nginx` (uid 101)
chứ không phải root, và user đó không ghi được vào thư mục web: chính xác điều ta muốn.

## 2.3. `# syntax=docker/dockerfile:1`

Dòng đầu tiên của cả ba Dockerfile trong dự án:

```dockerfile
# syntax=docker/dockerfile:1
```

- Đây là **parser directive**: bảo BuildKit tải frontend Dockerfile phiên bản mới nhất của nhánh `1`
  thay vì dùng bản đi kèm Docker Engine.
- Nhờ đó bạn dùng được tính năng mới (như `RUN --mount=type=cache`, bài [03](03-multi-stage-build.md))
  mà không phụ thuộc vào phiên bản Docker cài trên máy.
- Directive phải đứng **trước mọi dòng khác** (kể cả comment thường).

## 2.4. Chạy bằng user non-root

Mặc định, tiến trình trong container chạy là **root** (uid 0). Nếu kẻ tấn công khai thác được lỗi của
ứng dụng, họ có quyền root *bên trong* container, và vì container chung kernel với host nên bề mặt
tấn công lớn hơn. Tài liệu best practices của Docker khuyến nghị: nếu dịch vụ chạy được không cần đặc
quyền, tạo user và dùng `USER` để chuyển sang.

Đoạn tạo user trong [`docker/backend/Dockerfile`](../../docker/backend/Dockerfile):

```dockerfile
# Fixed numeric uid so Kubernetes (runAsNonRoot) and volume ownership can refer to it.
RUN addgroup -S -g 10001 forum && adduser -S -u 10001 -G forum forum \
    && mkdir -p /app/uploads/avatars /app/logs \
    && chown -R forum:forum /app
WORKDIR /app
...
USER forum
```

Các điểm cần hiểu:

1. **Uid cố định (10001).** Tài liệu Docker lưu ý: uid/gid tự cấp là *không xác định* giữa các lần
   build; nếu việc đó quan trọng thì phải gán tường minh. Ở đây nó quan trọng vì Kubernetes
   (`runAsUser: 10001`, `fsGroup: 10001`, bài [08](08-kubernetes-co-ban.md)) và quyền sở hữu volume
   (bài [05](05-network-volume-healthcheck.md)) đều tham chiếu đúng số này.
2. **Uid lớn (10001)** là quy ước thường dùng để không trùng với user có sẵn trong image nền.
3. **`chown -R forum:forum /app` làm khi còn là root**, trước `USER forum`: sau `USER`, tiến trình
   không còn quyền chown nữa.
4. **Thư mục ghi được phải tồn tại và thuộc user.** Backend ghi vào `/app/uploads` và `/app/logs`. Khi
   gắn *named volume* vào đường dẫn đã có trong image, Docker chép nội dung và quyền sở hữu của
   thư mục image vào volume trống, nên user `forum` ghi được (bài 05 có thí nghiệm).
5. Tránh chuyển `USER` qua lại nhiều lần để giữ Dockerfile đơn giản.

Với frontend và nginx, dự án không tự tạo user mà dùng image `nginxinc/nginx-unprivileged`, vốn sẵn
sàng chạy non-root và **nghe cổng 8080** thay vì 80 (cổng cao, không cần đặc quyền). Kiểm tra: `docker exec forum-nginx id` trả về
`uid=101(nginx)`.

Kiểm tra backend đang chạy với user nào:

```bash
docker exec forum-backend id     # uid=10001(forum) gid=10001(forum)
```

## 2.5. HEALTHCHECK

`HEALTHCHECK` cho Docker biết **ứng dụng bên trong còn hoạt động không**, khác với "tiến trình còn
sống". Một JVM có thể còn chạy nhưng chưa nhận request (đang khởi động) hoặc bị kẹt.

```dockerfile
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
  CMD wget -qO- http://localhost:8080/actuator/health || exit 1
```

| Tuỳ chọn | Ý nghĩa |
|---|---|
| `--interval` | khoảng cách giữa hai lần kiểm tra |
| `--timeout` | quá thời gian này thì lần kiểm tra tính là thất bại |
| `--start-period` | thời gian khởi động: thất bại trong khoảng này **chưa bị tính** vào số lần `retries` |
| `--retries` | số lần thất bại **liên tiếp** để chuyển sang `unhealthy` |

Mã thoát của lệnh quyết định trạng thái: `0` là healthy, `1` là unhealthy, `2` được dành riêng (đừng
dùng). Chỉ có `HEALTHCHECK` **cuối cùng** trong Dockerfile có tác dụng. Lệnh kiểm tra nên **không có
tác dụng phụ**.

Vì sao dự án dùng `wget`? Image `eclipse-temurin:25-jre-alpine` dựa trên Alpine, có sẵn `wget` của
BusyBox nhưng không có `curl`. Không nên cài thêm công cụ chỉ để kiểm tra sức khoẻ.

**HEALTHCHECK trong Dockerfile có thể bị Compose ghi đè.** Trong `compose.yaml`, service `backend` khai
báo lại `healthcheck:` với `interval: 15s`, `retries: 10`, `start_period: 90s`. Khối của Compose
**thắng** khối của Dockerfile. Kiểm chứng trên stack đang chạy:

```bash
docker inspect forum-backend --format '{{json .Config.Healthcheck}}'
# "Interval":15000000000 (15 giây), "Retries":10 ... : giá trị của compose.yaml, không phải của Dockerfile
```

Dockerfile vẫn giữ `HEALTHCHECK` để image **tự mô tả** khi chạy ở nơi không có Compose (ví dụ
`docker run`). Kubernetes thì bỏ qua cả hai và dùng probes riêng (bài 08).

## 2.6. ENTRYPOINT dạng exec và vì sao bỏ entrypoint script

Docker Official docs mô tả hai dạng cho `RUN`, `CMD`, `ENTRYPOINT`:

```dockerfile
ENTRYPOINT ["java", "-jar", "application.jar"]   # exec form (khuyến nghị)
ENTRYPOINT java -jar application.jar              # shell form
```

- **Exec form** chạy thẳng file thực thi làm **PID 1** trong container, nên nhận được tín hiệu hệ
  điều hành như `SIGTERM` khi `docker stop`, và có thể tắt êm (graceful shutdown).
- **Shell form** chạy lệnh dưới dạng tiến trình con của `/bin/sh -c`; theo tài liệu Docker, khi đó
  ứng dụng **không phải PID 1** và **không nhận** `SIGTERM` từ `docker stop`.
- Exec form **không** có shell, nên không tự mở rộng biến `$VAR` trong mảng. Muốn truyền cấu hình hãy
  dùng biến môi trường mà chính ứng dụng đọc.

`backend/Dockerfile` dùng exec form, và đặt tuỳ chọn JVM qua biến môi trường thay vì ghép vào dòng lệnh:

```dockerfile
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0" \
    APP_UPLOAD_DIR=/app/uploads
ENTRYPOINT ["java", "-jar", "application.jar"]
```

`JAVA_TOOL_OPTIONS` là biến JVM tự đọc nên không cần shell để chèn tham số. `MaxRAMPercentage=75.0`
cho JVM dùng tối đa 75% bộ nhớ mà container được cấp (giới hạn của Compose/Kubernetes).

### Vì sao bỏ lớp bọc shell / entrypoint script

Phiên bản cũ của dự án (đã commit trước refactor) khởi động bằng một lớp bọc shell:

```dockerfile
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
```

Dạng này tuy có chữ `[...]` nhưng thực chất là **shell wrapper**: `sh` là PID 1 còn `java` là tiến trình
con. Một entrypoint script tự viết (`docker-entrypoint.sh`) cũng có cùng bản chất. Phiên bản hiện tại
bỏ cả hai vì mỗi việc mà một lớp bọc thường được dùng để làm đã có chỗ phù hợp hơn:

| Việc hay giao cho script/wrapper | Giờ làm ở đâu |
|---|---|
| Tạo thư mục, chỉnh quyền | `RUN mkdir ... && chown` lúc **build**; user non-root không cần quyền lúc chạy |
| Đợi MySQL/Kafka/Redis sẵn sàng | `depends_on: condition: service_healthy` trong Compose; probes trong Kubernetes |
| Ghép tham số JVM từ biến môi trường | `ENV JAVA_TOOL_OPTIONS`: JVM tự đọc, không cần shell mở rộng `$JAVA_OPTS` |
| Nhận tín hiệu để tắt êm | `ENTRYPOINT` dạng exec: `java` là PID 1 |

Ít lớp bọc hơn nghĩa là ít chỗ sai hơn: một script mà quên `exec java ...` sẽ chặn `SIGTERM` (đúng cảnh
báo của shell form). Nếu sau này thật sự cần script, hãy để dòng cuối là `exec "$@"` để tiến trình
chính thay thế shell.

## 2.7. `.dockerignore` và `EXPOSE`

- [`.dockerignore`](../../.dockerignore) ở gốc repo loại `.git`, `node_modules`, `target`, `.env*`
  (trừ `.env.example`), `documentations`, `*.md`... khỏi build context. Context nhỏ thì build nhanh
  hơn, và **file bí mật không bao giờ lọt vào image** (`COPY frontend/ .` sẽ không chép nhầm
  `.env`). Chi tiết ở bài [07](07-security-best-practices.md).
- `EXPOSE 8080` chỉ là chú thích. Cổng chỉ mở ra host khi bạn khai `ports:` (hoặc `-p`).

## Tự kiểm tra

1. Dòng `# syntax=docker/dockerfile:1` mang lại lợi ích gì, và đặt nó ở đâu?
2. Vì sao `chown` phải đứng **trước** `USER forum`?
3. Một Dockerfile viết `ENTRYPOINT java -jar app.jar`. Chuyện gì xảy ra với `docker stop`, và sửa thế
   nào?
4. Container báo `unhealthy` ngay 20 giây đầu dù ứng dụng khởi động bình thường mất 60 giây. Chỉnh
   tuỳ chọn `HEALTHCHECK` nào?
5. Dockerfile có `HEALTHCHECK` 30s/3 retries, Compose khai `healthcheck` 15s/10 retries. Giá trị nào
   được áp dụng khi `docker compose up`?

<details>
<summary>Gợi ý đáp án</summary>

1. Dùng frontend Dockerfile mới nhất nhánh 1 (tính năng mới như cache mount) độc lập với Docker
   Engine; phải ở dòng đầu tiên.
2. Sau `USER`, tiến trình build chạy bằng user thường, không còn quyền đổi chủ sở hữu.
3. Shell form chạy `java` dưới `sh -c`, `java` không phải PID 1 nên không nhận `SIGTERM`; chuyển sang
   exec form `["java", "-jar", "app.jar"]`.
4. Tăng `--start-period` (hoặc để Compose/Kubernetes khai startup riêng).
5. Của Compose.
</details>

## Bài tập

1. Mở rộng ví dụ ở 2.2: thêm `LABEL` và `EXPOSE 8080`, build lại, dùng `docker inspect` để xem hai
   thông tin đó nằm ở đâu.
2. Tạo Dockerfile thử nghiệm `FROM alpine:3.22`, thêm user uid 10001 như ở 2.4 (chạy
   `id app` để xác minh), rồi chạy `docker run --rm IMAGE id`. In ra uid nào khi có và không có `USER`?
3. Trên stack đang chạy, so sánh `docker inspect forum-backend --format '{{.Config.User}}'` với
   `docker inspect forum-nginx --format '{{.Config.User}}'`. Vì sao một bên là tên, một bên là số?

## Liên hệ với dự án

| Khái niệm | Nơi xem |
|---|---|
| `# syntax`, user uid 10001, `HEALTHCHECK`, `ENTRYPOINT` exec | [`docker/backend/Dockerfile`](../../docker/backend/Dockerfile) |
| Image nginx không đặc quyền, nghe 8080 | [`docker/frontend/Dockerfile`](../../docker/frontend/Dockerfile), [`docker/nginx/Dockerfile`](../../docker/nginx/Dockerfile) |
| Healthcheck ghi đè trong Compose | [`docker/compose.yaml`](../../docker/compose.yaml) (service `backend`) |

---

Trước: [01](01-docker-basics.md) · Tiếp: [03. Multi-stage build](03-multi-stage-build.md)
