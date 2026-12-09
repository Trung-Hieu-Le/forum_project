# 03. Vue cơ bản

> Mục tiêu: hiểu cách một ứng dụng Vue khởi động, đọc và viết được template (`v-if`, `v-for`,
> `v-model`...), và hiểu Vite làm gì trong dự án.
>
> File dự án để đối chiếu: [`app/main.js`](../../frontend/src/app/main.js),
> [`app/App.vue`](../../frontend/src/app/App.vue), [`vite.config.js`](../../frontend/vite.config.js).
>
> Tài liệu gốc: [Vue Tutorial](https://vuejs.org/tutorial/), [Template Syntax](https://vuejs.org/guide/essentials/template-syntax.html).
> Làm tutorial này trên trình duyệt (khoảng 30 phút) song song với bài này là cách học nhanh nhất.

## 3.1. Vue giải quyết vấn đề gì

### Khái niệm

Với JavaScript thuần, muốn đổi nội dung hiển thị bạn phải tự tìm phần tử và sửa DOM:

```js
document.getElementById('count').textContent = count      // thủ công, dễ quên, dễ lệch
```

Vue đảo ngược: bạn **mô tả** giao diện phụ thuộc vào dữ liệu nào, dữ liệu đổi thì Vue tự cập nhật
DOM. Đó là **declarative rendering** (kết xuất khai báo).

```vue
<span>{{ count }}</span>      <!-- count đổi -> chữ trên màn hình tự đổi -->
```

### Vì sao quan trọng

Khi giao diện lớn lên, số chỗ phải "nhớ cập nhật" tăng theo cấp số nhân. Nếu quên một chỗ, giao
diện hiển thị lệch với dữ liệu. Vue loại bỏ cả nhóm lỗi này: **giao diện là hàm của state**.

### Ví dụ chạy được (không cần cài gì)

Lưu thành `counter.html`, mở bằng trình duyệt:

```html
<!doctype html>
<div id="app">
  <button @click="count++">Bấm {{ count }} lần</button>
  <p v-if="count >= 3">Đã bấm nhiều rồi!</p>
</div>
<script src="https://unpkg.com/vue@3/dist/vue.global.js"></script>
<script>
  const { createApp, ref } = Vue
  createApp({
    setup() {
      const count = ref(0)
      return { count }
    },
  }).mount('#app')
</script>
```

Bản này dùng build "global" của Vue qua CDN để chạy ngay. Dự án thật dùng Vite và file `.vue`
(mục 3.5), nơi `<script setup>` bỏ luôn bước `return { count }`.

## 3.2. Khởi tạo ứng dụng

### Khái niệm

```js
import { createApp } from 'vue'
import App from './App.vue'

const app = createApp(App)    // (1) tạo app, App là component gốc
app.use(somePlugin)           // (2) cài plugin (router, pinia, i18n...)
app.mount('#app')             // (3) gắn vào phần tử <div id="app"> của index.html
```

- **Component gốc** là cây component bắt đầu từ đó.
- **Plugin** là thứ có thể `app.use()`: thêm tính năng cho toàn app (router, Pinia, i18n).
- Mỗi app độc lập, có thể có nhiều app trên một trang (hiếm).

### Liên hệ dự án: `app/main.js`

```js
import { createApp } from 'vue'
import { createAppPinia } from '@/app/plugins/pinia.js'
import router from '@/app/router/index.js'
import App from '@/app/App.vue'
import i18n, { applyLocale, resolveLocale, watchLocaleAcrossTabs } from '@/shared/i18n/index.js'
import { bindSessionHooks, useAuthStore } from '@/features/auth/store.js'
import '@/assets/styles/base.css'

const app = createApp(App)
app.use(createAppPinia())
app.use(router)
app.use(i18n)
bindSessionHooks(router)
watchLocaleAcrossTabs()

// The first navigation hydrates the session, so the user's saved language is known by now.
router.isReady().then(async () => {
  const { user } = useAuthStore()
  await applyLocale(resolveLocale(user?.preferredLanguage), { persist: false })
  app.mount('#app')
})
```

Đọc theo thứ tự:

1. `createApp(App)`: tạo app.
2. Ba lần `app.use(...)`: cài Pinia (kèm plugin reset session, bài 07), router, i18n. **Pinia phải cài
   trước khi dùng bất kỳ store nào**, và cài trước router vì guard của router dùng store.
3. `bindSessionHooks(router)`: nối lớp HTTP với auth store (bài 08).
4. `router.isReady().then(...)`: **chờ** điều hướng đầu tiên xong rồi mới `mount`.

### Vì sao phải chờ `router.isReady()`

Điều hướng đầu tiên chạy guard `authGuard` ([`app/router/guards.js`](../../frontend/src/app/router/guards.js)),
và guard này gọi `authStore.hydrate()` (bất đồng bộ): đổi cookie refresh lấy access token và thông tin
người dùng. Nếu mount ngay, người dùng thấy trang trắng hoặc trang đăng nhập nhấp nháy rồi mới bị
chuyển. Chờ xong thì lần vẽ đầu tiên đã ở đúng trang, và đã biết ngôn ngữ ưa thích của người dùng để
`applyLocale` trước khi vẽ.

Dòng `const { user } = useAuthStore()` ở đây destructuring **chỉ để đọc một lần** lúc khởi động,
nên không sao. Dùng trong component thì sai (bài 07).

### Đăng ký component: cục bộ là mặc định

Dự án **không** đăng ký component toàn cục bằng `app.component()`. Mỗi file `.vue` tự `import`
những gì nó dùng (ví dụ `App.vue` import `AppToaster`). Lợi ích: nhìn file là biết nó phụ thuộc gì,
và công cụ build loại bỏ được component không dùng.

## 3.3. Component gốc

[`app/App.vue`](../../frontend/src/app/App.vue):

```vue
<template>
  <div id="app">
    <AppToaster />
    <router-view />
  </div>
</template>

<script setup>
import AppToaster from '@/shared/ui/AppToaster.vue'
</script>

<style>
* { margin: 0; padding: 0; box-sizing: border-box; }
/* ... */
</style>
```

- `<AppToaster />`: toast thông báo, luôn hiện diện, nổi trên mọi trang.
- `<router-view />`: chỗ trống mà Vue Router điền component tương ứng với URL (bài 06). Vì `layouts/`
  cũng là component có `<router-view />`, các route lồng nhau xếp tầng bên trong nhau.
- `<style>` ở đây **không** có `scoped`, cố ý: đây là CSS reset áp dụng toàn ứng dụng. Component
  khác dùng `<style scoped>` (bài 04).

`import AppToaster` trong `<script setup>` là **đủ** để dùng `<AppToaster />` trong template. Không
cần khai báo `components: { ... }` như cách viết cũ.

## 3.4. Cú pháp template

Template của Vue là HTML hợp lệ, được trình biên dịch Vue chuyển thành hàm vẽ. **Directive** là
thuộc tính đặc biệt bắt đầu bằng `v-`.

### Nội suy văn bản

```vue
{{ thread.title }}
{{ thread.commentCount || 0 }}
{{ isHidden ? 'Show' : 'Hide' }}
```

Trong `{{ }}` viết được **biểu thức** (một thứ có giá trị), không viết được câu lệnh (`if`, `for`,
`const x = 1`). Muốn logic phức tạp, đưa vào `computed` (bài 05).

Nội dung trong `{{ }}` luôn được **escape**, nên an toàn trước XSS.

### `v-bind`: gắn dữ liệu vào thuộc tính

```vue
<router-link :to="`/thread/${thread.id}`">   <!-- `:` là viết tắt của v-bind: -->
<button :disabled="isLoading">
<img :src="authStore.user.avatar" alt="" />
```

Không có dấu `:` thì `to="/thread/id"` là chuỗi cố định; có `:` thì phần trong nháy là **biểu thức
JavaScript**. Từ Vue 3.4, tên thuộc tính trùng tên biến có thể viết gọn: `<div :id>` thay cho
`<div :id="id">`.

Thuộc tính boolean (`disabled`): giá trị falsy thì Vue **bỏ hẳn** thuộc tính khỏi DOM.

### Class và style động

```vue
<!-- object: bật/tắt class theo điều kiện -->
<article class="thread-card" :class="{ 'thread-hidden': isHidden }">

<!-- mảng -->
<button :class="['btn', isPrimary ? 'btn-primary' : 'btn-secondary']">
```

Class tĩnh và class động **cùng tồn tại**, Vue tự gộp. Dòng đầu là code thật trong
[`ThreadCard.vue`](../../frontend/src/features/threads/components/ThreadCard.vue).

### `v-if` / `v-else-if` / `v-else`

```vue
<span v-if="thread.topic" class="thread-topic">{{ thread.topic.name }}</span>
<span v-if="isHidden" class="badge-hidden">{{ t('threadsUi.card.hidden') }}</span>
```

Dòng đầu là mẫu bảo vệ quan trọng: chỉ vẽ khi `thread.topic` tồn tại, không thì khi dữ liệu chưa
tải xong sẽ lỗi "Cannot read properties of undefined (reading 'name')".

Một chuỗi `v-if` / `v-else-if` / `v-else` phải là **các phần tử liền kề**. Ví dụ ba trạng thái kinh
điển của một trang tải dữ liệu, rút gọn từ
[`ThreadDetailPage.vue`](../../frontend/src/features/threads/pages/ThreadDetailPage.vue):

```vue
<div v-if="threadStore.loading && !threadStore.currentThread">Đang tải...</div>
<template v-else-if="threadStore.currentThread"> ...nội dung... </template>
<div v-else>Không tìm thấy / lỗi</div>
```

`<template>` là thẻ "vô hình": gom nhiều phần tử dưới một `v-if` mà không sinh thêm thẻ HTML.

### `v-show` và khác biệt với `v-if`

| | Hành vi |
|---|---|
| `v-if` | **không tạo** phần tử trong DOM khi sai (và huỷ component bên trong) |
| `v-show` | luôn tạo, chỉ đặt `display: none` |

Bật tắt liên tục -> `v-show` (không phải dựng lại). Ít đổi, hoặc nội dung nặng và có thể không bao giờ cần
-> `v-if`. `v-show` không dùng được trên `<template>` và không đi với `v-else`.

### `v-for`

```vue
<ThreadCard
  v-for="thread in threads"
  :key="thread.id"
  :thread="thread"
/>
```

**`:key` gần như bắt buộc** và phải **ổn định, duy nhất** (chuỗi hoặc số, không dùng object). Vue dùng
key để biết phần tử nào là phần tử nào khi danh sách đổi.

**Đừng dùng chỉ số mảng làm key** nếu danh sách có thể xoá, chèn, đổi thứ tự: xoá phần tử đầu thì mọi
chỉ số dịch, Vue tái sử dụng sai node, hậu quả điển hình là ô input hoặc checkbox "nhảy" sang hàng khác.

Biến thể:

```vue
<li v-for="(item, index) in list" :key="item.id">
<li v-for="(value, key) in object" :key="key">
<li v-for="n in 5" :key="n">          <!-- n chạy từ 1 đến 5 -->
```

Khi key phải ghép từ nhiều trường, dùng template literal, như
[`SearchPage.vue`](../../frontend/src/features/search/pages/SearchPage.vue):
`` :key="`${result.type}-${result.threadId}-${result.commentId}`" ``.

**Không đặt `v-for` và `v-if` trên cùng một phần tử.** Trong Vue 3, `v-if` có độ ưu tiên **cao hơn**
nên chạy trước và **không** thấy biến vòng lặp: `v-for="todo in todos" v-if="!todo.isComplete"` báo lỗi
"todo is not defined". Hai cách đúng: lọc sẵn bằng `computed` (khuyến nghị), hoặc bọc bằng `<template>`:

```vue
<template v-for="todo in todos" :key="todo.id">
  <li v-if="!todo.isComplete">{{ todo.name }}</li>
</template>
```

### `v-on`: bắt sự kiện

```vue
<button @click="confirmDelete">                          <!-- @ là viết tắt của v-on: -->
<button @click="$emit('toggle-visibility', thread.id)">  <!-- gọi trực tiếp (inline) -->
<button @click="open = !open">                           <!-- phép gán cũng là biểu thức -->
<form @submit.prevent="handleSubmit">
<input @keyup.enter="handleSearch">
```

Modifier hay dùng: `.prevent` (chặn hành vi mặc định), `.stop` (chặn nổi bọt), `.once`, `.self`;
phím: `.enter`, `.esc`. `.prevent` trên form rất quan trọng: không có nó trình duyệt **tải lại
trang** khi submit. `.stop` dùng trong
[`ThreadCreateModal.vue`](../../frontend/src/features/threads/components/ThreadCreateModal.vue):
`<div class="modal-content" @click.stop>` để bấm vào nội dung hộp thoại không kích hoạt
`@click="closeModal"` của lớp phủ phía ngoài.

Method handler (`@click="confirmDelete"`) nhận `event` làm tham số. Inline (`@click="foo(1, $event)"`)
thì truyền `$event` tường minh.

### `v-model`: liên kết hai chiều

```vue
<input v-model="username" />
```

Tương đương:

```vue
<input :value="username" @input="username = $event.target.value" />
```

`v-model` chọn thuộc tính và sự kiện phù hợp theo loại phần tử: `<input type="text">` và `<textarea>` dùng
`value` + `input`; checkbox dùng `checked` + `change`; `<select>` dùng `value` + `change`.

Ba modifier dựng sẵn:

```vue
<input v-model.trim="username" />     <!-- tự cắt khoảng trắng đầu/cuối -->
<input v-model.number="age" />        <!-- ép sang số bằng parseFloat -->
<input v-model.lazy="text" />         <!-- đồng bộ theo sự kiện change thay vì input -->
```

Chi tiết dễ sai:

- `.number` dùng `parseFloat()`, **nếu không parse được thì giữ nguyên chuỗi gốc**: `age` vẫn có thể là
  string. `<input type="number">` được Vue tự áp dụng `.number`.
- `.lazy` chỉ khác với input văn bản và textarea; checkbox, radio, select vốn đã dùng `change`.

Ví dụ thật: form tạo bài viết `v-model="formData.title"` trong
[`ThreadCreateModal.vue`](../../frontend/src/features/threads/components/ThreadCreateModal.vue); và
`v-model="searchType"` trên radio `value="THREAD"` trong `SearchPage.vue`.

### `v-html` và cảnh báo bảo mật

```vue
<div v-html="sanitizedBody"></div>
```

`v-html` chèn HTML **thô**, không escape. Nếu nội dung đến từ người dùng, đó là lỗ hổng XSS trực tiếp.

Nội dung bài viết của dự án là HTML từ TipTap, nên **bắt buộc** làm sạch trước bằng DOMPurify
([`shared/utils/html.js`](../../frontend/src/shared/utils/html.js)). Trong `ThreadDetailPage.vue`:

```vue
<!-- eslint-disable-next-line vue/no-v-html -- passed through sanitizeHtml (DOMPurify) -->
<div class="thread-body rich-content" v-html="sanitizedBody"></div>
```

ESLint có luật `vue/no-v-html` cảnh báo mọi chỗ dùng; dự án tắt nó **từng dòng, kèm lý do** (bài 13).
Quy tắc: **không bao giờ** đưa dữ liệu người dùng vào `v-html` mà chưa sanitize.

## 3.5. File `.vue` và Vite

Trình duyệt không hiểu `.vue`. **Vite** (cùng plugin `@vitejs/plugin-vue`) biên dịch mỗi file
`.vue` thành JavaScript thường. Vite có hai vai trò:

- **Dev server** (`npm run dev`): phục vụ file trực tiếp dạng ES module, cập nhật nóng (HMR) trong
  mili giây khi bạn sửa code.
- **Build** (`npm run build`): đóng gói, tối ưu, tách chunk vào `dist/`.

[`vite.config.js`](../../frontend/vite.config.js) của dự án (rút gọn cách xuống dòng):

```js
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
  },
  server: {
    port: 5173,
    proxy: {
      '/api': { target: 'http://localhost:8080', changeOrigin: true },
      '/ws': { target: 'http://localhost:8080', changeOrigin: true, ws: true },
    },
  },
  test: { environment: 'jsdom', include: ['src/**/*.test.js'] },
})
```

- **alias `@`**: viết `import x from '@/shared/utils/string.js'` thay vì `'../../shared/utils/string.js'`.
- **proxy**: dev server chuyển tiếp `/api` sang backend, nên frontend gọi đường dẫn tương đối và trình
  duyệt coi như cùng origin, **không gặp CORS khi phát triển**. `ws: true` cần cho WebSocket.
- **`test`**: cấu hình Vitest (jsdom giả lập trình duyệt), bài 12.

Config không còn `define: { global: 'globalThis' }` như trước: hack đó chỉ phục vụ thư viện SockJS cũ,
đã bỏ khi chuyển sang WebSocket native.

### Biến môi trường

```
# frontend/.env.development, .env.production
VITE_API_BASE_URL=/api
VITE_WS_URL=/ws
```

Chỉ biến có tiền tố `VITE_` mới lộ ra mã trình duyệt, đọc bằng `import.meta.env`:

```js
export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api'     // shared/api/http.js
```

**Không bao giờ** để bí mật (secret, password) trong biến `VITE_*`: chúng bị nhúng nguyên văn vào gói
JavaScript mà ai cũng đọc được. Chi tiết `.env` ở bài 13.

Lệnh:

```bash
npm run dev       # dev server, hot reload
npm run build     # đóng gói vào dist/
npm run preview   # xem thử bản build
```

## 3.6. Lỗi hay gặp

| Triệu chứng | Nguyên nhân thường gặp |
|---|---|
| Trang trắng, console báo "Cannot read properties of undefined" | dữ liệu chưa tải xong mà template đã đọc `a.b.c`; thêm `v-if` hoặc `?.` |
| Trình duyệt tải lại trang khi bấm Submit | quên `.prevent` ở `@submit` |
| Thuộc tính hiện đúng chữ `thread.id` thay vì giá trị | quên `:` trước tên thuộc tính |
| Chữ `{{ x }}` hiện nguyên văn | đang ở file HTML thường chưa được Vue mount tới phần tử đó |
| Input/checkbox "nhảy" sang hàng khác khi xoá | dùng chỉ số mảng làm `:key` |
| `v-for` và `v-if` cùng thẻ báo "not defined" | độ ưu tiên `v-if` cao hơn; lọc bằng `computed` |
| Component không hiện, console cảnh báo "Failed to resolve component" | thiếu `import` (hoặc sai tên) trong `<script setup>` |
| `v-html` hiện thẻ script/onerror chạy | dữ liệu người dùng chưa qua `sanitizeHtml` |

## Tự kiểm tra

**1.** Trong `ThreadCard.vue`, tìm mọi chỗ dùng `v-if` và nói mỗi cái bảo vệ khỏi lỗi gì.

<details><summary>Đáp án</summary>

`v-if="thread.topic"` (topic có thể null), `v-if="isHidden"` (badge chỉ cho thread bị ẩn),
`v-if="isOwnerOrAdmin"` (khối nút sửa/xoá chỉ cho chủ bài hoặc staff; chỉ là giao diện, quyền thật do backend).
</details>

**2.** Đổi `:key="thread.id"` thành `:key="index"` trong `ThreadFeed.vue`. Mô tả một thao tác của
người dùng khiến giao diện sai.

<details><summary>Đáp án</summary>

Xoá bài ở đầu danh sách: mọi chỉ số dịch, Vue tái sử dụng node cũ cho dữ liệu mới. Component có state
nội bộ (trạng thái focus, nội dung đang gõ, hiệu ứng) sẽ gắn nhầm sang bài khác.
</details>

**3.** Nếu xoá mục `proxy` trong `vite.config.js` và chạy `npm run dev`, lỗi gì và ở đâu?

<details><summary>Đáp án</summary>

Request `/api/...` gửi tới chính Vite (cổng 5173) chứ không tới backend, nên trả 404 (hoặc HTML của
`index.html`) và axios báo lỗi trong Network/Console. Với WebSocket, kết nối `/ws` thất bại.
</details>

**4.** Vì sao `<style>` của `App.vue` không `scoped` còn `ThreadCard.vue` thì có?

<details><summary>Đáp án</summary>

`App.vue` chứa CSS reset phải áp dụng cho toàn bộ trang. `scoped` giới hạn CSS trong component, đúng
cho phần còn lại.
</details>

**5.** Viết template hiển thị danh sách `items` với 3 trạng thái: đang tải, rỗng, có dữ liệu (dùng
`v-if` / `v-else-if` / `v-else`). Dữ liệu từ `loading` và `items`.

<details><summary>Đáp án</summary>

```vue
<p v-if="loading">Đang tải...</p>
<p v-else-if="items.length === 0">Chưa có dữ liệu</p>
<ul v-else>
  <li v-for="item in items" :key="item.id">{{ item.name }}</li>
</ul>
```
</details>

**6.** Mở https://play.vuejs.org, viết ô input `v-model.trim` và dòng chữ hiển thị độ dài chuỗi sau khi
trim. Thử thêm `.lazy` và quan sát thay đổi.

## Liên hệ dự án

- [`app/main.js`](../../frontend/src/app/main.js): thứ tự `use` -> `isReady` -> `mount`.
- [`app/pages/ErrorPage.vue`](../../frontend/src/app/pages/ErrorPage.vue): một component nhỏ hoàn chỉnh
  dùng nội suy, `router-link`, `computed`: đọc để thấy các mảnh của bài này ghép lại.
- [`features/admin/pages/TopicsPage.vue`](../../frontend/src/features/admin/pages/TopicsPage.vue) (trang admin
  quản lý chủ đề): form `@submit.prevent`, `v-model`, `v-if`/`v-else`, `v-for` trong 100 dòng template.

---

Trước: [02. Bất đồng bộ](02-javascript-async.md) | Tiếp: [04. Component và SFC](04-components-sfc.md)
