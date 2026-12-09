# Lộ trình học Docker (bám theo forum_project)

Bộ bài này dạy Docker từ khái niệm đầu tiên đến vận hành, bảo mật, Kubernetes và chạy test
bằng container. Mỗi bài đi theo cùng một trình tự:

> **khái niệm → vì sao cần → ví dụ nhỏ chạy được → câu hỏi tự kiểm tra → liên hệ với dự án**

Code của dự án chỉ đóng vai trò **ví dụ minh hoạ**: bạn học khái niệm bằng một ví dụ nhỏ trước, rồi
mới mở file thật trong [`docker/`](../../docker/) để thấy khái niệm đó được dùng ra sao.

## Điều kiện để học

- Một máy có Docker Engine và Docker Compose V2 (lệnh `docker compose`, không phải `docker-compose`).
- **Không cần JDK, Node hay Maven trên máy.** Mọi thứ build và test đều chạy trong container
  (xem [bài 09](09-build-test-bang-docker.md)).
- Biết dùng terminal cơ bản. Không cần biết Docker từ trước.

## Stack thật của dự án

| Thành phần | Giá trị | File nguồn |
|---|---|---|
| Orchestration cục bộ | Docker Compose, file `compose.yaml` (+ overlay `compose.dev.yaml`) | [`docker/compose.yaml`](../../docker/compose.yaml) |
| Image backend | build: `maven:3-eclipse-temurin-25` → chạy: `eclipse-temurin:25-jre-alpine`, user `forum` uid **10001** | [`docker/backend/Dockerfile`](../../docker/backend/Dockerfile) |
| Image frontend | build: `node:24-alpine` → chạy: `nginxinc/nginx-unprivileged:1.27-alpine` (nghe cổng **8080**) | [`docker/frontend/Dockerfile`](../../docker/frontend/Dockerfile) |
| Reverse proxy | `nginxinc/nginx-unprivileged:1.27-alpine`, header bảo mật, chặn `/actuator/` | [`docker/nginx/`](../../docker/nginx/) |
| Database | `mysql:8.4` | `compose.yaml` |
| Tìm kiếm | `elasticsearch:9.4.2` (single-node, tắt xpack security) | `compose.yaml` |
| Message broker | `apache/kafka:4.1.0` (KRaft, không ZooKeeper) | `compose.yaml` |
| Cache | `redis:7-alpine`, bật AOF, bắt buộc password | `compose.yaml` |
| Service chạy ứng dụng | **7**: `mysql`, `elasticsearch`, `kafka`, `redis`, `backend`, `frontend`, `nginx` | `compose.yaml` |
| Service chỉ chạy khi test | **2** (profile `test`): `backend-test`, `frontend-test` | `compose.yaml` |
| Named volume | 7: `mysql_data`, `es_data`, `kafka_data`, `redis_data`, `uploads_data`, `backend_logs`, `maven_cache` | `compose.yaml` |
| Network | 1 bridge: `forum-network` | `compose.yaml` |
| Kubernetes | manifest mẫu: namespace, secret, 2 Deployment, Service, PVC, Ingress | [`docker/k8s/`](../../docker/k8s/) |
| Biến cấu hình | một file duy nhất `docker/.env` (sao từ `.env.example`) | [`docker/.env.example`](../../docker/.env.example), [`docker/CONFIG.md`](../../docker/CONFIG.md) |

### Cổng nào mở ra máy host

| Cổng host | Service | Ghi chú |
|---|---|---|
| `8888` (mọi interface) | `nginx` | **Cửa vào duy nhất** của ứng dụng: `http://localhost:8888` |
| `127.0.0.1:3316` | `mysql` | chỉ máy bạn kết nối được (DBeaver, mysql CLI) |
| `127.0.0.1:9200` | `elasticsearch` | chỉ máy bạn |
| `127.0.0.1:6379` | `redis` | chỉ máy bạn, cần password |
| *(không có)* | `backend`, `frontend`, `kafka` | chỉ nói chuyện qua `forum-network` |

Vì `backend` và `frontend` không publish cổng, mọi request của trình duyệt đi qua nginx: trình duyệt
chỉ thấy **một origin** (`localhost:8888`). Bài [05](05-network-volume-healthcheck.md) giải thích
vì sao thiết kế này vừa an toàn hơn vừa đơn giản hơn.

Kiểm tra trên máy của bạn khi stack đang chạy:

```bash
cd docker
docker compose ps --format 'table {{.Service}}\t{{.Status}}\t{{.Ports}}'
```

## Thứ tự học

| # | Bài | Bạn sẽ làm được gì | File thật liên quan |
|---|---|---|---|
| 01 | [Khái niệm cơ bản](01-docker-basics.md) | Phân biệt image / container / layer / registry; chạy container đầu tiên | `compose.yaml` (phần `image:`) |
| 02 | [Dockerfile](02-dockerfile.md) | Đọc và viết Dockerfile: `# syntax`, non-root, `HEALTHCHECK`, `ENTRYPOINT` dạng exec | `backend/Dockerfile`, `nginx/Dockerfile` |
| 03 | [Multi-stage build](03-multi-stage-build.md) | Tách build/runtime, cache mount, layered jar, so với `spring-boot:build-image` | `backend/Dockerfile`, `frontend/Dockerfile` |
| 04 | [Docker Compose](04-docker-compose.md) | `env_file`, `:?` fail-fast, profiles, `develop.watch`, `secrets` | `compose.yaml`, `compose.dev.yaml`, `.env.example` |
| 05 | [Network, Volume, Healthcheck](05-network-volume-healthcheck.md) | Kafka listener, named volume vs bind mount, quyền sở hữu, security header nginx | `compose.yaml`, `nginx/nginx.conf` |
| 06 | [Vận hành thực tế](06-van-hanh-thuc-te.md) | Đọc log (stdout vs volume), `compose watch`, debug container | toàn bộ `docker/` |
| 07 | [Security best practices](07-security-best-practices.md) | Non-root, pin image, secrets, quét image, `.dockerignore` | `.dockerignore`, `backend/Dockerfile`, `k8s/` |
| 08 | [Kubernetes cơ bản](08-kubernetes-co-ban.md) | Deployment, Service, Ingress, probes, `securityContext`, PVC, Secret | `docker/k8s/*.yaml` |
| 09 | [Build và test bằng Docker](09-build-test-bang-docker.md) | Chạy backend test (Testcontainers), frontend test, Playwright E2E mà không cần JDK/Node | `compose.yaml` (profile `test`), `frontend/e2e/run.sh` |

Gợi ý lộ trình:

- **Chỉ cần chạy được dự án:** đọc 01, rồi 04 và 06.
- **Muốn tự viết Dockerfile tốt:** 01 → 02 → 03 → 07.
- **Chuẩn bị deploy:** thêm 05, 07, 08.
- **Muốn đóng góp code và test:** 09.

## Cách học hiệu quả

1. Đọc khái niệm và chạy **ví dụ nhỏ** trong bài (mỗi ví dụ tự đứng được, không cần stack của dự án).
2. Trả lời câu hỏi tự kiểm tra **trước khi** mở đáp án.
3. Mở đúng file trong `docker/` mà phần "Trong dự án" trỏ tới và đối chiếu.
4. Chạy thử trên stack thật:

   ```bash
   cd docker
   cp .env.example .env     # rồi điền JWT_SECRET và REDIS_PASSWORD (xem bài 04)
   docker compose up -d --build
   ```

> **Cảnh báo an toàn khi thực hành:** `docker compose down -v` và `docker volume rm` **xoá dữ liệu**
> (MySQL, uploads...). Chỉ dùng khi bạn thật sự muốn bắt đầu lại từ đầu.

## Nguồn tham khảo chính thức

- Docker docs: https://docs.docker.com/
- Dockerfile reference: https://docs.docker.com/reference/dockerfile/
- Dockerfile best practices: https://docs.docker.com/build/building/best-practices/
- Compose file reference: https://docs.docker.com/reference/compose-file/
- Kubernetes docs: https://kubernetes.io/docs/
- Spring Boot, container images: https://docs.spring.io/spring-boot/reference/packaging/container-images/
- Testcontainers for Java: https://java.testcontainers.org/
- Playwright, Docker: https://playwright.dev/docs/docker
- nginx docs: https://nginx.org/en/docs/
