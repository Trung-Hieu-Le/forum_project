# 07. Security best practices cho container

> Mục tiêu: nắm năm thói quen bảo mật cốt lõi (non-root, pin image, quản lý secret, quét image,
> `.dockerignore`), hiểu **vì sao** từng cái quan trọng bằng thí nghiệm nhỏ, rồi nhìn thấy chúng được áp
> dụng (và chỗ còn thiếu) ở dự án.

## 7.1. Nguyên tắc nền: giảm bề mặt tấn công và giới hạn thiệt hại

Bảo mật container không phải một công tắc mà là nhiều lớp phòng thủ nhỏ, mỗi lớp trả lời một câu hỏi:

| Câu hỏi | Lớp phòng thủ | Mục |
|---|---|---|
| Nếu ứng dụng bị chiếm quyền, kẻ tấn công có quyền gì? | chạy **non-root**, bỏ quyền thừa | 7.2 |
| Image tôi build hôm nay có giống hôm qua không? | **pin** phiên bản/digest | 7.3 |
| Bí mật nằm ở đâu, ai đọc được? | quản lý **secret** | 7.4 |
| Image có chứa lỗ hổng đã biết không? | **quét** image | 7.5 |
| Có thứ gì không nên có lọt vào image không? | **`.dockerignore`**, multi-stage | 7.6 |
| Ai tới được dịch vụ của tôi? | chỉ publish cổng cần thiết (bài [05](05-network-volume-healthcheck.md)) | 7.7 |

## 7.2. Chạy non-root

**Vì sao:** theo mặc định tiến trình trong container chạy là root. Container chung kernel với host; một lỗ
hổng thoát container hay một volume/socket nhạy cảm bị mount nhầm biến "root trong container" thành mối nguy
lớn hơn nhiều so với một user thường. Tài liệu Docker khuyến nghị: nếu dịch vụ chạy được không cần đặc
quyền thì dùng `USER`.

**Cách làm** (đã học ở bài [02](02-dockerfile.md)): tạo user với **uid cố định**, `chown` thư mục cần ghi lúc
build, rồi `USER`. Hệ quả cần xử lý (bài [05](05-network-volume-healthcheck.md)): thư mục ghi được phải thuộc
uid đó; dùng named volume thay cho bind mount thư mục root.

**Kiểm tra trên dự án:**

```bash
docker exec forum-backend id     # uid=10001(forum) gid=10001(forum)
docker exec forum-nginx id       # uid=101(nginx)
docker exec forum-frontend id    # uid=101(nginx) (cùng image nginx-unprivileged)
```

Điều kiện đi kèm: image nginx phải là bản **không đặc quyền** (`nginxinc/nginx-unprivileged`), nghe cổng 8080.
Kubernetes còn ép chặt hơn bằng `securityContext` (bài [08](08-kubernetes-co-ban.md)): `runAsNonRoot: true`
khiến kubelet **từ chối khởi động** container nếu image chạy bằng uid 0. Vì vậy dự án dùng uid **số** (10001)
chứ không chỉ tên user.

Một ví dụ nhỏ về quyền hạn bị thu hẹp (đã chạy thử với image nginx không đặc quyền):

```bash
docker run -d --name t -p 127.0.0.1:18080:8080 nginxinc/nginx-unprivileged:1.27-alpine
docker exec t touch /usr/share/nginx/html/x    # touch: ...: Permission denied
docker rm -f t
```

Kẻ tấn công kiểm soát tiến trình nginx cũng không sửa được nội dung web (thư mục thuộc root).

## 7.3. Pin image: để build lặp lại được và có thể kiểm toán

**Vấn đề:** `FROM node` hay `image: redis:latest` không nói bạn nhận phiên bản nào. Hai lần build cách nhau
vài tháng có thể ra hai môi trường khác nhau; một bản vá hỏng có thể vào production mà không ai quyết định.

Có ba mức ghim:

| Mức | Ví dụ | Đặc điểm |
|---|---|---|
| Không ghim | `redis`, `redis:latest` | **tránh**; nội dung thay đổi theo thời gian |
| Ghim tag phiên bản | `redis:7-alpine`, `mysql:8.4`, `apache/kafka:4.1.0` | dễ đọc; nhà phát hành vẫn có thể cập nhật nội dung dưới tag (ví dụ bản vá) |
| Ghim **digest** | `alpine:3.22@sha256:...` | trỏ đúng **một** nội dung bất biến |

Tài liệu Docker nói rõ cả hai mặt của digest: nó đảm bảo cùng phiên bản **dù publisher thay tag**, nhưng bạn
**không còn nhận bản vá bảo mật tự động**, vì vậy cần một quy trình định kỳ cập nhật digest.

Lấy digest của image đã kéo về:

```bash
docker inspect --format '{{index .RepoDigests 0}}' mysql:8.4
```

**Trong dự án:** mọi image đều ghim tag phiên bản, không dùng `latest`:

| Nơi | Image |
|---|---|
| `compose.yaml` | `mysql:8.4`, `elasticsearch:9.4.2`, `apache/kafka:4.1.0`, `redis:7-alpine`, `maven:3-eclipse-temurin-25`, `node:24-alpine` |
| Dockerfile | `maven:3-eclipse-temurin-25`, `eclipse-temurin:25-jre-alpine`, `node:24-alpine`, `nginxinc/nginx-unprivileged:1.27-alpine` |
| `k8s/*.yaml` | `your-registry/forum-backend:1.0.0`: ghi chú trong file: *pin a version or digest, never `:latest`* |

Lưu ý mức ghim của dự án: một số tag là "dòng phiên bản" (`mysql:8.4`, `redis:7-alpine`,
`maven:3-eclipse-temurin-25`), tức vẫn có thể nhận bản vá nhỏ khi bạn kéo lại image. Đó là sự đánh đổi giữa
lặp lại được tuyệt đối và nhận bản vá. Muốn lặp lại tuyệt đối cho production, ghim digest.

Với **image do bạn build** cho Kubernetes: dùng tag phiên bản (`1.0.0`) hoặc digest, không dùng `latest`, để
`kubectl rollout undo` quay về đúng phiên bản trước.

## 7.4. Secrets

### Nguyên tắc

1. **Không bao giờ để secret trong image.** Image có thể bị đẩy lên registry, sao chép, kéo về.
2. **Không commit secret vào Git.**
3. **Hạn chế nơi secret xuất hiện** và biết các nơi nó *vẫn* xuất hiện.

### Thí nghiệm 1: secret trong `ENV` lộ qua `docker history`

```dockerfile
FROM alpine:3.22
ENV API_TOKEN=abc123-demo-token
RUN echo ok
```

```bash
docker build -t leak .
docker history --no-trunc --format '{{.CreatedBy}}' leak | grep API_TOKEN   # thấy API_TOKEN=abc123-demo-token
docker inspect -f '{{.Config.Env}}' leak                                    # cũng thấy
```

Đã chạy thử: cả hai lệnh in ra token. Ai có image đều đọc được. `ARG` truyền secret lúc build cũng để lại dấu vết
tương tự trong lịch sử build.

### Thí nghiệm 2: build secret không để lại dấu vết

Khi bước **build** cần secret (ví dụ token tải gói riêng), dùng `RUN --mount=type=secret`:

```dockerfile
# syntax=docker/dockerfile:1
FROM alpine:3.22
RUN --mount=type=secret,id=TOKEN,env=TOKEN sh -c 'echo "token length: ${#TOKEN}"'
```

```bash
TOKEN=abc123-demo-token docker build --progress=plain --no-cache --secret id=TOKEN -t sec .
docker history --no-trunc --format '{{.CreatedBy}}' sec | grep -c abc123   # 0
docker run --rm sec env | grep -c TOKEN                                     # 0
```

Đã chạy thử: lệnh build đọc được token (in `token length: 17`) nhưng image cuối không chứa nó. Theo tài liệu
Docker, giá trị secret **không tham gia cache**; đổi giá trị không làm mất cache, nếu cần thì truyền thêm một
`ARG` đổi theo để buộc build lại.

### Secret lúc chạy: ai có thể thấy?

| Cách truyền | Ai thấy được |
|---|---|
| Biến môi trường (`environment:`, `env_file:`) | `docker inspect`, `docker exec ... env`, tiến trình trong container |
| Compose `secrets:` (file ở `/run/secrets/...`) | chỉ service được khai báo (bài [04](04-docker-compose.md)) |
| Kubernetes Secret + `secretKeyRef` | những ai có quyền đọc Secret trong namespace (bài [08](08-kubernetes-co-ban.md)) |

Lưu ý quan trọng của Kubernetes: Secret chỉ **mã hoá base64**, không phải mã hoá bí mật; tài liệu Kubernetes nói
rõ *base64 không phải phương pháp mã hoá*, và Secret mặc định lưu không mã hoá (có thể cấu hình mã hoá at rest).

### Trong dự án

- `docker/.env` chứa bí mật và bị loại bởi `.gitignore` (có dòng `docker/.env`) lẫn `.dockerignore`.
- `compose.yaml` bắt buộc mọi biến cấu hình bằng `${VAR:?}` (không có mặc định đoán được), và
  backend từ chối `JWT_SECRET` placeholder/ngắn (bài 04).
- Trong image backend **không có** secret nào: các `ENV` duy nhất là `JAVA_TOOL_OPTIONS` và `APP_UPLOAD_DIR`
  (`docker inspect docker-backend -f '{{range .Config.Env}}{{println .}}{{end}}'`).
- Kubernetes: Secret `forum-env` được tạo từ `docker/.env` bằng `kubectl create secret generic --from-env-file`; `.env` **không commit**.

**Cạm bẫy đã thấy trong chính dự án:**

1. **Healthcheck MySQL chứa mật khẩu.** Compose nội suy `${MYSQL_ROOT_PASSWORD}` vào lệnh
   healthcheck, nên mật khẩu nằm trong cấu hình container và đọc được bằng `docker inspect`. Healthcheck Redis
   làm đúng hơn: dùng `$$REDIS_PASSWORD` để shell trong container đọc biến môi trường, không ghi cứng giá trị.
2. **Mật khẩu mẫu cho dev** (`root_secret`, `forum_pass` trong `.env.example`) tiện lợi nhưng phải đổi trước khi dùng thật
   (`.env.example` và `CONFIG.md` đều cảnh báo). Vì `env_file` nạp cả `.env`, container backend cũng nhận `MYSQL_ROOT_PASSWORD` dù không cần: đánh đổi của việc dùng một file duy nhất.
3. **`docker compose config` in ra bí mật đã nội suy**: đừng dán đầu ra vào chat/ticket.

## 7.5. Quét image tìm lỗ hổng

**Vì sao:** image gồm nhiều lớp phần mềm bạn không tự viết (hệ điều hành nền, JRE, thư viện). Lỗ hổng mới
(CVE) được công bố liên tục; image hôm qua "sạch" hôm nay có thể không còn sạch.

Docker cung cấp **Docker Scout** để phân tích image so với cơ sở dữ liệu CVE. Theo tài liệu Docker:

```bash
docker scout quickview <image>             # tóm tắt nhanh
docker scout cves <image>                  # liệt kê CVE
docker scout quickview fs://.              # phân tích thư mục mã nguồn mà không cần build image
# Trong CI: thất bại nếu có lỗ hổng mức nghiêm trọng
docker scout cves <image> --exit-code --only-severity critical,high
```

> Khi biên soạn bài này, plugin `docker scout` **chưa được cài** trên máy dự án nên các lệnh trên lấy từ tài liệu
> Docker và **chưa được chạy thử**.

Cách dùng hiệu quả:

1. Quét **image bạn build** (backend, frontend, nginx), không chỉ image công khai.
2. Quét **định kỳ**, không chỉ lúc build, vì CVE mới xuất hiện sau đó.
3. Ưu tiên theo mức nghiêm trọng và việc lỗ hổng có thể khai thác được hay không; đừng cố đạt "0 CVE".
4. Cách giảm CVE hiệu quả nhất thường là **cập nhật base image** và **giảm số thứ có trong image**:
   multi-stage (bài [03](03-multi-stage-build.md)), `-jre-alpine` thay vì JDK, không cài công cụ thừa.
5. Vì lý do đó, pin digest cần đi kèm quy trình cập nhật (7.3): pin mà không cập nhật là đóng băng cả lỗ hổng.

## 7.6. `.dockerignore`: kiểm soát cái gì vào được build context

### Khái niệm và vì sao

`docker build` gửi **build context** cho builder. Mọi file trong context có thể bị `COPY` chép vào image. Hai
rủi ro khi không lọc: (1) **lọt secret** như `.env`; (2) context nặng gây build chậm. `.dockerignore` liệt kê
mẫu cần loại, cú pháp giống `.gitignore`.

### Thí nghiệm (đã chạy thử)

Thư mục có `small.txt`, một file `big.bin` 50 MB và `.env`, với Dockerfile `COPY . /app`:

```bash
docker build --progress=plain --no-cache . 2>&1 | grep "transferring context"
# transferring context: 50.01MB          <- chưa có .dockerignore
printf 'big.bin\n.env\n' > .dockerignore
docker build --progress=plain --no-cache -t ctx . 2>&1 | grep "transferring context"
# transferring context: 110B             <- sau khi loại big.bin và .env
docker run --rm ctx ls -a /app           # chỉ còn .dockerignore, Dockerfile, small.txt (không có .env)
```

Lưu ý: BuildKit chỉ gửi những file mà Dockerfile **thực sự tham chiếu**. Nếu mọi `COPY` đều chỉ định file cụ thể,
context ít khi lớn; nhưng `COPY . .` hoặc `COPY frontend/ .` (như dự án làm) kéo cả thư mục, nên lọc là bắt buộc.

### Trong dự án

[`.dockerignore`](../../.dockerignore) ở gốc repo (vì context là gốc repo) có các nhóm:

| Nhóm | Mẫu | Mục đích |
|---|---|---|
| Rác build | `**/.git`, `**/node_modules`, `**/dist`, `**/target`, `**/coverage`, `**/.vite` | nặng, và được tạo lại trong container |
| Log | `**/logs`, `**/*.log` | không cần, có thể chứa dữ liệu |
| **Secret** | `**/.env`, `**/.env.*`, `!**/.env.example`, `.mcp.json` | không được lọt vào image; `!` giữ lại file mẫu |
| Công cụ cá nhân/IDE | `**/.idea`, `**/.vscode`, `.agents`, `.claude`... | không liên quan tới ứng dụng |
| Không cần cho build | `documentations`, `**/*.md` | tài liệu |

Khớp với hành vi của `COPY frontend/ .` trong frontend Dockerfile: nếu không có dòng `**/node_modules`, thư mục
`node_modules` trên máy bạn sẽ bị chép đè lên cái `npm ci` vừa cài trong container.

## 7.7. Các thói quen bổ sung

| Thói quen | Trong dự án |
|---|---|
| Chỉ publish cổng cần thiết; debug thì bind `127.0.0.1` | nginx `8888`; MySQL/ES/Redis `127.0.0.1`; backend, frontend, Kafka không publish |
| Chặn endpoint quản trị ở cửa công khai | nginx trả 404 cho `/actuator/` |
| Header bảo mật ở reverse proxy | nginx: CSP, `X-Frame-Options`... (bài 05) |
| Giới hạn quyền trong Kubernetes | `allowPrivilegeEscalation: false`, `readOnlyRootFilesystem: true`, `capabilities.drop: [ALL]`, `seccompProfile: RuntimeDefault` (bài 08) |
| Tránh mount `docker.sock` trừ khi bắt buộc | chỉ `backend-test` (profile `test`) mount để chạy Testcontainers (bài [09](09-build-test-bang-docker.md)) |
| Base image nhỏ | `-jre-alpine`, `nginx-unprivileged:...-alpine` |

Hai điểm yếu có chủ đích ở môi trường **dev** mà bạn cần biết để không mang sang production:

1. **Elasticsearch tắt `xpack.security`** (`xpack.security.enabled=false`) nên không có xác thực; biện pháp bù
   là chỉ bind `127.0.0.1` và không publish ra mạng.
2. **Mount `/var/run/docker.sock` cho `backend-test`**: container đó điều khiển được Docker daemon của host, tương
   đương quyền root trên host. Chấp nhận được vì nó nằm sau `profiles: [test]` và chỉ chạy bởi lập trình viên
   trên máy của họ; **không bao giờ** làm vậy với service chạy ứng dụng.

## Tự kiểm tra

1. Vì sao dự án dùng uid **số** (10001) mà không chỉ `USER forum` khi chạy trên Kubernetes?
2. Khác biệt giữa `redis:7-alpine`, `redis:latest` và `redis:7-alpine@sha256:...` về khả năng lặp lại và nhận bản vá?
3. Đặt token vào `ENV` trong Dockerfile rồi xoá ở `RUN` sau có an toàn không? Vì sao?
4. Biến môi trường bí mật đi vào container qua `.env`; còn nơi nào ai đó có thể đọc được nó?
5. `**/.env` và `!**/.env.example` trong `.dockerignore` nghĩa là gì?
6. Vì sao quét image chỉ một lần lúc build là chưa đủ?
7. Vì sao mount `docker.sock` được chấp nhận ở `backend-test` nhưng không ở `backend`?

<details>
<summary>Gợi ý đáp án</summary>

1. `runAsNonRoot` được kubelet kiểm tra theo uid (không được là 0), và `runAsUser`/`fsGroup` là **số**; uid cố định trong image khớp với các giá trị đó (như chú thích trong Dockerfile).
2. `latest` thay đổi tuỳ lúc; `7-alpine` ổn định theo dòng 7 và nhận bản vá khi kéo lại; digest bất biến, không tự nhận vá.
3. Không: lớp có `ENV` vẫn nằm trong image, `docker history`/`docker inspect` đọc được. Dùng `--mount=type=secret` hoặc biến lúc chạy.
4. `docker inspect`, `docker exec ... env`, và đầu ra của `docker compose config`.
5. Loại mọi file `.env` (ở bất kỳ thư mục nào) khỏi context, trừ `.env.example`.
6. CVE mới được công bố sau khi image đã build.
7. Socket cho quyền điều khiển Docker host (tương đương root); `backend-test` chỉ chạy cục bộ theo yêu cầu, còn `backend` chạy liên tục và phục vụ người dùng.
</details>

## Bài tập

1. Chạy hai thí nghiệm ở 7.4 và xác nhận bằng `docker history`.
2. Tìm trong `docker/compose.yaml` mọi chỗ dùng `:?` và mọi chỗ để mật khẩu mặc định dạng `:-`. Cái nào nên đổi trước khi lên production?
3. Dùng `docker inspect forum-mysql --format '{{json .Config.Healthcheck.Test}}'` (che phần mật khẩu khi chia sẻ) và đề xuất cách viết lại theo kiểu healthcheck Redis.
4. Viết `.dockerignore` cho một dự án Node nhỏ của bạn và đo "transferring context" trước/sau.
5. Chọn một image bạn đang dùng, tra digest bằng `docker inspect --format '{{index .RepoDigests 0}}'`, rồi viết dòng `FROM` đã ghim digest.

## Liên hệ với dự án

- [`.dockerignore`](../../.dockerignore), [`docker/.env.example`](../../docker/.env.example).
- User non-root và layer: [`docker/backend/Dockerfile`](../../docker/backend/Dockerfile).
- `securityContext` và Secret: [`docker/k8s/backend-deployment.yaml`](../../docker/k8s/backend-deployment.yaml).

---

Trước: [06](06-van-hanh-thuc-te.md) · Tiếp: [08. Kubernetes cơ bản](08-kubernetes-co-ban.md)
