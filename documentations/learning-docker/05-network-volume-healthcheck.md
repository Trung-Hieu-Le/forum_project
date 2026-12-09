# 05. Network, Volume và Healthcheck

> Mục tiêu: hiểu container nói chuyện với nhau và với thế giới bên ngoài thế nào (network, `ports`,
> Kafka listener); dữ liệu sống sót qua restart ra sao (named volume vs bind mount, và vấn đề quyền sở
> hữu với user non-root); nginx làm reverse proxy và thêm security header; healthcheck nối mọi thứ
> với `depends_on`.

## 5.1. Network

### Khái niệm

Mỗi container có network namespace riêng. Container trên cùng một **user-defined bridge network** (như
`forum-network`) có hai đặc điểm:

1. Chúng gọi nhau bằng **tên service/container** (DNS nội bộ của Docker).
2. Chúng thấy mọi cổng ứng dụng của nhau mà **không cần `ports:`**.

`ports:` chỉ cần khi muốn **máy host (hoặc bên ngoài)** truy cập vào container.

### Ví dụ nhỏ chạy được (đã chạy thử)

```bash
docker network create demo-net
docker run -d --rm --name demo-web --network demo-net nginx:1.27-alpine

# Cùng network: gọi bằng tên được
docker run --rm --network demo-net alpine:3.22 wget -qO- -T 3 http://demo-web/ | head -3

# Khác network (network mặc định): không phân giải được tên
docker run --rm alpine:3.22 wget -qO- -T 3 http://demo-web/
# wget: bad address 'demo-web'

docker stop demo-web && docker network rm demo-net
```

### Trong dự án

Bảy service cùng gắn `forum-network`. Vì thế backend cấu hình kết nối bằng **tên service**:

```yaml
# docker/compose.yaml, service backend
MYSQL_HOST: mysql
SPRING_ELASTICSEARCH_URIS: http://elasticsearch:9200
SPRING_KAFKA_BOOTSTRAP_SERVERS: kafka:9092
SPRING_DATA_REDIS_HOST: redis
```

Không có địa chỉ IP nào bị ghi cứng. Trong nginx cũng vậy: `server backend:8080;`.

### Ai được mở cổng ra host

| Service | `ports:` | Lý do |
|---|---|---|
| `nginx` | `"${NGINX_HTTP_PORT}:8080"` | cửa vào duy nhất cho người dùng |
| `mysql` | `127.0.0.1:3316→3306` | cho DBeaver/mysql CLI trên máy dev |
| `elasticsearch` | `127.0.0.1:9200→9200` | gỡ lỗi từ máy dev |
| `redis` | `127.0.0.1:6379→6379` | gỡ lỗi từ máy dev |
| `backend`, `frontend` | **không** | chỉ nginx cần gọi tới |
| `kafka` | **không** | chỉ backend (cùng network) dùng, xem 5.3 |

Tiền tố `127.0.0.1:` làm cổng chỉ nhận kết nối từ chính máy bạn. Không có tiền tố, Docker publish trên
**mọi interface** và (trên máy có mạng chung) bất kỳ ai tới được máy bạn cũng chạm được vào MySQL hay
Redis. Quy tắc: **chỉ publish thứ cần publish, và gắn vào loopback nếu chỉ để debug**.

Hệ quả hay bị bỏ qua: vì `backend` và `frontend` không publish cổng, trình duyệt chỉ thấy **một
origin** `http://localhost:8888`. Nginx chuyển `/api`, `/ws`, `/uploads`, `/oauth2`, `/login/oauth2` sang
backend và mọi đường dẫn còn lại sang frontend, nên frontend gọi API bằng đường dẫn tương đối và không
cần cấu hình CORS cho trường hợp chạy Docker.

Xem thực tế:

```bash
docker ps --format '{{.Names}}\t{{.Ports}}' | grep forum
# forum-nginx   0.0.0.0:8888->8080/tcp
# forum-kafka   9092/tcp            <- chỉ "expose" trong network, KHÔNG có mũi tên -> host
```

## 5.2. Nginx: reverse proxy và security header

[`docker/nginx/nginx.conf`](../../docker/nginx/nginx.conf) là cửa vào duy nhất. Hình dạng:

```
trình duyệt ──► nginx:8080 (host 8888)
                  ├─ /api/ /oauth2/ /login/oauth2/ ──► backend:8080
                  ├─ /ws                            ──► backend:8080 (WebSocket, timeout 3600s)
                  ├─ /uploads/                      ──► backend:8080
                  ├─ /actuator/                     ──► 404 (chặn)
                  └─ mọi đường dẫn khác             ──► frontend:8080 (Vue SPA)
```

Điểm đáng học:

- **WebSocket:** cần `proxy_http_version 1.1` cùng `Upgrade`/`Connection "upgrade"` và `proxy_read_timeout 3600s`
  (mặc định nginx cắt kết nối rảnh rỗi sau 60 giây).
- **`/actuator/` trả 404** ở cửa công khai. Healthcheck của Compose gọi thẳng `backend:8080` bên trong
  network, không đi qua nginx. Kiểm chứng:

  ```bash
  curl -s -o /dev/null -w '%{http_code}\n' http://localhost:8888/actuator/health   # 404
  docker exec forum-backend wget -qO- http://localhost:8080/actuator/health        # {"groups":[...],"status":"UP"}
  ```
- **`server_tokens off`** ẩn phiên bản nginx trong header `Server` và trang lỗi.
- **`X-Real-IP $remote_addr`, `X-Forwarded-For`, `X-Forwarded-Proto`:** để backend biết IP và scheme thật
  của client (phục vụ rate limit và cookie), vì mọi request tới backend đều xuất phát từ nginx.

### Security header

```nginx
add_header X-Content-Type-Options "nosniff" always;
add_header X-Frame-Options "DENY" always;
add_header Referrer-Policy "strict-origin-when-cross-origin" always;
add_header Permissions-Policy "camera=(), microphone=(), geolocation=()" always;
add_header Content-Security-Policy "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; connect-src 'self' ws: wss:; frame-ancestors 'none'; base-uri 'self'; form-action 'self'" always;
```

| Header | Tác dụng (theo MDN) |
|---|---|
| `X-Content-Type-Options: nosniff` | trình duyệt không đoán lại kiểu nội dung, tin `Content-Type` do server khai |
| `X-Frame-Options: DENY` | không cho trang bị nhúng vào `frame/iframe` (chống clickjacking) |
| `Referrer-Policy: strict-origin-when-cross-origin` | gửi referrer đầy đủ cho cùng origin, chỉ gửi origin (không có path) khi sang origin khác |
| `Permissions-Policy` | tắt camera, micro, định vị |
| `Content-Security-Policy` | danh sách nguồn được phép tải tài nguyên (xem dưới) |

Giải nghĩa CSP của dự án:

- `default-src 'self'`: mặc định chỉ tải từ chính origin; các directive không khai riêng sẽ rơi về đây.
- `script-src 'self'`: **chỉ chạy script từ origin của mình**; script nhúng inline bị chặn. Chú thích trong
  file nói rõ: SPA không có inline script.
- `style-src 'self' 'unsafe-inline'`: cho phép style inline vì trình soạn thảo và hiệu ứng chuyển cảnh cần.
  Đây là một nhượng bộ có chủ đích, yếu hơn `script-src`.
- `img-src 'self' data: blob:`: ảnh từ origin, `data:` URL và `blob:` (xem trước ảnh upload).
- `connect-src 'self' ws: wss:`: gọi API và WebSocket **cùng origin**; `ws:`/`wss:` cho phép giao thức WebSocket.
- `frame-ancestors 'none'`: không ai được nhúng trang. (Directive này **không** rơi về `default-src`, nên phải
  khai riêng; vì vậy dự án có cả `X-Frame-Options` lẫn `frame-ancestors`.)
- `base-uri 'self'`, `form-action 'self'`: khoá thẻ `<base>` và đích của form.

`always` làm header được thêm **cả với mã lỗi** (4xx/5xx); không có `always`, nginx chỉ thêm cho một số
mã thành công/chuyển hướng (200, 201, 204, 206, 301, 302, 303, 304, 307, 308).

> **Bẫy kế thừa `add_header`:** theo tài liệu nginx, các `add_header` được kế thừa từ cấp trước **chỉ
> khi cấp hiện tại không khai `add_header` nào**. Dự án đặt chúng ở cấp `server` và các `location` không
> có `add_header` riêng nên header áp dụng khắp nơi. Nếu bạn thêm `add_header` vào một `location`, location
> đó **mất** toàn bộ header ở cấp `server`.

Xem header thật:

```bash
curl -sI http://localhost:8888/ | grep -iE 'x-content|x-frame|referrer|permissions|content-security'
```

## 5.3. Kafka: listener nội bộ và vì sao không publish cổng

### Khái niệm

Một Kafka broker có hai cấu hình dễ nhầm:

- **`listeners`**: các địa chỉ broker **lắng nghe** (bind) bên trong container.
- **`advertised.listeners`**: các địa chỉ broker **công bố cho client**. Theo tài liệu Kafka, client kết nối
  lần đầu tới `bootstrap` rồi **dùng địa chỉ mà broker quảng cáo** cho các kết nối sau đó; địa chỉ này phải
  là địa chỉ client **thực sự tới được**, và không được là `0.0.0.0`.

Vì vậy "bind được" chưa đủ: nếu broker quảng cáo `kafka:9092` thì client **ngoài Docker network** không
phân giải được tên `kafka` và kết nối sẽ thất bại dù bạn đã publish cổng.

### Cấu hình trong dự án

```yaml
# docker/compose.yaml, service kafka
KAFKA_PROCESS_ROLES: broker,controller
KAFKA_LISTENERS: PLAINTEXT://0.0.0.0:9092,CONTROLLER://0.0.0.0:9093
KAFKA_ADVERTISED_LISTENERS: PLAINTEXT://kafka:9092
KAFKA_CONTROLLER_LISTENER_NAMES: CONTROLLER
KAFKA_LISTENER_SECURITY_PROTOCOL_MAP: CONTROLLER:PLAINTEXT,PLAINTEXT:PLAINTEXT
KAFKA_CONTROLLER_QUORUM_VOTERS: 1@kafka:9093
```

| Listener | Cổng | Dùng bởi | Quảng cáo? |
|---|---|---|---|
| `PLAINTEXT` | 9092 | backend (cùng network) | `kafka:9092`, tên service trong `forum-network` |
| `CONTROLLER` | 9093 | KRaft controller nói chuyện với chính nó | không (kênh nội bộ) |

Dự án chạy **một node** vừa là broker vừa là controller (`broker,controller`), bản 4.1.0 dùng KRaft nên
không cần ZooKeeper. Backend dùng `kafka:9092`. **Không có `ports:`**, nên trên host `docker ps` chỉ hiện
`9092/tcp` (đã expose bởi image), không có ánh xạ ra host. Tài liệu Kafka cũng dặn: không bao giờ để
listener controller ra mạng của client.

Cách làm này tối giản và an toàn: không có gì để kẻ lạ nhắm tới, và không cần nghĩ tới chuyện hai loại địa
chỉ. Cái giá: bạn **không** thể trỏ công cụ trên máy host (IDE, `kafka-console-consumer` cài sẵn trên host) vào
Kafka. Muốn xem topic, chạy công cụ **trong container**:

```bash
docker exec forum-kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --list
```

(Script nằm ở `/opt/kafka/bin`, không có trên `PATH`: đó cũng là lý do healthcheck của dự án gọi đường dẫn đầy đủ.)

### Nếu bạn cần truy cập từ host (minh hoạ, dự án KHÔNG bật)

Ví dụ docker-compose chính thức của Apache Kafka dùng **hai listener**: một cho broker/container trong
network, một quảng cáo `localhost` cho client trên host, ví dụ:

| Listener | Quảng cáo | Cho ai |
|---|---|---|
| `PLAINTEXT` | `kafka:9092` | container trong cùng network |
| `PLAINTEXT_HOST` | `localhost:29092` | client chạy trên host (và publish cổng `29092`) |

Quy tắc ghi nhớ: **mỗi nhóm client cần một địa chỉ mà nhóm đó tới được**. Nếu bạn làm vậy, hãy bind cổng
host vào `127.0.0.1` như MySQL/Redis. Hướng này chỉ là minh hoạ khái niệm từ tài liệu Kafka; hãy tự kiểm
chứng với image `apache/kafka:4.1.0` trước khi áp dụng vào dự án.

## 5.4. Volume

### Khái niệm

Dữ liệu ghi vào filesystem của container nằm trong **lớp ghi** và mất khi container bị xoá. Để dữ liệu
sống sót cần **mount**. Hai loại chính (theo tài liệu Docker):

| | Named volume | Bind mount |
|---|---|---|
| Nguồn | thư mục do **Docker quản lý** | một thư mục/file **trên host** bạn chỉ định |
| Khai báo | `mysql_data:/var/lib/mysql` | `../backend:/src/backend` (service `backend-test`) |
| Tạo bằng | Docker tự tạo | thư mục host phải tồn tại (hoặc Docker tạo, thuộc root) |
| Backup/di chuyển | dễ bằng lệnh Docker | phụ thuộc cấu trúc host |
| Nội dung ban đầu | **được chép từ image** nếu volume trống | luôn là nội dung host (che nội dung image) |
| Dùng khi | dữ liệu ứng dụng (DB, upload) | cần **host cũng đọc/sửa** (config, mã nguồn dev) |

Tài liệu Docker: *volume là cơ chế được ưu tiên để lưu dữ liệu do container sinh ra và dùng*; dùng bind
mount khi cần truy cập file từ cả host lẫn container.

### Trong dự án

```yaml
volumes:
  mysql_data / es_data / kafka_data / redis_data   # dữ liệu 4 service
  uploads_data    # /app/uploads của backend (ảnh upload)
  backend_logs    # /app/logs của backend (file log)
  maven_cache     # ~/.m2 cho backend-test (bài 09)
```

Bind mount chỉ dùng cho nhóm `test` (mã nguồn `../backend`, `../frontend`, và Docker socket). Service
MySQL không mount script init: database, user, mật khẩu đều do biến `MYSQL_*` của image tạo, và charset
`utf8mb4` đặt bằng cờ `--character-set-server`/`--collation-server` trong `command`. Không cần script
`ALTER DATABASE` có tên database viết cứng. Ghi chú về MySQL:

- Theo tài liệu image `mysql`, `MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_ROOT_PASSWORD` chỉ có tác dụng khi
  container khởi động **lần đầu với data directory trống**; đổi chúng khi `mysql_data` đã có dữ liệu thì bị
  bỏ qua. (Cùng quy tắc áp dụng cho mọi file trong `/docker-entrypoint-initdb.d` nếu bạn thêm vào.)
- Xoá hẳn dữ liệu để chạy lại từ đầu (**MẤT toàn bộ dữ liệu DB**): `docker compose down -v`.

### MySQL 8.4: plugin `mysql_native_password` đã tắt

Dự án dùng `mysql:8.4` (LTS). Theo tài liệu MySQL, `mysql_native_password` **bị tắt mặc định từ 8.4.0**
(deprecated từ 8.0.34, bị gỡ ở 9.0.0) và mặc định mới là `caching_sha2_password`.

Hệ quả khi bạn mang một **volume `mysql_data` cũ do MySQL 8.0 tạo**: user cũ có thể đang dùng
`mysql_native_password` và không đăng nhập được trên 8.4. Cách xử lý (đã kiểm chứng khi nâng cấp dự án):
đăng nhập bằng root và đổi phương thức xác thực của user:

```sql
ALTER USER 'forum_user'@'%' IDENTIFIED WITH caching_sha2_password BY '<mật khẩu của forum_user>';
```

Volume mới tạo bằng 8.4 không gặp vấn đề này. Chuỗi kết nối JDBC của backend (`application.yml`) có sẵn
`useSSL=false&allowPublicKeyRetrieval=true`, tức là cho phép client lấy khoá công khai của server khi
xác thực bằng `caching_sha2_password` qua kết nối không mã hoá.

### Vấn đề quyền sở hữu với user non-root

Backend chạy bằng user `forum` (uid 10001), nên mọi thư mục nó **ghi** phải cho uid 10001 ghi được.

**Bind mount không sửa quyền cho bạn.** Nếu mount một thư mục host thuộc `root` vào nơi backend cần ghi,
user non-root bị `Permission denied`. Thí nghiệm (đã chạy thử, trong thư mục tạm):

```bash
mkdir -p demo && cd demo
# Tạo thư mục thuộc root (Docker chạy root mặc định):
docker run --rm -v "$PWD:/w" alpine mkdir /w/rootdir
# Bind mount nó rồi ghi bằng uid 10001:
docker run --rm -u 10001:10001 -v "$PWD/rootdir:/data" alpine sh -c 'id; touch /data/a.txt'
# uid=10001 ...
# touch: /data/a.txt: Permission denied
```

**Named volume thì khác.** Khi volume **mới và trống** được mount vào đường dẫn **đã tồn tại trong image**, Docker
chép nội dung và quyền sở hữu của đường dẫn đó vào volume. Trong image backend, `/app/uploads` thuộc `forum`
(nhờ `chown -R forum:forum /app` ở Dockerfile), nên:

```bash
docker run --rm -v demo-vol:/app/uploads --entrypoint sh docker-backend \
  -c 'ls -ld /app/uploads; touch /app/uploads/a.txt && echo OK'
# drwxr-xr-x ... forum forum ... /app/uploads
# OK
docker volume rm demo-vol          # xoá volume thử nghiệm của RIÊNG bạn
```

Đó là lý do dự án dùng **named volume** `uploads_data` và `backend_logs` thay vì bind mount thư mục host
(từng gặp lỗi: thư mục log trên host thuộc root nên user `forum` không ghi được). Quy tắc rút ra:

1. Dữ liệu ứng dụng → **named volume**, và tạo sẵn thư mục + `chown` trong Dockerfile.
2. Nếu buộc phải bind mount: chỉnh quyền thư mục host cho đúng uid (`chown 10001:10001`) hoặc dùng `:ro`
   khi chỉ cần đọc.
3. Trên Kubernetes dùng `fsGroup` để volume được chỉnh theo group của pod (bài [08](08-kubernetes-co-ban.md)).
4. Lưu ý: một volume **đã có dữ liệu** giữ nguyên quyền cũ; thay đổi `chown` trong Dockerfile không tự sửa nó.

Lệnh quản lý:

```bash
docker volume ls
docker volume inspect docker_uploads_data    # tên có tiền tố project "docker_"
```

## 5.5. Healthcheck: nối các service lại với nhau

Bài [02](02-dockerfile.md) đã nói `HEALTHCHECK`. Trong Compose, `healthcheck:` + `depends_on: condition:
service_healthy` tạo thứ tự khởi động đúng nghĩa: **backend chỉ được tạo khi mysql, elasticsearch, kafka,
redis đã healthy**, nginx chỉ khi backend healthy.

| Service | Lệnh kiểm tra | `start_period` |
|---|---|---|
| `mysql` | `mysqladmin ping -h localhost -u root -p...` | 30s |
| `elasticsearch` | `curl -f http://localhost:9200/_cluster/health` | 60s |
| `kafka` | `/opt/kafka/bin/kafka-broker-api-versions.sh --bootstrap-server localhost:9092` | 60s |
| `redis` | `redis-cli ping` (mật khẩu qua `REDISCLI_AUTH`) | 30s |
| `backend` | `wget -qO- http://localhost:8080/actuator/health` | 90s |
| `frontend` | `wget -qO- http://127.0.0.1:8080/` (từ Dockerfile) | mặc định |

Ba bài học:

1. **"Tiến trình chạy" khác "sẵn sàng".** MySQL mất vài chục giây khởi tạo; backend kết nối quá sớm sẽ thất bại.
2. **`start_period`** cho thời gian khởi động mà chưa bị tính thất bại; đặt quá thấp thì service chậm bị
   đánh `unhealthy` oan.
3. Healthcheck chạy **bên trong container**, nên lệnh phải tồn tại ở đó (`wget` có trong Alpine; Elasticsearch
   dùng `curl` vì image có sẵn).

Xem trạng thái:

```bash
docker compose ps --format 'table {{.Service}}\t{{.Status}}'
docker inspect -f '{{json .State.Health}}' forum-backend | head -c 400
```

## Tự kiểm tra

1. Vì sao backend dùng `kafka:9092` mà không cần `ports:` cho Kafka?
2. Phân biệt `listeners` và `advertised.listeners`. Nếu advertise `kafka:9092` và bạn publish `9092` ra host, client trên host có kết nối được không?
3. Vì sao `uploads_data` là named volume mà không phải `./uploads` bind mount?
4. Bạn đổi `MYSQL_PASSWORD` trong `.env` rồi `docker compose up -d`, backend vẫn đăng nhập bằng mật khẩu cũ. Vì sao?
5. `X-Frame-Options` đã có, vì sao còn `frame-ancestors 'none'` trong CSP?
6. Bạn thêm `add_header Cache-Control ...` vào một `location` và thấy mất header bảo mật ở location đó. Vì sao?
7. Sau khi nâng MySQL 8.0 lên 8.4 với volume cũ, backend báo lỗi xác thực. Nguyên nhân và cách sửa?

<details>
<summary>Gợi ý đáp án</summary>

1. Backend cùng `forum-network` nên gọi trực tiếp bằng tên; `ports:` chỉ cần cho truy cập từ host.
2. Không: client sẽ nhận `kafka:9092` làm địa chỉ kết nối tiếp theo và host không phân giải tên `kafka`; cần listener
   thứ hai quảng cáo địa chỉ host tới được.
3. Bind mount thư mục host thuộc root khiến user uid 10001 không ghi được; named volume thừa hưởng quyền của thư mục trong image.
4. Script init chỉ chạy khi data directory trống; `mysql_data` đã có dữ liệu.
5. `X-Frame-Options` là header cũ; `frame-ancestors` là cơ chế CSP hiện đại (và không rơi về `default-src`). Có cả hai
   để phủ nhiều trình duyệt.
6. `add_header` ở cấp location làm cấp đó không kế thừa các `add_header` của cấp `server`.
7. MySQL 8.4 tắt `mysql_native_password`; `ALTER USER ... IDENTIFIED WITH caching_sha2_password BY '...'`.
</details>

## Bài tập

1. Chạy thí nghiệm network ở 5.1 nhưng thêm `--network-alias web` cho container nginx; gọi bằng alias.
2. Chạy hai thí nghiệm quyền sở hữu ở 5.4 trên máy bạn và ghi lại kết quả.
3. Dùng `curl -I` lên `http://localhost:8888/` và đối chiếu từng header trả về với bảng ở 5.2. Header nào có ở
   `/actuator/health`?
4. Liệt kê tất cả cổng được publish của stack (`docker ps`) và đánh dấu cổng nào mở trên mọi interface. Có hợp lý không?

## Liên hệ với dự án

- Network, ports, healthcheck, volumes: [`docker/compose.yaml`](../../docker/compose.yaml).
- Reverse proxy và header: [`docker/nginx/nginx.conf`](../../docker/nginx/nginx.conf).
- SPA server bên trong container frontend: [`docker/frontend/nginx-spa.conf`](../../docker/frontend/nginx-spa.conf).

---

Trước: [04](04-docker-compose.md) · Tiếp: [06. Vận hành thực tế](06-van-hanh-thuc-te.md)
