# 09. Build và test chỉ bằng Docker

> Mục tiêu: chạy được toàn bộ kiểm thử của dự án (backend, frontend, end-to-end) mà **máy host chỉ cần Docker**,
> không cài JDK, Maven hay Node. Hiểu bốn ý tưởng nền: container dùng một lần (`run --rm`), profile `test`, Testcontainers
> chạy qua `docker.sock`, và Playwright trong container.

> **Độ tin cậy:** ví dụ nhỏ ở 9.1 và 9.3 đã được chạy thử. Ba lệnh test của dự án (`backend-test`, `frontend-test`, E2E) và
> `run.sh` được đọc và đối chiếu với file nhưng **chưa chạy lại khi biên soạn**, vì chúng ghi vào thư mục nguồn hoặc tạo lại
> container của stack đang hoạt động.

## 9.1. Ý tưởng: dùng container như một "máy build" dùng một lần

Thay vì cài Java 25 + Maven + Node 24 lên máy, bạn **mượn** chúng từ image: chạy lệnh trong container, mount mã nguồn vào, rồi
bỏ container.

```bash
# Ví dụ nhỏ: chạy node mà không cài node
docker run --rm node:24-alpine node --version

# Mount thư mục hiện tại vào container, chạy lệnh trên file của bạn
echo 'console.log("xin chao tu container")' > hello.js
docker run --rm -v "$PWD:/src" -w /src node:24-alpine node hello.js
```

| Cờ | Ý nghĩa |
|---|---|
| `--rm` | xoá container khi lệnh kết thúc |
| `-v "$PWD:/src"` | bind mount thư mục host vào `/src` |
| `-w /src` | thư mục làm việc trong container |

Lợi ích: mọi người dùng **cùng phiên bản công cụ** (đúng với bài [01](01-docker-basics.md)). Chi phí cần biết là **quyền sở hữu
file**: tiến trình trong container chạy root, nên file nó tạo ra trong thư mục mount **thuộc root** trên host (bài
[05](05-network-volume-healthcheck.md)). Trên máy biên soạn, `backend/target` thuộc `root` vì lý do này
(`ls -ld backend/target`). Hệ quả: bạn có thể không xoá được nó bằng user thường; khi cần dọn, chạy lệnh dọn
**trong container** hoặc dùng `sudo`, đừng đổi quyền bừa.

## 9.2. Profile `test` trong `compose.yaml`

Hai service test nằm sau `profiles: [test]` nên `docker compose up` **không bao giờ** chạy chúng (bài [04](04-docker-compose.md)):

```yaml
backend-test:
  profiles: [test]
  image: maven:3-eclipse-temurin-25
  working_dir: /src/backend
  volumes:
    - ../backend:/src/backend
    - maven_cache:/root/.m2
    - /var/run/docker.sock:/var/run/docker.sock
  environment:
    TESTCONTAINERS_HOST_OVERRIDE: host.docker.internal
  extra_hosts:
    - "host.docker.internal:host-gateway"
  command: ["mvn", "-B", "verify"]

frontend-test:
  profiles: [test]
  image: node:24-alpine
  working_dir: /src/frontend
  volumes:
    - ../frontend:/src/frontend
  command: ["sh", "-c", "npm ci && npm run lint && npm test && npm run build"]
```

Chạy (từ thư mục `docker/`):

```bash
docker compose --profile test run --rm backend-test     # mvn -B verify
docker compose --profile test run --rm frontend-test    # npm ci + lint + test + build
```

| | `backend-test` | `frontend-test` |
|---|---|---|
| Image | `maven:3-eclipse-temurin-25` (JDK 25 + Maven) | `node:24-alpine` |
| Nguồn | mount `../backend` | mount `../frontend` |
| Cache | named volume `maven_cache` ở `/root/.m2`, nên thư viện chỉ tải một lần giữa các lần chạy | không có (mỗi lần `npm ci`) |
| Lệnh | `mvn -B verify` (biên dịch + test) | `npm ci && npm run lint && npm test && npm run build` |
| Đặc biệt | `docker.sock` + hai cấu hình Testcontainers | không |

Chuỗi `&&` của frontend dừng ngay ở bước đầu tiên lỗi: `lint` đỏ thì `test` và `build` không chạy. `npm ci` cài đúng theo
`package-lock.json` (lặp lại được); `npm test` chạy `vitest run` (xem `frontend/package.json`); `lint` là ESLint.

`run --rm` khác `up`: chạy **một lần**, in kết quả ra terminal, **mã thoát của lệnh trở thành mã thoát của `docker compose run`**,
nên bạn gắn được vào CI: exit 0 là xanh.

Hai điều cần lưu ý, đều là hệ quả của mount root:

- `frontend-test` mount `../frontend` và chạy `npm ci` bằng root: thư mục `node_modules` bị tạo lại và thuộc root. Nếu
  sau đó bạn chạy công cụ Node trên host bằng user thường, có thể gặp lỗi quyền.
- `maven_cache` là named volume (không phải `~/.m2` trên host) nên không đụng cache Maven của máy và không có vấn đề quyền.

## 9.3. Testcontainers: container trong lúc test

### Khái niệm

**Testcontainers** là thư viện Java cho phép test **tự khởi động container thật** (MySQL, Redis...) rồi tắt khi xong,
để test tích hợp chạy với dịch vụ thật thay vì giả lập. Nó làm việc đó bằng cách gọi **Docker API**.

### Test của dự án dùng nó thế nào

[`IntegrationTestBase`](../../backend/src/test/java/com/forum/support/IntegrationTestBase.java) là lớp cha cho các test khởi động cả
ứng dụng:

```java
private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");
private static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

static {
    MYSQL.start();
    REDIS.start();
}

@DynamicPropertySource
static void containerProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
    ...
    registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
}
```

- MySQL (`mysql:8.4`, cùng phiên bản với `compose.yaml`) để chạy **Flyway migration thật** và kiểm tra schema; Redis để kiểm tra
  serialization của cache.
- Container được khởi động **một lần cho mỗi JVM** (khối `static`) và dùng chung cho mọi lớp test con, nên không phải khởi
  động lại ở từng test.
- `@DynamicPropertySource` nạp địa chỉ/cổng ngẫu nhiên mà Docker cấp (`getMappedPort`) vào cấu hình Spring.
- **Kafka và Elasticsearch không khởi động container**: `IntegrationTestBase` thay chúng bằng mock, và `application-test.yml` đặt
  `spring.kafka.listener.auto-startup: false`, trỏ Elasticsearch vào `localhost:1`, tắt outbox. Lý do ghi ngay trong chú thích
  của lớp: hành vi của chúng đã có test riêng, còn dựng broker/node chỉ làm mỗi lần khởi động context chậm hơn.

### Vấn đề: test chạy *trong* container

`mvn verify` giờ chạy trong container `backend-test`, nhưng Testcontainers vẫn cần gọi **Docker daemon**. Giải pháp là
mount socket của daemon (cách "sibling containers" trong tài liệu Testcontainers):

```yaml
volumes:
  - /var/run/docker.sock:/var/run/docker.sock
```

Từ trong `backend-test`, thư viện nói chuyện qua socket với daemon **của host**. Container MySQL/Redis do nó tạo ra là
container **anh em (sibling)** nằm cạnh `backend-test` trên host, **không phải** container con lồng bên trong.

Thí nghiệm nhỏ để thấy điều đó (đã chạy thử):

```bash
docker run --rm -v /var/run/docker.sock:/var/run/docker.sock docker:cli \
  sh -c 'docker run -d --name sibling -p 127.0.0.1:18081:80 nginx:1.27-alpine'
docker ps | grep sibling                 # host thấy container "sibling" đang chạy
curl -I http://127.0.0.1:18081/          # và truy cập được qua cổng đã publish trên host
docker rm -f sibling                     # dọn
```

Hệ quả mạng, và cũng là lý do hai dòng cấu hình còn lại:

- Container sibling publish cổng **trên host**. Từ trong `backend-test`, `localhost` là chính nó, không phải host, nên test phải
  tới được **host**.
- Tài liệu Testcontainers: khi test chạy trong container, cần đặt `TESTCONTAINERS_HOST_OVERRIDE` để thư viện dùng địa chỉ host
  đúng (tài liệu nêu `host.docker.internal` cho Docker Desktop; nếu không đặt, địa chỉ có thể sai và test hỏng).
- Trên Linux, tên `host.docker.internal` mặc định **không tồn tại**; `extra_hosts: "host.docker.internal:host-gateway"` ánh xạ
  nó tới địa chỉ cổng của host. Đã kiểm chứng:

  ```bash
  docker run --rm --add-host host.docker.internal:host-gateway alpine:3.22 getent hosts host.docker.internal
  # 172.17.0.1   host.docker.internal
  ```

Một lưu ý theo tài liệu Testcontainers: khi test cần **bind mount file từ thư mục dự án vào container con**, đường dẫn phải
**giống nhau trên host và trong container chạy test** (mẫu `-v $PWD:$PWD -w $PWD`), vì daemon hiểu đường dẫn theo host. Test của dự án
hiện không bind mount file nào (không có `withFileSystemBind`/`withCopyFile`), nên cách mount `../backend:/src/backend` ở trên là đủ.

### Rủi ro và phương án dự phòng

| Rủi ro | Giải thích |
|---|---|
| **`docker.sock` = quyền root trên host** | container nào mount socket cũng tạo/xoá được mọi container, mount được mọi thư mục. Chỉ chấp nhận ở `backend-test` (profile `test`, chạy tay trên máy dev), **không bao giờ** ở service chạy ứng dụng (bài [07](07-security-best-practices.md)) |
| Mạng khác môi trường | máy khác (Docker Desktop, rootless, CI) có thể cần giá trị `TESTCONTAINERS_HOST_OVERRIDE` khác |
| Phương án dự phòng | nếu mạng cho Testcontainers khó cấu hình, dùng thẳng các service của compose trong profile `test` thay cho Testcontainers (phương án đã nêu trong kế hoạch refactor; **hiện chưa được cài đặt**) |

## 9.4. Playwright E2E: kiểm thử toàn hệ thống qua trình duyệt thật

### Khái niệm

**Playwright** điều khiển trình duyệt thật (Chromium...) để chạy kịch bản người dùng từ đầu đến cuối. Unit test kiểm tra từng hàm;
**E2E** kiểm tra cả chuỗi frontend → nginx → backend → database có phối hợp đúng không. Vì vậy nó cần **toàn bộ stack đang chạy**.

Vì Playwright cần trình duyệt và thư viện hệ thống, Microsoft cung cấp image sẵn (`mcr.microsoft.com/playwright:v<phiên bản>-noble`).
Tài liệu Playwright nêu hai điểm: **pin image đúng phiên bản** thư viện `@playwright/test` của dự án (lệch phiên bản thì không tìm
thấy trình duyệt), và dùng `--ipc=host` với Chromium (không có thì Chromium có thể hết bộ nhớ và crash). Tài liệu cũng khuyến nghị
`--init` để tránh tiến trình zombie (PID 1), và cảnh báo image chạy bằng root chỉ nên dùng với **trang tin cậy**: ở đây là chính
ứng dụng của bạn trên localhost.

### `frontend/e2e/run.sh` làm gì

[`frontend/e2e/run.sh`](../../frontend/e2e/run.sh) bọc toàn bộ quy trình, chỉ cần Docker và bash:

| # | Bước | Chi tiết |
|---|---|---|
| 1 | Lấy phiên bản Playwright | đọc `@playwright/test` trong `frontend/package.json` (dùng `node` nếu có, nếu không thì `grep`/`sed`, nên chạy được trên máy không có Node) |
| 2 | Dựng/cập nhật stack | `docker compose up -d --build` với `APP_AUTH_RATE_LIMIT_MULTIPLIER=50` |
| 3 | Chờ backend khoẻ | vòng lặp `docker inspect -f '{{.State.Health.Status}}' forum-backend` tới khi `healthy` |
| 4 | Tạo 2 tài khoản tạm | `curl` tới `/api/auth/register`, rồi đánh dấu đã xác minh email trực tiếp trong MySQL (`docker exec forum-mysql mysql ...`) |
| 5 | Chạy test | `docker run --rm --network host --ipc=host -v frontend:/work ... mcr.microsoft.com/playwright:v<ver>-noble npx playwright test` |
| 6 | Dọn | `trap cleanup EXIT` xoá mọi dữ liệu test (người dùng, thread, comment, notification) và đồng bộ lại bộ đếm của topic |

Giải thích các lựa chọn:

- **`APP_AUTH_RATE_LIMIT_MULTIPLIER=50`:** bộ test đăng nhập nhiều lần từ cùng một IP nên sẽ vấp rate limit; biến này nhân hạn mức lên. Compose
  nội suy `${APP_AUTH_RATE_LIMIT_MULTIPLIER:-1}` (bài 04) nên mặc định vẫn là 1. Chú thích trong script: muốn trở lại hạn mức thật, khởi
  động lại stack **không** có biến này.
- **Xác minh email bằng SQL:** đăng ký yêu cầu xác minh email, mà trong stack này liên kết chỉ được ghi vào log. Script ghi thẳng
  `email_verified = 1` vào MySQL; chú thích trong script nói rõ đây là *test setup, không phải code ứng dụng*.
- **`--network host`:** container Playwright dùng mạng của host nên `http://localhost:8888` trong test chính là nginx đã publish. (Cách này
  dùng được trên Linux; trên Docker Desktop hành vi mạng host khác.)
- **`-v frontend:/work`:** mount thư mục `frontend` để Playwright đọc `playwright.config.js` và thư mục `e2e/`.
- **`trap cleanup EXIT`:** dọn dẹp dù test đỏ hay xanh. Dữ liệu tạm dùng tiền tố `e2e` + mã thời gian nên không đụng dữ liệu thật.

Cấu hình trong [`playwright.config.js`](../../frontend/playwright.config.js): `baseURL` mặc định `http://localhost:8888`, **một worker**, không
chạy song song, không retry, giữ `trace` khi test lỗi. Kịch bản: `auth.spec.js`, `forum.spec.js`, `language.spec.js` trong `frontend/e2e/`.

Chạy (từ gốc repo; máy chỉ cần Docker):

```bash
bash frontend/e2e/run.sh
```

> **Cảnh báo:** script **tạo lại container** backend của stack hiện tại (với hạn mức rate limit đã nhân lên) và ghi/xoá dữ liệu tạm trong
> MySQL của stack đó. Đừng chạy trên stack có dữ liệu bạn quan tâm. Sau khi chạy xong hãy `docker compose up -d` (không đặt biến) để về
> cấu hình thường.

## 9.5. Bức tranh tổng thể

| Muốn kiểm tra | Lệnh (cần Docker) | Chạy trong | Cần stack `app` chạy? |
|---|---|---|---|
| Backend: unit + tích hợp | `docker compose --profile test run --rm backend-test` (từ `docker/`) | `maven:3-eclipse-temurin-25` + Testcontainers | Không (tự dựng MySQL/Redis) |
| Frontend: lint + unit + build | `docker compose --profile test run --rm frontend-test` (từ `docker/`) | `node:24-alpine` | Không |
| Toàn hệ thống qua trình duyệt | `bash frontend/e2e/run.sh` (từ gốc repo) | image Playwright + stack compose | Script tự dựng/cập nhật |
| Chỉ build image để chạy | `docker compose up -d --build` | Dockerfile đa stage (bài 03) | n/a |

Thứ tự hợp lý khi phát triển: `frontend-test` (nhanh) → `backend-test` → E2E (chậm, kiểm tra tích hợp thật). Lưu ý **kế hoạch refactor có nhắc đến
`make test`/`make up` hoặc `./dev.sh`**; hiện trong repo **chưa có** Makefile hay `dev.sh`, nên dùng trực tiếp các lệnh ở trên.

## Tự kiểm tra

1. Vì sao `backend-test` mount `/var/run/docker.sock`? Container MySQL do Testcontainers tạo nằm ở đâu so với `backend-test`?
2. `TESTCONTAINERS_HOST_OVERRIDE` và `extra_hosts: host.docker.internal:host-gateway` mỗi cái giải quyết vấn đề gì?
3. Vì sao `maven_cache` là named volume?
4. Vì sao `IntegrationTestBase` không khởi động Kafka và Elasticsearch?
5. `frontend-test` chạy `lint` đỏ thì `build` có chạy không? Vì sao?
6. Vì sao image Playwright phải pin đúng phiên bản? Script `run.sh` làm điều đó thế nào?
7. Rủi ro bảo mật của việc mount `docker.sock` là gì, và dự án giới hạn nó ra sao?
8. Sau `backend-test`, `backend/target` thuộc root. Vì sao, và nên dọn thế nào?

<details>
<summary>Gợi ý đáp án</summary>

1. Để Testcontainers gọi Docker daemon của host; container MySQL là sibling (anh em) trên host, không lồng trong `backend-test`.
2. Biến đầu cho thư viện biết địa chỉ host đúng để kết nối tới cổng sibling đã publish; dòng `extra_hosts` làm tên `host.docker.internal` phân giải được trên Linux.
3. Giữ thư viện giữa các lần chạy mà không đụng `~/.m2` của host và không có vấn đề quyền.
4. Hành vi của chúng đã có test riêng; dựng broker/node chỉ làm khởi động context chậm hơn (mock + cấu hình `application-test.yml`).
5. Không: chuỗi `&&` dừng ở lệnh lỗi đầu tiên.
6. Lệch phiên bản thì Playwright không tìm được trình duyệt; script đọc phiên bản từ `package.json` và ghép vào tag `v<ver>-noble`.
7. Socket cho quyền điều khiển daemon (tương đương root host); chỉ mount ở service thuộc profile `test`.
8. Container chạy root và mount thư mục host; dọn bằng lệnh chạy trong container hoặc sudo.
</details>

## Bài tập

1. Chạy ví dụ 9.1 và kiểm tra chủ sở hữu của một file mà container tạo ra trong thư mục mount (`docker run --rm -v "$PWD:/src" alpine touch /src/by-root.txt; ls -l by-root.txt`).
2. Chạy thí nghiệm sibling ở 9.3 và dùng `docker inspect sibling` để xem container đó nằm trên network nào.
3. Đọc `IntegrationTestBase` và mô tả vòng đời của hai container (ai khởi động, khi nào dừng). Gợi ý: Testcontainers có tiến trình dọn dẹp riêng; đọc tài liệu về Ryuk trước khi kết luận.
4. Liệt kê các test backend dùng `IntegrationTestBase` (`grep -rl IntegrationTestBase backend/src/test`) và các test không dùng. Lớp nào cần `docker.sock`?
5. Đọc `run.sh` và viết lại bằng lời thứ tự các việc xảy ra nếu bước 5 (chạy test) lỗi: `cleanup` có chạy không?

## Liên hệ với dự án

- Profile `test` và `maven_cache`: [`docker/compose.yaml`](../../docker/compose.yaml).
- Test tích hợp dựa trên Testcontainers: [`backend/src/test/java/com/forum/support/IntegrationTestBase.java`](../../backend/src/test/java/com/forum/support/IntegrationTestBase.java), cấu hình `backend/src/test/resources/application-test.yml`.
- E2E: [`frontend/e2e/run.sh`](../../frontend/e2e/run.sh), [`frontend/playwright.config.js`](../../frontend/playwright.config.js).
- Quy ước pin image/giới hạn quyền: bài [07](07-security-best-practices.md).

---

Trước: [08](08-kubernetes-co-ban.md) · Về [mục lục](README.md)
