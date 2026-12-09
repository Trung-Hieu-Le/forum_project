# 06. Vue Router

> Mục tiêu: định nghĩa route, hiểu **layout là parent route** (route lồng nhau), tách trang bằng lazy
> route, và viết **navigation guard** để bảo vệ trang.
>
> File dự án để đối chiếu: [`app/router/routes.js`](../../frontend/src/app/router/routes.js),
> [`app/router/guards.js`](../../frontend/src/app/router/guards.js),
> [`app/router/index.js`](../../frontend/src/app/router/index.js),
> [`guards.test.js`](../../frontend/src/app/router/guards.test.js), thư mục [`layouts/`](../../frontend/src/layouts/).
>
> Tài liệu gốc: [Vue Router: Getting Started](https://router.vuejs.org/guide/), [Nested Routes](https://router.vuejs.org/guide/essentials/nested-routes.html),
> [Navigation Guards](https://router.vuejs.org/guide/advanced/navigation-guards.html), [Lazy Loading](https://router.vuejs.org/guide/advanced/lazy-loading.html).

## 6.1. SPA và routing phía client

### Khái niệm

Trang web truyền thống: bấm link -> trình duyệt tải lại **toàn bộ** trang từ server. SPA (Single Page
Application): chỉ tải một lần, sau đó JavaScript **thay component** theo URL: không tải lại trang, chuyển
trang tức thì, state trong bộ nhớ (store, WebSocket) còn nguyên.

**Vue Router** ánh xạ URL <-> component, và cập nhật URL (History API) khi bạn điều hướng.

### Ví dụ nhỏ chạy được

Cài tối thiểu (trên https://play.vuejs.org hoặc dự án Vite):

```js
import { createRouter, createWebHistory } from 'vue-router'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', component: Home },
    { path: '/about', component: About },
  ],
})
// main.js:  app.use(router)
```
```vue
<template>
  <nav><router-link to="/">Home</router-link> <router-link to="/about">About</router-link></nav>
  <router-view />       <!-- component khớp URL được vẽ ở đây -->
</template>
```

`<router-link>` sinh thẻ `<a>` nhưng chặn việc tải lại trang. **Đừng dùng `<a href>`** cho liên kết nội bộ:
nó tải lại cả ứng dụng và mất state.

## 6.2. Định nghĩa route

Bảng route thật nằm ở [`routes.js`](../../frontend/src/app/router/routes.js). Đây là bản **rút gọn** (bỏ bớt route, gộp dòng):

```js
export const routes = [
  { path: '/', redirect: '/home' },
  {
    path: '/',
    component: () => import('@/layouts/DefaultLayout.vue'),
    meta: { requiresAuth: true },
    children: [
      { path: 'home', name: 'Home', component: () => import('@/features/threads/pages/HomePage.vue') },
      { path: 'thread/:id', name: 'ThreadDetail', component: () => import('@/features/threads/pages/ThreadDetailPage.vue') },
    ],
  },
  { path: '/error/:statusCode(403|404|500)', name: 'ErrorPage', component: () => import('@/app/pages/ErrorPage.vue') },
  { path: '/:pathMatch(.*)*', redirect: '/error/404' },
]
```

Các trường thường dùng: `path`, `name` (duy nhất, để điều hướng không cần URL cứng), `component`,
`children`, `redirect`, `meta`.

### Tham số động

```js
'/thread/:id'                  // /thread/5 -> route.params.id = '5'
```

**`params.id` luôn là chuỗi**, kể cả khi trông như số. Đây là gốc của lỗi so sánh `5 === '5'` là `false`, và lý
do dự án có `isSameUser` ép về `Number` (bài 01).

### Ràng buộc bằng biểu thức chính quy

```js
'/error/:statusCode(403|404|500)'     // chỉ khớp đúng ba mã này
```

`/error/999` không khớp route này và rơi xuống route bắt-tất-cả.

### Route bắt tất cả (404)

```js
{ path: '/:pathMatch(.*)*', redirect: '/error/404' }
```

Dấu `*` cuối cho phép `pathMatch` là mảng các đoạn (`/a/b/c`), cần khi điều hướng tới route này bằng
tên. **Thứ tự mảng route không quyết định route nào thắng**: Vue Router 4 **xếp hạng** các route theo độ cụ thể
(path tĩnh thắng path có tham số, tham số thắng catch-all), nên catch-all đặt ở đâu cũng không nuốt route
khác. Đặt cuối cùng chỉ là quy ước để dễ đọc. (Cách hiểu cũ "chọn route khớp đầu tiên" đúng với Vue Router 3 chứ không phải 4.)

### `meta`: dữ liệu tuỳ ý gắn vào route

`meta` không có ý nghĩa với Vue Router; đó là chỗ **bạn** ghi chú để đọc lại trong guard. Dự án dùng bốn cờ:

| Cờ | Nghĩa | Nơi khai báo |
|---|---|---|
| `guest: true` | trang chỉ dành cho người **chưa** đăng nhập (login, register...) | từng route con của `AuthLayout` |
| `requiresAuth: true` | cần đăng nhập | route cha `DefaultLayout` |
| `requiresStaff: true` | cần ADMIN hoặc MODERATOR | route cha `admin` |
| `requiresAdmin: true` | cần ADMIN | route `admin/users` |

## 6.3. Layout là parent route (route lồng nhau)

### Vấn đề: layout bọc trong từng trang

Cách nghĩ đầu tiên: mỗi trang tự bọc layout.

```vue
<!-- Home.vue -->
<template><MainLayout> ...nội dung Home... </MainLayout></template>
<!-- ThreadDetail.vue -->
<template><MainLayout> ...nội dung thread... </MainLayout></template>
```

Mỗi lần chuyển trang, Vue **huỷ trang cũ cùng cái layout bên trong nó** rồi dựng lại layout mới: header
vẽ lại, các hook vòng đời chạy lại, kết nối WebSocket trong layout bị ngắt rồi nối lại và dễ mất thông
báo đang đến. Layout "nhấp nháy" là triệu chứng nhìn thấy được.

### Giải pháp: layout là route cha, trang là route con

```js
{
  path: '/',
  component: () => import('@/layouts/DefaultLayout.vue'),   // cha: khung có header
  meta: { requiresAuth: true },
  children: [
    { path: 'home', name: 'Home', component: () => import('@/features/threads/pages/HomePage.vue') },
    { path: 'threads', name: 'ThreadList', component: () => import('@/features/threads/pages/ThreadListPage.vue') },
    { path: 'thread/:id', name: 'ThreadDetail', component: () => import('@/features/threads/pages/ThreadDetailPage.vue') },
  ],
}
```

và trong layout đặt một `<router-view />` để chừa chỗ cho trang con:

```vue
<!-- layouts/DefaultLayout.vue (rút gọn) -->
<template>
  <div class="main-layout">
    <header> ...logo, chuông, nút đăng xuất... </header>
    <main class="main-content">
      <router-view />          <!-- Home / ThreadList / ThreadDetail hiện ở đây -->
    </main>
  </div>
</template>
```

Khi chuyển từ `/home` sang `/thread/5`, cả hai cùng khớp route cha `DefaultLayout`. Vue Router chỉ
**thay phần con**, còn layout **giữ nguyên, không remount**. Header, chuông thông báo, và kết nối WebSocket
(`useInboxSocket()` được gọi một lần trong `DefaultLayout.vue`) sống suốt phiên đăng nhập.

Cấu trúc các tầng `<router-view>` của dự án:

```
App.vue                      <router-view/>   ← tầng 1
 └─ AuthLayout               <router-view/>   ← tầng 2   (login, register, forgot-password, ...)
 └─ DefaultLayout            <router-view/>   ← tầng 2
     ├─ HomePage, ThreadListPage, ThreadDetailPage, SearchPage
     ├─ SettingsLayout       <router-view/>   ← tầng 3   (ProfilePage, PasswordPage, PreferencesPage)
     └─ AdminLayout          <router-view/>   ← tầng 3   (DashboardPage, ModerationPage, TopicsPage, UsersPage)
```

Mỗi `<router-view>` hiển thị **một cấp** của chuỗi route khớp. Vì vậy `SettingsLayout` và `AdminLayout` vừa
là con của `DefaultLayout` (có header chung) vừa là cha của các trang cài đặt/quản trị (có thanh bên riêng).

### Chi tiết cần biết

- **Hai route cha cùng `path: '/'`** (một cho `AuthLayout`, một cho `DefaultLayout`) là hợp lệ vì các route con
  khác path (`login` với `home`). Cha chỉ là "khung", không tự đại diện một URL.
- **`path: ''` ở route con** là trang mặc định của cha. `AdminLayout` dùng nó cho `DashboardPage` (URL `/admin`):
  ```js
  { path: 'admin', component: () => import('@/layouts/AdminLayout.vue'), meta: { requiresStaff: true },
    children: [ { path: '', name: 'AdminDashboard', component: ... }, { path: 'moderation', ... } ] }
  ```
- **`redirect` ở route cha** đưa người dùng tới trang con mặc định: `settings` có
  `redirect: '/settings/profile'`.
- **Đường dẫn con bắt đầu bằng `/` được coi là đường dẫn gốc** (không nối vào cha). Dự án dùng đường dẫn tương
  đối (`'home'`, không `'/home'`) để URL tự nhiên ghép với cha.
- **Đặt `name` cho route con**, như dự án làm (`Home`, `ThreadDetail`...). Route cha chỉ là khung nên không cần tên;
  với `path: ''`, docs khuyên đặt tên cho con để điều hướng bằng tên luôn hiện đúng trang con.

### `meta` được kế thừa từ cha

`route.meta` trong guard là kết quả **trộn nông** `meta` của mọi route khớp, từ cha xuống con (con ghi đè khoá
trùng). Cho nên chỉ cần `meta: { requiresAuth: true }` ở `DefaultLayout`, mọi trang con (home, threads,
settings, admin) đều tự cần đăng nhập, không phải lặp lại 10 lần. `admin/users` thêm `requiresAdmin: true` ở
con, nên mang đủ `requiresAuth` (từ ông), `requiresStaff` (từ cha) và `requiresAdmin` của chính nó. Có test
chứng minh điều này (`inherits requiresAuth for nested routes`, `guards.test.js`).

## 6.4. Lazy route (tách mã theo trang)

```js
component: () => import('@/features/threads/pages/ThreadDetailPage.vue')   // hàm trả Promise
```

So với `import ThreadDetailPage from ...` ở đầu file:

| | import tĩnh | `() => import(...)` (lazy) |
|---|---|---|
| Khi nào tải | cùng gói chính, ngay lúc đầu | **khi người dùng vào route lần đầu** |
| Kích thước tải lần đầu | lớn | nhỏ |
| Tải lại lần sau | | dùng bản đã cache |

Vite (Rollup) thấy `import()` động và **tách mỗi trang thành một file riêng** (chunk). Vue Router tài liệu khuyến
nghị dùng cho **mọi** route. Dự án lazy cả trang lẫn layout. Kết quả `vite build` thật (số liệu xấp xỉ, đã
chạy trong Docker):

```
dist/assets/index-*.js              ~257 kB   gói chính: Vue, router, Pinia, i18n, axios...
dist/assets/LoginPage-*.js          ~3.5 kB   chỉ tải khi vào /login
dist/assets/DefaultLayout-*.js      ~28 kB    khung có chuông + socket
dist/assets/ThreadCreateModal-*.js  ~432 kB   chứa TipTap (trình soạn thảo), chỉ tải khi cần
dist/assets/vi-*.js, ja-*.js        ~14-15 kB ngôn ngữ vi/ja, tải khi chọn
```

Người vào trang đăng nhập không phải tải mã trang Admin hay TipTap. Đây là lợi ích đo được, không chỉ
lý thuyết. (Con số có thể đổi khi code đổi: chạy `npm run build` để xem bản của bạn.)

**Lỗi hay gặp:** sau khi triển khai bản mới, tab đang mở giữ tên chunk cũ, và khi người dùng chuyển tới
route chưa tải sẽ lỗi "Failed to fetch dynamically imported module" (file chunk cũ đã bị xoá). Cách giảm
thiểu: bắt `router.onError` và tải lại trang khi gặp lỗi tải chunk.

## 6.5. Tạo router: history mode

```js
const router = createRouter({ history: createWebHistory(), routes })
```

| Chế độ | URL | Yêu cầu |
|---|---|---|
| `createWebHistory()` | `/thread/5` (đẹp) | server phải trả `index.html` cho mọi đường dẫn không phải file |
| `createWebHashHistory()` | `/#/thread/5` | không cần cấu hình server |

Dự án dùng `createWebHistory`, nên nginx của container frontend có fallback
([`docker/frontend/nginx-spa.conf`](../../docker/frontend/nginx-spa.conf)):

```nginx
location / {
    try_files $uri $uri/ /index.html;
}
```

Thiếu dòng này, người dùng F5 tại `/thread/5` nhận 404 từ nginx (vì không có file đó), dù route tồn tại phía
client. Vite dev server tự có fallback tương tự.

[`app/router/index.js`](../../frontend/src/app/router/index.js) rất ngắn: tạo router, rồi `router.beforeEach(authGuard)`.
Bảng route (`routes.js`) và guard (`guards.js`) tách thành file riêng để **test độc lập** (mục 6.6).

## 6.6. Navigation guard: bảo vệ route

### Khái niệm

Guard là hàm chạy **trước khi** điều hướng hoàn tất, có quyền cho qua, huỷ, hoặc chuyển hướng. Vue Router 4
dùng **giá trị trả về**:

| Trả về | Ý nghĩa |
|---|---|
| `undefined` / `true` | cho đi tiếp |
| `false` | huỷ điều hướng (URL được đặt lại như cũ) |
| chuỗi hoặc object địa chỉ | **chuyển hướng** tới đó (như `router.push`) |
| ném `Error` | huỷ và gọi `router.onError` |

Guard có thể `async` (trả Promise): router **chờ** xong rồi mới đi tiếp. Tham số thứ ba `next` đã bị tài
liệu đánh dấu **deprecated** và sẽ bị bỏ; **dự án không dùng `next`**.

Có ba loại: toàn cục (`router.beforeEach`, `afterEach`), theo route (`beforeEnter` trong route record), và
trong component (`onBeforeRouteUpdate`, `onBeforeRouteLeave`). Dự án dùng một guard toàn cục.

### Guard thật của dự án

[`guards.js`](../../frontend/src/app/router/guards.js):

```js
export async function authGuard(to) {
  const authStore = useAuthStore()

  if (!authStore.hydrated) {                                        // (1)
    await authStore.hydrate()
  }

  if (to.meta.guest && authStore.isAuthenticated) {                 // (2)
    return '/home'
  }
  if (to.meta.requiresAuth && !authStore.isAuthenticated) {         // (3)
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.meta.requiresAdmin && !authStore.isAdmin) {                // (4)
    return '/error/403'
  }
  if (to.meta.requiresStaff && !authStore.isStaff) {                // (4)
    return '/error/403'
  }
  return true                                                       // (5)
}
```

### (1) `hydrate()`: vì sao cần

Khi người dùng F5, mọi biến JavaScript bị xoá, **access token (nằm trong bộ nhớ) cũng mất**. Chỉ còn cookie
refresh `HttpOnly` mà JavaScript không đọc được. `hydrate()` gọi API refresh: nếu cookie còn hiệu lực
thì lấy lại access token và thông tin người dùng; nếu 401 thì coi như chưa đăng nhập.

```js
async hydrate() {
  if (this.hydrated) return
  try {
    await coordinator.refresh()
  } catch {
    this.clearSession()
  } finally {
    this.hydrated = true
  }
}
```

(`features/auth/store.js`; chi tiết refresh ở bài 08.) Cờ `hydrated` đảm bảo việc này xảy ra **một lần**
cho cả phiên, không phải mỗi lần chuyển trang. Đây cũng là lý do `main.js` chờ `router.isReady()` trước
khi `mount` (bài 03).

### (2) Chặn người đã đăng nhập vào trang đăng nhập

Đã đăng nhập mà gõ `/login` thì chuyển thẳng `/home`, nhờ cờ `guest`.

### (3) Lưu đích đến để quay lại

Người dùng mở `/thread/42` khi chưa đăng nhập -> bị chuyển tới `/login?redirect=/thread/42`. Sau đăng nhập,
`LoginPage.vue` đọc `route.query.redirect` và đưa họ **về đúng bài viết**:

```js
router.push(safeInternalPath(route.query.redirect))    // LoginPage.vue
```

`safeInternalPath` ([`shared/utils/navigation.js`](../../frontend/src/shared/utils/navigation.js)) chỉ chấp nhận
đường dẫn nội bộ bắt đầu bằng `/` và **không** bắt đầu bằng `//`. Nếu không, kẻ tấn công gửi link
`/login?redirect=//evil.com` để đưa nạn nhân sang trang giả sau khi đăng nhập (open redirect). Mọi giá trị đến từ URL
đều phải coi là **không tin cậy**.

### (4) Guard chỉ là giao diện, không phải bảo mật

Guard chặn `/admin` với người không đủ quyền. Nhưng đó chỉ để giao diện không hiện trang trống đầy lỗi
403. Người dùng sửa được mọi thứ trong trình duyệt (kể cả vá hàm guard). **Chặn thật nằm ở backend**,
kiểm tra quyền từ access token đã ký ở mỗi API. Frontend không bao giờ là tuyến phòng thủ duy nhất.

### (5) Đừng tạo vòng chuyển hướng

Guard chuyển hướng tới `/login`, rồi guard chạy lại cho `/login`: nếu `/login` cũng bị chuyển hướng ngược lại thì
lặp vô hạn. Dự án tránh bằng cách `/login` không có `requiresAuth`. Tài liệu Vue Router cảnh báo cùng điều này
(kiểm tra `to.name !== 'Login'` khi cần).

### Hook từ lớp HTTP

Khi refresh thất bại giữa phiên (cookie hết hạn), lớp HTTP gọi hook `lost` do `bindSessionHooks(router)` (trong
`auth/store.js`) cài:

```js
lost: () => {
  store.clearSession()
  if (router.currentRoute.value.meta.requiresAuth) {
    router.push({ path: '/login', query: { redirect: router.currentRoute.value.fullPath } })
  }
},
```

### Vì sao guard dùng được store

Guard gọi `useAuthStore()` ngoài component. Pinia chỉ hoạt động sau `app.use(pinia)`. Vì `main.js` cài Pinia
**trước** router (`app.use(createAppPinia())` rồi `app.use(router)`), và điều hướng đầu tiên chạy khi router được
cài, store đã sẵn sàng. Đảo thứ tự hai dòng đó thì guard lỗi "getActivePinia() was called but there was no active Pinia".

### Test guard

[`guards.test.js`](../../frontend/src/app/router/guards.test.js) dùng router với **memory history** và chính
`routes`, nên test đúng bảng route thật mà không cần trình duyệt:

```js
const router = createRouter({ history: createMemoryHistory(), routes })
router.beforeEach(authGuard)

it('sends anonymous users to /login with a redirect', async () => {
  await router.push('/threads')
  expect(router.currentRoute.value.path).toBe('/login')
  expect(router.currentRoute.value.query.redirect).toBe('/threads')
})
```

Chạy `npm test` (bài 12). Có test, bạn dám sửa bảng route mà không sợ vỡ phân quyền.

## 6.7. Điều hướng trong component

### Trong template

```vue
<router-link :to="`/thread/${thread.id}`">{{ thread.title }}</router-link>
<router-link :to="{ name: 'ThreadDetail', params: { id: thread.id } }">Chi tiết</router-link>
<router-link to="/settings/profile" active-class="active">Hồ sơ</router-link>
```

`active-class` tự thêm class khi URL hiện tại khớp (dùng trong `SettingsLayout.vue`).

### Trong script

```js
import { useRouter, useRoute } from 'vue-router'

const router = useRouter()      // để ĐIỀU HƯỚNG
const route = useRoute()        // để ĐỌC route hiện tại (reactive)

router.push('/home')
router.push({ name: 'ThreadDetail', params: { id: 5 } })
router.push({ path: '/search', query: { q: 'vue' } })
router.replace('/login')        // thay thế, không thêm vào lịch sử
router.back()

route.params.id
route.query.redirect
```

`push` thêm một mục vào lịch sử; `replace` thay mục hiện tại. Dùng `replace` khi bước hiện tại không nên
quay lại được: `AuthCallbackPage.vue` dùng `router.replace('/home')` để nút Back không đưa người dùng về trang
callback.

### Query và params

| | Ví dụ | Dùng cho |
|---|---|---|
| params | `/thread/5` | **định danh** tài nguyên, bắt buộc để vào đúng trang |
| query | `/search?q=vue&type=THREAD` | bộ lọc, từ khoá, trạng thái tuỳ chọn |

`SearchPage.vue` đọc `route.query.q` làm giá trị khởi đầu và ghi lại bằng `router.push({ query })`, nên URL
tìm kiếm chia sẻ/refresh được. Mọi giá trị trong `route.query` và `route.params` là **chuỗi**.

## 6.8. Phản ứng khi tham số route đổi

Chuyển từ `/thread/5` sang `/thread/6`: cùng một route record, nên Vue **tái sử dụng** component
`ThreadDetailPage`, `onMounted` **không** chạy lại. Nếu chỉ tải dữ liệu trong `onMounted`, màn hình vẫn hiện
bài cũ.

```js
const threadId = computed(() => route.params.id)

watch(threadId, (id) => {
  if (id) loadThread(id)
}, { immediate: true })           // immediate thay luôn cho onMounted
```

Đây đúng là code của `ThreadDetailPage.vue`. Hai cách khác: `onBeforeRouteUpdate((to) => ...)` của Vue Router, hoặc
ép dựng lại component bằng `:key` trên `<router-view>`: `<router-view :key="$route.fullPath" />` (đơn giản
nhưng mất cả state, và **không** nên đặt ở layout vì sẽ phá mục đích "layout giữ nguyên").

## 6.9. Lỗi hay gặp

| Triệu chứng | Nguyên nhân |
|---|---|
| Trang con trắng, layout vẫn hiện | layout cha thiếu `<router-view />` |
| F5 ở `/thread/5` trả 404 từ server | thiếu fallback `try_files ... /index.html` |
| `/admin` ai cũng vào được | quên `meta` ở route cha, hoặc guard không đọc cờ đó |
| Chuyển hướng vô hạn giữa `/login` và trang khác | trang đích của redirect cũng bị guard chuyển lại |
| Nhấp link trong trang mà cả ứng dụng tải lại | dùng `<a href>` thay `<router-link>` |
| Dữ liệu cũ khi đổi `:id` | tải trong `onMounted`, cần `watch` (mục 6.8) |
| `getActivePinia() ... no active Pinia` trong guard | `app.use(router)` chạy trước `app.use(pinia)` |
| So sánh `params.id === item.id` luôn `false` | params là chuỗi, id API là số |
| Guard chạy nhưng điều hướng "treo" | guard `async` không trả về (`return`) ở một nhánh; với async nên luôn `return` rõ |
| Console: "Failed to fetch dynamically imported module" | chunk cũ sau khi deploy bản mới (mục 6.4) |

## Tự kiểm tra

**1.** Trong `routes.js`, đưa route `/:pathMatch(.*)*` lên **đầu** mảng. Chuyện gì xảy ra khi vào
`/home`? (Chạy `npm test` trong Docker để kiểm chứng.)

<details><summary>Đáp án</summary>

Không có gì xảy ra: `/home` vẫn vào `HomePage`. Vue Router 4 xếp hạng route theo độ cụ thể nên catch-all
luôn thua route cụ thể bất kể vị trí trong mảng. (Điều này khác Vue Router 3.)
</details>

**2.** Bỏ `await authStore.hydrate()` khỏi guard. Người đã đăng nhập F5 tại `/threads` thấy gì?

<details><summary>Đáp án</summary>

Sau F5 access token trong bộ nhớ mất, `isAuthenticated` là `false` vì chưa hydrate, nên guard chuyển họ về
`/login?redirect=/threads` dù cookie refresh còn hiệu lực. Người dùng bị "đăng xuất" sau mỗi lần F5.
</details>

**3.** Mô tả chuỗi sự kiện đầy đủ khi người chưa đăng nhập mở `/thread/42`, đến lúc họ đăng nhập xong.

<details><summary>Đáp án</summary>

Điều hướng đầu tiên -> guard: `hydrated` false -> `hydrate()` gọi refresh, 401 -> `clearSession` -> `hydrated = true`.
`to.meta.requiresAuth` (kế thừa từ `DefaultLayout`) và chưa đăng nhập -> redirect `/login?redirect=/thread/42`.
Người dùng đăng nhập -> `LoginPage` gọi `router.push(safeInternalPath('/thread/42'))` -> guard cho qua
-> `ThreadDetailPage` hiện.
</details>

**4.** Người dùng sửa mã trong DevTools để vượt guard `/admin`. Họ thấy gì, tầng nào thực sự bảo vệ dữ liệu?

<details><summary>Đáp án</summary>

Họ thấy khung giao diện admin, nhưng mọi lời gọi API `/api/admin/**` trả 403 (backend kiểm quyền từ token
đã ký), nên danh sách trống/lỗi. Backend mới là tầng bảo vệ.
</details>

**5.** Thêm route `/about` (trang `AboutPage.vue`, không cần đăng nhập, dùng `DefaultLayout`) rồi viết
một test trong `guards.test.js` chứng minh người ẩn danh vào được. Có điều gì vướng?

<details><summary>Đáp án</summary>

`DefaultLayout` có `requiresAuth: true`, mọi con kế thừa nó, nên `/about` sẽ yêu cầu đăng nhập. Muốn trang công
khai: đặt dưới một layout không có `requiresAuth` (ví dụ `AuthLayout`) hoặc tạo layout riêng cho trang công
khai; **không** có cách "tắt" cờ kế thừa trừ khi con ghi đè `meta: { requiresAuth: false }`.
</details>

**6.** Giải thích vì sao đặt `<router-view :key="$route.fullPath" />` trong `App.vue` (tầng 1) sẽ phá ưu điểm của
parent route layout, còn đặt trong `DefaultLayout.vue` (tầng 2) thì không.

<details><summary>Đáp án</summary>

`:key` đổi theo URL buộc Vue huỷ và dựng lại **component mà `<router-view>` đó đang hiển thị**. Ở tầng 1, thứ được
hiển thị là chính layout, nên header, chuông và WebSocket bị dựng lại mỗi lần đổi URL. Ở tầng 2, thứ bị dựng lại là trang
con, layout giữ nguyên.
</details>

## Liên hệ dự án

- Đọc [`routes.js`](../../frontend/src/app/router/routes.js) từ trên xuống: tìm hai route cha `path: '/'`,
  `children`, `redirect`, `path: ''`, và `meta`.
- Mở [`DefaultLayout.vue`](../../frontend/src/layouts/DefaultLayout.vue): chỉ **một** `<router-view />`, và gọi
  `useInboxSocket()` ở đây. Đó là lý do WebSocket không bị ngắt khi chuyển trang.
- Đối chiếu với [`SettingsLayout.vue`](../../frontend/src/layouts/SettingsLayout.vue): layout cấp ba với thanh bên
  `<router-link active-class>`.
- Bài 07 (mục 7.9) giải thích cách `useInboxSocket` cập nhật store nhờ layout sống lâu.

---

Trước: [05. Reactivity](05-reactivity-composition-api.md) | Tiếp: [07. Pinia](07-pinia-state.md)
