# 08. Gọi API với axios và lớp `http.js`

> Sau bài này bạn sẽ: (1) biết một HTTP client làm những việc gì, (2) tự viết được `axios.create` +
> interceptor, (3) hiểu vì sao access token nên nằm trong **memory** còn refresh token nằm trong
> **cookie HttpOnly**, (4) hiểu **single-flight refresh** giải quyết lỗi gì, (5) biết chuẩn hoá lỗi để
> giao diện chỉ phải hiển thị một chuỗi.
>
> Cần biết trước: Promise, `async/await` ([bài 02](02-javascript-async.md)) và Pinia
> ([bài 07](07-pinia-state.md)).

Code thật của bài này nằm ở:

| File | Vai trò |
|---|---|
| [`shared/api/http.js`](../../frontend/src/shared/api/http.js) | axios instance + interceptor |
| [`shared/api/session.js`](../../frontend/src/shared/api/session.js) | nơi giữ access token (memory) |
| [`shared/api/refreshCoordinator.js`](../../frontend/src/shared/api/refreshCoordinator.js) | single-flight refresh (trong tab và giữa các tab) |
| [`shared/api/errors.js`](../../frontend/src/shared/api/errors.js) | chuẩn hoá lỗi thành chuỗi / lỗi theo field |
| [`features/auth/api.js`](../../frontend/src/features/auth/api.js) | một "service" mỏng gọi endpoint |

## 8.1. Vì sao cần một "HTTP client"

Trình duyệt có sẵn `fetch`. Vậy vì sao dự án dùng axios?

| | `fetch` | axios |
|---|---|---|
| Phản hồi 4xx/5xx | **không** ném lỗi (chỉ lỗi mạng mới ném) | ném lỗi, có `error.response` |
| Body JSON | tự gọi `.json()` và tự `JSON.stringify` | tự động |
| Interceptor | không có | có (request/response) |
| Query string | tự ghép | `params: { page: 0 }` |
| Huỷ request | `AbortController` | `AbortController` (qua `signal`) |

Lý do quyết định là **interceptor**: gắn token và xử lý 401 ở **một chỗ**, thay vì lặp lại ở 30 nơi gọi
API. Đây là một ví dụ của nguyên tắc _cross-cutting concern_: việc cắt ngang mọi request (xác thực, ngôn
ngữ, log, xử lý lỗi) nên nằm ở một lớp riêng.

## 8.2. Instance và `baseURL`

```js
import axios from 'axios'

const api = axios.create({
  baseURL: '/api',
  headers: { 'Content-Type': 'application/json' },
})

api.get('/threads', { params: { page: 0, size: 10 } }) // GET /api/threads?page=0&size=10
```

Dự án (xem [`http.js`](../../frontend/src/shared/api/http.js)):

```js
export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api'

const api = axios.create({
  baseURL: API_BASE_URL,
  headers: { 'Content-Type': 'application/json' },
})
```

Hai điểm cần hiểu:

1. **`baseURL` là đường dẫn tương đối (`/api`)**, không phải `http://localhost:8080/api`. Frontend và
   API luôn cùng _origin_: khi chạy Docker thì nginx (cổng 8888) chuyển `/api` sang backend; khi chạy
   `npm run dev` thì Vite proxy làm việc đó (xem [bài 13](13-tooling.md)). Cùng origin nghĩa là
   **không có CORS** và cookie được gửi tự động.
2. **`import.meta.env.VITE_API_BASE_URL`** là biến môi trường của Vite, được "nướng" vào bundle lúc
   build. Chỉ biến bắt đầu bằng `VITE_` mới lộ ra mã phía trình duyệt; tuyệt đối không đặt bí mật vào đó.

> Cảnh báo: dòng `headers: { 'Content-Type': 'application/json' }` ở trên là mặc định cho mọi request.
> Nó gây rắc rối khi upload file, xem mục 8.10 và [bài 11](11-settings-upload-admin.md).

## 8.3. Khi request thất bại: ba kiểu lỗi

Với axios, `await api.get(...)` ném `AxiosError` trong ba tình huống khác nhau:

```js
try {
  await api.post('/threads', payload)
} catch (error) {
  if (error.response) {
    // Server đã trả lời với status ngoài 2xx (400, 401, 403, 404, 500...)
    console.log(error.response.status, error.response.data)
  } else if (error.request) {
    // Đã gửi request nhưng không nhận được gì: mất mạng, server sập, timeout
    console.log('Không có phản hồi')
  } else {
    // Lỗi khi dựng request (cấu hình sai)
    console.log(error.message)
  }
}
```

Nếu mỗi màn hình tự viết ba nhánh này thì rất tệ. Dự án gom lại thành hai hàm nhỏ trong
[`errors.js`](../../frontend/src/shared/api/errors.js):

```js
export function errorMessage(error, fallback) {
  return error?.response?.data?.message || fallback
}

export function fieldErrors(error) {
  return error?.response?.data?.errors || {}
}
```

- Backend trả lỗi theo dạng _problem details_ (RFC 9457) và đặt thông điệp đọc được ở `message`.
  `errorMessage` lấy nó; nếu là lỗi mạng (không có `response`) thì rơi về chuỗi `fallback` do nơi gọi
  truyền vào (đã dịch bằng i18n).
- `fieldErrors` trả `{ tenField: 'thông báo' }` cho lỗi validation 400, hoặc `{}`.
- Dấu `?.` (optional chaining) khiến hàm **không bao giờ ném lỗi** dù `error` là gì. Một hàm xử lý lỗi
  mà tự ném lỗi là điều tồi tệ nhất có thể.

Cách dùng trong store ([`auth/store.js`](../../frontend/src/features/auth/store.js)):

```js
} catch (error) {
  this.error = errorMessage(error, t('authPages.login.failed'))
  throw error
}
```

Store lưu chuỗi để hiển thị **và** ném lại lỗi để trang quyết định làm gì thêm (ví dụ hiện lỗi theo field).

## 8.4. Token để ở đâu? (câu hỏi bảo mật quan trọng nhất của bài)

Đăng nhập xong server trả một **access token** (JWT). Mỗi request sau cần gửi nó. Bạn có ba chỗ để cất:

| Nơi lưu | JavaScript đọc được? | Rủi ro chính |
|---|---|---|
| `localStorage` / `sessionStorage` | có | Một lỗi **XSS** là kẻ tấn công đọc và mang đi token. Token sống lâu thì thiệt hại lớn |
| Biến trong memory (JS) | có, nhưng chỉ trong tab đang chạy | XSS vẫn dùng được token **khi trang còn mở**, nhưng không "mang đi" được lâu dài; reload là mất |
| Cookie `HttpOnly` | **không** | JS không đọc được; nhưng trình duyệt tự gửi kèm mọi request cùng origin nên phải lo **CSRF** |

Dự án chọn cách kết hợp:

- **Access token**: ngắn hạn (mặc định 15 phút, `JWT_EXPIRATION_MS`), cất **trong memory** — một `ref` ở
  [`session.js`](../../frontend/src/shared/api/session.js):

  ```js
  import { ref } from 'vue'

  export const accessToken = ref(null)
  ```

- **Refresh token**: chuỗi ngẫu nhiên dài hạn hơn, server đặt vào cookie
  `HttpOnly; SameSite=Strict` với `Path=/api/auth` (chỉ được gửi kèm các request tới `/api/auth/...`). JavaScript không thể đọc nó.

Luồng đầy đủ:

```
Đăng nhập      POST /auth/login ──► { token (access), user }  + Set-Cookie: refresh (HttpOnly)
                                     │
                                     └─► accessToken.value = token   (memory)

Mỗi request    interceptor gắn  Authorization: Bearer <accessToken>

Access hết hạn  server trả 401 ──► POST /auth/refresh (trình duyệt tự gửi cookie)
                                     └─► { token mới, user }  (refresh token cũ bị xoay vòng - rotate)
                                          └─► gắn token mới, thử lại request ban đầu

Reload trang   memory trống ──► hydrate(): gọi refresh bằng cookie ──► có lại access token
```

Hệ quả cần nhớ: **reload trang là mất access token, và đó là chủ ý.** Store `auth` có action `hydrate()`
gọi refresh lúc khởi động (route guard gọi nó ở lần điều hướng đầu tiên). Nếu cookie còn hạn thì người
dùng "vẫn đăng nhập"; nếu không, họ thấy trang login.

Lưu ý `withCredentials`: axios mặc định **không** gửi cookie cho request khác origin. Dự án cùng origin
nên cookie được gửi tự động và `withCredentials` không cần bật. Nếu một ngày API nằm ở domain khác,
bạn phải bật `withCredentials: true` **và** cấu hình CORS cho phép credentials phía server.

## 8.5. Request interceptor: gắn token và ngôn ngữ

```js
api.interceptors.request.use((config) => {
  if (accessToken.value && !config.headers.Authorization) {
    config.headers.Authorization = `Bearer ${accessToken.value}`
  }
  config.headers['Accept-Language'] = currentLocale()
  return config
})
```

- Interceptor nhận `config` của request, sửa, và **phải `return config`**.
- `!config.headers.Authorization`: nếu nơi gọi đã tự đặt header (ví dụ khi thử lại với token mới) thì
  không ghi đè.
- `Accept-Language` luôn lấy từ `currentLocale()` — nguồn sự thật duy nhất của ngôn ngữ (xem
  [bài 09](09-composables.md) và [bài 10](10-advanced-topics.md)), để backend trả thông báo lỗi đúng
  ngôn ngữ.

Vì `accessToken` là `ref` ở module riêng nên interceptor đọc được token mà **không phải import store**.
Điều này quan trọng ở mục 8.8.

## 8.6. Response interceptor: 401 thì refresh rồi thử lại

Ý tưởng: access token hết hạn → server trả 401 → gọi refresh → lấy token mới → **phát lại** đúng request
vừa lỗi → người dùng không hề biết.

```js
api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const original = error.config || {}
    const retriable =
      error.response?.status === 401 && !original._retried && !skipsRefresh(original.url)
    if (!retriable) {
      return Promise.reject(error)
    }

    try {
      const token = await coordinator.refresh()
      original._retried = true
      original.headers.Authorization = `Bearer ${token}`
      return api(original)
    } catch {
      accessToken.value = null
      onSessionLost()
      return Promise.reject(error)
    }
  }
)
```

Ba "van an toàn" cần hiểu:

1. **`_retried`**: đánh dấu request đã thử lại một lần. Không có cờ này, nếu server vẫn trả 401 thì
   interceptor sẽ lặp vô hạn.
2. **`NO_REFRESH_PATHS`**: 401 từ `/auth/login` nghĩa là _sai mật khẩu_, không phải _token hết hạn_.
   Refresh ở đây vừa vô nghĩa vừa che mất thông báo lỗi. Danh sách gồm `/auth/login`, `/auth/register`,
   `/auth/forgot-password`, `/auth/reset-password`, `/auth/refresh`, `/auth/logout`.
3. **Lời gọi refresh dùng `axios` trần, không dùng `api`**:

   ```js
   const requestRefresh = async () => {
     const response = await axios.post(`${API_BASE_URL}/auth/refresh`, null, {
       headers: { 'Accept-Language': currentLocale() },
     })
     return response.data.data
   }
   ```

   Nếu refresh đi qua `api` và chính nó nhận 401 thì interceptor lại gọi refresh, gọi refresh...
   (vòng lặp). Dùng instance trần cắt vòng đó.

Khi refresh thất bại (cookie hết hạn/bị thu hồi), `onSessionLost()` chạy: xoá token và để store đưa
người dùng về trang login (xem 8.8).

## 8.7. Single-flight refresh: nhiều request 401 cùng lúc

### Vấn đề

Trang chủ bắn 4 request cùng lúc (feed, notifications, unread count, topics). Token vừa hết hạn, cả 4 cùng
nhận 401, cả 4 cùng chạy interceptor ở 8.6 và cùng gọi `/auth/refresh`. Nhưng refresh token **xoay
vòng**: mỗi lần dùng, nó được thay bằng cái mới và cái cũ bị vô hiệu. Request refresh thứ hai mang cookie
cũ nên server thấy "một refresh token đã dùng rồi được dùng lại" — dấu hiệu bị đánh cắp — và **thu hồi
cả phiên**. Người dùng bị đá ra ngoài chỉ vì mở trang.

### Giải pháp: chỉ cho **một** refresh bay cùng lúc

Mẫu thiết kế này tên là _single-flight_. Phiên bản nhỏ nhất để hiểu (chạy được trong Vitest):

```js
function singleFlight(task) {
  let inflight = null
  return () => {
    if (!inflight) {
      inflight = task().finally(() => {
        inflight = null
      })
    }
    return inflight
  }
}

const refresh = singleFlight(async () => 'token-moi')
const results = await Promise.all([refresh(), refresh(), refresh()])
// ['token-moi', 'token-moi', 'token-moi'] và task chỉ chạy đúng 1 lần
```

Cốt lõi: **lưu chính Promise đang chạy**; ai gọi tới khi nó chưa xong thì nhận lại đúng Promise đó; khi nó
xong (`finally`) thì xoá để lần sau chạy mới.

### Phiên bản thật: thêm cả liên-tab

Người dùng hay mở nhiều tab. Hai tab cùng hết hạn cùng lúc thì mỗi tab có biến `inflight` riêng, vấn đề
quay lại. [`refreshCoordinator.js`](../../frontend/src/shared/api/refreshCoordinator.js) xử lý bằng ba
công cụ của trình duyệt:

| Công cụ | Dùng để |
|---|---|
| Promise dùng chung (`inflight`) | gộp các request trong **cùng tab** |
| [Web Locks API](https://developer.mozilla.org/en-US/docs/Web/API/Web_Locks_API) (`navigator.locks`) | xếp hàng: mỗi lúc chỉ **một tab** được chạy refresh |
| [BroadcastChannel](https://developer.mozilla.org/en-US/docs/Web/API/BroadcastChannel) | tab thắng thông báo token mới cho các tab đang chờ, và báo logout |

Trích phần lõi:

```js
const run = async (startedAt) => {
  // Another tab refreshed while we waited for the lock: use its token instead of rotating again.
  if (remote && remote.at >= startedAt) return remote.token
  const token = await refresh()
  channel?.postMessage({ type: 'token', token, at: now() })
  return token
}

return {
  refresh() {
    if (!inflight) {
      const startedAt = now()
      const task = locks ? locks.request(lockName, () => run(startedAt)) : run(startedAt)
      inflight = Promise.resolve(task).finally(() => {
        inflight = null
      })
    }
    return inflight
  },
  // ...
}
```

Đọc từng bước: tab B gọi `refresh()` ở thời điểm `startedAt`, xin lock và phải chờ vì tab A đang giữ. Khi
A xong, nó `postMessage` token mới kèm thời điểm `at`. B có lock; trong `run` nó thấy `remote.at >=
startedAt` — token này sinh ra **sau** khi B bắt đầu cần — nên dùng luôn mà **không** gọi server. Đây là
lý do có tham số `startedAt`: để phân biệt token "mới thật" với token từ lần refresh cũ.

Hàm nhận `locks`, `channel`, `now` qua tham số (_dependency injection_) với giá trị mặc định là đồ thật.
Nhờ vậy [`refreshCoordinator.test.js`](../../frontend/src/shared/api/refreshCoordinator.test.js) truyền
bản giả của Web Locks và BroadcastChannel để test toàn bộ kịch bản hai tab mà không cần trình duyệt
(xem [bài 12](12-testing.md)).

## 8.8. Tránh vòng import: `configureSessionHooks`

`http.js` cần báo "đã refresh xong" / "phiên đã mất" cho store `auth`; còn store `auth` lại import
`http.js` để gọi API. Nếu `http.js` import store thì ta có **vòng import** (A import B, B import A), một
nguồn lỗi "undefined" khó hiểu. Giải pháp: `http.js` không biết store, chỉ cung cấp "ổ cắm":

```js
let onSessionRefreshed = () => {}
let onSessionLost = () => {}

export function configureSessionHooks({ refreshed, lost }) {
  onSessionRefreshed = refreshed || onSessionRefreshed
  onSessionLost = lost || onSessionLost
}
```

Và `main.js` cắm store vào sau khi Pinia đã tồn tại, qua
[`bindSessionHooks`](../../frontend/src/features/auth/store.js):

```js
export function bindSessionHooks(router) {
  const store = useAuthStore()
  configureSessionHooks({
    refreshed: ({ user }) => {
      store.setUser(user)
    },
    lost: () => {
      store.clearSession()
      if (router.currentRoute.value.meta.requiresAuth) {
        router.push({ path: '/login', query: { redirect: router.currentRoute.value.fullPath } })
      }
    },
  })
}
```

Mẫu "lớp thấp cung cấp hook, lớp cao đăng ký callback" giúp phụ thuộc chỉ đi **một chiều**: store → http.

## 8.9. Tầng `api.js` của từng feature và quy tắc "view không gọi API"

Mỗi feature có `api.js` rất mỏng, chỉ dịch "ý định" thành HTTP:

```js
export const authService = {
  login(credentials) {
    return api.post('/auth/login', credentials)
  },
  // ...
  getCurrentUser() {
    return api.get('/auth/me')
  },
}
```

Quy tắc của dự án: **component (view/page) không import `api.js`; chỉ store được gọi `api.js`.** Chuỗi
gọi luôn là `Page → store action → api.js → http.js`. Vì sao?

- Một nơi duy nhất xử lý `loading`, `error` và bóc dữ liệu.
- Đổi endpoint hay cấu trúc phản hồi chỉ sửa ở `api.js`/store, không đụng 14 trang.
- Test trang chỉ cần mock store hoặc mock `http.js` (xem `mount-smoke.test.js` ở bài 12).

Backend bọc dữ liệu trong "envelope" `{ success, message, data }`, nên store bóc bằng
`response.data.data` (lớp `.data` đầu là của axios, lớp thứ hai là của envelope):

```js
const response = await authService.login(credentials)
this.applySession(response.data.data)
```

## 8.10. Upload file và `Content-Type`

Khi `data` là `FormData`, bạn **không** nên đặt `Content-Type` thủ công: trình duyệt phải tự sinh
`multipart/form-data; boundary=...`. Vấn đề: instance của ta có mặc định `application/json`, và axios khi
thấy `FormData` + `application/json` sẽ **chuyển FormData thành JSON** (kết quả thực tế khi thử:
`{"file":{}}`, file biến mất). Chi tiết, cách dự án xử lý và cách gọn hơn nằm ở
[bài 11](11-settings-upload-admin.md).

## 8.11. Timeout và huỷ request (đọc thêm)

```js
const controller = new AbortController()

api.get('/search', { params: { q }, signal: controller.signal, timeout: 8000 }).catch((error) => {
  if (axios.isCancel(error)) return // bị huỷ có chủ đích, không phải lỗi
  throw error
})

controller.abort() // ví dụ: người dùng gõ tiếp, bỏ kết quả của lần gõ trước
```

`timeout` tính bằng mili giây; hết hạn thì request lỗi (không có `response`). `AbortController` hữu ích
cho tìm kiếm khi đang gõ và cho việc rời trang giữa chừng.

## 8.12. Lỗi hay gặp

| Triệu chứng | Nguyên nhân thường gặp |
|---|---|
| Đăng nhập sai mà trang cứ "nháy" rồi báo lỗi lạ | Quên loại `/auth/login` khỏi danh sách không-refresh, interceptor đi refresh |
| Vòng lặp request vô hạn | Thiếu cờ `_retried`, hoặc refresh đi qua chính instance có interceptor |
| Mở nhiều tab thì bị đăng xuất | Refresh token xoay vòng nhưng không có single-flight liên tab |
| Reload là bị đăng xuất | Chưa gọi `hydrate()` lúc khởi động, hoặc cookie refresh không được gửi (khác origin/`Path` sai) |
| `Cannot read properties of undefined (reading 'data')` | Bóc `response.data.data` khi request lỗi mạng (không có `response`) |
| Interceptor "không chạy" | Quên `return config` / quên `return Promise.reject(error)` |
| Upload ảnh mà server nhận body rỗng | `FormData` bị đổi thành JSON vì default `Content-Type` |
| Lỗi `undefined` khi import | Vòng import giữa `http.js` và store |

## 8.13. Tự kiểm tra

1. Vì sao lời gọi refresh dùng `axios` trần thay vì `api`?
2. Điều gì xảy ra nếu hai request refresh cùng lúc mang cùng một refresh token đã xoay vòng?
3. Access token trong memory khác gì `localStorage` về mặt XSS? Nó có miễn nhiễm XSS không?
4. `startedAt` trong `refreshCoordinator` dùng để làm gì? Nếu bỏ nó, tab B có thể dùng nhầm token nào?
5. Vì sao `errorMessage` dùng `?.`?
6. Vì sao `http.js` không import `useAuthStore`? Hook được cắm vào lúc nào, ở đâu?

## 8.14. Bài tập

1. **Mini single-flight.** Tạo `singleFlight.js` như mục 8.7 và viết test Vitest: ba lời gọi đồng thời
   chỉ chạy `task` một lần; sau khi xong, lời gọi tiếp theo chạy lần hai; nếu `task` bị reject thì lần
   gọi sau vẫn chạy được (không "kẹt" ở lỗi).
2. **Interceptor thêm header.** Viết interceptor gắn `X-Request-Id` (dùng `crypto.randomUUID()`), test
   bằng cách thay `api.defaults.adapter` như trong
   [`http.test.js`](../../frontend/src/shared/api/http.test.js).
3. **Phân loại lỗi.** Viết `describeError(error)` trả `'network' | 'validation' | 'unauthorized' |
   'server' | 'unknown'` dựa trên `error.response?.status`; viết test cho 5 trường hợp.
4. **Đọc code.** Trong `http.test.js` có test "does not try to refresh when login itself returns 401".
   Bỏ `/auth/login` khỏi `NO_REFRESH_PATHS` rồi chạy test: test nào đỏ, vì sao?
5. **Thử thách.** Thêm vào `errors.js` hàm `isNetworkError(error)`; dùng nó trong một store để hiển thị
   thông báo "mất kết nối" riêng thay vì thông báo chung.

## 8.15. Liên hệ dự án

- Request đi qua: Page → `useXxxStore().action()` → `features/xxx/api.js` → `api` trong
  [`http.js`](../../frontend/src/shared/api/http.js).
- Phiên: [`auth/store.js`](../../frontend/src/features/auth/store.js) (`hydrate`, `applySession`,
  `clearSession`, `logout`) + route guard [`guards.js`](../../frontend/src/app/router/guards.js).
- Test: [`http.test.js`](../../frontend/src/shared/api/http.test.js) và
  [`refreshCoordinator.test.js`](../../frontend/src/shared/api/refreshCoordinator.test.js).
- Phía server của cặp access/refresh nằm ở tài liệu Spring Boot của dự án (xem
  [learning-java-springboot](../learning-java-springboot/README.md)).

## Tài liệu tham khảo

- axios: <https://axios-http.com/docs/intro> (Interceptors, Handling Errors, Cancellation, Multipart)
- MDN Web Locks API, BroadcastChannel: <https://developer.mozilla.org/en-US/docs/Web/API/Web_Locks_API>
- RFC 9457 (Problem Details for HTTP APIs): <https://www.rfc-editor.org/rfc/rfc9457>
- OWASP, JSON Web Token / session management cheat sheets: <https://cheatsheetseries.owasp.org/>

Trước: [07. Pinia](07-pinia-state.md) | Sau: [09. Composable](09-composables.md)
