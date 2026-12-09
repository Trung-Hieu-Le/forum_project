# 08. Kubernetes cơ bản (đi qua `docker/k8s/`)

> Mục tiêu: hiểu các đối tượng Kubernetes tối thiểu để chạy một ứng dụng web (Namespace, Deployment,
> Pod, Service, Ingress, PersistentVolumeClaim, Secret), cách **probes** quyết định pod sống hay sẵn sàng,
> và `securityContext` áp dụng tinh thần non-root của bài [07](07-security-best-practices.md). Mỗi khái niệm
> được nối với manifest thật trong [`docker/k8s/`](../../docker/k8s/).

> **Phạm vi và độ tin cậy:** máy biên soạn bài này **không có `kubectl` hay cluster**, nên các manifest và lệnh
> `kubectl` ở đây **chưa được chạy thử**. Nội dung dựa trên tài liệu Kubernetes và Spring Boot chính thức, và
> các trích đoạn YAML được đối chiếu với file trong repo.

## 8.1. Từ Compose sang Kubernetes: cái gì tương ứng với cái gì

Compose chạy trên **một máy**. **Kubernetes** (K8s) điều phối container trên **một cụm máy (cluster)**: tự
khởi động lại khi hỏng, cập nhật cuốn chiếu, chia traffic. Bạn mô tả **trạng thái mong muốn** bằng manifest YAML,
bộ điều khiển liên tục kéo thực tế về đúng trạng thái đó.

| Compose | Kubernetes | Ghi chú |
|---|---|---|
| service (một container) | **Pod** (nhóm 1+ container) do **Deployment** quản lý | Deployment giữ đủ số bản sao và cập nhật cuốn chiếu |
| tên service để gọi nhau | **Service** | cho nhóm Pod một tên + IP ổn định, chia tải |
| `nginx` làm reverse proxy | **Ingress** (+ Ingress controller) | định tuyến HTTP theo host/path từ ngoài vào |
| named volume | **PersistentVolumeClaim (PVC)** | "đơn xin" dung lượng lưu trữ |
| `environment:`, `.env` | `env:` / **Secret** / ConfigMap | Secret cho dữ liệu nhạy cảm |
| `healthcheck:` | **probes** (startup / liveness / readiness) | kubelet gọi, bỏ qua `HEALTHCHECK` của Dockerfile |
| `docker compose up` | `kubectl apply -f` | mô tả → áp dụng |
| project name | **Namespace** | không gian tên cô lập tài nguyên |

Image phải nằm trên **registry** mà cluster kéo được (Compose build tại chỗ, K8s thì không).

## 8.2. Các file trong `docker/k8s/`

| File | Đối tượng |
|---|---|
| [`namespace.yaml`](../../docker/k8s/namespace.yaml) | Namespace `forum` |
| [`backend-deployment.yaml`](../../docker/k8s/backend-deployment.yaml) | Deployment + PVC `forum-uploads` + Service `forum-backend` |
| [`frontend-deployment.yaml`](../../docker/k8s/frontend-deployment.yaml) | Deployment + Service `forum-frontend` |
| [`ingress.yaml`](../../docker/k8s/ingress.yaml) | Ingress `forum-ingress` |
| [`README.md`](../../docker/k8s/README.md) | thứ tự áp dụng, build/push image |

Thứ tự áp dụng theo README của thư mục (Namespace trước vì mọi thứ khác nằm trong nó, Secret trước Deployment vì
Deployment tham chiếu nó):

```bash
kubectl apply -f namespace.yaml
kubectl -n forum create secret generic forum-env --from-env-file=../.env   # từ docker/.env, KHÔNG commit
kubectl apply -f backend-deployment.yaml
kubectl apply -f frontend-deployment.yaml
kubectl apply -f ingress.yaml
```

> **Dự án chỉ cung cấp backend, frontend và Ingress.** MySQL, Redis, Elasticsearch, Kafka **không** có manifest:
> README của thư mục khuyên dùng dịch vụ managed khi lên production, hoặc tự viết manifest. Deployment backend
> trỏ tới các tên `forum-mysql`, `forum-redis`, `forum-elasticsearch`, `forum-kafka`; các Service tên đó phải tồn
> tại trong namespace `forum` thì backend mới kết nối được.

## 8.3. Namespace

```yaml
apiVersion: v1
kind: Namespace
metadata:
  name: forum
```

Mọi đối tượng khác khai `namespace: forum`. Gõ `kubectl -n forum ...` (hoặc đặt namespace mặc định) khi thao tác.

## 8.4. Deployment và Pod

Một **Pod** là đơn vị nhỏ nhất chạy container. Bạn hiếm khi tạo Pod trực tiếp; **Deployment** khai báo "tôi muốn N
bản sao của Pod này" và quản lý cập nhật cuốn chiếu.

Khung của `forum-backend`:

```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: forum-backend
  namespace: forum
spec:
  replicas: 1
  selector:
    matchLabels:
      app: forum-backend
  template:
    metadata:
      labels:
        app: forum-backend
    spec:
      ...
```

- `selector.matchLabels` phải khớp `template.metadata.labels`: đó là cách Deployment biết Pod nào của mình.
  Service cũng tìm Pod bằng **label** (8.5).
- `replicas: 1` là có chủ đích: thư mục upload nằm trên PVC `ReadWriteOnce` (8.8), kiểu này chỉ gắn đọc-ghi vào **một
  node** tại một thời điểm, nên chưa nhân bản ngang dễ dàng.
- `image: your-registry/forum-backend:1.0.0`: bạn phải build, push image lên registry và sửa tên (README). Ghi chú
  trong file: ghim phiên bản hoặc digest, không `:latest` (bài [07](07-security-best-practices.md)).

### Biến môi trường và Secret

```yaml
envFrom:
  - secretRef:
      name: forum-env          # toàn bộ docker/.env
env:
  - name: MYSQL_HOST
    value: forum-mysql         # địa chỉ trong cluster
```

- Một nguồn sự thật: người vận hành chỉ sửa `docker/.env`. Secret `forum-env` được tạo từ chính file đó:

```bash
kubectl -n forum create secret generic forum-env --from-env-file=docker/.env
```

- `envFrom` nạp **mọi** dòng của Secret thành biến môi trường, giống `env_file` trong Compose, nên tên biến
  y hệt (`MYSQL_*`, `JWT_SECRET`, `REDIS_PASSWORD`...). `env:` chỉ giữ địa chỉ dịch vụ trong cluster (topology).
- Đổi `.env` thì phải xoá và tạo lại Secret rồi khởi động lại Pod.

- K8s lưu giá trị Secret dạng `data` (base64). Khoá chỉ gồm chữ-số, `-`, `_`, `.`.
- **Base64 không phải mã hoá.** Tài liệu Kubernetes: Secret mặc định lưu **không mã hoá** trong etcd (có thể
  cấu hình mã hoá at rest) và base64 "không cung cấp thêm bảo mật gì so với văn bản thường". Hãy giới hạn quyền
  đọc Secret (RBAC) và **không commit `docker/.env`**.
- Container **không thấy** thay đổi của Secret nếu dùng biến môi trường cho tới khi Pod được khởi động lại.

## 8.5. Service

Pod có IP riêng nhưng **IP đổi mỗi khi Pod bị tạo lại**. **Service** cho một nhóm Pod một tên DNS và IP ổn định,
chọn Pod bằng **label selector**:

```yaml
apiVersion: v1
kind: Service
metadata:
  name: forum-backend
  namespace: forum
spec:
  selector:
    app: forum-backend
  ports:
    - port: 8080
      targetPort: 8080
```

`port` là cổng Service lắng nghe; `targetPort` là cổng container. Frontend khai `port: 80` → `targetPort: 8080`
(nginx-unprivileged nghe 8080, cổng khách vẫn là 80 chuẩn). Trong cluster, các pod khác gọi `forum-backend:8080`:
giống `backend:8080` ở Compose.

Service dạng mặc định (`ClusterIP`) **chỉ truy cập được trong cluster**. Traffic từ ngoài vào đi qua Ingress (8.7).

## 8.6. Probes: startup, liveness, readiness

kubelet kiểm tra container định kỳ bằng ba loại probe, mỗi loại trả lời một câu hỏi khác nhau (tài liệu Kubernetes):

| Probe | Câu hỏi | Khi thất bại `failureThreshold` lần liên tiếp |
|---|---|---|
| **startup** | "Đã khởi động xong chưa?" Tạm hoãn liveness/readiness cho tới khi thành công | container bị **khởi động lại** |
| **liveness** | "Còn sống (không kẹt) không?" | container bị **khởi động lại** |
| **readiness** | "Sẵn sàng nhận traffic chưa?" | container **không bị restart**; Pod được đánh dấu *not ready* |

`failureThreshold` mặc định là 3. Với startup/liveness, đủ số lần thất bại thì kubelet coi container không khoẻ
và khởi động lại nó (tuân theo `terminationGracePeriodSeconds`).

**Vì sao cần startup probe:** tài liệu Kubernetes: nếu container thường mất lâu hơn
`initialDelaySeconds + failureThreshold × periodSeconds` để lên, hãy thêm startup probe **trỏ cùng endpoint với
liveness**, đặt `failureThreshold` đủ cao, mà **không phải nới lỏng liveness**. Khi đó liveness vẫn bắt được
deadlock nhanh sau khi app đã chạy.

Backend của dự án:

```yaml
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

- Startup: `5s × 36 = 180s` để khởi động (Flyway chạy migration, kết nối Elasticsearch...: chú thích trong file).
  Chỉ khi vượt 180s mà vẫn chưa thành công thì container bị restart.
- Sau khi startup thành công: liveness mỗi 30s (rẻ, thưa), readiness mỗi 10s (nhanh hơn để cắt traffic sớm).
- **Endpoint `/actuator/health/liveness` và `/readiness`** là *health group* của Spring Boot Actuator, bật bằng
  `management.endpoint.health.probes.enabled: true` (có trong `application.yml` của dự án). Spring Boot quản lý
  *Availability state* của ứng dụng: lúc đang khởi động liveness là `BROKEN` và readiness là `REFUSING_TRAFFIC`; khi context đã
  nạp xong liveness thành `CORRECT` còn readiness vẫn `REFUSING_TRAFFIC` cho tới khi các tác vụ khởi động kết thúc; khi **graceful shutdown**, readiness chuyển sang không nhận traffic.
  Nhờ vậy hai probe phản ánh đúng hai khái niệm khác nhau, thay vì dùng chung `/actuator/health`.
- Trên stack Compose đang chạy bạn kiểm tra được cả hai endpoint:

  ```bash
  docker exec forum-backend wget -qO- http://localhost:8080/actuator/health/liveness    # {"status":"UP"}
  docker exec forum-backend wget -qO- http://localhost:8080/actuator/health/readiness   # {"status":"UP"}
  ```

Frontend chỉ có readiness và liveness gọi `/` cổng 8080; nginx phục vụ file tĩnh khởi động nhanh nên manifest không khai startup probe.

**So với Compose:** Compose dùng một `healthcheck` (`/actuator/health`, `start_period: 90s`) để vừa quyết định
`depends_on` vừa đánh dấu healthy. K8s tách thành ba probe vì nó cần quyết định ba việc khác nhau: *khi nào restart*,
*khi nào chờ*, *khi nào cho nhận traffic*.

## 8.7. Ingress

**Ingress** định tuyến HTTP(S) từ ngoài vào các Service theo host/path. Ingress chỉ là **khai báo**; cần một
**Ingress controller** trong cluster thực thi (manifest chọn `ingressClassName: nginx`).

```yaml
spec:
  ingressClassName: nginx
  tls:
    - hosts:
        - forum.example.com
      secretName: forum-tls
  rules:
    - host: forum.example.com
      http:
        paths:
          - path: /api
            pathType: Prefix
            backend:
              service:
                name: forum-backend
                port:
                  number: 8080
          ...
          - path: /
            pathType: Prefix
            backend:
              service:
                name: forum-frontend
                port:
                  number: 80
```

Bảng định tuyến (khớp với `nginx.conf` của Compose):

| Path (Prefix) | Đến |
|---|---|
| `/api`, `/oauth2`, `/login/oauth2`, `/ws`, `/uploads` | Service `forum-backend:8080` |
| `/` | Service `forum-frontend:80` |

Điểm cần hiểu:

- `pathType: Prefix` khớp theo tiền tố đường dẫn.
- **Không có path `/actuator`**: nên request tới `/actuator/...` không vào backend mà rơi về `/`, tức frontend. Cùng
  mục đích với `location /actuator/ { return 404; }` của nginx trong Compose, nhưng đạt được bằng cách *không khai báo*.
- `tls` với `secretName: forum-tls`: Secret chứa chứng chỉ TLS phải **tự tạo** (không nằm trong `docker/.env`).
  Theo tài liệu, `hosts` trong `tls` phải khớp host ở `rules`.
- Các annotation dành cho Ingress controller nginx (không phải chuẩn K8s chung):
  - `ssl-redirect: "true"`: ép HTTPS.
  - `proxy-body-size: 10m`: khớp `client_max_body_size 10m` của Compose (giới hạn upload).
  - `proxy-read-timeout`/`proxy-send-timeout: "3600"`: **WebSocket sống lâu**; chú thích trong file: mặc định 60s sẽ cắt
    kết nối. Khớp `proxy_read_timeout 3600s` trong `nginx.conf`.
- **Khoảng trống cần biết:** các **security header** (CSP, `X-Frame-Options`...) của bài [05](05-network-volume-healthcheck.md)
  được thêm bởi nginx của Compose. Ingress mẫu **không có tương đương**, và `nginx-spa.conf` của container frontend
  cũng không thêm chúng. Muốn có chúng trên K8s bạn phải cấu hình thêm theo tài liệu của Ingress controller đang dùng.

## 8.8. PersistentVolumeClaim (PVC)

Backend ghi ảnh upload vào `/app/uploads`. Trong K8s, dữ liệu bền vững cần **PVC**: Pod "xin" dung lượng, cluster
cấp một volume tương ứng.

```yaml
apiVersion: v1
kind: PersistentVolumeClaim
metadata:
  name: forum-uploads
  namespace: forum
spec:
  accessModes:
    - ReadWriteOnce
  resources:
    requests:
      storage: 5Gi
```

Rồi Deployment gắn nó vào Pod:

```yaml
volumeMounts:
  - name: uploads
    mountPath: /app/uploads
  - name: logs
    mountPath: /app/logs
  - name: tmp
    mountPath: /tmp
...
volumes:
  - name: logs
    emptyDir: {}
  - name: tmp
    emptyDir: {}
  - name: uploads
    persistentVolumeClaim:
      claimName: forum-uploads
```

| Volume | Loại | Vòng đời | Dùng cho |
|---|---|---|---|
| `uploads` | PVC `ReadWriteOnce` 5Gi | sống sau khi Pod bị xoá | ảnh upload |
| `logs` | `emptyDir` | **mất** khi Pod bị xoá | file log của backend (log thật nên thu từ stdout, bài [06](06-van-hanh-thuc-te.md)) |
| `tmp` | `emptyDir` | mất khi Pod bị xoá | thư mục tạm ghi được (rootfs chỉ đọc, 8.9) |

`ReadWriteOnce` nghĩa là volume gắn đọc-ghi vào **một node**. Đó là lý do `replicas: 1`.

**Quyền sở hữu volume** (cùng vấn đề với bind mount ở bài 05): `fsGroup: 10001` trong `securityContext` mức Pod yêu cầu kubelet
đổi group sở hữu của volume khớp 10001 khi mount, để user `forum` (uid 10001) ghi được. Mặc định kubelet chỉnh quyền đệ quy
(`fsGroupChangePolicy: Always`); volume lớn thì có thể chậm lúc Pod khởi động, và có chính sách `OnRootMismatch` để rút ngắn.

## 8.9. `securityContext`

`securityContext` giới hạn quyền của container. Có hai mức: **Pod** (áp dụng cho mọi container và volume) và
**container**; nếu cùng khai ở cả hai, mức container thắng.

Pod-level của backend:

```yaml
securityContext:
  runAsNonRoot: true
  runAsUser: 10001
  fsGroup: 10001
  seccompProfile:
    type: RuntimeDefault
```

Container-level (backend và frontend):

```yaml
securityContext:
  allowPrivilegeEscalation: false
  readOnlyRootFilesystem: true
  capabilities:
    drop: [ALL]
```

| Trường | Tác dụng (tài liệu Kubernetes) |
|---|---|
| `runAsNonRoot: true` | kubelet kiểm tra image không chạy bằng uid 0; nếu có thì **không khởi động** container |
| `runAsUser: 10001` | chạy bằng uid này; trùng uid tạo trong Dockerfile (bài [02](02-dockerfile.md)) |
| `fsGroup: 10001` | group sở hữu volume (8.8) |
| `seccompProfile: RuntimeDefault` | áp hồ sơ seccomp mặc định của runtime, chặn bớt syscall |
| `allowPrivilegeEscalation: false` | tiến trình không thể giành thêm đặc quyền so với tiến trình cha (ví dụ qua setuid). Nếu **không khai** thì mặc định là `true` |
| `readOnlyRootFilesystem: true` | filesystem gốc chỉ đọc: kẻ tấn công không ghi/sửa file trong image |
| `capabilities.drop: [ALL]` | bỏ mọi Linux capability; chỉ thêm lại thứ thật cần |

Ba trường cuối nằm trong "Application Security Checklist" của Kubernetes. Hệ quả của `readOnlyRootFilesystem: true`:
mọi nơi ứng dụng cần ghi phải là **volume** mount riêng, vì vậy manifest mount `uploads`, `logs`, `/tmp`. Nếu bạn thêm tính năng
ghi vào một thư mục mới mà quên mount, Pod sẽ lỗi quyền ghi.

Frontend không khai `runAsUser`: image `nginx-unprivileged` đã khai user số (`docker inspect forum-nginx --format '{{.Config.User}}'`
trả `101`), nên `runAsNonRoot: true` kiểm tra được.

## 8.10. Tài nguyên (resources)

```yaml
resources:
  requests: {cpu: 250m, memory: 512Mi}
  limits: {memory: 1Gi}
```

- **requests**: lượng tài nguyên scheduler **dành** cho Pod khi chọn node.
- **limits**: trần; vượt trần **bộ nhớ** thì container bị kill (OOM).
- Backend chỉ khai limit cho **memory**, không khai limit CPU (có chủ đích hay không là quyết định của người vận hành).
- Liên hệ bài 02: image đặt `-XX:MaxRAMPercentage=75.0`. Khi container có limit 1Gi, JVM dùng tối đa khoảng 75% làm heap,
  chừa phần còn lại cho metaspace, thread, bộ đệm.

## 8.11. Ví dụ nhỏ để tự thực hành

Cần một cluster cục bộ (tự cài, ví dụ công cụ cluster một-node bất kỳ) và `kubectl`. Manifest nhỏ chạy nginx không đặc
quyền với probes:

```yaml
# hello.yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: hello
spec:
  replicas: 2
  selector:
    matchLabels: {app: hello}
  template:
    metadata:
      labels: {app: hello}
    spec:
      securityContext:
        runAsNonRoot: true
        seccompProfile: {type: RuntimeDefault}
      containers:
        - name: web
          image: nginxinc/nginx-unprivileged:1.27-alpine
          ports:
            - containerPort: 8080
          securityContext:
            allowPrivilegeEscalation: false
            capabilities: {drop: [ALL]}
          readinessProbe:
            httpGet: {path: /, port: 8080}
          livenessProbe:
            httpGet: {path: /, port: 8080}
---
apiVersion: v1
kind: Service
metadata:
  name: hello
spec:
  selector: {app: hello}
  ports:
    - port: 80
      targetPort: 8080
```

```bash
kubectl apply -f hello.yaml
kubectl get pods -l app=hello            # chờ READY 1/1
kubectl port-forward svc/hello 8081:80   # rồi curl http://127.0.0.1:8081/
kubectl delete pod -l app=hello          # Deployment tạo lại pod mới (tự hồi phục)
kubectl delete -f hello.yaml             # dọn
```

*(Chưa chạy thử trên máy biên soạn vì không có cluster.)*

## 8.12. Lệnh `kubectl` cần biết

```bash
kubectl -n forum get pods,svc,ingress,pvc          # xem tổng quan
kubectl -n forum describe pod <tên>                # sự kiện, lý do probe thất bại, OOMKilled...
kubectl -n forum logs deploy/forum-backend         # stdout của pod (thêm -f để theo dõi, --previous cho lần chạy trước)
kubectl -n forum exec -it deploy/forum-backend -- sh
kubectl -n forum rollout status deploy/forum-backend
kubectl -n forum rollout undo deploy/forum-backend # quay về phiên bản trước (nhờ image có tag phiên bản)
kubectl -n forum port-forward svc/forum-backend 8080:8080
```

## Tự kiểm tra

1. Compose có `nginx` làm reverse proxy; K8s dùng đối tượng nào cho việc tương tự, và vì sao Service dạng mặc định chưa đủ?
2. Phân biệt liveness và readiness: khi mỗi loại thất bại thì chuyện gì xảy ra?
3. Backend khởi động mất khoảng 100 giây. Với `startupProbe` ở trên (5s × 36), Pod có bị restart không? Nếu bạn bỏ startup probe và đặt liveness `periodSeconds: 30` với `failureThreshold` mặc định 3, điều gì xảy ra?
4. Vì sao Deployment backend phải mount `/tmp` và `/app/logs` là `emptyDir`?
5. `runAsNonRoot: true` làm gì khi image chạy bằng root?
6. Vì sao `replicas: 1` ở backend?
7. Secret `forum-env` tạo từ `.env` có phải đã được mã hoá không?
8. Ingress mẫu thiếu thứ gì mà `nginx.conf` của Compose có?

<details>
<summary>Gợi ý đáp án</summary>

1. Ingress (+ Ingress controller); Service `ClusterIP` chỉ truy cập được trong cluster.
2. Liveness thất bại đủ số lần → restart container; readiness thất bại → Pod bị đánh dấu not ready, không nhận traffic nhưng không bị restart.
3. Không restart (còn 180s). Nếu bỏ startup probe, liveness thất bại liên tiếp 3 lần (~90s) khi app còn đang khởi động có thể khiến container bị restart liên tục. Đó là lý do có startup probe.
4. Vì rootfs chỉ đọc; ứng dụng cần chỗ ghi tạm/log, mà các chỗ này không cần bền vững.
5. kubelet từ chối khởi động container.
6. PVC `ReadWriteOnce` chỉ gắn đọc-ghi vào một node; upload lưu trên đĩa cục bộ.
7. Không: chỉ là base64 (và là file mẫu, đừng commit bản thật).
8. Security header, và (theo thiết kế) chặn `/actuator/` được thay bằng việc không khai path.
</details>

## Bài tập

1. Đọc `backend-deployment.yaml` và kẻ bảng: mỗi biến `env` là giá trị thẳng hay lấy từ Secret? Đối chiếu với `.env.example`.
2. Tính thời gian tối đa để startup probe của backend thành công trước khi container bị restart. Đối chiếu với `start_period: 90s` của Compose.
3. Viết thêm cho Deployment frontend một `startupProbe`. Có cần không? Giải thích bằng thời gian khởi động của nginx.
4. Thêm vào `hello.yaml` ở 8.11 giới hạn `resources` và `readOnlyRootFilesystem: true` kèm `emptyDir` cho `/tmp`. Pod còn chạy không? Nếu lỗi, `kubectl logs`/`describe` báo gì?
5. Vẽ lại sơ đồ đường đi của một request `https://forum.example.com/api/...` từ trình duyệt tới Pod backend.

## Liên hệ với dự án

- Toàn bộ manifest: [`docker/k8s/`](../../docker/k8s/) và [`docker/k8s/README.md`](../../docker/k8s/README.md).
- Health group cho probe: [`backend/src/main/resources/application.yml`](../../backend/src/main/resources/application.yml) (mục `management`).
- Hướng dẫn triển khai tổng thể: [`documentations/deployment.md`](../deployment.md).

---

Trước: [07](07-security-best-practices.md) · Tiếp: [09. Build và test bằng Docker](09-build-test-bang-docker.md)
