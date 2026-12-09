# 13. Công cụ: Vite, biến môi trường, ESLint (flat config) và Prettier

> Sau bài này bạn sẽ: (1) biết mỗi công cụ trong `package.json` làm gì và chạy lệnh nào, (2) đọc hiểu
> `vite.config.js` (plugin, alias `@`, proxy), (3) dùng biến môi trường `VITE_*` đúng cách và biết giới hạn
> của nó, (4) đọc và viết được `eslint.config.js` dạng **flat config**, (5) phân biệt linter với formatter
> và cấu hình để hai bên không cãi nhau.
>
> Cần biết trước: module ES (`import/export`, [bài 02](02-javascript-async.md)).

## 13.1. Bản đồ công cụ

| Công cụ | Vai trò | Lệnh (trong `frontend/`) | File cấu hình |
|---|---|---|---|
| **Vite** | dev server + đóng gói (build) | `npm run dev`, `npm run build`, `npm run preview` | `vite.config.js` |
| **ESLint** | _linter_: tìm lỗi/ mùi code | `npm run lint`, `npm run lint:fix` | `eslint.config.js` |
| **Prettier** | _formatter_: định dạng code thống nhất | `npm run format`, `npm run format:check` | `.prettierrc.json`, `.prettierignore` |
| **Vitest** | unit/component test | `npm test`, `npm run test:watch` | khối `test` trong `vite.config.js` |
| **Playwright** | E2E | `npm run e2e` | `playwright.config.js` |

Test đã có [bài 12](12-testing.md). Bài này lo phần còn lại. Toàn bộ chạy được trong Docker mà không cần cài
Node trên máy: `docker compose --profile test run --rm frontend-test` chạy
`npm ci && npm run lint && npm test && npm run build` (xem bài 12).

## 13.2. `package.json` đọc thế nào

```json
{
  "type": "module",
  "scripts": {
    "dev": "vite",
    "build": "vite build",
    "lint": "eslint .",
    "format:check": "prettier --check .",
    "test": "vitest run",
    "e2e": "bash e2e/run.sh"
  },
  "engines": { "node": ">=24" }
}
```

- `"type": "module"`: file `.js` là **module ES** (dùng `import/export`). Vì vậy `eslint.config.js` và
  `vite.config.js` cũng viết bằng `import`/`export default`.
- `scripts`: lệnh đặt tên; `npm run <tên>` (riêng `test` thì `npm test`). Tên `lint`, `test`, `build` là quy ước
  chung nên CI/Docker dùng được cho mọi dự án.
- `dependencies` (chạy ở trình duyệt: vue, pinia, axios...) và `devDependencies` (chỉ để phát triển:
  vite, eslint, vitest...). Gói `devDependencies` không có mặt trong bundle.
- Phiên bản `^3.5.47` nghĩa là "3.x, tối thiểu 3.5.47" (semver: `major.minor.patch`, `^` cho phép nâng
  minor/patch).
- **`package-lock.json`** khoá phiên bản chính xác của cả cây phụ thuộc. `npm ci` cài đúng theo lock (cho
  CI/Docker, báo lỗi nếu lock lệch `package.json`), còn `npm install` có thể sửa lock. Luôn commit lock.
- `engines.node`: phiên bản Node tối thiểu (Docker dùng `node:24-alpine`).

## 13.3. Vite

### Vite làm gì

- **Dev server**: phục vụ code qua **module ES gốc** của trình duyệt, chỉ biên dịch file được yêu cầu, và
  **HMR** (Hot Module Replacement) cập nhật trang gần như tức thì khi sửa file.
- **Build**: `vite build` gom, tối ưu, tách chunk (code-splitting theo `import()`), băm tên file, ra thư mục
  `dist/`. Vite 8 dùng **Rolldown** làm bộ đóng gói. Trong Docker, `dist/` được nginx phục vụ
  ([`docker/frontend/Dockerfile`](../../docker/frontend/Dockerfile)).
- `index.html` ở gốc là **điểm vào**: nó có `<script type="module" src="/src/app/main.js">`.

### Đọc `vite.config.js`

```js
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    port: 5173,
    proxy: {
      '/api': { target: 'http://localhost:8080', changeOrigin: true },
      '/ws': { target: 'http://localhost:8080', changeOrigin: true, ws: true },
    },
  },
  test: {
    environment: 'jsdom',
    include: ['src/**/*.test.js'],
  },
})
```

- **`plugins: [vue()]`**: dạy Vite biên dịch file `.vue` (SFC).
- **`resolve.alias`**: `'@'` trỏ tới thư mục `src`. Nhờ đó viết `import api from '@/shared/api/http.js'` thay vì
  `'../../../shared/api/http.js'`; chuyển file sang thư mục khác không phải sửa đường dẫn đếm `../`. Docs
  Vite lưu ý: khi alias tới đường dẫn file hệ thống, hãy dùng **đường dẫn tuyệt đối** (vì vậy có
  `fileURLToPath(new URL('./src', import.meta.url))`; `import.meta.url` là URL của chính file config).
  Vitest dùng lại alias này nên test cũng viết `@/...`.
- **`server.proxy`**: chỉ có tác dụng ở dev server (cổng 5173). Request `/api/...` và `/ws` được chuyển tới
  backend `localhost:8080`. Trình duyệt chỉ thấy một origin nên **không có CORS** — giống nginx ở môi trường
  Docker. `ws: true` bật chuyển tiếp WebSocket (bài 10). `changeOrigin: true` đổi header `Host` thành host
  đích.
- **`test`**: cấu hình của Vitest đặt cùng file (bài 12).

Hai cách chạy ứng dụng:

| | Lệnh | Địa chỉ | Ai chuyển `/api` |
|---|---|---|---|
| Docker (toàn bộ stack) | `docker compose up -d --build` (thư mục `docker/`) | `http://localhost:8888` | nginx |
| Vite thuần | `npm run dev` | `http://localhost:5173` | proxy của Vite (cần backend ở 8080) |

### Alias và trình soạn thảo

Alias ở `vite.config.js` chỉ Vite hiểu. Để editor (VS Code) nhảy tới định nghĩa khi bạn `Ctrl+Click` vào
`@/...`, người ta thêm `jsconfig.json` với `paths: { "@/*": ["./src/*"] }`. Dự án hiện chưa có file này;
alias vẫn chạy đúng khi build và test (xem bài tập 5).

## 13.4. Biến môi trường (`.env`)

### Vì sao cần

Cùng một code nhưng địa chỉ API/WS khác nhau theo môi trường. Thay vì sửa code, ta đọc từ biến môi trường.

### Quy tắc của Vite

- Các file: `.env` (mọi chế độ), `.env.development` (khi `vite`/`npm run dev`), `.env.production` (khi
  `vite build`), cộng hậu tố `.local` (ví dụ `.env.local`, không commit) để ghi đè trên máy cá nhân.
  Dự án có `.env.example`, `.env.development`, `.env.production`.
- Chỉ biến bắt đầu bằng **`VITE_`** mới được đưa vào code trình duyệt, qua `import.meta.env`:

  ```dotenv
  VITE_API_BASE_URL=/api
  VITE_WS_URL=/ws
  DB_PASSWORD=foobar
  ```

  ```js
  import.meta.env.VITE_API_BASE_URL // "/api"
  import.meta.env.DB_PASSWORD // undefined  (không có tiền tố VITE_)
  ```

- Ngoài ra có biến dựng sẵn: `import.meta.env.MODE`, `DEV` (boolean), `PROD` (boolean).
- Giá trị luôn là **chuỗi**; ép kiểu thủ công nếu cần số/boolean.

### Hai điều dễ hiểu sai

1. **Biến được "nướng" vào bundle lúc build, không phải đọc lúc chạy.** Với Docker, `npm run build` chạy khi
   build image; đổi `.env.production` thì phải **build lại image**, sửa biến trên container đang chạy
   không có tác dụng.
2. **Mọi thứ `VITE_*` đều công khai** (ai cũng đọc được trong bundle). Không bao giờ đặt secret (khoá API,
   mật khẩu) vào biến `VITE_*`. Bí mật chỉ thuộc về backend.

Dự án dùng như sau ([`http.js`](../../frontend/src/shared/api/http.js),
[`wsClient.js`](../../frontend/src/shared/api/wsClient.js)):

```js
export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api'
// ...
const url = new URL(import.meta.env.VITE_WS_URL || '/ws', window.location.href)
```

Cả hai có giá trị mặc định `|| '/api'`, `|| '/ws'` nên thiếu file `.env` ứng dụng vẫn chạy. Hai file `.env.*`
đang để địa chỉ **tương đối** vì frontend luôn cùng origin với API. `.env.example` là bản mẫu để sao chép.

## 13.5. ESLint và flat config

### Linter là gì

**ESLint** đọc code (không chạy nó), tìm lỗi và mùi code: biến khai báo mà không dùng, `v-html` không an
toàn, tên component một từ... Nó bắt lỗi **trước khi** chạy. Nguyên tắc: các quy tắc được viết thành _rules_,
mỗi rule bật dưới mức `error`, `warn` hoặc `off`.

### Flat config: một mảng các object

Từ ESLint 9 trở đi (dự án dùng 10), cấu hình là file **`eslint.config.js`** export một **mảng** các object
cấu hình, áp dụng **lần lượt từ trên xuống**; object sau ghi đè object trước cho những file mà nó khớp. Các
khoá chính của mỗi object:

| Khoá | Ý nghĩa |
|---|---|
| `files` | glob các file object này áp dụng (không có = mọi file) |
| `ignores` | glob loại trừ; **object chỉ có `ignores`** là danh sách bỏ qua toàn cục |
| `languageOptions.globals` | biến toàn cục hợp lệ (`window`, `process`...) |
| `rules` | bật/tắt/chỉnh rule |
| `plugins` | plugin cung cấp thêm rule/cấu hình |

Khác cấu hình cũ (`.eslintrc`): không còn `extends`/`env`/`overrides`/`ignorePatterns`, không còn
`.eslintignore`. Dùng các khoá ở bảng trên; "thừa hưởng" bằng cách **rải (spread) cấu hình có sẵn vào mảng**.

### Đọc `eslint.config.js` của dự án

```js
import js from '@eslint/js'
import pluginVue from 'eslint-plugin-vue'
import prettier from 'eslint-config-prettier'
import globals from 'globals'

export default [
  {
    ignores: ['dist/**', 'node_modules/**', 'coverage/**', 'test-results/**', 'playwright-report/**'],
  },
  js.configs.recommended,
  ...pluginVue.configs['flat/recommended'],
  {
    languageOptions: { globals: { ...globals.browser } },
    rules: {
      'no-unused-vars': ['error', { argsIgnorePattern: '^_', varsIgnorePattern: '^_' }],
      'vue/multi-word-component-names': 'error',
      'vue/block-lang': 'off',
    },
  },
  {
    files: ['*.config.js', 'e2e/**/*.js'],
    languageOptions: { globals: { ...globals.node } },
  },
  {
    files: ['**/*.test.js'],
    languageOptions: { globals: { ...globals.node } },
  },
  prettier,
]
```

Từng khối:

1. **`ignores`**: thư mục build/kết quả test không cần lint. (Lưu ý của docs: pattern `temp.js` chỉ khớp ở cùng
   thư mục với file config; muốn khớp mọi nơi viết `**/temp.js`. Và file bắt đầu bằng dấu chấm không bị bỏ qua
   mặc định.)
2. **`js.configs.recommended`**: bộ rule khuyến nghị của ESLint cho JavaScript.
3. **`...pluginVue.configs['flat/recommended']`**: rule cho Vue (`eslint-plugin-vue`); dấu `...` rải **một mảng**
   vì cấu hình này gồm nhiều object (một cho `.vue`, một cho parser...). Gồm cả `vue/no-v-html` mà bài 10 nói tới.
4. **Khối `languageOptions` + `rules` của dự án**: `globals.browser` khai báo `window`, `document`,
   `localStorage`... để rule `no-undef` không báo oan. `no-unused-vars` cho phép biến/tham số bắt đầu bằng `_`
   (quy ước "cố ý không dùng"). `vue/multi-word-component-names` bật `error`. `vue/block-lang` tắt (dự án không
   dùng TypeScript).
5. **Hai khối `files: [...]`**: file config và e2e/test chạy trong **Node** (có `process`, `Buffer`...), nên
   thêm `globals.node` cho các file này.
6. **`prettier` (eslint-config-prettier) đặt cuối cùng**: tắt mọi rule _định dạng_ (dấu nháy, chấm phẩy, thụt lề...)
   có thể mâu thuẫn với Prettier. Vì xử lý theo thứ tự nên nó phải ở cuối để thắng.

### Kết quả thực tế khi chạy

File mẫu với biến thừa:

```js
import { ref } from 'vue'
const unused = 1
export const answer = "42";
```

`npx eslint` báo:

```
  1:10  error  'ref' is defined but never used. Allowed unused vars must match /^_/u              no-unused-vars
  2:7   error  'unused' is assigned a value but never used. Allowed unused vars must match /^_/u  no-unused-vars
```

Chú ý: ESLint **không** phàn nàn về dấu nháy kép và dấu chấm phẩy (việc của Prettier, mục 13.6). Và một component
tên một từ (`Counter.vue`) báo `Component name "Counter" should always be multi-word  vue/multi-word-component-names`
— vì thế các trang có hậu tố `Page`, layout có hậu tố `Layout`.

### Tắt rule có chủ đích

```vue
<!-- eslint-disable-next-line vue/no-v-html -- passed through sanitizeHtml (DOMPurify) -->
```

Quy ước tốt: tắt **một dòng, một rule cụ thể**, kèm **lý do** sau `--`. Đừng bao giờ `/* eslint-disable */` cả
file.

`npm run lint:fix` tự sửa những gì sửa được an toàn (một số rule của plugin Vue, ví dụ thứ tự thuộc tính);
lỗi logic phải tự sửa.

## 13.6. Prettier

### Formatter là gì

**Prettier** đọc code rồi **in lại** theo quy tắc cố định (bỏ qua cách bạn đã định dạng). Mục đích: mọi người
trong nhóm có code cùng kiểu, review không mất thời gian cãi "dấu nháy nào". Nó định dạng JS, Vue, CSS, JSON...

### Cấu hình của dự án

[`.prettierrc.json`](../../frontend/.prettierrc.json):

```json
{
  "semi": false,
  "singleQuote": true,
  "trailingComma": "es5",
  "printWidth": 100
}
```

| Tuỳ chọn | Mặc định của Prettier | Dự án |
|---|---|---|
| `semi` (chấm phẩy cuối câu) | `true` | `false` |
| `singleQuote` | `false` | `true` |
| `trailingComma` | `"all"` | `"es5"` (dấu phẩy thừa ở object/mảng, không ở tham số hàm) |
| `printWidth` (độ rộng dòng) | `80` | `100` |

[`.prettierignore`](../../frontend/.prettierignore) loại `dist`, `node_modules`, `coverage`,
`package-lock.json`, `*.md`, thư mục kết quả test.

### Hai lệnh

- `npm run format:check` = `prettier --check .`: chỉ kiểm tra, **thoát lỗi** nếu có file chưa đúng (dùng trong CI).
- `npm run format` = `prettier --write .`: ghi đè file cho đúng kiểu.

Ví dụ khi chạy trên file mẫu ở 13.5: `--check` báo
`[warn] src/lintdemo/bad.js ... Code style issues found`, còn in ra kết quả
`export const answer = '42'` (nháy đơn, bỏ chấm phẩy).

### ESLint và Prettier: chia việc

| | ESLint | Prettier |
|---|---|---|
| Việc | Chất lượng/đúng sai của code | Cách trình bày code |
| Ví dụ | biến không dùng, `v-html`, tên component | thụt lề, dấu nháy, ngắt dòng |
| Sửa tự động | một phần | toàn bộ |
| Quan hệ | `eslint-config-prettier` tắt các rule trùng việc để hai bên **không cãi nhau** | |

## 13.7. Quy trình làm việc

1. Trong lúc viết: editor bật "format on save" (Prettier) và hiện gạch chân ESLint.
2. Trước khi commit: `npm run lint && npm run format:check && npm test` (hoặc dùng service Docker
   `frontend-test`; lưu ý service đó chạy `lint`, `test`, `build`).
3. CI/Docker: `npm ci` → `lint` → `test` → `build`, dừng ở bước đỏ đầu tiên.

(Dự án chưa cài hook pre-commit tự động như husky; bạn có thể bổ sung sau.)

## 13.8. Lỗi hay gặp

| Triệu chứng | Nguyên nhân / cách sửa |
|---|---|
| `import.meta.env.VITE_X` là `undefined` | Tên không có tiền tố `VITE_`; hoặc sửa `.env` mà chưa khởi động lại dev server / chưa build lại |
| Production dùng nhầm địa chỉ API | Biến được nướng lúc build; build lại với đúng `.env.production` |
| Lộ thông tin nhạy cảm trong bundle | Đặt secret trong `VITE_*` |
| `Failed to resolve import "@/..."` | Sai alias hoặc đường dẫn; kiểm tra `resolve.alias` và tên file (phân biệt hoa thường) |
| CORS error khi chạy `npm run dev` | Gọi thẳng `http://localhost:8080` thay vì đường dẫn tương đối `/api` có proxy |
| `ESLint: 'window' is not defined` | Thiếu `globals.browser` cho file đó |
| ESLint báo lỗi định dạng "lạ" | Quên đặt `eslint-config-prettier` **cuối** mảng |
| Cấu hình kiểu cũ báo "appears to be in eslintrc format" | Dùng khoá cũ (`env`, `extends`, `ignorePatterns`, `overrides`) trong flat config |
| Prettier và ESLint sửa qua lại nhau | Có rule định dạng của ESLint chưa bị tắt |
| `npm ci` lỗi "lock file out of sync" | Sửa `package.json` mà chưa chạy `npm install` để cập nhật lock |

## 13.9. Tự kiểm tra

1. Vì sao biến `VITE_*` không phải nơi để đặt mật khẩu?
2. Sửa `.env.production` rồi có cần build lại không? Vì sao?
3. `server.proxy` hoạt động ở `npm run build`/ở nginx không? Vì sao dev không bị CORS?
4. Trong flat config, vì sao `eslint-config-prettier` phải đứng cuối?
5. Object chỉ có khoá `ignores` khác object có cả `files` và `rules` thế nào?
6. Vì sao có hai khối cấu hình `globals.node` riêng cho file config/test?
7. ESLint và Prettier khác nhau ở đâu? Cho một lỗi mà chỉ ESLint bắt và một lỗi chỉ Prettier xử lý.
8. `npm ci` khác `npm install` thế nào?

## 13.10. Bài tập

1. Thêm biến `VITE_APP_TITLE` vào ba file `.env*`, in ra bằng `import.meta.env.VITE_APP_TITLE` trong
   `App.vue` (hoặc `console.log`) và kiểm tra giá trị ở dev và ở bản build.
2. Cố ý tạo `Counter.vue` (một từ) và chạy `npm run lint` (qua Docker) để thấy lỗi `multi-word-component-names`;
   đổi tên `CounterButton.vue`.
3. Thêm rule `eqeqeq: 'error'` vào khối `rules` trong `eslint.config.js`; viết `if (a == b)` ở một file thử và
   xem báo lỗi. Rồi thử chuyển `prettier` lên **đầu** mảng và quan sát rule nào của ESLint trở lại gây xung đột
   khi bạn bật thêm một rule định dạng (ví dụ `semi: 'error'`) — vì sao thứ tự quyết định kết quả?
4. Đổi `printWidth` thành 80, chạy `npm run format:check` và đếm số file bị báo. Hoàn tác.
5. Thêm `jsconfig.json` với `paths` cho alias `@`, rồi kiểm tra trong editor có `Ctrl+Click` vào `@/...`
   được không.
6. Đọc `docker/frontend/Dockerfile`: tìm bước chạy `npm run build` và giải thích vì sao đổi `.env.production`
   cần build lại image.

## 13.11. Liên hệ dự án

| Chủ đề | File |
|---|---|
| Vite, alias, proxy, test | [`vite.config.js`](../../frontend/vite.config.js) |
| Điểm vào | [`index.html`](../../frontend/index.html), [`app/main.js`](../../frontend/src/app/main.js) |
| Biến môi trường | [`.env.example`](../../frontend/.env.example), [`.env.development`](../../frontend/.env.development), [`.env.production`](../../frontend/.env.production) |
| ESLint | [`eslint.config.js`](../../frontend/eslint.config.js) |
| Prettier | [`.prettierrc.json`](../../frontend/.prettierrc.json), [`.prettierignore`](../../frontend/.prettierignore) |
| Scripts, phiên bản | [`package.json`](../../frontend/package.json) |
| Build trong Docker | [`docker/frontend/Dockerfile`](../../docker/frontend/Dockerfile) |

## Tài liệu tham khảo

- Vite — Env Variables and Modes, `resolve.alias`, `server.proxy`: <https://vite.dev/guide/env-and-mode>, <https://vite.dev/config/>
- ESLint — Configuration Files, Migrate to flat config: <https://eslint.org/docs/latest/use/configure/configuration-files>
- eslint-plugin-vue: <https://eslint.vuejs.org/user-guide/>
- Prettier — Options, Configuration File, Integrating with Linters: <https://prettier.io/docs/options>
- npm — `npm ci`, semver: <https://docs.npmjs.com/cli/commands/npm-ci>

Trước: [12. Testing](12-testing.md) | Sau: [14. TypeScript (đọc thêm)](14-typescript-doc-them.md)
