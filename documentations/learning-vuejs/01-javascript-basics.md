# 01. JavaScript cơ bản

> Mục tiêu: nắm phần JavaScript mà Vue dùng hằng ngày, đủ để đọc hiểu mọi file trong
> `frontend/src/shared/utils/`, `frontend/src/shared/constants/` và phần logic của các `store.js`.
>
> Tài liệu gốc để đối chiếu: [MDN JavaScript Guide](https://developer.mozilla.org/en-US/docs/Web/JavaScript/Guide).

Cách chạy ví dụ trong bài: tạo file `demo.mjs`, rồi
`docker run --rm -v "$PWD":/w -w /w node:24-alpine node demo.mjs` (xem README). Hoặc dán vào Console
của trình duyệt (F12).

## 1.1. Khai báo biến

### Khái niệm

```js
const PER_PAGE = 10      // không gán lại được   <- DÙNG MẶC ĐỊNH
let count = 0            // gán lại được
var old = 1              // cũ, TRÁNH DÙNG
```

### Vì sao

`var` có phạm vi theo hàm và cơ chế hoisting (khai báo bị "kéo lên đầu"), gây nhiều lỗi khó hiểu.
`let` và `const` có phạm vi theo khối `{ }`. Quy tắc: **luôn bắt đầu bằng `const`**, chỉ đổi sang
`let` khi thực sự cần gán lại.

### Ví dụ chạy được

`const` chỉ khoá **việc gán lại**, không khoá nội dung:

```js
const arr = [1, 2]
arr.push(3)          // HỢP LỆ: nội dung đổi được
console.log(arr)     // [1, 2, 3]

try {
  arr = [4]          // gán lại thì lỗi
} catch (e) {
  console.log(e.name)   // TypeError
}
```

### Lỗi hay gặp

- Tưởng `const` làm object "bất biến". Muốn đóng băng thật phải dùng `Object.freeze`, nhưng hiếm khi cần.
- Dùng `let` cho mọi thứ "cho chắc". Đọc code thấy `const` là biết biến đó không bị gán lại, đỡ phải
  dò cả hàm.

### Liên hệ dự án

Trong Pinia và Vue, bạn gặp `const` ở mọi nơi mà dữ liệu vẫn đổi được: `const count = ref(0)` rồi
`count.value++` (bài 05), hay `const threadStore = useThreadStore()` rồi `threadStore.threads = [...]`
(bài 07). Biến chỉ trỏ tới "hộp"; nội dung hộp đổi thoải mái.

## 1.2. Kiểu dữ liệu

### Khái niệm

JavaScript có **7 kiểu nguyên thuỷ (primitive)** cộng với `object`:

```js
const s = 'chuỗi'          // string
const n = 42               // number (không phân biệt int/float)
const b = true             // boolean
const u = undefined        // undefined: chưa gán giá trị
const nul = null           // null: cố ý để trống
const big = 9007123456789n // bigint: số nguyên rất lớn
const sym = Symbol('id')   // symbol: khoá duy nhất

const obj = { a: 1 }       // object: kiểu duy nhất KHÔNG phải primitive
const arr = [1, 2, 3]      // array, thực chất cũng là object
```

Dự án chủ yếu dùng `string`, `number`, `boolean`, `null`/`undefined` và `object`.

### Hai cái bẫy kinh điển

```js
console.log(typeof null)        // 'object'  <- lỗi lịch sử, không sửa được vì sẽ phá web cũ
try { 1n + 1 } catch (e) { console.log(e.name) }   // TypeError: bigint và number không trộn được
```

### Giá trị falsy và truthy

Khi đưa vào `if`, những giá trị sau được coi là `false`: `false`, `0`, `-0`, `0n`, `''`, `null`,
`undefined`, `NaN`. **Mọi giá trị còn lại là truthy**, kể cả `'0'`, `'false'`, `[]` và `{}`.

```js
console.log(!!'0', !![], !!{})     // true true true
console.log(!!'', !!0, !!NaN)      // false false false
```

Đây là nền tảng của mẫu viết tắt:

```js
if (!text) return ''                       // shared/utils/string.js
{{ thread.commentCount || 0 }}             <!-- ThreadCard.vue -->
```

### `||` và `??`: khác nhau ở đâu

```js
console.log(0 || 10)         // 10  : `||` thay MỌI giá trị falsy
console.log(0 ?? 10)         // 0   : `??` chỉ thay null và undefined
console.log('' ?? 'mặc định')  // ''
```

Khi `0` hoặc chuỗi rỗng là giá trị hợp lệ (số lượng, kích thước trang), dùng `??`. Dự án dùng đúng
như vậy: `this.unreadCount = response.data.data.unreadCount ?? 0` trong
[`features/notifications/store.js`](../../frontend/src/features/notifications/store.js).

### So sánh: luôn dùng `===`

```js
console.log(1 == '1')     // true  : ép kiểu ngầm, khó lường
console.log(1 === '1')    // false : so sánh cả kiểu  <- DÙNG CÁI NÀY
```

Bẫy thực tế trong dự án: tham số route `params.id` luôn là **chuỗi**, còn id từ API là **số**.
Vì vậy code có hàm [`isSameUser`](../../frontend/src/shared/utils/user.js) ép về `Number` trước khi so:

```js
export function isSameUser(currentUserId, ownerId) {
  if (currentUserId == null || ownerId == null) return false
  return Number(currentUserId) === Number(ownerId)
}
```

(`x == null` là trường hợp **duy nhất** nên dùng `==`: nó đúng với cả `null` lẫn `undefined`.)

## 1.3. Template literal

```js
const id = 5
console.log(`/thread/${id}`)          // '/thread/5'
console.log(`Bearer ${'abc'}`)        // 'Bearer abc'
```

Dùng dấu backtick, chèn biểu thức bằng `${}`, viết được nhiều dòng. Dự án dùng để dựng URL:
`api.get(`/threads/${threadId}`)` trong [`features/threads/api.js`](../../frontend/src/features/threads/api.js).

Lỗi hay gặp: dùng nháy đơn `'/thread/${id}'` thì `${id}` **không** được thay, ra đúng chuỗi đó.

## 1.4. Hàm

### Khái niệm

```js
// Khai báo thường (có giá trị mặc định cho tham số)
function truncateText(text, maxLength = 100) {
  if (!text) return ''
  if (text.length <= maxLength) return text
  return text.substring(0, maxLength).trim() + '...'
}

// Arrow function: dạng dùng nhiều nhất cho callback
const double = (x) => x * 2           // một biểu thức: TỰ ĐỘNG return

// Arrow có thân hàm: phải viết return
const remove = (list, id) => {
  return list.filter((n) => n.id !== id)
}

// Trả về object: bọc trong ngoặc tròn, nếu không {} bị hiểu là thân hàm
const make = (id) => ({ id })
```

Hàm `truncateText` ở trên là code thật ở
[`shared/utils/string.js`](../../frontend/src/shared/utils/string.js).

### Early return

Hàm trên dùng **early return**: xử lý các trường hợp "ngoại lệ" ở đầu rồi thoát, phần chính của
hàm khỏi bị lồng nhiều tầng `if`. Gặp ở khắp dự án, ví dụ `if (!this.hasMore || this.loading) return`
trong [`search/store.js`](../../frontend/src/features/search/store.js).

### Khác biệt then chốt: `this`

Arrow function **không có `this` riêng**, nó mượn `this` của phạm vi bao ngoài. Hệ quả: trong
**Pinia options store**, mỗi action phải viết dạng **method** hoặc `function` thường để `this` trỏ
vào store; còn callback bên trong action thì dùng arrow để vẫn "thấy" `this` đó.

```js
actions: {
  async fetchTopics() {            // method: this = store
    const response = await topicService.fetchTopics()
    this.items = response.data.data || []
  },
  // SAI: arrow ở cấp action -> this không phải store
  // fetchTopics: async () => { this.items = [] },
}
```

## 1.5. Mảng và các method quan trọng

```js
const arr = [1, 2, 3, 4, 5]

arr.map((x) => x * 2)              // [2, 4, 6, 8, 10]  biến đổi từng phần tử
arr.filter((x) => x > 2)           // [3, 4, 5]         lọc
arr.find((x) => x === 3)           // 3                 phần tử đầu tiên khớp (không có -> undefined)
arr.findIndex((x) => x === 3)      // 2                 (không có -> -1)
arr.some((x) => x > 4)             // true              có ít nhất một
arr.every((x) => x > 0)            // true              tất cả đều thoả
arr.includes(3)                    // true
arr.reduce((sum, x) => sum + x, 0) // 15                gộp thành một giá trị
arr.forEach((x) => console.log(x)) // duyệt, không trả về gì
```

### Mutating và non-mutating

`map`, `filter`, `slice`, `concat` **trả về mảng mới**, không sửa mảng gốc. `push`, `splice`,
`sort`, `reverse` **sửa tại chỗ**. ES2023 có bản không sửa gốc của chúng: `toSorted()`, `toReversed()`,
`toSpliced()`, `with()`.

```js
const a = [3, 1, 2]
console.log(a.toSorted(), a)    // [1, 2, 3] [3, 1, 2]  a không đổi
a.sort()
console.log(a)                  // [1, 2, 3]            a bị đổi
```

Vue phản ứng với cả hai kiểu (xem bài 05), nhưng **tạo mảng mới rồi gán lại** cho code dễ theo dõi
hơn, nhất là trong store. Ví dụ thật trong
[`notifications/store.js`](../../frontend/src/features/notifications/store.js):

```js
this.items = this.items.map((item) =>
  Number(item.id) === Number(id) ? { ...item, ...updated } : item
)
```

### Lỗi hay gặp

- `forEach(async ...)` không chờ (bài 02, mục 2.5).
- Quên `return` trong `map` với arrow có thân hàm `{ }` -> ra mảng toàn `undefined`.
- `find` trả `undefined` khi không thấy; đọc `.id` của nó thì lỗi. Dùng `?.` (mục 1.8).

## 1.6. Spread và Rest

### Spread `...`: trải phần tử ra

```js
const a = [1, 2]
const b = [...a, 3]                   // [1, 2, 3]

const o1 = { name: 'a' }
const o2 = { ...o1, age: 5 }          // { name: 'a', age: 5 }
const o3 = { ...o1, name: 'b' }       // { name: 'b' }  khoá viết sau ghi đè khoá trước
```

Spread chỉ sao chép **nông (shallow)**: object lồng bên trong vẫn là cùng một tham chiếu. Muốn sao
chép sâu dùng `structuredClone(obj)`.

Ví dụ thật, `_applyPageResponse` trong
[`threads/store.js`](../../frontend/src/features/threads/store.js):

```js
this.threads = append ? [...this.threads, ...content] : content
```

Đọc là: nếu đang tải thêm (cuộn vô hạn, `append = true`) thì **nối** dữ liệu mới vào cuối danh
sách cũ; không thì thay thế hoàn toàn.

### Rest: gom phần còn lại

```js
const { id, ...rest } = { id: 1, a: 2, b: 3 }    // rest = { a: 2, b: 3 }
function f(first, ...others) {}                  // others là mảng các tham số còn lại
```

## 1.7. Destructuring: cực kỳ quan trọng

```js
// Object
const { title, body } = { title: 'Hi', body: '...' }

// Đổi tên
const { data: responseData } = response

// Giá trị mặc định (chỉ áp dụng khi giá trị là undefined)
const { size = 10 } = params

// Lồng nhau
const { content, number, totalPages } = response.data.data

// Mảng
const [first, second] = [10, 20]
```

Dòng "lồng nhau" là code thật trong
[`comments/store.js`](../../frontend/src/features/comments/store.js): lấy một lúc ba trường từ
response phân trang của Spring (`content`, `number`, `totalPages`).

Destructuring ngay ở tham số hàm, kèm giá trị mặc định cho cả object:

```js
export function connectInboxSocket(token, handlers = {}) {
  const { onMessage, onConnected } = handlers
}
```

(`shared/api/wsClient.js`.) Có `= {}` nên gọi `connectInboxSocket(token)` không truyền `handlers`
vẫn không lỗi.

Cảnh báo cho các bài sau: destructuring một object **reactive** của Vue hoặc store của Pinia sẽ
**đứt liên kết reactive** (bài 05, 07). Với object thường thì hoàn toàn an toàn.

## 1.8. Optional chaining `?.` và nullish `??`

```js
const user = null
console.log(user?.id)                  // undefined, KHÔNG lỗi
console.log(user?.profile?.avatar)     // đi sâu nhiều tầng vẫn an toàn
const fn = undefined
fn?.()                                 // chỉ gọi nếu fn tồn tại
console.log(user?.name ?? 'Ẩn danh')   // kết hợp với ?? để có giá trị dự phòng
```

Ví dụ thật:

```js
authStore.user?.avatar                           // DefaultLayout.vue
onMessage?.(JSON.parse(message.body))            // wsClient.js
return error?.response?.data?.message || fallback   // shared/api/errors.js
```

Hàm cuối là [`errorMessage`](../../frontend/src/shared/api/errors.js). Cần **cả hai** `?.`: lỗi mạng
(timeout, mất kết nối) không có `error.response`; đến `error.response.data` là ném `TypeError` ngay
trong `catch`, che mất lỗi gốc.

## 1.9. Object

```js
const user = { id: 1, username: 'hieult' }

user.username                  // truy cập bằng dấu chấm
user['username']               // bằng khoá động, vd user[key]

const id = 1
const obj = { id }             // viết tắt: { id: id }

const key = 'role'
const o = { [key]: 'ADMIN' }   // tên khoá động: { role: 'ADMIN' }

Object.keys(user)              // ['id', 'username']
Object.values(user)
Object.entries(user)           // [['id', 1], ['username', 'hieult']]
```

Mẫu "bảng tra" gọn hơn chuỗi `if/else`, và là cách dự án khai báo các service API:

```js
export const topicService = {
  fetchTopics() {
    return api.get('/topics')
  },

  deleteTopic(topicId) {
    return api.delete(`/admin/topics/${topicId}`)
  },
}
```

(Trích hai method từ `features/topics/api.js`. Object chứa các method; xem bài 08.)

## 1.10. JSON

```js
const text = JSON.stringify({ id: 1, name: 'a' })   // '{"id":1,"name":"a"}'
const obj = JSON.parse(text)                        // object trở lại
```

**`JSON.parse` ném lỗi nếu chuỗi không hợp lệ**, nên khi đọc dữ liệu không tin cậy (localStorage,
người dùng có thể sửa tay) phải bọc `try/catch`:

```js
function safeParse(text) {
  try {
    return JSON.parse(text)
  } catch {
    return null
  }
}
console.log(safeParse('{bad'))     // null, không làm sập ứng dụng
```

Lưu ý: `JSON.stringify` bỏ qua `undefined` và hàm, và biến `Date` thành chuỗi. Axios tự lo
stringify/parse JSON cho bạn.

## 1.11. localStorage và các nơi lưu dữ liệu trên trình duyệt

```js
localStorage.setItem('language', 'vi')    // chỉ lưu được CHUỖI
localStorage.getItem('language')          // null nếu không có
localStorage.removeItem('language')
```

Dữ liệu tồn tại qua các lần đóng mở trình duyệt, cùng origin thì mọi tab thấy chung.

Dự án **chỉ** dùng localStorage cho lựa chọn ngôn ngữ (`LOCALE_STORAGE_KEY = 'language'` trong
[`shared/i18n/index.js`](../../frontend/src/shared/i18n/index.js)). **Access token không nằm ở
đó** mà nằm trong bộ nhớ: [`shared/api/session.js`](../../frontend/src/shared/api/session.js) chỉ
có một `ref(null)`.

| Nơi lưu | JavaScript đọc được | Sống qua F5 | Phù hợp cho |
|---|---|---|---|
| Biến trong bộ nhớ (`ref`) | có | không | access token ngắn hạn |
| `localStorage` | có | có | tuỳ chọn giao diện (ngôn ngữ, theme) |
| Cookie `HttpOnly` | **không** | có | refresh token (chỉ server đặt và đọc) |

> **Vì sao bảo mật**: mọi thứ JavaScript đọc được thì một lỗ hổng XSS cũng đọc được. Token dài hạn
> để trong `localStorage` là mất ngay khi có XSS. Dự án giữ access token ngắn hạn trong bộ nhớ và
> refresh token trong cookie HttpOnly (bài 08). Đồng thời lọc HTML bằng DOMPurify (bài 10).

## 1.12. Module: import / export

```js
// export có tên: một file nhiều export
export function truncateText() {}
export const PER_PAGE = 10
import { truncateText, PER_PAGE } from '@/shared/utils/string.js'

// export mặc định: một file một export chính
export default api
import api from '@/shared/api/http.js'

// đổi tên khi import
import { formatDateTime as formatDate } from '@/shared/utils/format.js'

// import cả hai loại
import i18n, { applyLocale } from '@/shared/i18n/index.js'
```

Hai điểm riêng của dự án:

- **Alias `@`** trỏ tới `src/` (cấu hình trong `vite.config.js`).
- **Phần mở rộng `.js` luôn được viết rõ** trong import (`'@/features/auth/store.js'`).
  File `.vue` cũng vậy: `import AppToaster from '@/shared/ui/AppToaster.vue'`.

`import` là **tĩnh** (xử lý khi build). Muốn tải theo yêu cầu dùng `import()` động, trả về Promise.
Router dùng đúng cách này để tách mỗi trang thành một file riêng (bài 06), còn i18n dùng để chỉ tải
file ngôn ngữ vi/ja khi cần.

### Lỗi hay gặp

- Nhầm `import x from` (export default) với `import { x } from` (export có tên): báo lỗi
  "does not provide an export named ...".
- Import vòng (A import B, B import A) gây giá trị `undefined` khó hiểu. Dự án tránh bằng cách để
  `http.js` không import store: store "cắm" hook vào `http.js` qua `configureSessionHooks`.

## Tự kiểm tra

Đáp án nằm trong thẻ mở rộng, hãy tự trả lời trước khi mở.

**1.** `truncateText('abc', 10)` và `truncateText('', 10)` trả về gì? Dòng nào xử lý trường hợp thứ hai?

<details><summary>Đáp án</summary>

`'abc'` (ngắn hơn giới hạn, trả nguyên) và `''`. Trường hợp thứ hai do `if (!text) return ''`:
chuỗi rỗng là falsy.
</details>

**2.** Viết `formatCount(n)`: trả `'999+'` nếu `n > 999`, ngược lại trả `String(n)`.

<details><summary>Đáp án</summary>

```js
const formatCount = (n) => (n > 999 ? '999+' : String(n))
```
</details>

**3.** Đoạn `this.threads = append ? [...this.threads, ...content] : content`: mỗi nhánh xảy ra ở
tình huống nào của giao diện?

<details><summary>Đáp án</summary>

`append = true`: cuộn xuống cuối, tải trang kế (`loadMoreThreads`), nối vào danh sách đang hiển thị.
`append = false`: tải trang đầu, đổi sắp xếp hoặc tìm kiếm mới, thay toàn bộ danh sách.
</details>

**4.** Kết quả của `[0, '', null, 5].map((x) => x ?? 'N')` và `[0, '', null, 5].map((x) => x || 'N')`?

<details><summary>Đáp án</summary>

`[0, '', 'N', 5]` và `['N', 'N', 'N', 5]`. `??` chỉ thay `null`/`undefined`.
</details>

**5.** Vì sao `error.response?.data?.message` cần dấu `?.` thứ nhất? Nêu tình huống cụ thể.

<details><summary>Đáp án</summary>

Khi request không nhận được phản hồi (mất mạng, timeout, bị chặn), axios ném lỗi không có
`response`. Thiếu `?.` thì `undefined.data` ném `TypeError` ngay trong khối `catch`.
</details>

**6.** Viết `pick(obj, keys)` trả object mới chỉ giữ các khoá trong `keys` (gợi ý: `Object.entries`,
`filter`, `Object.fromEntries`).

<details><summary>Đáp án</summary>

```js
const pick = (obj, keys) =>
  Object.fromEntries(Object.entries(obj).filter(([k]) => keys.includes(k)))
console.log(pick({ a: 1, b: 2, c: 3 }, ['a', 'c']))   // { a: 1, c: 3 }
```
</details>

## Liên hệ dự án

- [`shared/utils/`](../../frontend/src/shared/utils/): `string.js`, `user.js`, `html.js`,
  `format.js`, `navigation.js`, `password.js` đều là hàm thuần nhỏ, đọc từng file dưới 40 dòng.
- [`shared/constants/pagination.js`](../../frontend/src/shared/constants/pagination.js): ba hằng số
  `DEFAULT_PAGE`, `PER_PAGE`, `MAX_PAGE_SIZE`. Hằng số dùng chung thì gom một chỗ, đừng rải số `10`
  khắp nơi.
- [`shared/utils/navigation.js`](../../frontend/src/shared/utils/navigation.js): `safeInternalPath`
  chỉ cho phép đường dẫn nội bộ, chặn `//evil.com`. Một ví dụ đẹp về `startsWith` và kiểm tra kiểu
  đầu vào.

---

Tiếp: [02. JavaScript bất đồng bộ](02-javascript-async.md)
