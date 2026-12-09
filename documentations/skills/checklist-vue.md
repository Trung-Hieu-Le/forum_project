# Checklist review — Vue 3 (frontend)

Vue 3 `<script setup>` (JavaScript), Pinia 3, Vue Router, vue-i18n, Vite, Vitest, ESLint. Code ở `frontend/src/`.

## Cấu trúc thật

- `app/` — `main.js`, `App.vue`, `router/{index,routes,guards}.js`, `plugins/pinia.js`, `pages/ErrorPage.vue`.
- `layouts/` — `DefaultLayout.vue`, `AuthLayout.vue`, `SettingsLayout.vue`, `AdminLayout.vue` (layout là parent route, không bọc trong từng page).
- `features/<feature>/` — `admin`, `auth`, `comments`, `notifications`, `search`, `settings`, `threads`, `topics`; mỗi feature có `api.js`, `store.js`, `pages/`, `components/` (vd `features/auth/store.js`, `features/auth/pages/LoginPage.vue`, `features/threads/components/ThreadCard.vue`).
- `shared/` — `api/` (`http.js`, `session.js`, `refreshCoordinator.js`, `wsClient.js`, `errors.js`), `composables/` (`useNotification.js`, `useLocale.js`, `useInfiniteScroll.js`, `useSessionReset.js`), `ui/`, `i18n/`, `utils/`, `constants/`.
- Alias `@` trỏ tới `frontend/src`. Lệnh: `npm run lint`, `npm test`, `npm run build` (chạy trong Docker theo `docker/README.md`).

## Mức độ lỗi và chặn merge

- **Critical**: XSS (`v-html` với input người dùng chưa sanitize), lộ token, bypass route guard, mất dữ liệu người dùng.
- **Major**: race condition, memory leak (listener/socket/watch không dọn), state sai sau logout, lỗi API không xử lý.
- **Minor**: naming, style, import thừa.
- Mỗi finding có file:dòng và cách sửa.

## Checklist

### Cấu trúc và code
- [ ] Component dùng `<script setup>`; tên file PascalCase (`ThreadCard.vue`, trang kết thúc `Page.vue`).
- [ ] Code thuộc đúng feature; thứ dùng chung nhiều feature mới vào `shared/`.
- [ ] Gọi API chỉ qua `features/<x>/api.js` dùng `shared/api/http.js`; không gọi `axios`/`fetch` trực tiếp trong component.
- [ ] Route khai báo tập trung ở `app/router/routes.js`; quyền truy cập ở `app/router/guards.js`.
- [ ] Hằng số trong `shared/constants/` (vd `pagination.js`); không magic number.
- [ ] Không `console.log` debug.

### State (Pinia)
- [ ] Store theo feature (`features/<x>/store.js`); không mutate state từ ngoài store, dùng action.
- [ ] State theo user phải được reset khi logout (`shared/composables/useSessionReset.js`); thêm store mới thì kiểm tra có reset.
- [ ] Ngôn ngữ chỉ có một nguồn sự thật (`shared/composables/useLocale.js`); không lưu rải rác.

### Auth và bảo mật
- [ ] Access token chỉ ở bộ nhớ (`shared/api/session.js`), không `localStorage`/`sessionStorage`; reload khôi phục qua refresh cookie HttpOnly.
- [ ] Refresh dùng chung một promise (`shared/api/refreshCoordinator.js`) để tránh nhiều request refresh cùng lúc.
- [ ] Google login là redirect `/oauth2/authorization/google` (`features/auth/components/GoogleSignInButton.vue`, callback `features/auth/pages/AuthCallbackPage.vue`); không load script Google, không gửi ID token.
- [ ] Không `v-html` với dữ liệu người dùng; HTML rich-text phải qua `shared/utils/html.js` (sanitizer khớp extension TipTap trong `shared/ui/editorExtensions.js`).
- [ ] UI ẩn nút theo role chỉ là UX; quyền thật do backend.

### API và lỗi
- [ ] Lỗi từ backend là problem+json; hiển thị qua `shared/api/errors.js`; toast bằng `useNotification` (`shared/composables/useNotification.js`, `shared/ui/AppToaster.vue`).
- [ ] Request có thể chồng (search, đổi trang) phải hủy/bỏ qua kết quả cũ.
- [ ] Loading và error state có xử lý; không nuốt lỗi im lặng.

### Reactivity
- [ ] `ref` cho primitive, `reactive` cho object; không mất reactivity khi destructure (dùng `storeToRefs`/`toRefs`).
- [ ] `watch`/`watchEffect`/listener/WebSocket (`features/notifications/useInboxSocket.js`) được dọn trong `onUnmounted`.
- [ ] `v-for` có `:key` ổn định; không `v-if` cùng `v-for` trên một phần tử.
- [ ] Route lớn lazy-load; không remount layout khi đổi trang.

### i18n và form
- [ ] Mọi text hiển thị qua `t()` với key trong `shared/i18n/locales/` (en/vi/ja đủ key); không hardcode chuỗi.
- [ ] Validate form phía client chỉ bổ trợ; hiển thị lỗi field từ server.

### Test
- [ ] Logic mới có Vitest cạnh file (`*.test.js`, vd `app/router/guards.test.js`, `shared/api/http.test.js`).
- [ ] `npm run lint`, `npm test`, `npm run build` xanh.

### API contract
- [ ] Thay đổi `api.js` khớp `documentations/api/*.md` và backend.

## Anti-noise
Không báo lỗi style do Prettier/ESLint xử lý, không đề xuất refactor ngoài phạm vi diff, không báo vấn đề không có bằng chứng trong code.
