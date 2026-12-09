# 03. Multi-stage build, cache và layered jar

> Mục tiêu: hiểu vì sao tách stage build/runtime; dùng BuildKit cache mount để không tải lại
> thư viện mỗi lần build; hiểu layered jar (`jarmode=tools`) giúp image Spring Boot đẩy/kéo nhanh;
> biết khi nào dùng Dockerfile và khi nào dùng `spring-boot:build-image`.

## 3.1. Khái niệm: multi-stage build

Một Dockerfile có thể chứa **nhiều `FROM`**. Mỗi `FROM` mở một **stage** (có thể đặt tên bằng `AS`).
Stage cuối cùng là image bạn nhận; stage trước chỉ để làm việc rồi **bỏ lại**. Muốn lấy gì từ stage
trước, dùng `COPY --from=<stage>`.

Vì sao cần? Công cụ **build** (Maven, JDK đầy đủ, npm, mã nguồn, cache) rất nặng và không cần khi
**chạy**. Để chúng trong image cuối làm tăng kích thước, thời gian kéo image và bề mặt tấn công.

### Ví dụ nhỏ chạy được

```dockerfile
# syntax=docker/dockerfile:1
FROM alpine:3.22 AS build
# Giả lập bước build tốn chỗ: file tạm 50 MB và một "sản phẩm" nhỏ
RUN dd if=/dev/zero of=/big.tmp bs=1M count=50 2>/dev/null \
    && echo "artifact v1" > /artifact.txt

FROM alpine:3.22 AS runtime
COPY --from=build /artifact.txt /artifact.txt
CMD ["cat", "/artifact.txt"]
```

```bash
docker build --target build   -t demo:build   .   # chỉ build tới stage "build"
docker build                  -t demo:runtime .   # build stage cuối
docker run --rm demo:runtime                      # artifact v1
docker images | grep demo
```

Kết quả đã chạy thử: `demo:runtime` khoảng **12.8 MB**, `demo:build` khoảng **65.3 MB**. Cái 50 MB
file tạm không có trong image cuối. `--target <stage>` rất hữu ích để **debug riêng một stage**.

## 3.2. Trong dự án: backend

[`docker/backend/Dockerfile`](../../docker/backend/Dockerfile) có hai stage:

```dockerfile
FROM maven:3-eclipse-temurin-25 AS build
WORKDIR /build
COPY backend/pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline
COPY backend/src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -DskipTests \
    && cp target/*.jar application.jar \
    && java -Djarmode=tools -jar application.jar extract --layers --destination /extracted

FROM eclipse-temurin:25-jre-alpine AS runtime
...
COPY --from=build /extracted/dependencies/ ./
COPY --from=build /extracted/spring-boot-loader/ ./
COPY --from=build /extracted/snapshot-dependencies/ ./
COPY --from=build /extracted/application/ ./
```

| Stage | Image nền | Chứa | Có trong image cuối? |
|---|---|---|---|
| `build` | `maven:3-eclipse-temurin-25` (JDK + Maven) | mã nguồn, Maven, cache, jar đầy đủ | **Không** |
| `runtime` | `eclipse-temurin:25-jre-alpine` (chỉ JRE) | jar đã tách lớp, user `forum` | Có |

Kiểm tra: trong image cuối **không có** `mvn` hay `javac` hay thư mục `/build`.

```bash
docker run --rm --entrypoint sh docker-backend -c 'which mvn javac; ls /build 2>&1'
```

Stage `build` có thể chạy riêng để xem sản phẩm trung gian (đã chạy thử, mất ~20 giây khi cache còn):

```bash
docker build -f docker/backend/Dockerfile --target build -t forum-backend-build .   # chạy từ gốc repo
docker run --rm forum-backend-build ls /extracted
# application  dependencies  snapshot-dependencies  spring-boot-loader
docker rmi forum-backend-build
```

## 3.3. Thứ tự lớp và cache

Quy tắc của Docker: mỗi chỉ thị được so với lớp cache; **hễ một lớp không khớp thì mọi lớp sau đều
build lại**. Với `COPY`, Docker so sánh metadata/nội dung file được chép (không tính thời gian sửa
`mtime`). Với `RUN`, chỉ so **chuỗi lệnh**, không nhìn vào kết quả.

Vì thế Dockerfile backend chép `pom.xml` **trước**, chạy `dependency:go-offline`, rồi mới chép `src`:

```
COPY pom.xml        ← đổi hiếm
RUN go-offline      ← cache hit nếu pom.xml không đổi
COPY src            ← đổi liên tục
RUN package         ← build lại mỗi khi code đổi
```

Sửa một dòng Java chỉ làm mất cache từ `COPY src` trở đi; bước tải thư viện được giữ.

Frontend làm tương tự:

```dockerfile
COPY frontend/package.json frontend/package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci
COPY frontend/ .
RUN npm run build
```

`npm ci` cài đúng theo `package-lock.json` nên lặp lại được; nó chỉ chạy lại khi hai file kia đổi.

## 3.4. Cache mount: giữ cache công cụ giữa các lần build

Layer cache có một điểm yếu: khi `pom.xml` đổi dù chỉ một dòng, lớp `go-offline` bị vô hiệu và Maven
**tải lại toàn bộ** thư viện. `RUN --mount=type=cache` giải quyết bằng cách gắn một thư mục cache của
**BuildKit** (tồn tại giữa các lần build, **không** nằm trong layer của image) vào lệnh `RUN`:

```dockerfile
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -DskipTests
```

- Maven vẫn ghi vào `/root/.m2`, nhưng thư mục đó là cache mount nên được **giữ cho lần build sau**.
- Vì cache mount không thuộc layer, **`/root/.m2` không phình vào image**.
- Cần `# syntax=docker/dockerfile:1` (bài [02](02-dockerfile.md)) và BuildKit (mặc định trong Docker
  hiện đại).
- Tài liệu Docker lưu ý các tuỳ chọn như `sharing=locked` khi nhiều build song song dùng chung một cache.

### Ví dụ nhỏ chạy được

```dockerfile
# syntax=docker/dockerfile:1
FROM alpine:3.22
ARG RUN_ID=1
RUN --mount=type=cache,target=/cache sh -c 'echo "build $RUN_ID" >> /cache/log; cat /cache/log'
```

```bash
docker build --progress=plain --build-arg RUN_ID=1 . 2>&1 | grep -E "build [0-9]|CACHED"
docker build --progress=plain --build-arg RUN_ID=2 . 2>&1 | grep -E "build [0-9]|CACHED"
docker build --progress=plain --build-arg RUN_ID=2 . 2>&1 | grep -E "build [0-9]|CACHED"
```

Kết quả đã chạy thử:

| Lần | Đầu ra của `RUN` | Giải thích |
|---|---|---|
| 1 | `build 1` | cache mount trống |
| 2 | `build 1` rồi `build 2` | `ARG` đổi nên lớp `RUN` chạy lại, nhưng **nội dung cache mount còn nguyên** |
| 3 | `CACHED` | không gì đổi, dùng luôn layer |

Đây chính là khác biệt giữa **layer cache** (cache kết quả cả bước) và **cache mount** (cache thư mục
công cụ cho bước phải chạy lại).

> Cache mount là cache của builder trên **máy build**. Trên CI mới (máy sạch) nó trống, nên lần build
> đầu vẫn tải đủ. Muốn dùng lại giữa các lần CI cần cấu hình cache của CI; điều đó nằm ngoài phạm vi
> bài này.

## 3.5. Layered jar và `jarmode=tools`

Một Spring Boot jar đóng gói là **fat jar** gom mọi thư viện: jar backend nặng khoảng 131 MB, trong đó
code của dự án chỉ vài trăm kB. Nếu `COPY` nguyên jar vào image thì **cả 131 MB là một layer**: sửa một
dòng code là phải tạo lại và đẩy/kéo lại cả layer đó.

Spring Boot hỗ trợ **layer index** (`layers.idx`) trong jar, chia nội dung theo mức độ hay đổi
(tài liệu Spring Boot):

| Layer | Nội dung | Mức đổi |
|---|---|---|
| `dependencies` | thư viện bản phát hành | hiếm |
| `spring-boot-loader` | lớp `org/springframework/boot/loader` | rất hiếm |
| `snapshot-dependencies` | thư viện `-SNAPSHOT` | thỉnh thoảng |
| `application` | class và resource của bạn | **mỗi lần build** |

Lệnh của `jarmode=tools`:

```bash
java -Djarmode=tools -jar application.jar list-layers          # liệt kê layer
java -Djarmode=tools -jar application.jar extract --layers --destination /extracted
```

Chạy trên jar thật của dự án (stage `build`) cho thấy:

```
list-layers:  dependencies  spring-boot-loader  snapshot-dependencies  application
/extracted/application      312K
/extracted/dependencies     126M
```

Rồi Dockerfile `COPY` **từng thư mục** theo thứ tự từ ít đổi đến hay đổi, mỗi `COPY` thành một layer:

```dockerfile
COPY --from=build /extracted/dependencies/ ./
COPY --from=build /extracted/spring-boot-loader/ ./
COPY --from=build /extracted/snapshot-dependencies/ ./
COPY --from=build /extracted/application/ ./
ENTRYPOINT ["java", "-jar", "application.jar"]
```

Kết quả: sửa code chỉ làm layer `application` (~324 kB) đổi; layer `dependencies` (~131 MB) được dùng lại
từ cache khi build và **không phải đẩy/kéo lại** qua registry. `docker history docker-backend` cho thấy
đúng bốn layer này. `application.jar` trong image cuối là jar mỏng chỉ chứa code, tham chiếu các thư viện
trong thư mục `lib/` đã tách. Spring Boot ghi rằng cách bố trí này cũng thân thiện với AOT cache và
CDS (ví dụ hướng nâng cao cho Java 25 trong tài liệu Spring Boot; dự án **chưa** dùng).

## 3.6. Giữ image nhỏ và sạch

- **Chọn base nhỏ:** `-jre-alpine` (chỉ JRE) thay vì JDK.
- Frontend: image cuối là `nginx-unprivileged` + thư mục `dist/` tĩnh. Trên máy khi viết bài,
  `docker-frontend` khoảng 75 MB trong khi image `node:24-alpine` dùng để build khoảng 244 MB: Node
  và `node_modules` hoàn toàn không có trong image chạy.
- **Chỉ `COPY` thứ cần:** `.dockerignore` (bài 07) giữ `node_modules`, `target`, `.git`, `.env` ngoài
  context.
- **Gộp các lệnh liên quan trong một `RUN`** khi chúng tạo file tạm rồi dọn: file tạm nằm trong layer
  cũ vẫn chiếm chỗ nếu dọn ở layer sau.

## 3.7. So sánh với `spring-boot:build-image`

Spring Boot Maven plugin có goal `build-image`: tạo **OCI image trực tiếp từ jar** bằng
**Cloud Native Buildpacks (CNB)**, không cần viết Dockerfile.

```bash
mvn spring-boot:build-image
```

| | Dockerfile (dự án đang dùng) | `spring-boot:build-image` |
|---|---|---|
| Viết gì | Dockerfile tự viết | không viết Dockerfile; cấu hình qua plugin |
| Quyền kiểm soát | toàn bộ: uid cố định 10001, `HEALTHCHECK`, `ENV`, base image | theo mặc định của builder/buildpack |
| Cần Docker daemon lúc build | `docker build` chạy bình thường | plugin cần một Docker daemon để dựng image |
| Non-root | tự cấu hình (`USER`) | tài liệu Spring Boot: image build và chạy bằng non-root vì lý do bảo mật |
| Cache build | `RUN --mount=type=cache`, layer cache | do buildpack quản lý |
| Tích hợp CI/Compose | `build:` trong `compose.yaml` | cần bước build riêng, rồi `image:` trong Compose |
| Phù hợp | cần tuỳ biến, một Dockerfile dùng chung cho dev/CI | muốn nhanh, ít cấu hình, team đã quen buildpacks |

Dự án chọn Dockerfile vì ba lý do cụ thể: cần **uid cố định** cho `runAsUser`/`fsGroup` ở Kubernetes,
cần `HEALTHCHECK` và `JAVA_TOOL_OPTIONS` của riêng mình, và Compose build trực tiếp từ `build:` (không
cần chạy Maven trên máy host, nơi không có JDK). Buildpacks vẫn là lựa chọn hợp lệ cho dự án khác.

## Tự kiểm tra

1. Image cuối của backend không chứa Maven. Vì sao điều này tốt cho (a) kích thước, (b) bảo mật?
2. Bạn đổi một dòng trong `pom.xml`. Layer `go-offline` có bị build lại không? Cache mount giúp được gì?
3. Hai lần build liên tiếp, lần hai chỉ sửa code Java. Layer nào trong image được dùng lại, layer nào đổi?
4. Cache mount khác layer cache ở điểm nào?
5. Nêu hai lý do dự án chọn Dockerfile thay vì `spring-boot:build-image`.

<details>
<summary>Gợi ý đáp án</summary>

1. (a) Maven + JDK + cache rất nặng; (b) ít công cụ trong image nghĩa là kẻ tấn công ít thứ để lợi dụng.
2. Có (lớp vô hiệu); cache mount giữ `~/.m2` nên Maven chỉ tải thư viện mới/đổi.
3. `dependencies` được dùng lại; `application` đổi.
4. Layer cache lưu kết quả cả bước và bị vô hiệu theo quy tắc layer; cache mount lưu thư mục công cụ
   và vẫn còn khi lớp phải chạy lại, đồng thời không nằm trong image.
5. Cần uid cố định cho Kubernetes; cần `HEALTHCHECK`/`ENV` riêng; Compose build trực tiếp từ `build:`.
</details>

## Bài tập

1. Chạy ví dụ multi-stage ở 3.1 và đổi `count=50` thành `count=200`. Kích thước image runtime có đổi không? Vì sao?
2. Với ví dụ cache mount ở 3.4, thử `docker builder prune` rồi build lại: nội dung cache có còn không?
   (Lệnh này xoá cache build, không xoá image hay volume đang dùng; đọc `docker builder prune --help`
   trước khi chạy.)
3. Chạy `docker history docker-backend:latest` trước và sau khi sửa một comment trong
   `backend/src/main/java/...` rồi build lại: dòng nào đổi ID, dòng nào giữ?
4. Thử đảo thứ tự: copy `src` trước `pom.xml` trong một bản Dockerfile thử. Điều gì xảy ra khi sửa
   một dòng Java?

## Liên hệ với dự án

- Backend: [`docker/backend/Dockerfile`](../../docker/backend/Dockerfile): 2 stage, cache mount Maven, layered jar.
- Frontend: [`docker/frontend/Dockerfile`](../../docker/frontend/Dockerfile): 2 stage, cache mount npm.
- Bài 09 dùng chính image `maven:3-eclipse-temurin-25` và `node:24-alpine` để chạy test.

---

Trước: [02](02-dockerfile.md) · Tiếp: [04. Docker Compose](04-docker-compose.md)
