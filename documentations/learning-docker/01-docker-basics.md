# 01. Khái niệm cơ bản

> Mục tiêu: phân biệt **image**, **container**, **layer**, **registry**; chạy được container đầu tiên;
> hiểu vì sao dự án cần 7 container (`mysql`, `elasticsearch`, `kafka`, `redis`, `backend`,
> `frontend`, `nginx`) thay vì cài thẳng lên máy.

## 1.1. Vấn đề Docker giải quyết

Không có Docker, để chạy `forum_project` bạn phải tự cài đúng phiên bản Java 25, Node 24, MySQL 8.4,
Elasticsearch 9, Kafka 4, Redis, nginx, rồi cấu hình chúng nối với nhau. Máy đồng nghiệp cài lệch một
phiên bản là kết quả khác đi: "chạy được trên máy tôi" là vấn đề kinh điển.

Docker đóng gói ứng dụng **cùng với** môi trường nó cần (runtime, thư viện, cấu hình mặc định) thành
một đơn vị di chuyển được gọi là **image**. Cùng một image chạy giống nhau trên máy dev, máy CI và
server.

## 1.2. Image và Container

| | Image | Container |
|---|---|---|
| Là gì | Bản đóng gói **bất biến** (read-only) | Một **thực thể đang chạy** tạo từ image |
| Ví von | `class` trong lập trình | object tạo bằng `new` từ class đó |
| Tạo bằng | `docker build` hoặc `docker pull` | `docker run` / `docker compose up` |
| Số lượng | 1 | nhiều container từ cùng 1 image |

Mỗi container có tiến trình, network và một lớp ghi (writable layer) riêng nằm trên các layer
read-only của image. **Xoá container là mất mọi thứ nó ghi vào lớp ghi đó**: đây là lý do cần volume
(bài [05](05-network-volume-healthcheck.md)).

### Ví dụ nhỏ chạy được

```bash
docker run --rm hello-world           # kéo image (nếu chưa có), chạy, in lời chào, rồi tự xoá container
docker run -d --name web -p 127.0.0.1:18080:80 nginx:1.27-alpine
curl -I http://127.0.0.1:18080/       # HTTP/1.1 200 OK
docker ps                             # thấy container "web"
docker logs web                       # access log của nginx
docker stop web && docker rm web      # dừng rồi xoá container (image vẫn còn)
docker images                         # image vẫn nằm trên máy
```

`-p 127.0.0.1:18080:80` nghĩa là: cổng 18080 của máy host (chỉ interface loopback) chuyển vào cổng
80 của container. Không có `-p` thì host không truy cập được cổng đó.

## 1.3. Container khác máy ảo (VM) thế nào

| | Máy ảo (VM) | Container |
|---|---|---|
| Ảo hoá ở tầng | phần cứng, mỗi VM có **hệ điều hành riêng** | hệ điều hành, container **dùng chung kernel** của host |
| Khởi động | chục giây đến vài phút | thường dưới vài giây |
| Kích thước | hàng GB (chứa cả OS) | vài chục đến vài trăm MB |
| Cách ly | mạnh (kernel riêng) | tốt, nhưng yếu hơn VM vì chung kernel |

Hệ quả thực tế: vì chung kernel nên một container chạy với **user root bên trong** vẫn gần với root
trên host hơn là bạn tưởng. Đó là lý do bài [07](07-security-best-practices.md) bắt buộc chạy
non-root.

## 1.4. Layer: vì sao build lần hai nhanh

Image gồm **nhiều lớp (layer) xếp chồng**; mỗi chỉ thị như `RUN`, `COPY` tạo ra một lớp. Docker
**cache** từng lớp: nếu chỉ thị và nội dung đầu vào không đổi thì dùng lại lớp cũ. Quy tắc quan trọng
từ tài liệu Docker: *khi một lớp bị vô hiệu cache, mọi lớp phía sau nó cũng bị build lại*. Vì thế hãy
sắp xếp chỉ thị từ **ít thay đổi** đến **hay thay đổi**.

Xem các lớp của image backend dự án (sau khi bạn đã `docker compose build backend`):

```bash
docker history docker-backend:latest
```

Trên máy khi viết bài, các lớp cuối cùng là (rút gọn):

```
324kB   COPY /extracted/application/ ./          <- code của bạn, đổi mỗi lần build
4.1kB   COPY /extracted/snapshot-dependencies/ ./
4.1kB   COPY /extracted/spring-boot-loader/ ./
131MB   COPY /extracted/dependencies/ ./          <- thư viện, hiếm khi đổi
```

Code ứng dụng chỉ nặng 324 kB, còn thư viện nặng 131 MB. Nếu để chung một lớp, mỗi lần sửa một dòng
Java bạn phải tạo và đẩy lại cả 131 MB. Bài [03](03-multi-stage-build.md) giải thích cách tách.

> Tên image `docker-backend` do Compose đặt theo tên thư mục chứa `compose.yaml` (`docker/`) và tên
> service. Nếu bạn đặt project name khác, tên sẽ khác.

## 1.5. Registry và tag

Image được kéo từ / đẩy lên một **registry**; mặc định là Docker Hub. Một tham chiếu image có dạng
`[registry/]repo:tag[@digest]`.

Trong dự án, image đến theo hai đường:

| Đường | Ví dụ | Dùng khi |
|---|---|---|
| `FROM` trong Dockerfile | `FROM eclipse-temurin:25-jre-alpine` | làm **nền** để build thêm |
| `image:` trong Compose | `image: mysql:8.4`, `image: apache/kafka:4.1.0` | dùng **nguyên xi** |

Chỉ `backend`, `frontend`, `nginx` được build từ Dockerfile của dự án; bốn service dữ liệu kéo image
có sẵn.

### Tag không phải lời hứa bất biến

- `latest` chỉ là tag mặc định khi bạn không ghi tag; nội dung nó trỏ tới **thay đổi theo thời gian**.
- Tag như `mysql:8.4` vẫn có thể được nhà phát hành trỏ sang bản vá mới.
- Chỉ **digest** (`@sha256:...`) trỏ đúng một nội dung duy nhất. Tài liệu Docker nói rõ: ghim digest
  bảo đảm cùng phiên bản dù publisher cập nhật tag, nhưng bạn cũng **không nhận bản vá bảo mật tự
  động**.

Dự án ghim phiên bản rõ ràng ở mọi image (`mysql:8.4`, `elasticsearch:9.4.2`, `apache/kafka:4.1.0`,
`redis:7-alpine`, `nginxinc/nginx-unprivileged:1.27-alpine`); không có `latest` nào trong
`compose.yaml` hay Dockerfile. Chi tiết về chiến lược pin ở bài [07](07-security-best-practices.md).

## 1.6. Các lệnh nền tảng

```bash
docker build -t myimage .          # đọc Dockerfile, tạo image
docker run [-d] [-p H:C] IMAGE     # tạo và chạy container
docker ps [-a]                     # container đang chạy (-a: cả đã dừng)
docker images                      # image trên máy
docker logs [-f] NAME              # log (stdout/stderr) của container
docker exec -it NAME sh            # mở shell trong container đang chạy
docker stop NAME / docker rm NAME  # dừng / xoá container
docker rmi IMAGE                   # xoá image
```

Với dự án gồm nhiều container, bạn hiếm khi gõ các lệnh này riêng lẻ: Docker Compose (bài
[04](04-docker-compose.md)) điều phối cả nhóm bằng một lệnh.

## Tự kiểm tra

1. Image và container khác nhau thế nào? Nếu xoá container `web` ở ví dụ trên, image `nginx` còn không?
2. Vì sao `-p 127.0.0.1:18080:80` an toàn hơn `-p 18080:80` trên máy có mạng chung?
3. Hai Dockerfile chỉ khác nhau ở thứ tự `COPY src` và `RUN tải thư viện`. Cái nào build lại nhanh hơn
   khi bạn sửa một file nguồn, và vì sao?
4. Vì sao `FROM node:latest` là lựa chọn tồi cho một dự án cần build lặp lại được?

<details>
<summary>Gợi ý đáp án</summary>

1. Image là bản thiết kế bất biến; container là thực thể chạy tạo từ nó. Xoá container không xoá image.
2. Tiền tố `127.0.0.1` giới hạn cổng chỉ nhận kết nối từ chính máy bạn; không có tiền tố, cổng mở trên
   mọi interface. (Chính vì vậy `compose.yaml` publish MySQL/ES/Redis dạng `127.0.0.1:...`.)
3. Cách "tải thư viện trước, copy mã nguồn sau": sửa nguồn chỉ vô hiệu cache từ `COPY src` trở đi,
   bước tải thư viện vẫn dùng cache.
4. `latest` thay đổi theo thời gian, hai lần build cách nhau có thể ra hai môi trường khác nhau.
</details>

## Bài tập

1. Chạy `docker history docker-backend:latest` (hoặc image bất kỳ trên máy bạn) và tìm lớp lớn nhất.
   Lớp đó đến từ chỉ thị nào?
2. Chạy hai container nginx cùng lúc từ một image với hai cổng host khác nhau. `docker ps` hiển thị gì
   khác nhau giữa chúng, và image được lưu bao nhiêu bản?
3. Mở [`docker/compose.yaml`](../../docker/compose.yaml) và liệt kê service nào dùng `image:`, service
   nào dùng `build:`.

## Liên hệ với dự án

- Danh sách service và image: [`docker/compose.yaml`](../../docker/compose.yaml).
- Tách lớp dependencies/application: [`docker/backend/Dockerfile`](../../docker/backend/Dockerfile).

---

Tiếp: [02. Dockerfile](02-dockerfile.md)
