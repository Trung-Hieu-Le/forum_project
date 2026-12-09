# 04. Docker Compose

> Mục tiêu: mô tả cả một hệ nhiều container bằng **một file** và vận hành bằng một lệnh; hiểu
> `env_file`, nội suy biến `${VAR:?}`/`${VAR:-}`, `profiles`, `develop.watch` và `secrets`, rồi đọc
> được [`docker/compose.yaml`](../../docker/compose.yaml) của dự án.

## 4.1. Khái niệm

**Docker Compose** đọc một file YAML (`compose.yaml`) mô tả các **service** (mỗi service là một
container hoặc một nhóm container cùng image), **network** và **volume**, rồi tạo/khởi động/dừng cả
nhóm. Bạn khai báo **trạng thái mong muốn**; Compose lo việc tạo network, volume, thứ tự khởi động.

Vì sao cần? Dự án có 7 service. Gõ 7 lệnh `docker run` với đủ cờ, đúng thứ tự, cùng network là việc
dễ sai và không lặp lại được. File Compose được đưa vào Git, ai clone về cũng chạy giống nhau.

Mặc định Compose tìm `compose.yaml` (hoặc `compose.yml`, `docker-compose.yaml` kiểu cũ) ở thư mục hiện
tại. Tên **project** mặc định là tên thư mục (`docker`), nên container/volume/network được đặt tên có
tiền tố đó, trừ khi bạn đặt `container_name:` hay `name:` như dự án làm.

## 4.2. Ví dụ nhỏ chạy được: web + redis có healthcheck

```yaml
# compose.yaml
services:
  cache:
    image: redis:7-alpine
    healthcheck:
      test: ["CMD", "redis-cli", "ping"]
      interval: 3s
      retries: 10
  app:
    image: alpine:3.22
    depends_on:
      cache:
        condition: service_healthy     # chờ cache "healthy" mới tạo app
    command: ["sh", "-c", "echo app started after cache was healthy; sleep 2"]
```

```bash
docker compose up -d                 # chạy nền (redis không tự thoát nên không chạy ở foreground)
docker compose logs app              # app started after cache was healthy
docker compose ps                    # cache: (healthy)
docker compose down                  # dừng và xoá container + network (KHÔNG xoá named volume)
```

`depends_on` dạng ngắn chỉ bảo đảm **đã khởi động**. Dạng dài với
`condition: service_healthy` mới bảo đảm **đã khoẻ** (dựa vào `healthcheck`); các giá trị khác là
`service_started` và `service_completed_successfully`.

## 4.3. Đọc `compose.yaml` của dự án

Sơ đồ phụ thuộc:

```
mysql, elasticsearch, kafka, redis  ──(service_healthy)──►  backend ──(service_healthy)──►  nginx
                                                           frontend ──(service_started)──►  nginx
```

Một service đầy đủ (rút gọn từ `redis`):

```yaml
redis:
  image: redis:7-alpine
  container_name: forum-redis
  restart: unless-stopped
  environment:
    REDIS_PASSWORD: ${REDIS_PASSWORD:?set it in docker/.env}
  command: ["sh", "-c", "exec redis-server --appendonly yes --requirepass \"$$REDIS_PASSWORD\""]
  ports:
    - "127.0.0.1:${REDIS_PORT_HOST:?set it in docker/.env}:6379"
  volumes:
    - redis_data:/data
  healthcheck:
    test: ["CMD-SHELL", "REDISCLI_AUTH=\"$$REDIS_PASSWORD\" redis-cli ping | grep -q PONG"]
    ...
  networks:
    - forum-network
```

| Khoá | Ý nghĩa |
|---|---|
| `restart: unless-stopped` | tự khởi động lại khi crash hoặc khi Docker daemon bật lại, trừ khi bạn tự dừng |
| `ports: "127.0.0.1:...:6379"` | publish cổng chỉ trên loopback (bài [05](05-network-volume-healthcheck.md)) |
| `volumes: redis_data:/data` | named volume giữ dữ liệu qua lần recreate |
| `healthcheck` | định nghĩa "khoẻ" (ghi đè `HEALTHCHECK` của image, bài [02](02-dockerfile.md)) |
| `networks: forum-network` | service nói chuyện với nhau bằng **tên service** (`redis`, `mysql`...) |
| `$$REDIS_PASSWORD` | `$$` là **escape**: Compose không nội suy mà để `$REDIS_PASSWORD` nguyên văn cho shell **trong container** đọc (xem 4.5) |

Cũng ở file này: service `backend` và `frontend` dùng `build:` với `context: ..` (gốc repo) và
`dockerfile: docker/backend/Dockerfile`; service `nginx` build từ `./nginx`. Bốn service dữ liệu dùng
`image:`.

## 4.4. Biến môi trường: ba cơ chế khác nhau

Đây là phần dễ nhầm nhất. Có **ba** cách giá trị đi vào hệ thống:

| Cơ chế | Cú pháp | Nơi có hiệu lực |
|---|---|---|
| **Nội suy** (interpolation) | `${VAR}` trong chính file Compose | thay thế **lúc Compose đọc file**, trước khi tạo container |
| **`environment:`** | `KEY: value` | đặt biến vào **môi trường container** |
| **`env_file:`** | trỏ tới file `KEY=value` | nạp cả file vào môi trường container |

Compose tự đọc file `.env` cạnh `compose.yaml` để phục vụ **nội suy**. `env_file:` là việc **khác**:
đưa biến vào container. Dự án dùng cùng một file `docker/.env` cho cả hai (xem phần đầu
[`.env.example`](../../docker/.env.example)).

```yaml
backend:
  env_file:
    - path: .env
      required: true
  environment:
    MYSQL_HOST: mysql
    APP_FRONTEND_URL: ${APP_FRONTEND_URL:-http://localhost:${NGINX_HTTP_PORT}}
```

- `required: true` (mặc định): thiếu `.env` thì Compose báo lỗi ngay. `.env` là **nguồn sự thật duy nhất**:
  mọi giá trị do người vận hành đặt chỉ viết ở đó; `environment:` chỉ giữ những gì Compose phải tự quyết
  (tên host `mysql`, origin suy ra từ `NGINX_HTTP_PORT`). Không lặp lại giá trị ở nhiều nơi.
- **Thứ tự ưu tiên:** các giá trị trong `environment:` **ghi đè** `env_file`. Vì vậy `MYSQL_HOST: mysql`
  cố định trong compose luôn thắng, dù `.env` có dòng cùng tên.
- **Dòng bị comment trong `.env` thì biến không tồn tại**, và Spring dùng giá trị mặc định. Đây là chủ
  đích: một biến rỗng như `SPRING_MAIL_HOST=` sẽ vô tình bật tính năng gửi mail (xem
  [`CONFIG.md`](../../docker/CONFIG.md)).
- `docker compose restart` **không** đọc lại `.env`. Sửa `.env` xong phải chạy `docker compose up -d`
  để container được tạo lại với biến mới.

### Cú pháp nội suy (theo tài liệu Compose)

| Cú pháp | Nghĩa |
|---|---|
| `${VAR}` | giá trị của `VAR` |
| `${VAR:-mặc_định}` | `VAR` nếu **có và không rỗng**, ngược lại `mặc_định` |
| `${VAR-mặc_định}` | `VAR` nếu **có** (kể cả rỗng), ngược lại `mặc_định` |
| `${VAR:?lỗi}` | `VAR` nếu có và không rỗng, ngược lại **dừng với thông báo lỗi** |
| `${VAR:+thay_thế}` | `thay_thế` nếu `VAR` có và không rỗng, ngược lại rỗng |

Dự án dùng `:?` cho mọi biến bắt buộc (cổng, DB, mật khẩu): giá trị nằm ở `.env`, compose không có mặc định
thứ hai. `:-` chỉ dùng để **suy ra** giá trị từ biến khác (ví dụ `APP_FRONTEND_URL` mặc định theo `NGINX_HTTP_PORT`).

## 4.5. `:?` fail-fast: thà dừng sớm còn hơn chạy sai

Nếu mật khẩu có giá trị mặc định (ví dụ `${JWT_SECRET:-secret}`), ai quên cấu hình sẽ vô tình chạy
production với bí mật đoán được. Với `:?`, Compose **từ chối chạy** khi biến thiếu hoặc rỗng.

Thí nghiệm (đã chạy thử, không cần stack của dự án):

```yaml
# compose.yaml (thư mục thử nghiệm)
services:
  app:
    image: alpine
    environment:
      SECRET: ${APP_SECRET:?APP_SECRET is required - copy .env.example to .env}
      PORT: ${APP_PORT:-8888}
```

```bash
docker compose config                # lỗi: required variable APP_SECRET is missing a value: ... exit 1
APP_SECRET= docker compose config    # rỗng cũng lỗi (vì dùng ':?')
APP_SECRET=abc docker compose config # OK, PORT tự thành "8888"
```

Trên dự án thật: chạy `docker compose up` mà `docker/.env` thiếu `JWT_SECRET` hoặc `REDIS_PASSWORD`
thì dừng ngay với thông báo "copy docker/.env.example to docker/.env". Backend cũng tự từ chối giá trị
placeholder/ngắn (xem `.env.example`), tạo thành hai lớp bảo vệ.

Tạo giá trị ngẫu nhiên theo gợi ý trong `.env.example`:

```bash
openssl rand -base64 48
```

> **Cẩn thận:** `docker compose config` in ra file Compose đã **nội suy hết**, tức là bao gồm cả giá trị
> bí mật. Đừng dán đầu ra của nó vào ticket/chat.

Về `$$`: nếu bạn viết `$REDIS_PASSWORD` (một dấu `$`) thì **Compose** nội suy trên máy host; viết `$$`
thì Compose để lại `$REDIS_PASSWORD` cho shell trong container. Dự án cố ý dùng `$$` ở healthcheck Redis
để mật khẩu **không bị ghi cứng** vào cấu hình healthcheck, khác với healthcheck MySQL (`-p${MYSQL_ROOT_PASSWORD...}`
được nội suy nên nằm trong `docker inspect`; bài [07](07-security-best-practices.md) phân tích).

## 4.6. Profiles: service chỉ chạy khi được gọi

Một service có `profiles: [tên]` **không chạy** khi bạn gõ `docker compose up` trơn; nó chỉ chạy khi
profile đó được bật (`--profile`, hoặc biến `COMPOSE_PROFILES`), hoặc khi bạn **gọi đích danh** nó
bằng `docker compose run`. Service **không** có `profiles` luôn được bật. Profiles chỉ tác động tới
service; network/volume/secret luôn hiện diện.

Dự án dùng profile `test`:

```yaml
backend-test:
  profiles: [test]
  image: maven:3-eclipse-temurin-25
  ...
```

```bash
docker compose config --services                  # 7 service ứng dụng
docker compose --profile test config --services   # thêm backend-test, frontend-test
docker compose --profile test run --rm backend-test
```

Kết quả đã chạy thử: lệnh đầu in 7 service ứng dụng, lệnh thứ hai in 9. Nhờ vậy `docker compose up -d`
**không bao giờ** khởi động nhầm container test. Bài [09](09-build-test-bang-docker.md) khai thác sâu.

Ví dụ nhỏ để tự thử:

```yaml
services:
  web:
    image: alpine:3.22
    command: ["echo", "web ran"]
  tools:
    image: alpine:3.22
    profiles: [test]
    command: ["echo", "tools ran"]
```

```bash
docker compose config --services            # web
docker compose --profile test config --services   # tools, web
docker compose run --rm tools               # chạy đích danh: profile tự kích hoạt
```

## 4.7. Nhiều file Compose và `develop.watch`

Bạn có thể gộp nhiều file: `docker compose -f compose.yaml -f compose.dev.yaml ...`. File sau **bổ
sung/ghi đè** file trước. Dự án giữ `compose.yaml` cho chạy thật và một **overlay** nhỏ chỉ thêm khối
`develop`:

```yaml
# docker/compose.dev.yaml
services:
  backend:
    develop:
      watch:
        - action: rebuild
          path: ../backend/src
        - action: rebuild
          path: ../backend/pom.xml
  frontend:
    develop:
      watch:
        - action: rebuild
          path: ../frontend/src
        - action: rebuild
          path: ../frontend/package.json
```

`docker compose watch` theo dõi `path` và thực hiện `action` khi file đổi. Theo tài liệu Compose:

| `action` | Việc làm |
|---|---|
| `rebuild` | build lại image từ phần `build:` rồi tạo lại container |
| `sync` | chép file đổi vào container đang chạy (`target` bắt buộc) |
| `restart` | khởi động lại container |
| `sync+restart` | sync rồi restart (hợp với file cấu hình như `nginx.conf`) |
| `sync+exec` | sync rồi chạy một lệnh trong container |

Dự án chỉ dùng `rebuild` vì cả backend lẫn frontend chạy từ **sản phẩm đã build** (jar, thư mục
`dist/`): chép mã nguồn vào container đang chạy sẽ không có tác dụng nếu chưa biên dịch lại. Nhờ cache
mount (bài [03](03-multi-stage-build.md)) và layered jar, mỗi lần rebuild tải thư viện ít hơn và đẩy
layer `dependencies` không đổi.

```bash
cd docker
docker compose -f compose.yaml -f compose.dev.yaml watch
```

Bài [06](06-van-hanh-thuc-te.md) nói thêm về cách vận hành và giới hạn của `watch`.

Kiểm tra overlay có ghép đúng (chỉ đọc cấu hình, không chạy gì):

```bash
docker compose -f compose.yaml -f compose.dev.yaml config | grep -A6 'develop:'
```

## 4.8. Secrets

**Vấn đề:** biến môi trường tiện nhưng dễ lộ: chúng hiện trong `docker inspect`, có thể bị in ra log
khi debug, và được con cháu của tiến trình kế thừa. **Compose secrets** đưa bí mật vào container dưới
dạng **file** ở `/run/secrets/<tên>`, và chỉ service nào được khai báo mới thấy.

Ví dụ nhỏ chạy được (đã chạy thử):

```yaml
services:
  web:
    image: alpine:3.22
    command: ["sh", "-c", "cat /run/secrets/db_password; echo"]
    secrets:
      - db_password
secrets:
  db_password:
    file: ./db_password.txt        # file này KHÔNG được commit
```

```bash
printf 's3cr3t' > db_password.txt
docker compose run --rm web        # in: s3cr3t
docker compose down
```

Nhiều image chính thức (MySQL, PostgreSQL...) hỗ trợ quy ước biến `*_FILE`, ví dụ
`MYSQL_ROOT_PASSWORD_FILE: /run/secrets/db_root_password`, để đọc mật khẩu từ file thay vì từ biến môi
trường (theo ví dụ trong tài liệu Docker).

**Trong dự án hôm nay:** `compose.yaml` **chưa** dùng khối `secrets:`. Bí mật đi qua `docker/.env`
(đã bị `.gitignore` và `.dockerignore` loại) và `${VAR:?}`. Đây là mức chấp nhận được cho dev cục bộ.
Với triển khai thật, dự án dùng **Kubernetes Secret** (bài [08](08-kubernetes-co-ban.md)). Chuyển
sang Compose secrets là hướng nâng cấp nếu chạy Compose trên server, nhưng khi đó backend phải đọc được
mật khẩu từ file; dự án **chưa** cấu hình điều này nên đây chỉ là hướng tham khảo.

## 4.9. Lệnh Compose cần thuộc

```bash
docker compose up -d --build          # tạo/khởi động, build lại image nếu cần, chạy nền
docker compose ps                     # trạng thái và health
docker compose logs -f backend        # theo dõi log một service
docker compose up -d backend          # recreate chỉ backend (đọc lại .env)
docker compose stop / start           # dừng/tiếp tục, giữ container
docker compose down                   # xoá container + network, GIỮ named volume
docker compose down -v                # xoá cả named volume: MẤT DỮ LIỆU
docker compose config                 # in cấu hình đã nội suy (có thể lộ bí mật)
docker compose config --quiet         # chỉ kiểm tra cú pháp (exit code)
```

## Tự kiểm tra

1. `.env` vừa có `MYSQL_HOST=abc`, vừa có `MYSQL_HOST: mysql` trong `environment:` của backend. Container thấy giá trị nào?
2. `${X:-1}` và `${X-1}` khác nhau thế nào khi `X=` (rỗng)?
3. Vì sao compose không đặt mặc định `:-8888` cho `NGINX_HTTP_PORT` mà bắt buộc đặt trong `.env`?
4. Bạn sửa `.env`, chạy `docker compose restart backend`, biến mới không có hiệu lực. Vì sao, và sửa thế nào?
5. `docker compose up -d` có khởi động `backend-test` không? Làm sao chạy nó?
6. Vì sao dự án dùng `action: rebuild` chứ không phải `sync`?

<details>
<summary>Gợi ý đáp án</summary>

1. `mysql`: `environment:` ghi đè `env_file`.
2. `${X:-1}` cho `1` (rỗng coi như thiếu); `${X-1}` cho giá trị rỗng (vì `X` có đặt).
3. Để `.env` là nguồn sự thật duy nhất: một mặc định trong compose sẽ lặp giá trị và dễ lệch với `.env`/tài liệu.
4. `restart` không đọc lại `.env`; dùng `docker compose up -d backend` để recreate.
5. Không (có `profiles: [test]`); chạy `docker compose --profile test run --rm backend-test`.
6. Ứng dụng chạy từ jar/`dist` đã build; sync mã nguồn sẽ không ảnh hưởng nếu không biên dịch lại.
</details>

## Bài tập

1. Dựng lại ví dụ 4.5 và thêm biến `APP_MODE: ${APP_MODE:+debug}`. Chạy `docker compose config` khi có
   và không có `APP_MODE` để quan sát `:+`.
2. Viết một compose nhỏ có `db` (healthcheck bằng lệnh của bạn) và `app` `depends_on: service_healthy`.
   Làm hỏng healthcheck cố ý để thấy `app` không bao giờ khởi động.
3. Chạy `docker compose --profile test config --services` trong thư mục `docker/` của dự án và đối chiếu
   với danh sách service trong `compose.yaml`.
4. Đọc [`.env.example`](../../docker/.env.example): liệt kê các biến **bắt buộc** (không mặc định) và
   các biến **tuỳ chọn** (đang bị comment).

## Liên hệ với dự án

- [`docker/compose.yaml`](../../docker/compose.yaml): toàn bộ service, `env_file`, `:?`, profile `test`.
- [`docker/compose.dev.yaml`](../../docker/compose.dev.yaml): overlay `develop.watch`.
- [`docker/.env.example`](../../docker/.env.example) và [`docker/CONFIG.md`](../../docker/CONFIG.md):
  danh sách biến và cách chúng đến được Spring.

---

Trước: [03](03-multi-stage-build.md) · Tiếp: [05. Network, Volume, Healthcheck](05-network-volume-healthcheck.md)
