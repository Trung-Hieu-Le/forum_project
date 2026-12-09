# 11. Settings, upload avatar và khu vực Admin

> Sau bài này bạn sẽ: (1) dựng được trang có **route lồng nhau** (layout con trong layout cha) và quyền
> truy cập theo `meta`, (2) làm được form chỉnh sửa dùng "bản nháp cục bộ", (3) upload file bằng
> `FormData` đúng cách và tránh bẫy `Content-Type`, (4) đọc hiểu khu vực admin: lọc, phân trang, xác nhận,
> thông báo.
>
> Cần biết trước: Vue Router ([bài 06](06-vue-router.md)), Pinia ([bài 07](07-pinia-state.md)), axios
> ([bài 08](08-api-axios.md)).

## 11.1. Route lồng nhau và quyền theo `meta`

### Khái niệm

Một route có thể có `children`; component của route cha chứa `<router-view />` để hiển thị route con. Cha
**không bị mount lại** khi chuyển giữa các con. Cùng cơ chế đó cho phép **layout là route cha** (bài 06).

Mỗi route có `meta` (object tuỳ ý). Trong `to.meta` mà guard nhận được, `meta` của **mọi route khớp** (từ cha
tới con) được gộp lại, nên con **thừa hưởng** `meta` của cha.

### Cây route thật

[`app/router/routes.js`](../../frontend/src/app/router/routes.js) (rút gọn):

```js
{
  path: '/',
  component: () => import('@/layouts/DefaultLayout.vue'),
  meta: { requiresAuth: true },
  children: [
    // home, threads, thread/:id, search ...
    {
      path: 'settings',
      component: () => import('@/layouts/SettingsLayout.vue'),
      redirect: '/settings/profile',
      children: [
        { path: 'profile', name: 'SettingsProfile', component: () => import('@/features/settings/pages/ProfilePage.vue') },
        { path: 'password', name: 'SettingsPassword', component: () => import('@/features/settings/pages/PasswordPage.vue') },
        { path: 'preferences', name: 'SettingsPreferences', component: () => import('@/features/settings/pages/PreferencesPage.vue') },
      ],
    },
    {
      path: 'admin',
      component: () => import('@/layouts/AdminLayout.vue'),
      meta: { requiresStaff: true },
      children: [
        { path: '', name: 'AdminDashboard', component: () => import('@/features/admin/pages/DashboardPage.vue') },
        { path: 'moderation', /* ... */ },
        { path: 'topics', /* ... */ },
        { path: 'users', /* ... */ meta: { requiresAdmin: true } },
      ],
    },
  ],
}
```

Ba tầng lồng nhau: `DefaultLayout` (thanh trên, chuông thông báo, socket) → `SettingsLayout` /
`AdminLayout` (menu bên trái) → trang cụ thể. Nhờ vậy:

- Vào `/settings/password` thì `DefaultLayout` và `SettingsLayout` **giữ nguyên**, chỉ phần
  `<router-view />` trong `SettingsLayout` đổi.
- `requiresAuth` đặt **một lần** ở cha là mọi trang con đều cần đăng nhập; `/admin/users` có
  `requiresStaff` (thừa hưởng từ `admin`) **và** `requiresAdmin` (của riêng nó).
- `redirect: '/settings/profile'`: vào `/settings` trơn tự chuyển tới trang đầu tiên.
- `path: ''` của `AdminDashboard` là trang mặc định của `/admin`.

### Guard

[`guards.js`](../../frontend/src/app/router/guards.js):

```js
export async function authGuard(to) {
  const authStore = useAuthStore()

  if (!authStore.hydrated) {
    await authStore.hydrate()
  }

  if (to.meta.guest && authStore.isAuthenticated) return '/home'
  if (to.meta.requiresAuth && !authStore.isAuthenticated) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.meta.requiresAdmin && !authStore.isAdmin) return '/error/403'
  if (to.meta.requiresStaff && !authStore.isStaff) return '/error/403'
  return true
}
```

- Guard là hàm **trả về** (không dùng `next()` kiểu cũ): trả `true` cho đi tiếp, trả đường dẫn để chuyển
  hướng.
- Lần điều hướng đầu tiên đợi `hydrate()` (đổi refresh cookie lấy access token, bài 08), nên reload trang
  `/settings/profile` không bị đá ra login oan.
- `redirect: to.fullPath` giữ nơi người dùng định tới, đăng nhập xong quay lại.
- Quyền theo vai trò dựa trên getter của store `auth`: `isAdmin` (`role === 'ADMIN'`) và `isStaff` (ADMIN
  hoặc MODERATOR).

> **Guard chỉ là trải nghiệm người dùng, không phải bảo mật.** Mã chạy ở trình duyệt người dùng có thể bị sửa.
> Chốt chặn thật nằm ở backend (cấu hình bảo mật và kiểm tra quyền trên từng endpoint); phía frontend
> ẩn/hiện nút và chặn route chỉ để người dùng không phải nhìn thứ họ không dùng được.

[`AdminLayout.vue`](../../frontend/src/layouts/AdminLayout.vue) dùng đúng getter đó để ẩn mục "Users" với
moderator: `<router-link v-if="authStore.isAdmin" to="/admin/users" ...>`.

### Test route guard (chạy không cần trình duyệt)

[`guards.test.js`](../../frontend/src/app/router/guards.test.js) dựng router thật với `createMemoryHistory`,
gắn `authGuard`, rồi `await router.push(...)` và kiểm tra `router.currentRoute.value.path`:

```js
it('inherits requiresAuth for nested routes (settings, admin)', async () => {
  await router.push('/settings/profile')
  expect(router.currentRoute.value.path).toBe('/login')
})
```

Test này chứng minh lồng route thừa hưởng `meta`. Xem thêm ở [bài 12](12-testing.md).

## 11.2. Settings: store và form với "bản nháp cục bộ"

### Store theo mẫu của dự án

[`settings/store.js`](../../frontend/src/features/settings/store.js) tuân theo quy tắc chung: state
`{ settings, loading, error }`, chỉ store gọi `api`:

```js
async fetchSettings() {
  this.loading = true
  this.error = null
  try {
    const response = await settingService.getSettings()
    this.settings = response.data.data
    return this.settings
  } catch (error) {
    this.error = errorMessage(error, t('miscUi.stores.loadSettingsFailed'))
    throw error
  } finally {
    this.loading = false
  }
},
```

Khuôn `loading → try → lưu dữ liệu / lưu lỗi + throw → finally` lặp lại ở mọi action. `finally` đảm bảo
`loading` về `false` dù thành công hay lỗi (quên nó là nguồn của nút "đang lưu..." kẹt vĩnh viễn).

### Form chỉnh sửa: đừng gắn `v-model` thẳng vào state của store

[`ProfilePage.vue`](../../frontend/src/features/settings/pages/ProfilePage.vue):

```js
const form = ref({ fullname: '', phone: '' })

const syncForm = () => {
  form.value.fullname = authStore.user?.fullname || ''
  form.value.phone = authStore.user?.phone || ''
}
onMounted(syncForm)

const handleSubmit = async () => {
  loading.value = true
  try {
    await authStore.updateProfile({ fullname: form.value.fullname, phone: form.value.phone || '' })
    notification.success(t('settings.profileSaved'))
  } catch (error) {
    notification.error(errorMessage(error, authStore.error))
  } finally {
    loading.value = false
  }
}
```

Mẫu "bản nháp" (_draft_): sao chép dữ liệu từ store vào một `ref` cục bộ (`form`), người dùng sửa bản sao,
bấm Lưu mới gửi lên server và cập nhật store. Nếu `v-model` gắn thẳng vào `authStore.user.fullname`, thì chỉ
gõ một chữ, thanh header (đang hiển thị tên) đã đổi theo dù chưa lưu, và "Huỷ" không còn nghĩa lý gì.

Chỉ `fullname` và `phone` được gửi: `email` hiển thị ở ô `disabled`, và ảnh đại diện **không** đi qua form
này mà có endpoint upload riêng (11.3).

Trang Mật khẩu ([`PasswordPage.vue`](../../frontend/src/features/settings/pages/PasswordPage.vue)) validate
phía client trước khi gọi API (đủ ô, `validatePassword`, hai ô mật khẩu khớp nhau) và báo bằng toast;
[`utils/password.js`](../../frontend/src/shared/utils/password.js) phản chiếu luật của server: độ dài
8–128, không ép ký tự đặc biệt. **Validate ở client là để phản hồi nhanh; server vẫn phải validate lại.**

Trang Preferences ([`PreferencesPage.vue`](../../frontend/src/features/settings/pages/PreferencesPage.vue))
nạp settings bằng `fetchSettings()` trong `onMounted` rồi `syncForm`; trang chỉ còn chọn ngôn ngữ (các công tắc thông báo đã bị xóa) và vùng "danger zone" để tự disable tài khoản (ẩn với ADMIN, gọi `authStore.disableAccount`). Khi lưu nó gọi `updateSettings`, rồi
`applyLocale` và cập nhật `authStore.user`. Việc đổi ngôn ngữ từ menu ngôn ngữ thì đi qua `useLocale` (bài 09).

### Thông báo cho người dùng

Mọi trang trên dùng `useNotification()` (toast, bài 09) cho thành công/lỗi; lỗi lấy từ `errorMessage`
(bài 08) với chuỗi dự phòng đã dịch bằng i18n.

## 11.3. Upload avatar (multipart)

### Khái niệm

Gửi file lên server dùng định dạng **`multipart/form-data`**: body gồm nhiều "phần" ngăn cách nhau bằng
một chuỗi **boundary**, mỗi phần có tên và nội dung (ở đây là file). Ở trình duyệt:

1. `<input type="file">` cho người dùng chọn → `event.target.files[0]` là một đối tượng **`File`**.
2. Tạo `FormData`, `append('file', file)`.
3. Gửi `FormData` làm body. **Trình duyệt tự sinh header** `Content-Type: multipart/form-data; boundary=...`.

```js
const formData = new FormData()
formData.append('file', file) // tên 'file' phải khớp @RequestParam("file") ở backend
await axios.post('/api/files/avatar', formData) // đừng tự đặt Content-Type
```

### Bẫy: mặc định `application/json` làm hỏng upload

Instance của dự án có mặc định `Content-Type: application/json` (bài 08). Axios khi thấy body là `FormData`
mà header đang là JSON thì **chuyển FormData thành JSON**. Khi thử bằng test, kết quả là chuỗi
`{"file":{}}`: file biến mất, server nhận body rỗng và báo thiếu file.

Bảng kết quả đã thử (adapter giả, xem dữ liệu axios chuẩn bị gửi):

| Cách gọi | Body axios chuẩn bị |
|---|---|
| Instance có mặc định JSON, gọi thẳng `post(url, formData)` | chuỗi JSON `{"file":{}}` (sai) |
| Cùng instance, thêm `{ headers: { 'Content-Type': undefined } }` | `FormData` nguyên vẹn (đúng) |
| Instance **không** đặt `Content-Type` mặc định | `FormData` nguyên vẹn (đúng); object thường vẫn tự thành JSON |

Dự án chọn gỡ header bằng `transformRequest`
([`settings/api.js`](../../frontend/src/features/settings/api.js)):

```js
uploadAvatar(file) {
  const formData = new FormData()
  formData.append('file', file)
  // Clear default application/json so browser sets multipart boundary
  return api.post('/files/avatar', formData, {
    transformRequest: [
      (data, headers) => {
        if (headers && typeof headers.set === 'function') {
          headers.set('Content-Type', undefined)
        } else if (headers) {
          delete headers['Content-Type']
          delete headers['content-type']
        }
        return data
      },
    ],
  })
},
```

`transformRequest` chạy sau khi header đã dựng, ngay trước khi gửi; hàm này xoá `Content-Type` rồi trả
`data` nguyên vẹn (FormData) để trình duyệt tự điền header đúng. Hai nhánh `if/else if` để chịu được cả
kiểu header mới (`AxiosHeaders` có `.set`) lẫn object thường.

Cách gọn hơn, để đọc thêm: bỏ dòng `headers: { 'Content-Type': 'application/json' }` ở `axios.create`
(axios vốn tự gửi JSON cho object thường), hoặc truyền
`{ headers: { 'Content-Type': undefined } }` cho riêng request upload như bảng ở trên. Hai cách này đã
được thử ở mức dữ liệu axios chuẩn bị, chưa thử trên trình duyệt thật.

### Component `AvatarUpload`

[`AvatarUpload.vue`](../../frontend/src/features/settings/components/AvatarUpload.vue):

```vue
<input
  type="file"
  accept="image/jpeg,image/png,image/webp"
  class="file-input"
  :disabled="uploading"
  @change="handleFileChange"
/>
```

```js
const handleFileChange = async (event) => {
  const file = event.target.files?.[0]
  event.target.value = ''
  if (!file) return

  uploading.value = true
  try {
    const avatarPath = await settingStore.uploadAvatar(file)
    previewUrl.value = avatarPath
    emit('uploaded', avatarPath)
  } catch (error) {
    emit('uploaded', null, error)
  } finally {
    uploading.value = false
  }
}
```

Điểm đáng học:

- `accept` chỉ là **gợi ý** cho hộp thoại chọn file (người dùng vẫn chọn được file khác, hoặc kẻ tấn công
  gọi API thẳng). Kiểm tra thật nằm ở server.
- `event.target.value = ''` đặt lại ô input, nếu không thì chọn **cùng một file** lần thứ hai sẽ không bắn
  sự kiện `change`.
- `uploading` vô hiệu hoá input và đổi chữ nút → chống bấm đúp.
- `try/catch/finally` quen thuộc; component **không tự báo lỗi** mà `emit('uploaded', null, error)` để trang
  cha (`ProfilePage`) quyết định (toast, cập nhật `authStore.user.avatar`). Kiểu emit hai tham số
  `(giáTrị, lỗi)` giống callback Node; cách khác là hai sự kiện `uploaded` và `failed` — rõ nghĩa hơn,
  xem bài tập 3.
- Component nhận `avatar` qua props nhưng giữ `previewUrl` riêng và `watch` props để đồng bộ.
- Store `uploadAvatar` trả `response.data.data.avatar`: chuỗi đường dẫn như `/uploads/avatars/...`; nginx
  chuyển `/uploads/` sang backend phục vụ file.

### Server kiểm tra gì (để biết client không cần và không thể thay thế)

`FileUploadService` ở backend giới hạn 2 MB, chỉ nhận `image/jpeg|png|webp`, so loại khai báo với loại
**phát hiện từ nội dung file**, và giới hạn số điểm ảnh. Client có thể kiểm tra trước để phản hồi nhanh:

```js
const MAX_BYTES = 2 * 1024 * 1024
const ALLOWED = ['image/jpeg', 'image/png', 'image/webp']

function validateAvatar(file) {
  if (!ALLOWED.includes(file.type)) return 'type'
  if (file.size > MAX_BYTES) return 'size'
  return null
}
```

### Xem trước ảnh trước khi gửi (đọc thêm)

```js
const url = URL.createObjectURL(file) // URL tạm trỏ tới file trong bộ nhớ
img.src = url
// khi không cần nữa:
URL.revokeObjectURL(url) // giải phóng bộ nhớ
```

## 11.4. Khu vực Admin

### Cấu trúc

Dưới `/admin`: Dashboard, Moderation (kiểm duyệt thread/comment, log), Topics, Users. Moderator vào được
ba mục đầu; Users chỉ ADMIN (route `requiresAdmin`, mục menu ẩn nếu không phải admin).
[`admin/api.js`](../../frontend/src/features/admin/api.js) gom các endpoint `/admin/...`;
[`admin/store.js`](../../frontend/src/features/admin/store.js) giữ dữ liệu từng tab.

### Query string bằng `params`

```js
fetchUsers(page = 0, size = PER_PAGE, role = null, keyword = '') {
  return api.get('/admin/users', {
    params: { page, size, role: role || undefined, keyword: keyword || undefined },
  })
},
```

axios **bỏ qua** tham số có giá trị `undefined` (và `null`). Mẹo `role || undefined` biến chuỗi rỗng "không
lọc" thành `undefined` để URL không có `role=` thừa.

### Dữ liệu phân trang

Backend (Spring) trả một "trang": `{ content: [...], number, totalPages, totalElements }`. Store chuyển nó
thành state của mình:

```js
const data = response.data.data
this.users = data.content || []
this.usersPage = {
  page: data.number ?? page,
  totalPages: data.totalPages ?? 0,
  totalElements: data.totalElements ?? 0,
}
```

`??` (nullish coalescing) khác `||`: `data.number ?? page` chỉ dùng `page` khi `number` là `null/undefined`,
còn trang `0` (hợp lệ nhưng "falsy") vẫn giữ nguyên. Dùng `||` ở đây là bug kinh điển: trang 0 bị thay
bằng giá trị mặc định.

Ba hằng số `DEFAULT_PAGE = 0`, `PER_PAGE = 10`, `MAX_PAGE_SIZE = 50` trong
[`shared/constants/pagination.js`](../../frontend/src/shared/constants/pagination.js) phải khớp backend. Chú
ý trang bắt đầu từ **0**. Thành phần
[`BasePagination.vue`](../../frontend/src/shared/ui/BasePagination.vue) nhận `page`, `totalPages` và emit
`prev`/`next`.

### Trang Users: lọc, hành động nguy hiểm, làm mới

Trích từ [`UsersPage.vue`](../../frontend/src/features/admin/pages/UsersPage.vue):

```js
const loadUsers = async (nextPage = 0) => {
  page.value = nextPage
  await adminStore.fetchUsers(nextPage, roleFilter.value || null, keyword.value.trim())
  totalPages.value = adminStore.usersPage.totalPages
}

const changeRole = async (user, role) => {
  if (user.role === role) return
  if (!window.confirm(t('admin.confirmRoleChange'))) return
  try {
    await adminStore.updateUserRole(user.id, role)
    toast.success(t('admin.roleUpdated'))
    await loadUsers(page.value)
  } catch (error) {
    toast.error(errorMessage(error, t('admin.actionFailed')))
  }
}
```

Các nguyên tắc UX cho thao tác thay đổi dữ liệu quan trọng:

1. **Xác nhận** trước hành động khó hoàn tác (`window.confirm`; ứng dụng lớn dùng dialog riêng).
2. **Báo kết quả** (toast thành công/lỗi).
3. **Tải lại** dữ liệu sau mutation (`loadUsers(page.value)` giữ nguyên trang đang xem) thay vì tự sửa tay
   mảng cục bộ — đơn giản và luôn khớp server. Đây là "cách làm mới dữ liệu" của quy tắc store trong dự án.
4. Loại trừ trường hợp vô nghĩa sớm (`user.role === role` thì return).

### Một điểm để suy nghĩ về thiết kế

Trong `admin/store.js`, năm action `fetchUsers`, `fetchModerationThreads`, `fetchHiddenComments`,
`fetchModerationLogs`... đều có cùng khuôn lặp lại (loading, gọi API, đổ `content` và thông tin trang, bắt
lỗi). Lặp có ưu điểm (dễ đọc, sửa từng cái độc lập) và nhược điểm (sửa khuôn phải sửa năm chỗ). Xem bài tập 5.

## 11.5. Các câu hỏi tự kiểm tra

1. Khi chuyển từ `/settings/profile` sang `/settings/password`, component nào được mount lại, component nào
   giữ nguyên?
2. `/admin/users` có những cờ `meta` nào và chúng đến từ đâu?
3. Vì sao guard chỉ là UX chứ không phải bảo mật?
4. Vì sao form profile dùng `form` cục bộ thay vì `v-model="authStore.user.fullname"`?
5. Điều gì xảy ra nếu gửi `FormData` bằng instance có mặc định `Content-Type: application/json`?
6. Vì sao cần `event.target.value = ''` sau khi lấy file?
7. Vì sao `data.number ?? page` chứ không phải `data.number || page`?

## 11.6. Bài tập

1. Đăng nhập tài khoản moderator: vào `/admin/moderation` (được), `/admin/users` (403). Mở
   `guards.test.js`, tìm test tương ứng, đọc và tự giải thích vì sao nó đúng.
2. Đổi ngôn ngữ sang `vi`, cố ý tạo lỗi validation (ví dụ gửi form thiếu tiêu đề). Thông báo lỗi từ server
   bằng ngôn ngữ nào? Header nào quyết định điều đó? (bài 08, 10)
3. Tách sự kiện `uploaded(path, error)` của `AvatarUpload` thành `uploaded(path)` và `failed(error)`; sửa
   `ProfilePage` tương ứng.
4. Thêm kiểm tra `validateAvatar` (11.3) vào `handleFileChange`, hiện toast bằng khoá i18n mới
   (nhớ thêm vào cả ba file ngôn ngữ — test sẽ đỏ nếu thiếu).
5. Viết helper trong `admin/store.js` để gom khuôn lặp của các action fetch phân trang (gợi ý:
   `async function loadPage(store, key, pageKey, request, errorKey)`). Cân nhắc vì sao nhiều dự án chấp nhận
   lặp.
6. Viết test cho `settingService.uploadAvatar` kiểu bài 08: thay `api.defaults.adapter` rồi khẳng định
   `config.data instanceof FormData` và không phải chuỗi JSON.

## 11.7. Liên hệ dự án

| Chủ đề | File |
|---|---|
| Cây route, layout cha | [`routes.js`](../../frontend/src/app/router/routes.js), [`SettingsLayout.vue`](../../frontend/src/layouts/SettingsLayout.vue), [`AdminLayout.vue`](../../frontend/src/layouts/AdminLayout.vue) |
| Guard | [`guards.js`](../../frontend/src/app/router/guards.js) + [`guards.test.js`](../../frontend/src/app/router/guards.test.js) |
| Settings | [`settings/`](../../frontend/src/features/settings/) (`api.js`, `store.js`, `pages/`, `components/`) |
| Upload avatar | [`AvatarUpload.vue`](../../frontend/src/features/settings/components/AvatarUpload.vue), `settings/api.js` |
| Admin | [`admin/`](../../frontend/src/features/admin/) (`api.js`, `store.js`, `pages/`) |

## Tài liệu tham khảo

- MDN — FormData, File, `<input type="file">`: <https://developer.mozilla.org/en-US/docs/Web/API/FormData>
- axios — Multipart/form-data: <https://axios-http.com/docs/multipart>
- Vue Router — Nested Routes, Route Meta Fields, Navigation Guards: <https://router.vuejs.org/guide/essentials/nested-routes.html>

Trước: [10. Chủ đề nâng cao](10-advanced-topics.md) | Sau: [12. Testing](12-testing.md)
