# Quy tắc Review Code — Vue.js (forum_project)

## I. Mục tiêu và nguyên tắc áp dụng

- Checklist tối ưu cho AI review commit/PR/diff trên Vue SPA.
- Ưu tiên rủi ro thật sự: XSS, lộ token, auth bypass phía client, logic regression, memory leak.
- Tôn trọng convention `forum_project`: `views/`, `stores/`, `services/`, `router/`.
- Chỉ review trong phạm vi diff được yêu cầu.
- **Lưu ý:** guard/route check phía client chỉ là UX; bảo mật thật phải ở backend.

---

## II. Quy tắc review bắt buộc (AI reviewer contract)

### 1. Bằng chứng cho mỗi finding
- (PASS/FAIL) Mỗi finding có đủ: `Severity` + `Vị trí` + `Vấn đề` + `Impact` + `Cách sửa`.
- (PASS/FAIL) Nêu file + layer (View/Store/Service/Router/Composable).
- (PASS/FAIL) Không kết luận cảm tính khi thiếu bằng chứng.

### 2. Mức độ lỗi (Severity)
- **Critical**: XSS (`v-html` user input), lưu password plain text, hardcode secret, bypass auth chỉ bằng client flag.
- **Major**: token leak, race condition API, guard sai → user vào trang không được phép (kèm backend cũng lỗi), memory leak watcher.
- **Minor**: convention, đặt tên, style, không chặn merge.

### 3. Luật chặn merge (override điểm)
- (PASS/FAIL) `Cần sửa lại` nếu có Critical.
- (PASS/FAIL) `Cần sửa lại` nếu điểm trung bình < 6.0.
- (PASS/FAIL) `Cần sửa lại` nếu mục Security/Auth/Router <= 3.
- (PASS/FAIL) `Được phép merge` khi không có Critical và điểm trung bình >= 7.0.

---

## III. Checklist review Vue.js

### 1. Clean code
- (PASS/FAIL) Không có `console.log` debug, comment code chết, import không dùng.
- (PASS/FAIL) Tên component/file rõ nghĩa (`Login.vue`, `auth.js`, `authService.js`).
- (PASS/FAIL) Component không quá dài; tách khi > ~200 dòng hoặc nhiều trách nhiệm.
- (PASS/FAIL) Logic phức tạp không nhồi inline trong template.

### 2. Comment cho logic khó
- (PASS/FAIL) Workaround (proxy, token refresh, race API) có comment ngắn giải thích "vì sao".

### 3. Error handling
- (PASS/FAIL) API call có `try/catch` hoặc `.catch()`; hiển thị lỗi user-friendly.
- (PASS/FAIL) Phân biệt lỗi validation (field errors) vs lỗi chung (message).
- (PASS/FAIL) Không nuốt lỗi im lặng (`catch(() => {})` không xử lý).

**Ví dụ:**
```js
// Không tốt
await authStore.login(credentials)

// Tốt
try {
  await authStore.login(credentials)
  router.push('/home')
} catch (error) {
  message.value = error.response?.data?.message || 'Login failed'
  errors.value = error.response?.data?.data || {}
}
```

### 4. State management (Pinia)
- (PASS/FAIL) Auth state tập trung trong `stores/auth.js`, không duplicate token/user ở nhiều component.
- (PASS/FAIL) Store action async có `loading` / `error` state khi cần UX.
- (PASS/FAIL) Không mutate state ngoài action/getter (tránh sửa `authStore.user` trực tiếp từ view nếu có action tương ứng).
- (PASS/FAIL) Đồng bộ `localStorage` và Pinia state (login/logout).

**Ví dụ:**
```js
// Không tốt — set token rải rác
localStorage.setItem('token', token)
this.user = user

// Tốt — qua store action
await authStore.login(credentials) // action tự lưu token + user
```

### 5. Performance
- (PASS/FAIL) `v-for` có `:key` duy nhất và ổn định (`item.id`, không dùng `index` khi list thay đổi).
- (PASS/FAIL) Không `v-if` + `v-for` cùng element; filter bằng `computed`.
- (PASS/FAIL) Component nặng lazy load (`() => import(...)` trong router).
- (PASS/FAIL) Watcher không deep không cần thiết trên object lớn.

**Ví dụ:**
```vue
<!-- Không tốt -->
<li v-for="(item, i) in items" :key="i" v-if="item.active">

<!-- Tốt -->
<li v-for="item in activeItems" :key="item.id">
```

### 6. Logging / Debug
- (PASS/FAIL) Không log token, password, PII ra console trên production build.
- (PASS/FAIL) Xóa `console.log` debug trước merge.

### 7. Config / Secret / Env
- (PASS/FAIL) API base URL qua env (`VITE_API_BASE_URL`) hoặc proxy Vite, không hardcode domain production trong source.
- (PASS/FAIL) Không commit `.env` chứa secret.

**Ví dụ:**
```js
// Không tốt
axios.create({ baseURL: 'https://api.production.com' })

// Tốt — forum_project dùng relative /api (nginx proxy)
axios.create({ baseURL: '/api' })
```

### 8. Auth / Authorization (client-side)
- (PASS/FAIL) Router guard kiểm tra `requiresAuth`, `requiresAdmin` trước khi vào route.
- (PASS/FAIL) Không chỉ dựa vào `user.role` trong template; route guard phải chặn `/admin`.
- (PASS/FAIL) 401 từ API → clear token + redirect login (axios interceptor).
- (PASS/FAIL) Không tin tưởng role từ localStorage mà không verify qua `/api/auth/me` khi cần (optional nhưng khuyến nghị sau login).

**Ví dụ:**
```js
// Tốt — router guard
if (to.meta.requiresAdmin && !authStore.isAdmin) {
  return next('/home')
}
```

### 9. Dữ liệu nhạy cảm
- (PASS/FAIL) **Không** lưu password vào `localStorage` / `sessionStorage`.
- (PASS/FAIL) Chỉ lưu JWT token + user info tối thiểu (id, username, role).
- (PASS/FAIL) Biết trade-off: token trong `localStorage` dễ bị XSS đọc — tránh `v-html` với dữ liệu user.

### 10. Application security (XSS / CSRF)
- (PASS/FAIL) Không dùng `v-html` với nội dung user-generated (forum thread/comment sau này).
- (PASS/FAIL) Bind URL động qua `:href` cẩn thận (`javascript:` injection).
- (PASS/FAIL) Form auth dùng `@submit.prevent`, không submit full page reload ngoài ý muốn.
- (PASS/FAIL) Bearer token: CSRF risk thấp hơn cookie; vẫn cần XSS hygiene.

**Ví dụ:**
```vue
<!-- Không tốt -->
<div v-html="thread.body"></div>

<!-- Tốt — text interpolation auto-escape -->
<div>{{ thread.body }}</div>
```

### 11. API / Race condition
- (PASS/FAIL) Search/filter debounce khi gõ liên tục (nếu có).
- (PASS/FAIL) Request async hủy được khi component unmount hoặc param đổi nhanh (`AbortController`).
- (PASS/FAIL) Không gọi API trùng lặp không cần thiết khi mount.

**Ví dụ:**
```js
// Tốt — abort request cũ
watch(searchQuery, async (query, _, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  await api.get('/search', { params: { q: query }, signal: controller.signal })
})
```

### 12. Validation / Form / i18n
- (PASS/FAIL) Form hiển thị lỗi field từ backend (`errors.username`, `errors.email`).
- (PASS/FAIL) Required field có label/indication rõ (dấu * hoặc text).
- (PASS/FAIL) Loading state khi submit (`:disabled="loading"`).
- (PASS/FAIL) Chuẩn bị i18n: text UI không hardcode rải rác nếu dự án bật `vue-i18n` (vi/en/ja).

### 13. Nhất quán kiến trúc repo

#### 13.1 Single Responsibility
- (PASS/FAIL) View chỉ layout + gọi store/service; không chứa business rule phức tạp.
- (PASS/FAIL) API call nằm trong `services/`, không gọi `axios` trực tiếp từ mọi view.

#### 13.2 Tách service layer
- (PASS/FAIL) `authService.js` wrap endpoint; view/store gọi service, không hardcode URL.

**Ví dụ:**
```js
// Không tốt — trong Login.vue
axios.post('/api/auth/login', credentials)

// Tốt
import { authService } from '@/services/authService'
await authService.login(credentials)
```

#### 13.3 Router tập trung
- (PASS/FAIL) Route definition chỉ trong `router/index.js`.
- (PASS/FAIL) Meta `requiresAuth`, `requiresAdmin`, `guest` nhất quán.

#### 13.4 Đặt tên rõ ràng
- (PASS/FAIL) Tránh `data`, `temp`, `handle()` chung chung.
- (PASS/FAIL) Event handler: `handleLogin`, `handleLogout`, `handleRegister`.

#### 13.5 Constants
- (PASS/FAIL) Role string `'ADMIN'` / `'USER'` gom constant nếu dùng nhiều nơi.
- (PASS/FAIL) Storage key `token`, `user` gom một chỗ (store).

### 14. UI/UX
- (PASS/FAIL) Form có trạng thái loading và error message.
- (PASS/FAIL) Nút submit disabled khi đang gửi request.
- (PASS/FAIL) Link navigation (`router-link`) thay vì `<a href>` full reload.
- (PASS/FAIL) Trang protected redirect hợp lý khi chưa login.

### 15. Quản lý phiên bản và Git
- (PASS/FAIL) Commit message rõ nghĩa.
- (PASS/FAIL) Không commit `dist/`, `node_modules/`.
- (PASS/FAIL) PR tập trung một feature/fix.

### 16. Kiểm tra chất lượng tự động
- (PASS/FAIL) `npm run build` pass (không lỗi Vite).
- (PASS/FAIL) ESLint pass nếu dự án đã cấu hình.

**Ví dụ:**
```bash
cd frontend && npm run build
```

### 17. Build / Deploy safety
- (PASS/FAIL) `VITE_*` env đúng cho Docker build (`VITE_API_BASE_URL=/api`).
- (PASS/FAIL) Vue Router `history` mode có nginx fallback `try_files` (đã cấu hình trong `docker/`).

### 18. API contract alignment
- (PASS/FAIL) Frontend parse đúng shape `ApiResponse` (`status`, `message`, `data`).
- (PASS/FAIL) Login đọc `data.token` và `data.user` khớp backend.
- (PASS/FAIL) Thay đổi API có cập nhật cả `authService` và store.

**Ví dụ:**
```js
// Khớp backend AuthController
const { token, user } = response.data.data
```

### 19. Permission matrix (UI)

| Route | Guest | USER | ADMIN |
|-------|-------|------|-------|
| /login, /register | ✅ | redirect home | redirect home |
| /home | redirect login | ✅ | ✅ |
| /admin | redirect login | redirect home | ✅ |

- (PASS/FAIL) UI ẩn link admin cho user thường **và** router guard chặn.

### 20. Observability (client)
- (PASS/FAIL) Lỗi API quan trọng có feedback cho user (toast/alert).
- (PASS/FAIL) Không expose raw error stack cho end user.

---

## IV. Reactivity & Composition API (Vue 3)

### Ref / Reactive
- (PASS/FAIL) Primitive dùng `ref`; tránh destructure `reactive` mất reactivity (dùng `toRefs` hoặc `ref`).
- (PASS/FAIL) Không side-effect trong `computed`.
- (PASS/FAIL) Props không mutate trực tiếp; dùng `emit`.

### Watchers
- (PASS/FAIL) `watch` async có cleanup (`onCleanup` / `AbortController`).
- (PASS/FAIL) Ưu tiên `computed` thay vì `watch` khi chỉ derive state.

### Composables (khi mở rộng)
- (PASS/FAIL) Logic tái sử dụng trích `composables/useAuth.js`, `useFetch.js`.
- (PASS/FAIL) Composable trả ref/reactive, không trả `.value` đã unwrap.
- (PASS/FAIL) `onUnmounted` cleanup listener/timer.

---

## V. Các lỗi tiềm ẩn phải săn trong mọi review

- (PASS/FAIL) Token không gắn vào header sau login.
- (PASS/FAIL) Interceptor 401 không clear state → loop redirect.
- (PASS/FAIL) Admin route không có `requiresAdmin` meta.
- (PASS/FAIL) `localStorage` desync với Pinia sau refresh.
- (PASS/FAIL) Form submit double-click gọi API 2 lần (thiếu `loading` guard).
- (PASS/FAIL) `v-html` với user content (XSS).
- (PASS/FAIL) Hardcode API URL sai môi trường Docker/production.
- (PASS/FAIL) Quên proxy `/api` trong `vite.config.js` khi dev native.

---

## VI. Anti-noise

- Không lặp một lỗi ở nhiều file; gom theo root cause.
- Không bắt buộc migrate Options API → Composition API nếu diff không liên quan.
- Không đề xuất đổi UI library (Element, Vuetify) ngoài scope.
- Nếu thiếu dữ liệu: ghi rõ giả định.

---

## VII. Tham chiếu nhanh — cấu trúc forum_project

```
frontend/src/
├── router/index.js       # guards: guest, requiresAuth, requiresAdmin
├── stores/auth.js        # token, user, login/logout/register
├── services/
│   ├── api.js            # axios + Bearer interceptor
│   └── authService.js    # API wrappers
├── views/
│   ├── auth/             # Login, Register, ForgotPassword, ResetPassword
│   ├── Home.vue
│   └── Admin.vue
└── assets/main.css
```
