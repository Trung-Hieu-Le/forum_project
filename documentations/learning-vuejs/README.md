# Lộ trình học Vue.js (bám theo forum_project)

Bộ tài liệu này dạy từ **JavaScript cơ bản** đến **Vue 3 + Pinia + Vue Router**. Mỗi bài đi theo
một trình tự cố định: khái niệm -> vì sao cần -> ví dụ nhỏ chạy được -> lỗi hay gặp -> bài tập tự
kiểm tra -> liên hệ với code thật trong `forum_project-0/frontend`.

Code của dự án chỉ là **ví dụ minh hoạ**. Mục tiêu là bạn hiểu Vue đủ để viết một ứng dụng khác,
không chỉ đọc hiểu dự án này.

## Stack của dự án

Phiên bản lấy từ `frontend/package.json` (khoảng phiên bản) và `node_modules` (bản đang cài).

| Thành phần | Phiên bản | Vai trò |
|---|---|---|
| Vue | 3.5 | framework giao diện, viết bằng `<script setup>` |
| Vite | 8 | dev server và công cụ build |
| Vue Router | 4.5+ (đang cài 4.6) | điều hướng trang, layout là parent route |
| Pinia | 3 | quản lý state, một store cho mỗi feature |
| axios | 1.x | gọi HTTP API (lớp `api.js` của từng feature) |
| vue-i18n | 11 | đa ngôn ngữ (en, vi, ja) |
| TipTap | 3 | trình soạn thảo văn bản |
| `@stomp/stompjs` | 7 | thông báo realtime qua **WebSocket native** (không còn SockJS) |
| DOMPurify | 3 | làm sạch HTML chống XSS |
| Vitest, Vue Test Utils, Playwright | 5 / 2 / 1 | unit test, component test, E2E |
| ESLint (flat config), Prettier | 10 / 3 | kiểm tra và định dạng code |

Ngôn ngữ là **JavaScript thuần**, không dùng TypeScript. Chất lượng giữ bằng ESLint, Prettier,
Vitest và JSDoc. TypeScript là bài đọc thêm ở [14](14-typescript-doc-them.md).

Yêu cầu Node: `>=24` (xem `engines` trong `package.json`). Máy không cài Node vẫn học được: chạy ví dụ
trong Docker, xem mục "Chạy ví dụ trong bài học" bên dưới.

## Thứ tự học

| # | File | Nội dung | Học xong đọc hiểu được |
|---|---|---|---|
| 01 | [JavaScript cơ bản](01-javascript-basics.md) | biến, kiểu, hàm, mảng, object, destructuring, module | `shared/utils/`, `shared/constants/` |
| 02 | [JavaScript bất đồng bộ](02-javascript-async.md) | Promise, async/await, race condition | `features/*/api.js`, các action trong `store.js` |
| 03 | [Vue cơ bản](03-vue-basics.md) | app, template, directive, Vite | `app/main.js`, `app/App.vue` |
| 04 | [Component và SFC](04-components-sfc.md) | props, emit, slot, đặt tên, cấu trúc thư mục | `features/*/components/`, `*Page.vue` |
| 05 | [Reactivity và Composition API](05-reactivity-composition-api.md) | `ref`, `computed`, `watch`, vòng đời, `useTemplateRef` | `shared/composables/` |
| 06 | [Vue Router](06-vue-router.md) | route, layout là parent route, lazy route, guard | `app/router/` |
| 07 | [Pinia](07-pinia-state.md) | quy tắc store, `$reset`, plugin, WebSocket | `features/*/store.js` |
| 08 | [Gọi API với axios](08-api-axios.md) | instance, interceptor, refresh token | `shared/api/http.js` |
| 09 | [Composable](09-composables.md) | tái sử dụng logic | `shared/composables/` |
| 10 | [Chủ đề nâng cao](10-advanced-topics.md) | i18n, WebSocket, XSS, hiệu năng | `shared/i18n/`, `shared/api/wsClient.js` |
| 11 | [Settings, upload, admin](11-settings-upload-admin.md) | trang cài đặt, upload avatar, trang admin | `features/settings/`, `features/admin/` |
| 12 | [Testing](12-testing.md) | Vitest, Vue Test Utils, Playwright | `*.test.js`, `e2e/` |
| 13 | [Tooling](13-tooling.md) | ESLint, Prettier, `.env` | `eslint.config.js`, `.prettierrc.json` |
| 14 | [TypeScript (đọc thêm)](14-typescript-doc-them.md) | giới thiệu TS cho người muốn học tiếp | không bắt buộc |

Người mới nên đọc **01 -> 07 theo thứ tự**, vì mỗi bài dùng kiến thức của bài trước. Bài 08 trở đi
có thể đọc rời theo nhu cầu.

## Sơ đồ thư mục `frontend/src/`

```
src/
├── app/                   khởi động ứng dụng
│   ├── main.js            createApp, cài plugin, mount
│   ├── App.vue            component gốc: <AppToaster /> + <router-view />
│   ├── router/            index.js (createRouter), routes.js (bảng route), guards.js
│   ├── plugins/pinia.js   createAppPinia(): Pinia + plugin reset session
│   └── pages/ErrorPage.vue
├── layouts/               khung trang, là parent route (có <router-view/> bên trong)
│   ├── AuthLayout.vue  DefaultLayout.vue  AdminLayout.vue  SettingsLayout.vue
├── features/              mỗi tính năng nghiệp vụ một thư mục
│   ├── auth/  threads/  comments/  notifications/
│   ├── admin/  settings/  search/  topics/
│   │     mỗi feature có:  api.js  store.js  components/  pages/*Page.vue
├── shared/                dùng chung, KHÔNG biết gì về nghiệp vụ của feature nào
│   ├── api/               http.js (axios), session.js, errors.js, wsClient.js
│   ├── ui/                AppToaster, BasePagination, RichTextEditor ...
│   ├── composables/       useInfiniteScroll, useLocale, useNotification, useSessionReset
│   ├── utils/             string.js, html.js, format.js, user.js, navigation.js ...
│   ├── constants/         pagination.js
│   └── i18n/              index.js + locales/{en,vi,ja}.json
└── assets/styles/         base.css
```

Quy tắc phụ thuộc, đọc từ trên xuống: `app` biết tất cả; `layouts` và `features` được dùng `shared`;
`shared` **không** import từ `features`. Ngoại lệ nhỏ cần biết:
`shared/composables/useLocale.js` đang import `auth` và `settings` store, nên nó thực chất là một
composable của ứng dụng chứ chưa "thuần" shared.

Alias `@` trỏ vào `src/` (khai báo trong `vite.config.js`), nên mọi import đều viết dạng
`@/features/threads/store.js` thay vì `../../../`.

## Phong cách code của dự án

Toàn bộ component dùng `<script setup>`: cú pháp gọn nhất, Vue khuyến nghị cho dự án mới.

```vue
<script setup>
import { ref } from 'vue'
const count = ref(0)       // không cần return: biến cấp cao nhất tự dùng được trong template
</script>
```

Dạng cũ (`export default { setup() { ... return {...} } }`) vẫn chạy và bạn sẽ gặp nó trong tài
liệu, bài viết cũ trên mạng. Vue vẫn hỗ trợ đầy đủ, nhưng dự án này không dùng.

Store Pinia dùng dạng **options** (`state`, `getters`, `actions`). Lý do và quy tắc ở
[bài 07](07-pinia-state.md).

## Chạy dự án

Cách chính thức, cần đúng Docker (không cần Node trên máy):

```bash
cd docker
cp .env.example .env                 # điền JWT_SECRET và REDIS_PASSWORD
docker compose up -d --build         # http://localhost:8888
docker compose --profile test run --rm frontend-test    # lint + unit test + build
```

Mọi thứ đi qua nginx cổng **8888**, nên frontend và API cùng origin (không gặp CORS).

Nếu máy có Node 24 và muốn dùng hot reload:

```bash
cd frontend
npm ci
npm run dev          # http://localhost:5173, proxy /api và /ws sang http://localhost:8080
npm run lint
npm test
npm run build        # đóng gói vào dist/
```

Vite native cần backend nghe ở `localhost:8080` (xem `server.proxy` trong `vite.config.js`). Khi
chạy bằng Docker Compose, backend không publish cổng, nên dùng cổng 8888 thay vì 5173.

## Chạy ví dụ trong bài học

Ví dụ JavaScript trong bài 01, 02 và các đoạn dùng `vue` thuần (bài 05) chạy được bằng Node. Máy
không có Node thì dùng Docker:

```bash
# tạo file demo.mjs rồi chạy
docker run --rm -v "$PWD":/w -w /w node:24-alpine node demo.mjs
```

Ví dụ cần `vue` hoặc `pinia` thì chạy ngay trong thư mục `frontend` (đã có `node_modules`), mount
chỉ-đọc để không đổi gì trong dự án:

```bash
cd frontend
docker run --rm -i -v "$PWD":/app:ro -w /app node:24-alpine node --input-type=module < demo.mjs
```

Ví dụ có template (`.vue`) nên thử trên https://play.vuejs.org, không cần cài gì.

## Nguồn tham khảo chính thức

- Vue 3 Guide và Tutorial: https://vuejs.org/guide/introduction.html, https://vuejs.org/tutorial/
- Vue Router: https://router.vuejs.org/
- Pinia: https://pinia.vuejs.org/
- Vite: https://vite.dev/guide/
- MDN JavaScript: https://developer.mozilla.org/en-US/docs/Web/JavaScript
