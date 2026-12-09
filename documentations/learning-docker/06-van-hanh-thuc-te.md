# 06. Vận hành thực tế: log, `compose watch`, debug

> Mục tiêu: đọc log đúng chỗ (stdout vs file trong volume), phát triển với `docker compose watch`, và có
> quy trình debug khi container không chạy như mong đợi.

Các lệnh dưới đây giả định bạn đang ở thư mục `docker/` và stack đã chạy (`docker compose up -d --build`).

## 6.1. Log: stdout/stderr là kênh chính

### Khái niệm

Docker thu **stdout và stderr** của tiến trình chính (PID 1) rồi lưu bằng *logging driver* (mặc định
`json-file`). Lệnh `docker logs` / `docker compose logs` đọc chính luồng đó. Vì vậy quy ước của container là:
**ứng dụng ghi log ra stdout/stderr** và để nền tảng thu gom (Docker, Kubernetes, hệ thống tập trung log).

Hai điều cần nhớ:

1. Ghi file *trong container* mà không mount volume thì file mất khi container bị xoá.
2. Log của `json-file` không tự giới hạn dung lượng nếu bạn không cấu hình. Tài liệu Docker hướng dẫn đặt
   `max-size`/`max-file` trong `daemon.json`:

   ```json
   { "log-driver": "json-file", "log-opts": { "max-size": "10m", "max-file": "3" } }
   ```

### Trong dự án: ba nguồn log

| Service | Log đi đâu | Cách đọc |
|---|---|---|
| `nginx` | image đã trỏ `access.log` về `/dev/stdout` và `error.log` về `/dev/stderr` (symlink) | `docker compose logs nginx` |
| `backend` | **cả hai**: console (stdout) **và** file `application.log`, `error.log` trong `/app/logs` | `docker compose logs backend` hoặc đọc file |
| `mysql`, `redis`, `kafka`, `elasticsearch`, `frontend` | stdout | `docker compose logs <service>` |

Kiểm chứng symlink của nginx:

```bash
docker exec forum-nginx ls -l /var/log/nginx
# access.log -> /dev/stdout
# error.log  -> /dev/stderr
```

### Backend: stdout và named volume `backend_logs`

[`logback-spring.xml`](../../backend/src/main/resources/logback-spring.xml) khai ba appender gắn vào root logger:
`CONSOLE`, `FILE_ALL` (`application.log`) và `FILE_ERROR` (`error.log`, chỉ mức ERROR). Thư mục file lấy từ
`logging.file.path`, mà profile `docker` đặt là `/app/logs`. Thư mục này được mount từ **named volume**
`backend_logs` (xem [`compose.yaml`](../../docker/compose.yaml)).

Rolling: tối đa 10 MB mỗi file, giữ 10 ngày, `application.log` bị chặn trần 100 MB tổng.

Vì sao dùng **named volume** chứ không bind mount `../logs`? User `forum` (uid 10001) phải ghi được. Bind mount
một thư mục host thuộc root sẽ bị `Permission denied` (thí nghiệm ở bài [05](05-network-volume-healthcheck.md));
named volume thừa hưởng quyền của `/app/logs` trong image.

Hai cách đọc log file:

```bash
# 1) Trong container đang chạy (alpine: dùng sh, không có bash)
docker exec forum-backend tail -n 50 /app/logs/error.log

# 2) Từ container tạm gắn volume ở chế độ chỉ đọc (kể cả khi backend đã dừng)
docker run --rm -v docker_backend_logs:/logs:ro alpine:3.22 ls -l /logs
```

Tên volume có tiền tố project (`docker_`); tra bằng `docker volume ls`. Cờ `:ro` bảo đảm bạn không vô tình ghi.

### Chọn kênh nào khi nào?

| Nhu cầu | Dùng |
|---|---|
| Xem nhanh, lọc theo thời gian | `docker compose logs --since 10m backend` (stdout) |
| Tìm lỗi cũ sau khi container recreate | file trong `backend_logs` (còn vì nằm trong volume) |
| Triển khai Kubernetes | stdout; Kubernetes `kubectl logs` đọc stdout (bài [08](08-kubernetes-co-ban.md)) |

Trong Kubernetes manifest của dự án, `/app/logs` là `emptyDir` (mất khi pod bị xoá); log bền vững nên
được thu từ stdout bởi hệ thống log của cluster. Vì thế **stdout luôn là kênh đáng tin nhất**.

### Lệnh log thường dùng

```bash
docker compose logs -f backend            # theo dõi liên tục (Ctrl+C để thoát, container vẫn chạy)
docker compose logs --tail 100 backend    # 100 dòng cuối
docker compose logs --since 10m nginx     # 10 phút gần đây
docker compose logs -t backend            # kèm timestamp của Docker
docker compose logs backend | grep -i error
```

### Link email khi không có SMTP

Khi không đặt `SPRING_MAIL_HOST`, link đặt lại mật khẩu/xác minh email chỉ được ghi ở mức **DEBUG**, còn profile
`docker` ghi `com.forum` ở INFO (xem [`CONFIG.md`](../../docker/CONFIG.md)). Để thấy chúng:

```bash
# 1. thêm vào docker/.env:  LOGGING_LEVEL_COM_FORUM=DEBUG
docker compose up -d backend              # recreate để nạp lại .env (restart sẽ KHÔNG đọc lại)
docker compose logs backend | grep -iE 'verification link|reset link'
```

## 6.2. `docker compose watch`: vòng lặp phát triển

### Khái niệm

`watch` theo dõi file nguồn trên host và tự thực hiện hành động (sync, restart, rebuild) mỗi khi file đổi, để
bạn không phải gõ lại `up --build` sau mỗi lần sửa. Cấu hình nằm ở khối `develop.watch` của service
(bài [04](04-docker-compose.md) liệt kê các `action`).

### Trong dự án

Cấu hình tách ra [`docker/compose.dev.yaml`](../../docker/compose.dev.yaml): `rebuild` khi `backend/src`,
`backend/pom.xml`, `frontend/src`, `frontend/package.json` đổi.

```bash
cd docker
docker compose -f compose.yaml -f compose.dev.yaml watch
```

Vòng lặp: bạn sửa file → Compose build lại image của service đó (nhờ cache mount và layered jar, lần build lại
nhanh hơn build lạnh) → tạo lại container → bạn thử trong trình duyệt ở `http://localhost:8888`.

Hiểu đúng giới hạn:

- Đây là **rebuild image**, không phải hot reload: backend phải biên dịch lại và JVM khởi động lại, mất cỡ
  thời gian build + khởi động Spring Boot. Nếu bạn cần phản hồi tức thì khi sửa giao diện, chạy Vite dev
  server native (cổng 5173) như plan dự án đã nêu; khi đó hãy xem `CORS_ALLOWED_ORIGINS` trong `.env.example`.
- Hãy chạy `docker compose up -d --build` trước để stack đã có mặt, rồi mới bật `watch`.
- Chỉ các `path` được khai mới được theo dõi; sửa `nginx.conf` không kích hoạt gì (cần `docker compose up -d --build nginx`).
- Mở terminal khác để theo dõi `docker compose logs -f backend` trong lúc `watch` chạy.

*Lưu ý trung thực:* khi biên soạn bài này, cấu hình overlay đã được kiểm tra bằng `docker compose -f compose.yaml
-f compose.dev.yaml config` (hai khối `develop.watch` hiện đúng), nhưng quá trình `watch` rebuild thật **chưa
được chạy** để tránh làm gián đoạn stack đang hoạt động.

## 6.3. Quy trình debug

Đi từ ngoài vào trong, từ rẻ tới đắt. Mỗi bước trả lời một câu hỏi.

### Bước 1: container có chạy không?

```bash
docker compose ps                         # Status: Up (healthy) / Up (unhealthy) / Exited (1)
docker compose ps -a                      # cả container đã thoát
```

- `Exited (N)`: tiến trình đã thoát; xem mã `N` và log (bước 2).
- `Up (unhealthy)`: tiến trình sống nhưng healthcheck thất bại (bước 3).
- `Restarting`: `restart: unless-stopped` đang khởi động lại do crash lặp.

```bash
docker inspect -f '{{.State.ExitCode}} oom={{.State.OOMKilled}} restarts={{.RestartCount}}' forum-backend
# 0 oom=false restarts=0   (kết quả trên stack khoẻ)
```

`OOMKilled=true` nghĩa là kernel giết tiến trình vì hết bộ nhớ: cần tăng bộ nhớ cấp cho container hoặc xem lại mức dùng bộ nhớ của ứng dụng.

### Bước 2: log nói gì?

```bash
docker compose logs --tail 100 backend
```

Backend không khởi động được thường do một trong các nguyên nhân: sai thông tin DB, `JWT_SECRET`/`REDIS_PASSWORD`
thiếu hoặc là giá trị placeholder (xem [04](04-docker-compose.md)), Elasticsearch/Kafka chưa sẵn sàng.

### Bước 3: healthcheck thất bại ra sao?

```bash
docker inspect -f '{{json .State.Health}}' forum-backend
```

Phần `Log` ghi từng lần kiểm tra gần nhất cùng mã thoát và đầu ra. Tự chạy lại đúng lệnh kiểm tra:

```bash
docker exec forum-backend wget -qO- http://localhost:8080/actuator/health
# {"groups":["liveness","readiness"],"status":"UP"}
```

### Bước 4: biến môi trường có đến được container không?

```bash
docker exec forum-backend env | grep -E 'SPRING_|APP_|MYSQL_' | sort
```

> **Đừng dán đầu ra này vào chỗ công khai:** nó chứa mật khẩu và `JWT_SECRET`. Để chỉ kiểm tra *tên* biến:
> `docker exec forum-backend env | cut -d= -f1 | sort`.

Nhớ rằng giá trị trong `environment:` ghi đè `.env`, và `.env` chỉ có hiệu lực khi container được **tạo lại**.

### Bước 5: kiểm tra từ bên trong network

Container tạm gắn vào `forum-network` giúp bạn đứng ở vị trí của một service và thử gọi service khác:

```bash
docker run --rm --network forum-network alpine:3.22 nslookup mysql
docker run --rm --network forum-network alpine:3.22 wget -qO- http://backend:8080/actuator/health
```

Nếu tên phân giải được nhưng gọi không được thì vấn đề ở ứng dụng/cổng; nếu tên không phân giải được thì vấn đề
ở network. (Đã chạy thử trên stack: `mysql` phân giải ra địa chỉ trong dải `172.19.x.x` của network và backend trả `UP`.)

### Bước 6: vào trong container

```bash
docker exec -it forum-backend sh          # image Alpine: có sh, không có bash
docker exec -it forum-mysql bash          # image mysql có bash
docker exec -it forum-mysql mysql -u root -p forum_db
```

Container chạy non-root và image runtime không có Maven/JDK, nên bạn sẽ không "sửa tạm" được bên trong; đó là chủ đích.
Muốn thử nghiệm, sửa code/cấu hình rồi build lại.

### Bước 7: tài nguyên

```bash
docker stats --no-stream                  # CPU/RAM từng container
docker compose top backend                # tiến trình bên trong
```

### Bảng tra nhanh sự cố

| Triệu chứng | Nguyên nhân thường gặp | Cách xử lý |
|---|---|---|
| `required variable JWT_SECRET is missing a value` | chưa có `docker/.env` hoặc thiếu biến | `cp .env.example .env`, điền `JWT_SECRET` và `REDIS_PASSWORD` |
| `port is already allocated` (8888, 3316...) | cổng host đang bị chương trình khác giữ | đổi `NGINX_HTTP_PORT` hoặc `MYSQL_PORT_HOST` trong `.env`, rồi `docker compose up -d` |
| backend `unhealthy` mãi | dịch vụ phụ thuộc chậm/hỏng, hoặc cấu hình sai | `docker compose logs backend`, kiểm tra `depends_on` đều `healthy` |
| `Permission denied` khi ghi file | bind mount thư mục thuộc root, user non-root | dùng named volume (bài 05) hoặc chỉnh `chown` |
| Sửa `.env` không có tác dụng | dùng `restart` | `docker compose up -d <service>` |
| MySQL từ chối đăng nhập sau khi nâng 8.0 → 8.4 | `mysql_native_password` bị tắt | `ALTER USER ... caching_sha2_password` (bài 05) |
| Đổi code mà giao diện không đổi | image chưa build lại | `docker compose up -d --build <service>` |
| Khởi động lại từ đầu sạch sẽ | dữ liệu cũ gây lỗi | `docker compose down -v` (**xoá toàn bộ dữ liệu**; hãy chắc chắn) |

## 6.4. Dọn dẹp và dung lượng

```bash
docker system df                          # image, container, volume, build cache đang chiếm bao nhiêu
docker compose down                       # xoá container + network, GIỮ volume
docker image prune                        # xoá image không gắn tag ("dangling")
docker builder prune                      # xoá build cache (mất tốc độ build lần sau)
```

Mức cẩn thận tăng dần:

| Lệnh | Xoá gì | Mất dữ liệu ứng dụng? |
|---|---|---|
| `docker compose down` | container, network của project | không |
| `docker builder prune` | build cache | không |
| `docker compose down -v` | + **volume** của project | **có** (MySQL, ES, Kafka, uploads, log) |
| `docker system prune -a --volumes` | mọi thứ không dùng trên máy | **có**, và ảnh hưởng cả project khác |

`docker system df` trên máy dev dễ cho thấy build cache và image là phần lớn dung lượng; dọn chúng thường là đủ.

## Tự kiểm tra

1. Vì sao `stdout` là kênh log đáng tin hơn file trong container?
2. Backend ghi log ở hai nơi nào? Khi container backend bị **xoá và tạo lại**, log nào còn, log nào mất, và vì sao?
3. Nginx không có file log trong container; làm sao đọc access log?
4. `docker compose watch` khác hot reload ở điểm nào? Nó theo dõi những đường dẫn nào?
5. Container báo `Up (unhealthy)`. Liệt kê ba lệnh bạn chạy, theo thứ tự.
6. Sự khác nhau giữa `docker compose down` và `docker compose down -v`?

<details>
<summary>Gợi ý đáp án</summary>

1. Nền tảng (Docker, Kubernetes) thu stdout sẵn, không phụ thuộc filesystem của container và không cần quản lý volume/xoay vòng file.
2. Console (stdout) và file trong `/app/logs`. File nằm trong named volume `backend_logs` nên còn; log stdout của container cũ mất cùng container.
3. `docker compose logs nginx`: access log là symlink tới `/dev/stdout`.
4. `watch` rebuild image rồi tạo lại container (JVM khởi động lại); chỉ theo dõi `backend/src`, `backend/pom.xml`, `frontend/src`, `frontend/package.json`.
5. `docker compose logs --tail 100 <svc>`; `docker inspect -f '{{json .State.Health}}' <container>`; `docker exec <container> <lệnh healthcheck>`.
6. `down` xoá container/network, giữ volume; `down -v` xoá cả volume (mất dữ liệu).
</details>

## Bài tập

1. Mở hai terminal: một chạy `docker compose logs -f nginx`, một chạy `curl -I http://localhost:8888/`. Tìm dòng access log tương ứng.
2. Chạy `docker run --rm -v docker_backend_logs:/logs:ro alpine:3.22 ls -l /logs` và cho biết chủ sở hữu (uid) của các file. Vì sao là số đó?
3. Chạy `docker inspect -f '{{json .State.Health}}' forum-backend` và đọc `Log`. Khoảng cách giữa hai lần kiểm tra là bao nhiêu? Con số này lấy từ Dockerfile hay `compose.yaml`?
4. (Chỉ làm trên stack thử nghiệm của riêng bạn, không làm trên môi trường đang dùng.) Dừng *chỉ* service `redis` (`docker compose stop redis`) rồi quan sát `docker compose ps` trong vài phút (chú ý: backend phụ thuộc Redis). Sau đó `docker compose start redis`. Bạn học được gì về `depends_on` (nó áp dụng lúc *khởi tạo*, không giám sát liên tục)?

## Liên hệ với dự án

- Cấu hình log của backend: [`backend/src/main/resources/logback-spring.xml`](../../backend/src/main/resources/logback-spring.xml).
- Volume `backend_logs`, healthcheck và thứ tự khởi động: [`docker/compose.yaml`](../../docker/compose.yaml).
- Overlay `watch`: [`docker/compose.dev.yaml`](../../docker/compose.dev.yaml).
- Biến cấu hình và mức log: [`docker/CONFIG.md`](../../docker/CONFIG.md).

---

Trước: [05](05-network-volume-healthcheck.md) · Tiếp: [07. Security best practices](07-security-best-practices.md)
