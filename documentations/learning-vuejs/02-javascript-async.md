# 02. JavaScript bất đồng bộ

> Mục tiêu: hiểu mọi `async` / `await` trong `features/*/api.js` và `features/*/store.js`, và biết
> viết đúng các mẫu "gọi API trong store" mà dự án dùng.
>
> Tài liệu gốc: [MDN: Using promises](https://developer.mozilla.org/en-US/docs/Web/JavaScript/Guide/Using_promises),
> [MDN: async function](https://developer.mozilla.org/en-US/docs/Web/JavaScript/Reference/Statements/async_function).

## 2.1. Vì sao cần bất đồng bộ

### Khái niệm

JavaScript chạy **một luồng duy nhất**. Gọi API mà chờ kiểu đồng bộ thì toàn bộ giao diện đứng
hình cho tới khi có phản hồi: không cuộn được, không bấm được.

Giải pháp: gửi yêu cầu, **tiếp tục làm việc khác**, khi có kết quả thì xử lý sau. Cơ chế
"xử lý sau" đó là **Promise**.

## 2.2. Promise

### Khái niệm

Một `Promise` đại diện cho "một giá trị sẽ có trong tương lai", với ba trạng thái:

```
pending (đang chờ)  ->  fulfilled (thành công)   hoặc   rejected (thất bại)
```

Sau khi đã fulfilled hoặc rejected (gọi chung là **settled**) thì không đổi nữa.

### Ví dụ chạy được

```js
const wait = (ms, value) => new Promise((resolve) => setTimeout(() => resolve(value), ms))

wait(100, 'xong')
  .then((v) => console.log(v))               // thành công
  .catch((e) => console.error(e))            // thất bại
  .finally(() => console.log('luôn chạy'))   // dù thành công hay thất bại
```

`.then()` trả về **Promise mới**, nên xâu chuỗi được. Đây là gốc rễ của `async/await` ở mục 2.3.

### Liên hệ dự án: tầng `api.js` trả về Promise

Mọi hàm trong [`features/threads/api.js`](../../frontend/src/features/threads/api.js) **trả về
Promise** (axios `api.get(...)` trả Promise):

```js
export const threadService = {
  fetchThreads(page = 0, size = PER_PAGE, sortBy = 'createdAt', sortDir = 'DESC') {
    return api.get('/threads', {
      params: { page, size, sortBy, sortDir },
    })
  },

  getThreadDetail(threadId) {
    return api.get(`/threads/${threadId}`)
  },
}
```

Tầng `api.js` **không xử lý lỗi và không đụng vào state**: nó chỉ mô tả "gọi endpoint nào, với tham
số gì". Xử lý kết quả thuộc về store (bài 07). Muốn biết frontend gọi những API nào chỉ cần mở các
file `api.js`.

## 2.3. async / await

### Khái niệm

`await` tạm dừng **hàm đang chạy** cho tới khi Promise xong, nhưng **không** chặn phần còn lại của
ứng dụng. Nó chỉ là cách viết dễ đọc hơn của `.then()`.

```js
// Kiểu .then: lồng nhiều tầng khó đọc
function login(credentials) {
  return authService.login(credentials).then((response) => {
    return response.data.data
  })
}

// Kiểu async/await: đọc như code tuần tự
async function login(credentials) {
  const response = await authService.login(credentials)
  return response.data.data
}
```

Hai quy tắc:

- `await` chỉ dùng được **bên trong** hàm `async` (hoặc ở cấp cao nhất của một ES module).
- Hàm `async` **luôn** trả về Promise, kể cả khi bạn `return` một giá trị thường (nó được bọc lại).

### Ví dụ chạy được

```js
async function f() { return 1 }
console.log(f())                  // Promise { 1 }, KHÔNG phải 1
console.log(await f())            // 1 (top-level await trong file .mjs)
```

## 2.4. Xử lý lỗi với try/catch/finally

### Mẫu chuẩn trong mọi store của dự án

[`topics/store.js`](../../frontend/src/features/topics/store.js) là phiên bản gọn nhất:

```js
async fetchTopics() {
  this.loading = true                  // (1) bật trạng thái tải
  this.error = null                    // (2) xoá lỗi cũ
  try {
    const response = await topicService.fetchTopics()
    this.items = response.data.data || []
    return this.items
  } catch (error) {
    this.error = errorMessage(error, t('miscUi.stores.loadTopicsFailed'))
    throw error                        // (3) ném tiếp để component biết
  } finally {
    this.loading = false               // (4) LUÔN tắt loading
  }
}
```

Bốn điểm cần học:

1. `loading` bật **trước** khi gọi, component hiện spinner và khoá nút bấm.
2. Xoá lỗi cũ, tránh hiển thị lỗi của lần thử trước.
3. `throw error` sau khi lưu vào state: store giữ thông điệp lỗi để hiển thị, **đồng thời** component
   gọi action vẫn biết đã thất bại (để không chuyển trang, để hiện toast). Bỏ `throw` thì component
   tưởng thành công.
4. `finally` đảm bảo `loading` luôn tắt, kể cả khi lỗi. Quên là spinner quay mãi.

Hàm [`errorMessage`](../../frontend/src/shared/api/errors.js) lấy `error.response.data.message` do
backend trả về (theo chuẩn RFC 9457 problem details), nếu không có (mất mạng) thì dùng chuỗi dự phòng
đã dịch.

### Lỗi hay gặp: promise bị bỏ rơi

```js
const onClick = () => { threadStore.deleteThread(id) }        // không await, không catch
```

Nếu `deleteThread` lỗi, bạn nhận "Unhandled promise rejection" trong console và người dùng không thấy
gì. Một trong hai: `await` trong hàm `async` có `try/catch`, hoặc `.catch()`. Mẫu của dự án trong
trang:

```js
const deleteThread = async () => {
  try {
    await threadStore.deleteThread(threadId.value)
    router.push('/home')
  } catch (error) {
    notification.error(errorMessage(error, t('threadsUi.errors.deleteThread')))
  }
}
```

(`features/threads/pages/ThreadDetailPage.vue`.) Chú ý `router.push` nằm **sau** `await`, nên chỉ
chạy khi xoá thành công. Đây là lý do store phải `throw`.

## 2.5. Bẫy: quên `await`, và `forEach` với async

```js
const response = authStore.login(creds)    // response là Promise, KHÔNG phải dữ liệu
console.log(response.data)                 // undefined
```

Trong vòng lặp:

```js
// SAI: forEach không chờ callback async
const items = [1, 2, 3]
let sum = 0
items.forEach(async (n) => { sum = await Promise.resolve(sum + n) })
console.log(sum)       // 0, in ra TRƯỚC khi cộng xong

// ĐÚNG: tuần tự
for (const n of items) { sum = await Promise.resolve(sum + n) }

// ĐÚNG: song song
const doubled = await Promise.all(items.map(async (n) => n * 2))
```

(MDN ghi rõ: `forEach` mong đợi hàm đồng bộ, không chờ Promise.)

## 2.6. Chạy song song

```js
// Tuần tự: tổng thời gian = a + b
const threads = await threadService.fetchThreads()
const topics  = await topicService.fetchTopics()

// Song song: tổng = cái chậm nhất
const [threadsRes, topicsRes] = await Promise.all([
  threadService.fetchThreads(),
  topicService.fetchTopics(),
])
```

| Hàm | Khi nào hoàn thành | Dùng khi |
|---|---|---|
| `Promise.all` | tất cả thành công; **lỗi ngay khi một cái lỗi** | các lời gọi độc lập, thiếu một cái là vô nghĩa |
| `Promise.allSettled` | tất cả đã xong (thành công hoặc lỗi), không bao giờ reject | muốn kết quả từng cái |
| `Promise.race` | cái đầu tiên xong (thành công hoặc lỗi) | timeout |
| `Promise.any` | cái đầu tiên **thành công** | thử nhiều nguồn dự phòng |

Chỉ song song khi các lời gọi **không phụ thuộc nhau**. Trang
[`ThreadDetailPage.vue`](../../frontend/src/features/threads/pages/ThreadDetailPage.vue) đang gọi
tuần tự `await topicStore.fetchTopics()` rồi `await threadStore.getThreadDetail(id)`. Hai việc này
độc lập nên có thể song song; nhưng nếu `fetchTopics` lỗi thì hiện tại thread không được tải. Đó là
đánh đổi thật khi thiết kế, xem bài tập 5.

## 2.7. Race condition và cách dự án xử lý

### Vấn đề

Người dùng bấm chuyển trang hoặc đổi sắp xếp liên tục. Request 1 gửi trước nhưng mạng chậm, request 2
gửi sau lại về trước. Kết quả: dữ liệu **cũ** của request 1 về sau và ghi đè lên dữ liệu **mới**.
Giao diện hiển thị sai mà không báo lỗi gì.

### Cách xử lý: đánh số thứ tự

[`threads/store.js`](../../frontend/src/features/threads/store.js):

```js
let detailRequestSeq = 0
let listRequestSeq = 0        // biến ở cấp module, ngoài store

async fetchThreads(page = 0, size = PER_PAGE, append = false) {
  const requestId = ++listRequestSeq           // (1) đánh số cho lần gọi này
  this.loading = true
  this.error = null
  this.searchQuery = ''
  try {
    const response = await threadService.fetchThreads(page, size, this.sortBy, this.sortDir)
    if (requestId !== listRequestSeq) return   // (2) có request mới hơn -> BỎ kết quả này
    this._applyPageResponse(response.data.data, append)
  } catch (error) {
    if (requestId !== listRequestSeq) return   // (3) lỗi của request cũ cũng bỏ qua
    this.error = errorMessage(error, t('threadsUi.errors.fetchThreads'))
    throw error
  } finally {
    if (requestId === listRequestSeq) {        // (4) chỉ request mới nhất được tắt loading
      this.loading = false
    }
  }
}
```

Mỗi lần gọi nhận một số tăng dần. Khi kết quả về, so số của mình với số mới nhất: không khớp nghĩa là
lỗi thời, bỏ qua toàn bộ.

Điểm (4) tinh tế: nếu request cũ tắt `loading`, spinner biến mất trong khi request mới vẫn đang chạy.

### Vì sao biến đếm nằm ngoài `state`

Nó là chi tiết cài đặt, không cần hiển thị, và không cần reactive. Hệ quả: `$reset()` của Pinia
**không** reset được nó. Vì vậy store có thêm action `onSessionReset()` để tăng các biến đếm,
nhờ đó phản hồi đến muộn sau khi đăng xuất cũng bị loại (bài 07, mục 7.8):

```js
onSessionReset() {
  listRequestSeq += 1
  detailRequestSeq += 1
},
```

### Cách khác: huỷ request thật sự

Cách đánh số vẫn để request chạy hết, chỉ bỏ kết quả. Cách còn lại là **huỷ** request bằng
`AbortController` (cả `fetch` lẫn axios đều nhận `signal`):

```js
const controller = new AbortController()
fetch('/api/threads', { signal: controller.signal })
controller.abort()          // fetch bị reject với AbortError
```

Vue 3.5 có `onWatcherCleanup` để gắn việc huỷ vào `watch` (bài 05). Dự án chọn cách đánh số vì nó
đơn giản và hoạt động giống nhau ở mọi store.

Đây là mẫu nên áp dụng cho **mọi** danh sách có tìm kiếm hoặc phân trang. `comments/store.js` dùng
cùng cách (`fetchRequestSeq`); `search/store.js` đơn giản hơn: chỉ chặn `loadMore` chồng chéo bằng
`if (!this.hasMore || this.loading) return`, còn `search()` mới thì chưa chặn phản hồi cũ về muộn. Một
chỗ có thể cải thiện.

## 2.8. Fetch API và vì sao dùng axios

```js
const res = await fetch('/api/threads')
if (!res.ok) throw new Error('HTTP ' + res.status)    // fetch KHÔNG tự ném lỗi khi 4xx/5xx
const data = await res.json()                         // đọc body cũng là bất đồng bộ
```

`fetch` chỉ reject khi lỗi mạng hoặc yêu cầu sai; mã 404, 500 vẫn là fulfilled, bạn phải tự kiểm tra
`response.ok`. Dự án dùng axios (bài 08): tự ném lỗi với 4xx/5xx, tự parse JSON, có interceptor để
gắn token và tự refresh khi gặp 401.

## 2.9. Vòng lặp sự kiện (tóm tắt)

```js
console.log('1')
setTimeout(() => console.log('2'), 0)
Promise.resolve().then(() => console.log('3'))
console.log('4')
// In ra: 1, 4, 3, 2
```

Thứ tự: code đồng bộ chạy hết -> **microtask** (callback của Promise) -> rồi mới đến **task**
(`setTimeout`, sự kiện). Hiểu điều này giúp giải thích `nextTick()` của Vue (bài 05): Vue gom các cập
nhật DOM và chạy chúng ở microtask.

## 2.10. setTimeout và dọn dẹp

[`useNotification.js`](../../frontend/src/shared/composables/useNotification.js) hẹn giờ tự ẩn toast:

```js
const timeout = duration || defaultDuration[type.toUpperCase()] || 3000
setTimeout(() => remove(id), timeout)
```

và xoá theo **id**, không theo vị trí:

```js
notifications.value = notifications.value.filter((n) => n.id !== id)
```

Nếu xoá theo chỉ số, khi nhiều toast cùng tồn tại và một cái biến mất giữa chừng, các chỉ số lệch và
xoá nhầm cái khác.

Quy tắc: thứ gì đăng ký (`setTimeout`, `setInterval`, `addEventListener`, WebSocket) thì phải
huỷ khi không còn dùng (`clearTimeout`...). Trong component, huỷ ở `onBeforeUnmount` (bài 05).
(Toast là state toàn cục sống suốt ứng dụng nên không cần huỷ timer này.)

## Tự kiểm tra

**1.** Bỏ `throw error` khỏi `catch` trong `authStore.login`
([`auth/store.js`](../../frontend/src/features/auth/store.js)). Đăng nhập sai mật khẩu thì giao diện
hành xử sai thế nào?

<details><summary>Đáp án</summary>

`login()` trả về `undefined` thay vì ném lỗi, nên trang đăng nhập coi như thành công: chuyển trang (hoặc
hiện toast "thành công") dù chưa có phiên. `this.error` vẫn được set nhưng luồng điều khiển ở component
đã đi sai nhánh.
</details>

**2.** Bỏ `finally { this.loading = false }`. Điều gì xảy ra khi mất mạng?

<details><summary>Đáp án</summary>

`catch` chạy nhưng `loading` vẫn `true`: spinner quay mãi, nút bị `:disabled` mãi, người dùng phải F5.
</details>

**3.** Vì sao `threads/store.js` cần **cả** `listRequestSeq` lẫn `detailRequestSeq`, không dùng chung một biến?

<details><summary>Đáp án</summary>

Danh sách và chi tiết là hai luồng độc lập. Nếu dùng chung, mở một thread (tăng biến đếm) sẽ làm kết
quả danh sách đang tải bị coi là "cũ" và bị bỏ, và ngược lại.
</details>

**4.** Dự đoán thứ tự in ra:
```js
console.log('a')
setTimeout(() => console.log('b'))
queueMicrotask(() => console.log('c'))
;(async () => { console.log('d'); await null; console.log('e') })()
console.log('f')
```

<details><summary>Đáp án</summary>

`a, d, f, c, e, b`. `await null` đẩy phần sau vào microtask (sau `c` vì `c` xếp hàng trước), `setTimeout`
là task nên chạy sau cùng. Chạy thử để kiểm chứng.
</details>

**5.** Viết lại đoạn tải trang chi tiết để lấy topics và thread song song, nhưng việc topics lỗi
**không** làm thread mất. (Gợi ý: `Promise.allSettled`.)

<details><summary>Đáp án</summary>

```js
const [topicsResult, threadResult] = await Promise.allSettled([
  topicStore.fetchTopics(),
  threadStore.getThreadDetail(id),
])
if (threadResult.status === 'rejected') throw threadResult.reason
// topicsResult lỗi thì bỏ qua: store đã giữ topicStore.error
```
</details>

**6.** Viết `sleep(ms)` trả Promise, rồi `retry(fn, times)` gọi lại `fn` tối đa `times` lần, chờ 200ms
giữa các lần, ném lỗi cuối nếu hết lượt.

<details><summary>Đáp án</summary>

```js
const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))
async function retry(fn, times) {
  let lastError
  for (let i = 0; i < times; i++) {
    try { return await fn() } catch (e) { lastError = e; await sleep(200) }
  }
  throw lastError
}
```
</details>

## Liên hệ dự án

- Đọc [`features/search/store.js`](../../frontend/src/features/search/store.js): action `_load` có
  đủ bốn điểm của mục 2.4. Chỗ nào nó chặn việc gọi chồng chéo? (`loadMore` kiểm tra `this.loading`.)
- Mở [`shared/api/refreshCoordinator.js`](../../frontend/src/shared/api/refreshCoordinator.js) sau khi
  học bài 08: đó là ví dụ nâng cao về dùng **một** Promise chung cho nhiều người gọi (single-flight).

---

Trước: [01. JavaScript cơ bản](01-javascript-basics.md) | Tiếp: [03. Vue cơ bản](03-vue-basics.md)
