# 05. Reactivity và Composition API

> Đây là bài quan trọng nhất của bộ tài liệu Vue. Hiểu bài này là hiểu Vue.
>
> File dự án để đối chiếu: [`useInfiniteScroll.js`](../../frontend/src/shared/composables/useInfiniteScroll.js),
> [`useNotification.js`](../../frontend/src/shared/composables/useNotification.js),
> [`ThreadDetailPage.vue`](../../frontend/src/features/threads/pages/ThreadDetailPage.vue),
> [`NotificationBell.vue`](../../frontend/src/features/notifications/components/NotificationBell.vue).
>
> Tài liệu gốc: [Reactivity Fundamentals](https://vuejs.org/guide/essentials/reactivity-fundamentals.html),
> [Computed](https://vuejs.org/guide/essentials/computed.html), [Watchers](https://vuejs.org/guide/essentials/watchers.html),
> [Lifecycle](https://vuejs.org/guide/essentials/lifecycle.html), [Template Refs](https://vuejs.org/guide/essentials/template-refs.html).

Hầu hết ví dụ trong bài chạy được bằng Node với gói `vue` (xem README, mục "Chạy ví dụ trong bài học"),
không cần trình duyệt.

## 5.1. Reactivity là gì

### Khái niệm

Vue **theo dõi** xem template (và `computed`, `watch`) dùng những dữ liệu nào. Khi một dữ liệu đó
thay đổi, Vue tự cập nhật đúng phần phụ thuộc vào nó, không nhiều hơn.

```js
import { ref, watchEffect } from 'vue'

const count = ref(0)
watchEffect(() => console.log('count là', count.value))   // in: count là 0
count.value++                                              // in: count là 1
```

### Vì sao cần cơ chế đặc biệt

JavaScript thường không báo cho ai biết khi một biến bị gán lại. Vue bọc dữ liệu trong `Proxy`
(với object) hoặc một object có getter/setter cho `.value` (với `ref`) để **ghi nhận ai đọc** (track) và
**báo cho họ khi ghi** (trigger). Hệ quả quan trọng cần nhớ suốt bài này: **chỉ khi đi qua "hộp" reactive
thì Vue mới thấy**. Mọi cách "lấy ruột ra khỏi hộp" (destructure, gán sang biến thường) đều làm mất
liên kết (mục 5.9).

## 5.2. `ref()`: hộp chứa giá trị reactive

```js
import { ref } from 'vue'

const count = ref(0)
const notifications = ref([])
const root = ref(null)

count.value           // 0       trong JS PHẢI dùng .value
count.value = 5
```

**Trong template thì không cần `.value`**: Vue tự "mở hộp":

```vue
<span>{{ count }}</span>          <!-- không phải count.value -->
```

Việc tự mở hộp chỉ áp dụng cho ref ở **cấp cao nhất** của `<script setup>`. Ref nằm lồng trong
object thì không:

```js
const state = { count: ref(0) }
```
```vue
{{ state.count }}          <!-- hiện object ref, KHÔNG phải 0 -->
{{ state.count.value }}    <!-- phải viết .value -->
```

(Đây là hành vi đã kiểm chứng. Nhầm lẫn phổ biến nhất khi mới học: quên `.value` trong `<script>`, hoặc
thừa `.value` trong `<template>`.)

### Vì sao cần `.value`

JavaScript không cho chặn việc gán một biến thường (`count = 5`). Bọc trong object thì Vue mới chặn được
thao tác đọc/ghi thuộc tính `value` để theo dõi.

### Object và mảng trong ref là **sâu** (deep)

```js
const todos = ref([{ done: false }])
todos.value.push({ done: true })        // cập nhật giao diện
todos.value[0].done = true              // cập nhật giao diện (ref biến ruột thành reactive sâu)
todos.value = todos.value.filter(...)   // gán mảng mới: cũng cập nhật
```

Cả sửa tại chỗ lẫn gán mới đều hoạt động. Dự án ưu tiên **gán mảng mới** (dễ theo dõi), như trong
[`useNotification.js`](../../frontend/src/shared/composables/useNotification.js):

```js
const notifications = ref([])
notifications.value.push({ id, message, type, timestamp: Date.now() })
notifications.value = notifications.value.filter((n) => n.id !== id)
```

Cần một giá trị **không** theo dõi sâu (ví dụ instance của thư viện bên ngoài, danh sách rất lớn chỉ
đọc)? Dùng `shallowRef`: chỉ gán lại `.value` mới kích hoạt.

## 5.3. `reactive()`: cho object

```js
import { reactive } from 'vue'

const form = reactive({ title: '', body: '', visibility: 'PUBLIC' })
form.title = 'Hi'          // không cần .value
```

Dự án dùng `reactive` đúng chỗ phù hợp: `formData` trong
[`ThreadCreateModal.vue`](../../frontend/src/features/threads/components/ThreadCreateModal.vue), một
object cố định có nhiều trường, chỉ gán từng trường, **không bao giờ gán lại cả object**.

Hạn chế khiến `ref` được ưa dùng hơn:

```js
let s = reactive({ a: 1 })
s = { a: 2 }                       // MẤT reactivity: biến s trỏ sang object thường

const { a } = reactive({ a: 1 })   // MẤT reactivity: a chỉ là số 1

reactive(5)                        // không dùng với kiểu nguyên thuỷ
```

**Khuyến nghị: mặc định dùng `ref()`**, vì dùng được cho mọi kiểu và gán lại được. Dùng `reactive()` khi
là một object cố định như form. (Cả hai kết hợp tốt: `ref({...})` cũng cho object reactive sâu.)

## 5.4. `computed()`: giá trị dẫn xuất

```js
const isHidden = computed(() => props.thread.visibility === 'PRIVATE')

const excerpt = computed(() => {
  const plain = stripHtml(props.thread.body || '')
  return truncateText(plain, 200)
})
```

Đặc điểm quyết định: **computed có cache**. Nó chỉ tính lại khi dữ liệu phụ thuộc đổi. Kiểm chứng:

```js
const n = ref(1)
let calls = 0
const double = computed(() => { calls++; return n.value * 2 })
double.value; double.value; double.value
console.log(calls)      // 1: đọc ba lần nhưng chỉ tính một lần
```

### So với method

```vue
{{ excerpt }}            <!-- computed: dùng lại kết quả đã cache -->
{{ getExcerpt() }}       <!-- method: chạy LẠI mỗi lần component vẽ lại -->
```

Quy tắc: **dẫn xuất dữ liệu -> computed; phản ứng với hành động của người dùng -> method.**
`stripHtml` phải duyệt cả chuỗi HTML dài nên việc nó là computed có ý nghĩa thật về hiệu năng.

### Computed phải thuần khiết

Computed chỉ **tính và trả về**: không gọi API, không sửa state, không hẹn giờ trong đó. (Gọi
`console.log` để gỡ lỗi thì vô hại.) Việc có tác dụng phụ thì dùng `watch` hoặc handler sự kiện.

### Computed ghi được (hiếm dùng)

```js
const first = ref('Ann')
const label = computed({
  get: () => first.value + '!',
  set: (v) => { first.value = v.replace('!', '') },
})
label.value = 'Bob!'      // first.value thành 'Bob'
```

### Dùng computed để "bọc" store

Dự án hay làm: `const topics = computed(() => topicStore.items)` (xem `ThreadFeed.vue`). Lý do ở
bài 07 (không destructure store).

## 5.5. `watch()` và `watchEffect()`

### Khái niệm

Dùng khi bạn cần **làm một việc có tác dụng phụ** (gọi API, thao tác DOM, ghi log) mỗi khi dữ liệu đổi.

```js
import { watch } from 'vue'

watch(sentinel, () => observe())                 // theo dõi một ref

watch(() => props.threadId, (newId, oldId) => {  // theo dõi một biểu thức (getter)
  fetchThread(newId)
})

watch([a, b], ([newA, newB]) => {})             // theo dõi nhiều nguồn
```

Nguồn của `watch` chỉ có thể là: một **ref**, một **object reactive**, một **hàm getter**, hoặc **mảng**
của chúng. Truyền một giá trị tĩnh là sai và Vue cảnh báo:

```js
const props = reactive({ id: 1 })
watch(props.id, cb)          // SAI: props.id là số 1, cảnh báo "Invalid watch source"
watch(() => props.id, cb)    // ĐÚNG
```

### Tuỳ chọn

```js
watch(source, callback, {
  immediate: true,   // chạy ngay lần đầu, không đợi thay đổi
  deep: true,        // theo dõi cả thay đổi bên trong object/mảng lồng nhau
  once: true,        // (3.4+) chạy một lần rồi tự huỷ
  flush: 'post',     // thời điểm chạy: 'pre' (mặc định) | 'post' | 'sync'
})
```

- `immediate: true` thay cho việc gọi tay thêm một lần trong `onMounted`. Dự án dùng đúng mẫu này trong
  `ThreadDetailPage.vue` (mục 5.10).
- `deep: true` tốn kém trên cấu trúc lớn, chỉ dùng khi thật cần. Bẫy thật:

  ```js
  const list = ref([])
  watch(list, (v) => console.log(v.length))
  list.value.push(1)                    // KHÔNG chạy: danh sách cùng một mảng, chưa "đổi" theo nghĩa của watch
  list.value = [...list.value, 1]       // chạy: gán giá trị mới
  // hoặc watch(list, cb, { deep: true }), hoặc watch(() => list.value.length, cb)
  ```

- **`flush`**: mặc định `'pre'` nghĩa là callback chạy **trước** khi Vue cập nhật DOM, nên đọc DOM trong
  callback là DOM **cũ**. Cần thao tác với DOM đã cập nhật (đo kích thước, cuộn tới phần tử mới) thì đặt
  `flush: 'post'`. Kiểm chứng:

  ```js
  watch(msg, () => console.log(el.value.textContent))                      // 'old'
  watch(msg, () => console.log(el.value.textContent), { flush: 'post' })   // 'new'
  ```

### `watchEffect`: tự phát hiện phụ thuộc

```js
watchEffect(() => {
  console.log(count.value)     // phụ thuộc là mọi thứ đọc được trong hàm; chạy ngay lập tức
})
```

| | `watch` | `watchEffect` |
|---|---|---|
| Khai báo nguồn | tường minh | tự phát hiện |
| Chạy lần đầu | không (trừ `immediate`) | có |
| Biết giá trị cũ | có | không |
| Dùng khi | muốn kiểm soát chính xác khi nào chạy | nhiều nguồn, gọn |

Dự án dùng `watch` cho mọi trường hợp (rõ ràng hơn).

### Dọn dẹp khi chạy lại: tránh phản hồi cũ ghi đè

Mỗi lần `watch` chạy lại, bạn thường muốn **huỷ việc của lần trước** (request đang bay, timer). Vue 3.5
có `onWatcherCleanup`, hoặc tham số thứ ba `onCleanup`:

```js
import { watch, onWatcherCleanup } from 'vue'

watch(query, async (q) => {
  const controller = new AbortController()
  onWatcherCleanup(() => controller.abort())        // chạy trước lần kế tiếp và khi watch bị huỷ
  const res = await fetch(`/api/search?q=${q}`, { signal: controller.signal })
  results.value = await res.json()
})
```

`onWatcherCleanup` phải gọi **đồng bộ** (trước mọi `await`). Cách thứ hai, `watch(src, (v, old, onCleanup) => ...)`,
không bị ràng buộc đó. (Đây là cách thay thế cho kiểu "đánh số request" của dự án ở bài 02 mục 2.7.)

### Khi nào computed, khi nào watch

| Nhu cầu | Dùng |
|---|---|
| Tính ra một giá trị từ giá trị khác | `computed` |
| Gọi API, thao tác DOM, hẹn giờ khi dữ liệu đổi | `watch` |

Sai lầm hay gặp: dùng `watch` để gán một `ref` khác từ `ref` này. Hầu như luôn nên là `computed`.

## 5.6. Vòng đời component

### Khái niệm

```
setup  ->  onBeforeMount  ->  onMounted
       ->  [mỗi lần cập nhật: onBeforeUpdate -> onUpdated]
       ->  onBeforeUnmount  ->  onUnmounted
```

Trong `<script setup>`, phần thân script **chính là** `setup()`: chạy một lần khi component được tạo.

| Hook | Chạy khi | Dùng để |
|---|---|---|
| thân `<script setup>` | trước khi vẽ | khai báo state, computed, watch |
| `onMounted` | sau khi vào DOM | gọi API khởi tạo, thao tác DOM, đăng ký listener |
| `onBeforeUnmount` / `onUnmounted` | trước/sau khi bị gỡ | **dọn dẹp** |
| `onUpdated` | sau mỗi lần DOM cập nhật | hiếm dùng; ưu tiên `watch` với `flush: 'post'` |

Hook phải được **gọi đồng bộ** trong `setup` (trực tiếp hoặc trong composable được gọi từ `setup`), vì Vue
cần biết "component nào đang được tạo" để gắn hook vào.

### Vì sao dọn dẹp là bắt buộc

[`useInfiniteScroll.js`](../../frontend/src/shared/composables/useInfiniteScroll.js):

```js
export function useInfiniteScroll(onLoadMore, canLoadMore, isLoading) {
  const sentinel = ref(null)
  let observer = null

  const observe = () => {
    if (!sentinel.value) return
    observer?.disconnect()                    // (1) huỷ observer cũ trước khi tạo mới
    observer = new IntersectionObserver(
      (entries) => {
        if (entries[0]?.isIntersecting && canLoadMore.value && !isLoading.value) {
          onLoadMore()
        }
      },
      { rootMargin: '120px' }                 // (2) tải trước khi chạm đáy 120px
    )
    observer.observe(sentinel.value)
  }

  onMounted(() => observe())
  watch(sentinel, () => observe())            // (3) phần tử mốc đổi -> quan sát lại
  onBeforeUnmount(() => {
    observer?.disconnect()                    // (4) BẮT BUỘC dọn dẹp
  })

  return { sentinel }
}
```

Không có (4), `IntersectionObserver` vẫn giữ tham chiếu tới phần tử DOM và hàm `onLoadMore`: component đã
gỡ nhưng bộ nhớ không giải phóng, và observer vẫn có thể gọi `onLoadMore()` cho một trang không còn tồn
tại. Chuyển trang qua lại nhiều lần sẽ tích tụ hàng loạt observer.

Điểm (1) cũng quan trọng: `observe()` gọi từ cả `onMounted` lẫn `watch`, nên phải tự dọn bản cũ, nếu
không hai observer cùng bắn và tải trùng dữ liệu.

Quy tắc chung: **cái gì bạn đăng ký, bạn phải huỷ**: `setInterval`, `setTimeout` dài, `addEventListener`,
observer, kết nối WebSocket. Cùng mẫu đó ở
[`NotificationBell.vue`](../../frontend/src/features/notifications/components/NotificationBell.vue):

```js
onMounted(() => { document.addEventListener('click', onClickOutside) })
onUnmounted(() => { document.removeEventListener('click', onClickOutside) })
```

và ở `useInboxSocket.js`: `onUnmounted(disconnectInboxSocket)`.

### Tải dữ liệu: `onMounted` hay `watch(..., { immediate: true })`

`onMounted` chạy **một lần**. Nếu dữ liệu phụ thuộc tham số (id trong URL) có thể đổi **mà component được
tái sử dụng**, dùng `watch` (xem bài 06, mục 6.8). Không phụ thuộc tham số thì `onMounted` là đủ, như
`onMounted(loadTopics)` trong `TopicsPage.vue`.

## 5.7. `nextTick()`

Vue cập nhật DOM theo lô, không đồng bộ:

```js
count.value = 5
console.log(el.textContent)          // VẪN là giá trị cũ

await nextTick()
console.log(el.textContent)          // đã cập nhật
```

Dùng khi cần đo kích thước hoặc `focus` vào phần tử ngay sau khi dữ liệu đổi. (Nhắc lại bài 02: Vue gom
cập nhật và chạy ở microtask.)

## 5.8. Template ref và `useTemplateRef`

### Khái niệm

Đôi khi bạn cần truy cập **phần tử DOM thật** (focus một ô input, quan sát một phần tử, đo kích thước).
Gắn thuộc tính `ref="tên"` vào phần tử, rồi lấy nó trong script.

### Cách hiện đại (Vue 3.5+): `useTemplateRef`

```vue
<script setup>
import { useTemplateRef, onMounted } from 'vue'

const input = useTemplateRef('input')       // chuỗi khớp với ref="input" trong template

onMounted(() => {
  input.value?.focus()
})
</script>

<template>
  <input ref="input" />
</template>
```

Điều đã kiểm chứng: `input.value` là `null` cho đến khi component **mounted** (DOM chưa tồn tại), nên
dùng `?.`, hoặc chỉ đọc trong `onMounted` / `watch`.

Trong `v-for`, ref chứa **mảng** phần tử, và thứ tự **không đảm bảo** khớp thứ tự nguồn dữ liệu:

```vue
<ul><li v-for="item in list" :key="item.id" ref="items">{{ item.name }}</li></ul>
```
```js
const items = useTemplateRef('items')      // sau mounted: mảng các <li>
```

### Cách cũ (vẫn dùng được và vẫn còn trong dự án)

Trước 3.5 phải khai báo một `ref` có **tên trùng** với giá trị của `ref=""`:

```vue
<script setup>
const root = ref(null)          // phải trùng tên với ref="root"
</script>
<template><div ref="root">...</div></template>
```

Dự án dùng cách này, ví dụ `ref="root"` + `const root = ref(null)` trong `NotificationBell.vue`, và
`ref="sentinel"` ghép với `const { sentinel } = useInfiniteScroll(...)` trong `ThreadFeed.vue`. Nó vẫn
chạy bình thường trong Vue 3.5. **Code mới nên dùng `useTemplateRef`** vì tên chuỗi tường minh, không
phụ thuộc "ma thuật" trùng tên biến (dễ gây nhầm khi biến bị đổi tên).

`useTemplateRef` cũng dùng được trong composable: truyền tên ref làm tham số (`useTemplateRef(key)`), như hàm
`useFocus(key)` trong bài tập 6 (đã chạy thử với `jsdom`).

## 5.9. Bẫy mất reactivity

| Cách viết | Vì sao hỏng | Cách đúng |
|---|---|---|
| `const { a } = reactive({ a: 1 })` | `a` chỉ là số 1, đã ra khỏi hộp | `toRefs(state)`, hoặc dùng `state.a` |
| `state = { a: 2 }` với `let state = reactive(...)` | biến trỏ sang object thường | sửa trường (`state.a = 2`), hoặc dùng `ref` |
| `const { user } = useAuthStore()` | `user` là ảnh chụp tại thời điểm đó | `useAuthStore().user`, hoặc `storeToRefs(store)` |
| `const { thread } = props` | chép một giá trị ra biến thường | luôn `props.thread` (hoặc destructure trực tiếp từ `defineProps(...)` ở 3.5+, bài 04) |
| `watch(props.id, cb)` | truyền giá trị tĩnh | `watch(() => props.id, cb)` |
| `doSomething(count.value)` rồi mong hàm đó tự cập nhật | hàm nhận một số, không nhận hộp | truyền chính ref: `doSomething(count)` |
| `watch(list, cb)` rồi `list.value.push(x)` | cùng một mảng, không kích hoạt | `deep: true` hoặc gán mảng mới |

Kiểm chứng nhanh ví dụ 1 và 4 trong Node:

```js
const { a } = reactive({ a: 1 })        // a là 1 mãi mãi
let st = reactive({ a: 1 })
watchEffect(() => console.log(st.a))    // in 1
st = reactive({ a: 2 })                 // KHÔNG in thêm: effect vẫn theo dõi object cũ
```

Đây chính là lý do `ThreadCard.vue` viết `props.thread.visibility` bên trong `computed` thay vì tách
`thread` ra biến ngoài.

## 5.10. Composable: đóng gói logic có reactivity

Composable là **hàm** bắt đầu bằng `use`, dùng API của Vue (`ref`, `computed`, `watch`, hook vòng đời)
bên trong, và trả về state/hàm. Nó là cách tái sử dụng logic **có trạng thái**.

```js
// shared/composables/useCounter.js (ví dụ minh hoạ)
import { ref } from 'vue'
export function useCounter(start = 0) {
  const count = ref(start)
  const inc = () => count.value++
  return { count, inc }
}
```

Mỗi lần gọi `useCounter()` ra một bộ state **riêng**. Muốn state **dùng chung** thì khai báo ở cấp module (như
`notifications` trong `useNotification.js`, nằm ngoài hàm) hoặc dùng Pinia. Chi tiết, quy ước, và các
composable của dự án ở [bài 09](09-composables.md).

### Ví dụ ghép: tải theo tham số route

[`ThreadDetailPage.vue`](../../frontend/src/features/threads/pages/ThreadDetailPage.vue):

```js
const threadId = computed(() => route.params.id)

watch(
  threadId,
  (id) => {
    if (id) {
      commentStore.clearComments(id)
      loadThread(id)
    }
  },
  { immediate: true }
)

onBeforeUnmount(() => {
  commentStore.clearComments(threadId.value)
  threadStore.invalidateDetailRequest()
})
```

Nhìn lại bài này: `computed` dẫn xuất id từ route, `watch` + `immediate` thay cho `onMounted` và còn xử lý
khi id đổi, `onBeforeUnmount` dọn state (huỷ phản hồi đang bay, xoá bình luận cũ).

## 5.11. Lỗi hay gặp

| Triệu chứng | Nguyên nhân |
|---|---|
| Giao diện không cập nhật khi đổi dữ liệu | dữ liệu không đi qua `ref`/`reactive`; hoặc mất liên kết (mục 5.9) |
| `[object Object]` hiện trong template | ref lồng trong object nên không tự mở hộp |
| `undefined` khi đọc `.value` của `useTemplateRef` | đọc trước `onMounted`, hoặc tên chuỗi không khớp `ref="..."` |
| `watch` không chạy khi `push` vào mảng | thiếu `deep` (mục 5.5) |
| Màn hình hiện dữ liệu cũ khi chuyển `/thread/5` -> `/thread/6` | tải dữ liệu trong `onMounted` nhưng component được tái sử dụng; dùng `watch` |
| Request cũ ghi đè request mới | không huỷ/đánh số request (bài 02, 2.7; `onWatcherCleanup`) |
| Rò rỉ bộ nhớ, handler chạy "ma" sau khi đổi trang | quên huỷ listener/observer/timer ở `onBeforeUnmount` |
| Cảnh báo "onMounted is called when there is no active component instance" | gọi hook sau một `await` trong `setup`, hoặc ngoài `setup` |

## Tự kiểm tra

**1.** Trong `ThreadCard.vue`, đổi `excerpt` từ `computed` thành một hàm thường `getExcerpt()` gọi trong
template. Giải thích thay đổi về hiệu năng khi component vẽ lại nhiều lần.

<details><summary>Đáp án</summary>

Hàm chạy lại `stripHtml` (parse HTML) **mỗi lần component render**, kể cả khi `thread.body` không đổi
(ví dụ vì `isLoading` đổi). `computed` chỉ tính lại khi `props.thread` đổi.
</details>

**2.** Bỏ `onBeforeUnmount` khỏi `useInfiniteScroll`. Mô tả cụ thể cái gì tích tụ khi người dùng chuyển qua
lại giữa trang chủ và trang chi tiết 20 lần.

<details><summary>Đáp án</summary>

20 `IntersectionObserver` còn sống, mỗi cái giữ tham chiếu tới một phần tử DOM đã gỡ và tới closure
`onLoadMore`: rò rỉ bộ nhớ, và các observer cũ vẫn có thể gọi `threadStore.loadMoreThreads()`.
</details>

**3.** Vì sao `useInfiniteScroll` cần **cả** `onMounted` lẫn `watch(sentinel, ...)`?

<details><summary>Đáp án</summary>

`onMounted` quan sát lần đầu khi phần tử đã vào DOM. `watch(sentinel)` xử lý trường hợp phần tử mốc
xuất hiện/đổi sau đó (ví dụ bị `v-if` tạo lại). Thiếu một trong hai thì có tình huống không quan sát.
</details>

**4.** Dự đoán kết quả, rồi chạy kiểm chứng:
```js
const list = ref([])
watch(list, () => console.log('A'))
watch(list, () => console.log('B'), { deep: true })
list.value.push(1)
await nextTick()
```

<details><summary>Đáp án</summary>

Chỉ in `B`. `A` không chạy vì mảng vẫn là cùng một tham chiếu; `deep` mới theo dõi thay đổi bên trong.
</details>

**5.** Viết `useDebounce(value, delay)`: trả về ref chỉ cập nhật sau khi `value` ngừng đổi `delay` ms. Dọn
`setTimeout` đúng chỗ.

<details><summary>Đáp án</summary>

```js
import { ref, watch, onWatcherCleanup } from 'vue'
export function useDebounce(value, delay = 300) {
  const debounced = ref(value.value)
  watch(value, (v) => {
    const id = setTimeout(() => { debounced.value = v }, delay)
    onWatcherCleanup(() => clearTimeout(id))     // lần sau chạy, huỷ timer lần trước
  })
  return debounced
}
```
</details>

**6.** Viết composable `useFocus(key)` dùng `useTemplateRef(key)` và `onMounted` để focus phần tử, rồi dùng
nó trong một component có `<input ref="box" />`. Thử trên https://play.vuejs.org.

<details><summary>Đáp án</summary>

```js
import { useTemplateRef, onMounted } from 'vue'
export function useFocus(key) {
  const el = useTemplateRef(key)
  onMounted(() => el.value?.focus())
  return el
}
// component: const box = useFocus('box')    // template: <input ref="box" />
```
</details>

**7.** Dự án viết `ref="root"` với `const root = ref(null)`. Viết lại cho `NotificationBell.vue` bằng
`useTemplateRef`. Thay đổi nào trong template? (Gợi ý: không đổi gì.)

<details><summary>Đáp án</summary>

Template giữ `ref="root"`; script đổi `const root = ref(null)` thành `const root = useTemplateRef('root')`
(và import `useTemplateRef`). Phần `onClickOutside` dùng `root.value` y nguyên.
</details>

## Liên hệ dự án

- Đọc [`useNotification.js`](../../frontend/src/shared/composables/useNotification.js): state nằm **ngoài** hàm (dùng
  chung toàn app), xoá theo id, `setTimeout` hẹn giờ. Đối chiếu mục 5.2 và bài 02, mục 2.10.
- [`ThreadFeed.vue`](../../frontend/src/features/threads/components/ThreadFeed.vue): kết hợp `computed` bọc store,
  `onMounted` tải dữ liệu, `useInfiniteScroll`.
- [`RichTextEditor.vue`](../../frontend/src/shared/ui/RichTextEditor.vue): hai `watch` đồng bộ prop vào thư viện
  bên ngoài (`modelValue` -> nội dung editor, `disabled` -> `setEditable`) và chặn vòng lặp cập nhật.
- [`DefaultLayout.vue`](../../frontend/src/layouts/DefaultLayout.vue): gọi `useInboxSocket()` một lần trong
  setup để đăng ký `watch` token và `onUnmounted` ngắt WebSocket (bài 07, mục 7.9).

---

Trước: [04. Component và SFC](04-components-sfc.md) | Tiếp: [06. Vue Router](06-vue-router.md)
