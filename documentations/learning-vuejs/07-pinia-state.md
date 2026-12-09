# 07. Quản lý state với Pinia

> Mục tiêu: hiểu store là gì, **quy tắc store theo feature** của dự án, dạng state chuẩn
> `{ items, loading, error }`, cách `$reset` mọi store khi đăng xuất, và cách đồng bộ store với WebSocket.
>
> File dự án để đối chiếu: [`features/topics/store.js`](../../frontend/src/features/topics/store.js) (dạng chuẩn),
> [`features/threads/store.js`](../../frontend/src/features/threads/store.js),
> [`features/auth/store.js`](../../frontend/src/features/auth/store.js),
> [`features/notifications/store.js`](../../frontend/src/features/notifications/store.js),
> [`shared/composables/useSessionReset.js`](../../frontend/src/shared/composables/useSessionReset.js),
> [`app/plugins/pinia.js`](../../frontend/src/app/plugins/pinia.js).
>
> Tài liệu gốc: [Pinia: Getting Started](https://pinia.vuejs.org/getting-started.html), [Core Concepts](https://pinia.vuejs.org/core-concepts/),
> [Plugins](https://pinia.vuejs.org/core-concepts/plugins.html), [Testing](https://pinia.vuejs.org/cookbook/testing.html).

## 7.1. Vấn đề Pinia giải quyết

### Khái niệm

Thông tin người dùng đăng nhập cần cho: header (hiện tên), `ThreadCard` (hiện nút sửa/xoá), router guard
(chặn route), lớp HTTP (gắn token). Những chỗ này nằm rải rác khắp cây component.

Truyền qua props thành **prop drilling**: chuyền tay qua 5 tầng component không dùng đến nó. Pinia là **kho dữ
liệu chung**: component nào cũng gọi `useAuthStore()` và mọi nơi thấy cùng một dữ liệu.

### Ví dụ nhỏ chạy được (Node + `pinia`, xem README)

```js
import { createApp } from 'vue'
import { createPinia, defineStore, setActivePinia } from 'pinia'

const useCounter = defineStore('counter', {
  state: () => ({ count: 0 }),
  getters: { double: (state) => state.count * 2 },
  actions: { increment() { this.count++ } },
})

const pinia = createPinia()
createApp({}).use(pinia)
setActivePinia(pinia)

const a = useCounter()
const b = useCounter()
a.increment()
console.log(b.count, b.double, a === b)      // 1 2 true: cùng một store
```

`useCounter()` ở đâu cũng trả về **cùng một thể hiện** (singleton theo từng `pinia`).

### Vì sao không để mọi thứ vào store

Store là state **toàn cục**: khó theo dõi hơn state cục bộ. Chỉ đưa vào store thứ gì **nhiều nơi cùng cần**
hoặc **phải sống sót khi đổi route** (mục 7.10).

## 7.2. Cấu trúc một store: options store

Pinia có hai cách viết store:

```js
// 1) Options store: dự án dùng cách này
export const useAuthStore = defineStore('auth', {     // 'auth' = id duy nhất
  state: () => ({ user: null, loading: false }),      // dữ liệu         (như data)
  getters: { isAdmin: (state) => state.user?.role === 'ADMIN' },   // dẫn xuất (như computed)
  actions: { async login(credentials) { /* ... */ } },             // thay đổi (như methods)
})

// 2) Setup store: giống một hàm setup()
export const useCounterStore = defineStore('counter', () => {
  const count = ref(0)
  const double = computed(() => count.value * 2)
  function increment() { count.value++ }
  return { count, double, increment }                 // phải return mọi thứ muốn chia sẻ
})
```

Dự án chọn **options store** vì:

- Cấu trúc cố định (`state` / `getters` / `actions`), người mới đọc ở file nào cũng quen.
- **`$reset()` có sẵn**. Điều đã kiểm chứng: gọi `$reset()` trên setup store ném lỗi *"Store ... is built using
  the setup syntax and does not implement $reset()"*; muốn dùng phải tự viết hàm `$reset`. Cơ chế reset mọi
  store khi đăng xuất (mục 7.8) dựa vào `$reset()`, nên nhất quán dùng options store là đơn giản nhất.

Setup store linh hoạt hơn (dùng `watch`, composable khác bên trong) và hoàn toàn hợp lệ; nếu bạn dùng nó
trong dự án khác hãy nhớ tự viết `$reset`.

Quy ước đặt tên: id là danh từ số ít theo feature (`'thread'`, `'topic'`, `'inbox'`), hàm khởi tạo `use...Store`
(`useThreadStore`). `state` **phải là hàm** trả về object, không thì mọi nơi dùng chung một tham chiếu.

### `getters`

```js
getters: {
  isAuthenticated: (state) => !!accessToken.value && !!state.user,
  isAdmin: (state) => state.user?.role === 'ADMIN',
  isStaff: (state) => state.user?.role === 'ADMIN' || state.user?.role === 'MODERATOR',
},
```

(`auth/store.js`.) Getter có **cache** như `computed`. Nó biến logic thành ngôn ngữ nghiệp vụ: component viết
`authStore.isStaff` thay vì lặp lại điều kiện dài ở mười chỗ, sửa luật một lần là xong.

Getter có thể **trả về hàm** để nhận tham số (mất cache theo tham số), như trong `comments/store.js`:

```js
getCommentsByThreadId: (state) => (threadId) => {
  return state.commentsByThreadId[threadId] || []
},
```

Dùng trong template: `commentStore.getCommentsByThreadId(threadId)`.

### `actions`

Action dùng `this` để truy cập state, được phép bất đồng bộ. Phải là **method/`function`**, không phải arrow
(bài 01, mục 1.4). Action gọi được action khác (`await this.fetchTopics()`) và store khác.

## 7.3. Dùng store trong component

```vue
<script setup>
import { computed } from 'vue'
import { useAuthStore } from '@/features/auth/store.js'

const authStore = useAuthStore()
const isStaff = computed(() => authStore.isStaff)      // hoặc dùng thẳng authStore.isStaff trong template
</script>
<template><p v-if="authStore.isStaff">Bạn là staff</p></template>
```

### Bẫy: destructure làm mất reactivity

```js
// SAI: items là mảng rỗng tại thời điểm gọi, không bao giờ cập nhật
const { items } = useTopicStore()

// ĐÚNG 1: truy cập qua store (đơn giản nhất)
const topicStore = useTopicStore()
topicStore.items

// ĐÚNG 2: bọc computed (cách của dự án)
const topics = computed(() => topicStore.items)

// ĐÚNG 3: storeToRefs cho state và getters
import { storeToRefs } from 'pinia'
const { items, loading } = storeToRefs(useTopicStore())
const { fetchTopics } = useTopicStore()        // action destructure bình thường
```

Điều đã kiểm chứng trong Node: sau `const { items } = store; store.items = [9]`, `items` vẫn là giá trị cũ,
còn `storeToRefs(store).items.value` thì theo kịp.

`storeToRefs` chỉ áp dụng cho state và getters, bỏ qua action. Actions đã gắn sẵn vào store nên destructure
được. (`main.js` có `const { user } = useAuthStore()` nhưng đó là đọc một lần lúc khởi động, không cần phản ứng.)

### Dùng store ngoài component

Router guard, composable, file `api` thường cần store. `useXxxStore()` chạy được ở bất cứ đâu **sau** khi Pinia
đã được cài vào app (`app.use(pinia)`). Gọi **trước** đó (ví dụ ở cấp module của một file được import sớm) sẽ lỗi
*"getActivePinia() was called but there was no active Pinia"*. Quy tắc: gọi bên **trong hàm** (guard, action, setup),
không gọi ở cấp module.

### `$patch`, `$subscribe`, `$reset`

```js
store.$patch({ page: 0, totalPages: 3 })       // đổi nhiều trường một lần
store.$subscribe((mutation, state) => {})      // lắng nghe thay đổi state (hiếm dùng)
store.$reset()                                 // về giá trị khởi đầu của state() (options store)
```

## 7.4. Quy tắc store theo feature

Đây là các quy tắc dự án áp dụng (xem plan refactor), kèm lý do. Kiểm chứng được bằng `grep`.

### Quy tắc 1: mỗi feature một store, nằm ở `features/<x>/store.js`

`auth`, `threads`, `comments`, `notifications`, `search`, `topics`, `settings`, `admin` mỗi thư mục một `store.js`. Tên
file giống nhau ở mọi feature nên tìm kiếm dễ, và store gắn liền với `api.js`, `components/`, `pages/` của nó
(bài 04, mục 4.9).

### Quy tắc 2: chỉ store được gọi `api.js`

Page và component **không** import `api.js`/`http.js` (kiểm: `grep -rln "api.js\|http.js" frontend/src --include=*.vue`
ra rỗng). Component gọi **action của store**; store gọi service. Ba tầng có trách nhiệm rõ ràng:

- **`api.js`**: biết URL và tham số, không biết state.
- **store**: biết state và cách xử lý lỗi, không biết URL.
- **page/component**: biết cách hiển thị và điều hướng, không biết URL.

Lợi ích: đổi endpoint chỉ sửa một file; test store chỉ cần giả `api.js`; không có hai component cùng gọi một API
theo hai cách khác nhau rồi ra dữ liệu lệch nhau.

### Quy tắc 3: state có dạng `{ items, loading, error }`

Đây là **dạng chuẩn** cho store dữ liệu từ server. Mẫu đầy đủ là
[`features/topics/store.js`](../../frontend/src/features/topics/store.js):

```js
export const useTopicStore = defineStore('topic', {
  state: () => ({
    items: [],
    loading: false,
    error: null,
  }),

  actions: {
    async fetchTopics() {
      this.loading = true
      this.error = null
      try {
        const response = await topicService.fetchTopics()
        this.items = response.data.data || []
        return this.items
      } catch (error) {
        this.error = errorMessage(error, t('miscUi.stores.loadTopicsFailed'))
        throw error
      } finally {
        this.loading = false
      }
    },

    // Mutations re-fetch so counters (threadCount) stay server-authoritative.
    async createTopic(payload) {
      await topicService.createTopic(payload)
      await this.fetchTopics()
    },
  },
})
```

Ba trường, ba vai trò:

| Trường | Vai trò | Component dùng để |
|---|---|---|
| `items` | dữ liệu | vẽ danh sách |
| `loading` | đang tải | spinner, `:disabled` cho nút |
| `error` | thông báo lỗi đã dịch, hoặc `null` | hiện lỗi |

Ví dụ chạy được (Node với `pinia` trong `frontend/node_modules`, dùng `api` giả; kết quả đã kiểm chứng):

```js
import { createApp } from 'vue'
import { createPinia, defineStore, setActivePinia } from 'pinia'

let serverTopics = [{ id: 1, name: 'General' }]
const topicService = {                       // thay cho features/topics/api.js
  fetchTopics: async () => ({ data: { data: [...serverTopics] } }),
  createTopic: async (p) => { serverTopics.push({ id: serverTopics.length + 1, ...p }) },
}

const useTopicStore = defineStore('topic', {
  state: () => ({ items: [], loading: false, error: null }),
  actions: {
    async fetchTopics() {
      this.loading = true
      this.error = null
      try {
        this.items = (await topicService.fetchTopics()).data.data || []
      } catch (error) {
        this.error = error.message
        throw error
      } finally {
        this.loading = false
      }
    },
    async createTopic(payload) {
      await topicService.createTopic(payload)
      await this.fetchTopics()
    },
  },
})

const pinia = createPinia()
createApp({}).use(pinia)
setActivePinia(pinia)

const topics = useTopicStore()
const p = topics.fetchTopics()
console.log(topics.loading)                         // true
await p
console.log(topics.loading, topics.items)           // false [ { id: 1, name: 'General' } ]
await topics.createTopic({ name: 'Vue' })
console.log(topics.items.map((t) => t.name))        // [ 'General', 'Vue' ]
topics.$reset()
console.log(topics.items, topics.loading, topics.error)   // [] false null
```

Và cách component dùng (`TopicsPage.vue`):

```js
const topicStore = useTopicStore()
const topics = computed(() => topicStore.items)
const loading = computed(() => topicStore.loading)
onMounted(loadTopics)
```

**Ngoại lệ có chủ ý.** Các store **cũ** chưa theo dạng này vì mỗi feature có nhiều bộ dữ liệu, hoặc dữ liệu không
phải danh sách. Store **mới** viết theo dạng chuẩn: `topics` (đúng chuẩn), `search` (chuẩn cộng thêm `query`, `type`,
`page`, `totalPages`).

| Store | Hình dạng state | Vì sao khác chuẩn |
|---|---|---|
| `topic` | `items`, `loading`, `error` | **chuẩn** |
| `search` | `items`, `query`, `type`, `page`, `totalPages`, `loading`, `error` | chuẩn + bộ lọc và phân trang |
| `inbox` (notifications) | `items`, `unreadCount`, `pagination`, `loading`, `error` | chuẩn + số chưa đọc |
| `thread` | `threads`, `currentThread`, `pagination`, `loading`, `error`, `sortBy`, `sortDir`, `searchQuery` | hai nhu cầu (danh sách và chi tiết), tên `threads` thay vì `items` |
| `comment` | `commentsByThreadId`, `paginationByThreadId`, `loadingList`, `mutating`, `error` | dữ liệu **theo từng thread**; hai trạng thái tải |
| `admin` | `stats`, `users`, `moderationThreads`, `hiddenComments`, `moderationLogs` + phân trang từng cái, `loading`, `error` | nhiều bộ dữ liệu độc lập |
| `setting` | `settings` (một object), `loading`, `error` | không phải danh sách |
| `auth` | `user`, `loading`, `error`, `hydrated` | không phải danh sách |

**Điểm chung bất biến**: mọi store dữ liệu đều có `loading` và `error`. Khi viết store mới, bắt đầu từ
`{ items, loading, error }` và chỉ thêm trường khi cần; **đừng** đổi tên `threads` thành `items` ở store cũ chỉ để
đẹp (sửa đồng loạt nhiều component, không có lợi ích tương xứng). Nếu một store có hai bộ dữ liệu, đặt tên theo
nội dung (`users`, `moderationThreads`) và gộp `loading` chung hoặc tách (`loadingList`, `mutating` ở `comment`).

### Quy tắc 4: làm mới dữ liệu có ba cách, chọn theo nhu cầu

| Cách | Khi nào | Ví dụ |
|---|---|---|
| **Gọi lại action tải** sau mutation | dữ liệu có thể đổi ở nhiều nơi, hoặc có số đếm do server tính | `topics`: `createTopic` rồi `await this.fetchTopics()` |
| **Cập nhật tại chỗ** từ phản hồi của mutation | danh sách lớn, không muốn tải lại cả trang | `threads`: `updateThread` thay phần tử theo id; `comments`: chèn reply vào cây |
| **Lắng nghe sự kiện WebSocket** | dữ liệu do người khác tạo ra | `inbox`: `prependFromSocket` (mục 7.9) |

Tải lại là cách **đơn giản và đúng nhất** (server là nguồn sự thật); chỉ chuyển sang cập nhật tại chỗ khi chi
phí tải lại thật sự đáng kể.

### Quy tắc 5: lỗi vào `error`, rồi `throw`

Store lưu thông điệp lỗi đã dịch vào `error` **và ném tiếp**. Component quyết định hiển thị
(toast, thông báo trên form) hoặc không chuyển trang (bài 02, mục 2.4). Store **không** gọi `router.push` và
**không** tự bật toast: đó là việc của giao diện. (Ngoại lệ có chủ ý: `bindSessionHooks(router)` nhận `router`
được tiêm vào từ `main.js`, để lớp HTTP chuyển về `/login` khi mất phiên.)

### Quy tắc 6: store toàn cục ít và rõ

Chỉ `auth` là store toàn cục thật sự (ai cũng cần). Dự án **không** có store `ui` hay `locale` riêng: trạng thái
toast nằm trong composable [`useNotification`](../../frontend/src/shared/composables/useNotification.js) (state cấp
module), ngôn ngữ nằm trong `vue-i18n` với composable `useLocale` (bài 09, 10). Cũng không phải mọi state dùng chung
đều phải thành store Pinia.

### Quy tắc 7: access token KHÔNG nằm trong state của store

```js
// shared/api/session.js
export const accessToken = ref(null)

// auth/store.js
getters: {
  token: () => accessToken.value,
  isAuthenticated: (state) => !!accessToken.value && !!state.user,
}
```

Token chỉ tồn tại trong bộ nhớ (một `ref` ở cấp module), store chỉ **phơi ra** nó. Lý do: lớp HTTP cần đọc token
mà không phải import store (tránh import vòng); và không có plugin lưu trữ nào vô tình ghi nó xuống
`localStorage` (bài 01, mục 1.11).

## 7.5. Race condition và biến cấp module

Store của `threads` và `comments` dùng biến **ngoài** `state` để loại phản hồi cũ:

```js
let listRequestSeq = 0                      // cấp module, không reactive
async fetchThreads(...) {
  const requestId = ++listRequestSeq
  ...
  if (requestId !== listRequestSeq) return  // có request mới hơn -> bỏ kết quả này
}
```

Phân tích đầy đủ ở [bài 02, mục 2.7](02-javascript-async.md). Điều cần nhớ cho bài này: biến này **nằm ngoài state**
nên `$reset()` **không** reset được nó. Đó là lý do có hook `onSessionReset` (mục 7.8).

## 7.6. Luồng dữ liệu đầy đủ

```
Page/Component -> gọi action của store
Store          -> gọi service trong api.js
api.js         -> shared/api/http.js (axios) -> backend
                                                  |
api.js         <-- response  <--------------------+
Store          <-- cập nhật state (this.items = ...)
Page/Component <-- Vue tự vẽ lại vì state là reactive
```

Chiều mũi tên là luật: component **không bao giờ gọi thẳng axios**.

## 7.7. Cái gì nên vào store, cái gì không

| Vào store | Giữ trong component |
|---|---|
| Nhiều component cùng cần | chỉ một component dùng |
| Phải sống sót khi chuyển route | trạng thái đóng/mở của một modal |
| Dữ liệu từ server dùng chung | giá trị đang gõ trong ô input |
| Cần reset khi đăng xuất | state tạm của một lần hiển thị |

Ví dụ trong code: `ThreadCreateModal.vue` giữ `formData`, `isLoading`, `error` ở **component** (chỉ modal dùng),
nhưng khi bấm gửi, nó gọi **store** (`threadStore.createThread`) để danh sách thread của cả trang cập nhật. Đưa
mọi thứ vào store là sai lầm phổ biến: nó biến state cục bộ đơn giản thành state toàn cục khó theo dõi.

## 7.8. `$reset` và plugin reset session

### Vấn đề

Người A đăng xuất, người B đăng nhập **trên cùng tab**. Nếu store giữ nguyên, B thoáng thấy thread, bình
luận, thông báo, dữ liệu admin của A (rò rỉ dữ liệu giữa người dùng). Lỗi gốc của dự án: logout chỉ reset store
`inbox`, các store còn lại giữ dữ liệu.

### `$reset()`: đã có sẵn trong options store

`store.$reset()` gọi lại hàm `state()` và thay thế state bằng giá trị mới (đã kiểm chứng:
`items` về `[]`, `loading` về `false`, `error` về `null`). Nhưng nó **không** chạm tới thứ ngoài state: biến cấp
module như `listRequestSeq`, và thuộc tính do plugin thêm.

### Plugin gom mọi store

[`shared/composables/useSessionReset.js`](../../frontend/src/shared/composables/useSessionReset.js):

```js
const stores = new Set()

/** Pinia plugin: `pinia.use(sessionResetPlugin)`. */
export function sessionResetPlugin({ store }) {
  stores.add(store)
}

/** Reset every registered store except those whose `$id` is listed in `except`. */
export function resetAllStores({ except = [] } = {}) {
  for (const store of stores) {
    if (except.includes(store.$id)) continue
    store.$reset()
    store.onSessionReset?.()
  }
}
```

Và đăng ký plugin ở [`app/plugins/pinia.js`](../../frontend/src/app/plugins/pinia.js):

```js
export function createAppPinia() {
  const pinia = createPinia()
  pinia.use(sessionResetPlugin)
  return pinia
}
```

Cách hoạt động:

1. Pinia gọi plugin **mỗi khi một store được tạo** (lần đầu `useXxxStore()` được gọi), truyền `{ store }`.
2. Plugin ghi store vào một `Set`. Không cần liệt kê tay danh sách store: store mới thêm vào tự được reset.
3. `resetAllStores()` duyệt tập đó, gọi `$reset()`, rồi gọi hook tuỳ chọn `onSessionReset()` nếu store định nghĩa.

Hai chi tiết quan trọng (đã kiểm chứng):

- **Plugin chỉ áp dụng cho store được tạo sau khi `pinia` được cài vào app** (`app.use(pinia)`). Test của dự án phải
  gọi `createApp({}).use(pinia)` dù không dùng app (xem `useSessionReset.test.js`): thiếu bước đó plugin không chạy,
  tập store rỗng, `resetAllStores()` không làm gì và test báo "xanh giả".
- Store chưa từng được `use...()` thì chưa có trong tập, nhưng cũng chưa giữ dữ liệu nào để rò rỉ.

### Hook `onSessionReset`: dọn thứ `$reset` không với tới

```js
// threads/store.js
onSessionReset() {
  listRequestSeq += 1
  detailRequestSeq += 1
},
```

Tăng biến đếm khiến phản hồi API đến **muộn** sau khi đăng xuất bị loại bỏ (nếu không, dữ liệu của A có thể
bay vào store vừa reset). Store `comments` làm tương tự với `fetchRequestSeq`. Đây là action tuỳ chọn, theo quy ước của
dự án (không phải API của Pinia).

### Khi nào gọi `resetAllStores`

Duy nhất ở **auth store**, trong `clearSession()`:

```js
clearSession() {
  accessToken.value = null
  this.user = null
  resetAllStores({ except: [this.$id] })
},
```

`clearSession` được gọi từ ba nơi: `logout()`, hook `lost` (mất phiên giữa chừng, cookie hết hạn), và `hydrate()` khi
refresh thất bại. Loại trừ chính `auth` (`except: [this.$id]`) vì nó đang tự dọn state của mình ở hai dòng trên.

Bạn tự kiểm chứng được: đăng nhập, mở một thread, đăng xuất, đăng nhập bằng tài khoản khác. Không còn dữ liệu cũ
nhấp nháy.

## 7.9. Đồng bộ store với WebSocket

### Nguyên tắc

- WebSocket chỉ là **kênh đẩy sự kiện**. Dữ liệu vẫn sống trong **store**, component chỉ đọc store và **không biết** gì về
  WebSocket.
- Kafka và Redis nằm hoàn toàn ở backend. Trình duyệt chỉ nói chuyện qua REST và WebSocket (STOMP).
- REST là nguồn sự thật; socket là tối ưu để không phải hỏi liên tục (polling).

### Luồng thông báo

```
Backend đẩy  /user/queue/notifications
        |
shared/api/wsClient.js        nhận frame, JSON.parse, gọi handler onMessage
        |
features/notifications/useInboxSocket.js     onMessage -> inboxStore.prependFromSocket(payload)
        |
useInboxStore (state items, unreadCount)     getter hasUnread đổi
        |
NotificationBell.vue          tự vẽ lại: số chưa đọc, danh sách
```

Phần nối, [`useInboxSocket.js`](../../frontend/src/features/notifications/useInboxSocket.js):

```js
export function useInboxSocket() {
  const authStore = useAuthStore()
  const inboxStore = useInboxStore()

  watch(
    () => authStore.token,
    (token) => {
      if (!token) {
        disconnectInboxSocket()
        return
      }
      connectInboxSocket(token, {
        onMessage: (payload) => inboxStore.prependFromSocket(payload),
        onConnected: () =>
          inboxStore.fetchUnreadCount().catch((error) => {
            console.error('Failed to load unread count', error)
          }),
      })
    },
    { immediate: true }
  )

  onUnmounted(disconnectInboxSocket)
}
```

Gọi **một lần** ở `DefaultLayout.vue`. Vì layout là parent route (bài 06), nó không bị huỷ khi chuyển trang, nên kết nối
sống suốt phiên đăng nhập. Layout chỉ bị huỷ khi rời hẳn khu vực đăng nhập, và `onUnmounted` ngắt socket.

### Bốn điểm thiết kế đáng học

1. **Vòng đời theo token**: `watch` theo `authStore.token`. Đăng nhập -> có token -> kết nối. Access token được **refresh** ->
   token mới -> `connectInboxSocket` ngắt kết nối cũ rồi nối lại bằng token mới (header `Authorization` của STOMP chỉ gửi
   lúc kết nối). Đăng xuất -> `token` thành `null` -> ngắt. Một `watch` xử lý cả ba trạng thái.
2. **Handler idempotent** trong store: `prependFromSocket` bỏ qua thông báo có `id` đã tồn tại.
   ```js
   prependFromSocket(notification) {
     if (!notification?.id) return
     const exists = this.items.some((item) => Number(item.id) === Number(notification.id))
     if (exists) return
     this.items = [notification, ...this.items]
     if (!notification.read) {
       this.unreadCount += 1
     }
   },
   ```
   Vì một thông báo có thể đến cả qua socket **lẫn** qua danh sách REST (người dùng mở chuông đúng lúc), nhận hai lần
   không được làm đếm đôi.
3. **Sửa sai bằng REST khi (re)connect**: `onConnected` gọi `fetchUnreadCount()`. Socket có thể mất vài sự kiện khi đứt mạng;
   mỗi lần nối lại, hỏi REST lấy số chưa đọc đúng. Quy tắc: socket đẩy để nhanh, **REST sửa lại để đúng**.
4. **Đồng bộ với reset session**: `inbox` cũng nằm trong tập `resetAllStores`, nên đăng xuất xoá cả danh sách
   thông báo, không riêng một store như lỗi cũ.

Khi một sự kiện socket cập nhật store, mọi component đọc store đó tự vẽ lại. Component không cần biết sự kiện đến từ
đâu. Đó là lợi ích của quy tắc "chỉ đọc store".

## 7.10. Lỗi hay gặp

| Triệu chứng | Nguyên nhân |
|---|---|
| Giao diện không đổi dù `store.items` đã đổi | destructure store (`const { items } = store`) |
| `getActivePinia() was called but there was no active Pinia` | gọi `useXxxStore()` ở cấp module, hoặc trước `app.use(pinia)` |
| Người dùng mới thấy dữ liệu người cũ | chưa `$reset`; store mới không thuộc plugin (tạo trước khi cài plugin) |
| `$reset` ném "does not implement $reset()" | đang dùng setup store, cần tự viết `$reset` |
| Dữ liệu cũ ghi đè dữ liệu mới sau đăng xuất | quên hook `onSessionReset` tăng biến đếm request |
| `this` là `undefined` trong action | viết action bằng arrow function |
| Hai thông báo hiển thị cho cùng một sự kiện | handler socket không idempotent (không kiểm tra id) |
| Test store báo `getActivePinia` | thiếu `setActivePinia(createPinia())` trong `beforeEach` (bài 12) |
| Test `resetAllStores` xanh nhưng không reset gì | chưa `createApp().use(pinia)` nên plugin không chạy |

## Tự kiểm tra

**1.** Trong `logout()` ([`auth/store.js`](../../frontend/src/features/auth/store.js)), chuyển lời gọi `this.clearSession()` từ khối
`finally` vào cuối khối `try`. Điều gì xảy ra khi người dùng đăng xuất lúc mất mạng?

<details><summary>Đáp án</summary>

`authService.logout()` ném lỗi, nhảy vào `catch`, `clearSession()` không chạy: người dùng vẫn ở trạng thái đăng nhập
trên máy dù đã bấm đăng xuất. Dọn dẹp phải ở `finally` (dự án làm đúng).
</details>

**2.** Vì sao `isAuthenticated` cần **cả** `accessToken` lẫn `user`? Nêu trạng thái sai nếu chỉ kiểm token.

<details><summary>Đáp án</summary>

Có token nhưng chưa có `user` (ví dụ giữa lúc `hydrate` xong refresh và trước khi `setUser`) thì giao diện hiện
"đã đăng nhập" mà thiếu tên, vai trò; các getter `isAdmin`/`isStaff` sai. Yêu cầu cả hai tránh trạng thái nửa vời.
</details>

**3.** Trong component viết `const { items } = useTopicStore()`, rồi gọi `fetchTopics()`. Danh sách có hiện không? Sửa bằng hai cách.

<details><summary>Đáp án</summary>

Không hiện: `items` là mảng rỗng chụp lúc destructure. Sửa: `const topicStore = useTopicStore()` rồi `topicStore.items`, hoặc
`const { items } = storeToRefs(useTopicStore())`, hoặc `computed(() => topicStore.items)`.
</details>

**4.** Viết store `bookmark` theo dạng chuẩn `{ items, loading, error }` với action `fetchBookmarks` và `addBookmark(threadId)` (tải lại sau khi thêm).
Dùng `bookmarkService` giả. Chạy thử trong Node.

<details><summary>Đáp án</summary>

Sao chép mẫu `topics/store.js` (mục 7.4, quy tắc 3), đổi `topicService` thành `bookmarkService`, tên action; `addBookmark` gọi
`await service.add(threadId)` rồi `await this.fetchBookmarks()`.
</details>

**5.** Thêm một store `draft` (state `{ text: '' }`). Sau khi đăng xuất, `text` có được xoá không? Cần sửa gì
không? Nếu `draft` được tạo **trước** khi đăng nhập thì sao?

<details><summary>Đáp án</summary>

Có, không cần sửa: plugin ghi mọi store khi nó được tạo (miễn là sau `app.use(pinia)`), `resetAllStores` gọi `$reset()` nên
`text` về `''`. Store tạo trước hay sau đăng nhập đều nằm trong tập vì tạo sau khi plugin được cài.
</details>

**6.** Thêm hook để store `search` huỷ truy vấn đang bay khi đăng xuất. Mô tả cần thêm gì (state hay biến ngoài?).

<details><summary>Đáp án</summary>

Thêm biến cấp module `let searchSeq = 0`, tăng nó trong `_load` (`const id = ++searchSeq`), so sánh sau `await` như
`threads/store.js`, và định nghĩa `onSessionReset() { searchSeq += 1 }`. Vì là biến ngoài state nên `$reset` không đụng tới.
</details>

**7.** Vì sao `prependFromSocket` kiểm tra `exists` thay vì luôn thêm? Mô tả tình huống cụ thể xảy ra bug nếu bỏ kiểm tra.

<details><summary>Đáp án</summary>

Người dùng mở chuông (gọi `fetchNotifications`, danh sách có thông báo #42) đúng lúc socket cũng đẩy #42: thiếu kiểm tra thì #42 xuất hiện hai
lần và `unreadCount` bị cộng thêm 1.
</details>

## Liên hệ dự án

- Đọc [`topics/store.js`](../../frontend/src/features/topics/store.js) (45 dòng) và [`search/store.js`](../../frontend/src/features/search/store.js)
  (56 dòng): hai store mới, theo dạng chuẩn.
- So với [`threads/store.js`](../../frontend/src/features/threads/store.js) (store cũ): để ý `threads`, `currentThread`, hai biến đếm
  request, `onSessionReset`, và vì sao nó không theo dạng `items`.
- Chạy `useSessionReset.test.js` (`docker compose --profile test run --rm frontend-test`, bài 12) và thử bỏ dòng `createApp({}).use(pinia)`
  để xem test hỏng ra sao.
- [`DefaultLayout.vue`](../../frontend/src/layouts/DefaultLayout.vue): nơi gọi `useInboxSocket()`.
- Bài tiếp theo (08) cho biết `http.js` đưa access token vào request và gọi hook `lost` khi mất phiên.

---

Trước: [06. Vue Router](06-vue-router.md) | Tiếp: [08. Gọi API với axios](08-api-axios.md)
