# 12. Kiểm thử: Vitest, Vue Test Utils và Playwright (chạy bằng Docker)

> Sau bài này bạn sẽ: (1) biết ba tầng test (unit, component, E2E) và khi nào dùng tầng nào, (2) viết được
> test Vitest có mock, timer, store Pinia, (3) mount component bằng Vue Test Utils, (4) hiểu
> **mount-smoke test** của dự án, (5) đọc và viết được test E2E bằng Playwright, (6) chạy toàn bộ bằng
> Docker mà không cần cài Node.
>
> Cần biết trước: Promise/`async` ([bài 02](02-javascript-async.md)), composable
> ([bài 09](09-composables.md)), axios ([bài 08](08-api-axios.md)).

## 12.1. Ba tầng test

| Tầng | Công cụ | Chạy ở đâu | Kiểm tra gì | Tốc độ |
|---|---|---|---|---|
| **Unit** | Vitest | Node + jsdom (DOM giả) | một hàm/composable/store | rất nhanh (mili giây) |
| **Component** | Vitest + Vue Test Utils | jsdom | một component: render, props, sự kiện | nhanh |
| **E2E** (end-to-end) | Playwright | trình duyệt thật + cả hệ thống | luồng người dùng thật: đăng nhập, đăng bài | chậm (giây tới phút) |

Nguyên tắc "kim tự tháp": nhiều test nhỏ nhanh ở đáy, ít test E2E ở đỉnh. Test E2E chậm và dễ chập chờn
nên chỉ dành cho **luồng quan trọng nhất**; logic (token, locale, sanitizer) kiểm bằng unit test.

Một test tốt có ba phần **Arrange – Act – Assert** (dựng dữ liệu, thực hiện, khẳng định), kiểm tra
**hành vi** chứ không phải chi tiết cài đặt, và **độc lập** với test khác.

## 12.2. Vitest cơ bản

**Vitest** là test runner chạy trên Vite, nên dùng lại đúng cấu hình của dự án (alias `@`, plugin Vue). Cấu hình
nằm ngay trong [`vite.config.js`](../../frontend/vite.config.js):

```js
test: {
  environment: 'jsdom',
  include: ['src/**/*.test.js'],
},
```

- `environment: 'jsdom'`: dựng một `window`/`document` giả bằng JavaScript để code chạm DOM chạy được trong
  Node (không có `IntersectionObserver`, layout, hay CSS thật).
- `include`: tìm file `*.test.js` trong `src/`. Test đặt **cạnh** code nó kiểm tra (`http.js` ↔
  `http.test.js`).
- Lệnh (`package.json`): `npm test` = `vitest run` (chạy một lần, dùng cho CI), `npm run test:watch` =
  `vitest` (chạy lại khi sửa file).

Test đầu tiên:

```js
import { describe, it, expect } from 'vitest'

function normalize(code) {
  const base = String(code || '').toLowerCase().split('-')[0]
  return ['en', 'vi', 'ja'].includes(base) ? base : null
}

describe('normalize', () => {
  it('đổi en-US thành en', () => {
    expect(normalize('en-US')).toBe('en')
  })
  it('không hỗ trợ -> null', () => {
    expect(normalize('fr-FR')).toBeNull()
    expect(normalize(undefined)).toBeNull()
  })
})
```

Các matcher hay dùng: `toBe` (so `===`), `toEqual` (so cấu trúc), `toBeNull`, `toContain`, `toHaveLength`,
`toThrow`, `toHaveBeenCalledTimes`. Với Promise: `await expect(promise).rejects.toThrow('msg')`.

## 12.3. Mock: thay phần phụ thuộc bằng đồ giả

Unit test không nên gọi mạng thật hay phụ thuộc đồng hồ thật. Các công cụ của Vitest (tất cả đều có trong
code dự án):

| Công cụ | Dùng để | Ví dụ trong dự án |
|---|---|---|
| `vi.fn()` | hàm giả, ghi lại lời gọi | `refresh: vi.fn()` trong `http.test.js` |
| `.mockResolvedValue(x)` / `.mockRejectedValue(e)` | hàm async giả trả/ném | `coordinator.refresh.mockResolvedValue('new')` |
| `vi.mock(path, factory)` | thay **cả module** | `http.test.js`, `mount-smoke.test.js` |
| `vi.spyOn(obj, prop, 'get')` | theo dõi/ghi đè getter | `navigator.language` trong `locale.test.js` |
| `vi.stubGlobal(name, value)` | thay biến toàn cục | `IntersectionObserver` trong `mount-smoke.test.js` |
| `vi.useFakeTimers()` / `vi.advanceTimersByTime(ms)` | điều khiển đồng hồ | debounce ở bài 09 |
| `vi.waitFor(fn)` | chờ điều kiện không đồng bộ | `locale.test.js` |

### `vi.mock` được "kéo lên" đầu file

Lời gọi `vi.mock` được hoist (đưa lên trước mọi `import`), nên module bị thay sẽ được thay **trước khi**
code khác import nó. Hệ quả: trong factory không dùng được biến khai báo bên ngoài (chúng chưa tồn tại).
Mẫu của [`http.test.js`](../../frontend/src/shared/api/http.test.js):

```js
vi.mock('@/shared/api/refreshCoordinator.js', () => ({
  createRefreshCoordinator: () => ({
    refresh: vi.fn(),
    onRemoteToken: vi.fn(),
    onRemoteLogout: vi.fn(),
    announceLogout: vi.fn(),
  }),
}))

const { default: api, coordinator, configureSessionHooks } = await import('@/shared/api/http.js')
```

`http.js` được import động (`await import`) **sau** khi mock đã sẵn sàng để chắc chắn nó nhận bản giả của
`refreshCoordinator`.

### Giả adapter của axios thay vì giả cả axios

Cách hay của dự án để test interceptor mà vẫn chạy code axios thật: thay `adapter` (tầng cuối cùng thực sự
gửi request) bằng hàm trả kết quả dựng sẵn.

```js
const reply = (status, config, data = {}) => ({ status, data, headers: {}, config, statusText: '' })

it('on 401 refreshes once and retries the original request with the new token', async () => {
  accessToken.value = 'old'
  coordinator.refresh.mockResolvedValue('new')
  const calls = []
  api.defaults.adapter = async (config) => {
    calls.push(config.headers.Authorization)
    return calls.length === 1
      ? Promise.reject(Object.assign(new Error('401'), { config, response: reply(401, config) }))
      : reply(200, config, { ok: true })
  }

  const response = await api.get('/threads')

  expect(response.data).toEqual({ ok: true })
  expect(calls).toEqual(['Bearer old', 'Bearer new'])
  expect(coordinator.refresh).toHaveBeenCalledTimes(1)
})
```

Test khẳng định đúng **hành vi**: hai request (token cũ rồi token mới), refresh gọi đúng một lần.

### Dependency injection giúp test dễ

[`refreshCoordinator.js`](../../frontend/src/shared/api/refreshCoordinator.js) nhận `locks`, `channel`, `now`
qua tham số (giá trị mặc định là `navigator.locks`, `BroadcastChannel` thật). Test truyền bản giả để mô
phỏng **hai tab** trong một tiến trình, kiểm tra tab B dùng lại token của tab A thay vì refresh lần hai.
Bài học thiết kế: thứ nào khó test thì cho phép **truyền vào**, đừng gọi cứng.

### Dọn trạng thái giữa các test

Biến ở module scope (như `accessToken` trong `session.js`) sống suốt file test. Hãy đặt lại trong
`beforeEach` (xem `http.test.js`: `accessToken.value = null`, `coordinator.refresh.mockReset()`). Test phụ
thuộc thứ tự chạy là test hỏng.

## 12.4. Test store Pinia

Store cần một Pinia đang hoạt động. Mẫu (đã chạy thử), với `http.js` được mock:

```js
import { describe, it, expect, vi, beforeEach } from 'vitest'
import { setActivePinia, createPinia } from 'pinia'

vi.mock('@/shared/api/http.js', () => ({ default: { get: vi.fn() } }))
import api from '@/shared/api/http.js'

describe('thread store', () => {
  beforeEach(() => setActivePinia(createPinia())) // store mới, sạch ở mỗi test

  it('nạp dữ liệu', async () => {
    api.get.mockResolvedValue({ data: { data: { content: [{ id: 1 }] } } })
    const store = useThreadStore()
    const promise = store.fetchAll()
    expect(store.loading).toBe(true) // đang chờ
    await promise
    expect(store.items).toEqual([{ id: 1 }])
    expect(store.loading).toBe(false)
  })

  it('ghi lỗi', async () => {
    api.get.mockRejectedValue({ response: { data: { message: 'Boom' } } })
    const store = useThreadStore()
    await store.fetchAll()
    expect(store.error).toBe('Boom')
  })
})
```

Chú ý: phản hồi giả có hai lớp `data` (axios, rồi envelope của backend), giống thật. Hai nhánh thành công và
lỗi đều được kiểm.

## 12.5. Vue Test Utils: mount component

**Vue Test Utils (VTU)** cho phép `mount` một component vào DOM giả và thao tác như người dùng.

```vue
<!-- Counter.vue (tên 2 từ trong dự án thật, ở đây để ngắn) -->
<script setup>
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'

const props = defineProps({ start: { type: Number, default: 0 } })
const emit = defineEmits(['change'])
const { t } = useI18n()
const count = ref(props.start)
const inc = () => {
  count.value++
  emit('change', count.value)
}
</script>

<template>
  <button type="button" @click="inc">{{ t('counter.label', { n: count }) }}</button>
</template>
```

```js
import { mount } from '@vue/test-utils'
import { createI18n } from 'vue-i18n'
import Counter from './Counter.vue'

const i18n = createI18n({
  legacy: false,
  locale: 'en',
  messages: { en: { counter: { label: 'Clicked {n} times' } } },
})

it('đếm và emit change', async () => {
  const wrapper = mount(Counter, { props: { start: 2 }, global: { plugins: [i18n] } })
  expect(wrapper.text()).toBe('Clicked 2 times')
  await wrapper.get('button').trigger('click')
  expect(wrapper.text()).toBe('Clicked 3 times')
  expect(wrapper.emitted('change')).toEqual([[3]])
})
```

Các khái niệm:

- `mount(Component, { props, global })`: `global.plugins` cài plugin (Pinia, router, i18n) như `app.use`; nếu
  component dùng `useI18n()` mà thiếu plugin i18n là lỗi.
- `wrapper.get(selector)` (ném lỗi nếu không thấy) / `find` (trả rỗng); `.text()`, `.html()`.
- **`await` mọi thao tác DOM**: `trigger`, `setValue` trả Promise; DOM cập nhật sau một "tick" của Vue, quên
  `await` là assert chạy trước khi DOM đổi.
- `wrapper.emitted('tên')` trả mảng các lần phát: mỗi phần tử là mảng tham số.
- `global.stubs` thay component con bằng bản rỗng (`stubs: { RichTextEditor: true }`) để cô lập hoặc tránh
  thứ nặng/khó chạy trong jsdom.
- `flushPromises()`: chờ mọi Promise đang treo xong (ví dụ `onMounted` gọi API giả) rồi mới assert.

Với router: tạo router bộ nhớ, `router.push('/')`, `await router.isReady()` rồi `global.plugins: [router]`
(đúng như `mount-smoke.test.js` bên dưới).

Quy tắc: kiểm tra **cái người dùng thấy và làm** (text, nút, sự kiện phát ra), không đọc `wrapper.vm` để
moi trạng thái nội bộ.

## 12.6. Mount-smoke test: lưới an toàn rẻ tiền

[`app/mount-smoke.test.js`](../../frontend/src/app/mount-smoke.test.js) là một test đặc biệt: nó **mount
mọi file `.vue`** (ngoại trừ `App.vue`) và kiểm tra không có cảnh báo template nghiêm trọng.

```js
const modules = import.meta.glob(['@/**/*.vue', '!@/app/App.vue'])

describe('every Vue SFC mounts without template warnings', () => {
  // ...
  for (const [path, load] of Object.entries(modules)) {
    it(path, async () => {
      const component = (await load()).default
      const router = createRouter({
        history: createMemoryHistory(),
        routes: [{ path: '/:p(.*)*', component: { template: '<div />' } }],
      })
      router.push('/')
      await router.isReady()
      mount(component, {
        props: {
          thread: { id: 1, title: 't', createdBy: {} },
          comment: { id: 1 },
          page: 0,
          totalPages: 1,
          modelValue: '',
        },
        global: {
          plugins: [createPinia(), router, i18n],
          stubs: { RichTextEditor: true, EditorContent: true },
        },
      })
      await flushPromises()
      const bad = warn.mock.calls
        .map((c) => String(c[0]))
        .filter((m) => /not defined|Failed to resolve|Unhandled/.test(m))
      expect(bad).toEqual([])
    })
  }
})
```

Cách hoạt động:

1. `import.meta.glob(...)` (tính năng của Vite) liệt kê mọi file `.vue` khớp mẫu; hỗ trợ alias `@` và mẫu loại
   trừ `!`. Mỗi `it` sinh ra cho **một** file nên test đỏ là biết file nào hỏng.
2. `vi.mock` ở đầu file thay `http.js` bằng bản trả về phong bì rỗng (`content: []`...) và `wsClient.js`
   bằng hàm giả: mọi component có `onMounted` gọi API vẫn chạy mà không cần mạng.
3. `vi.stubGlobal('IntersectionObserver', ...)` vì jsdom không có.
4. `console.warn` bị theo dõi; test thất bại nếu có cảnh báo khớp `not defined` (template dùng biến chưa
   khai báo), `Failed to resolve` (component/directive chưa đăng ký), `Unhandled` (lỗi trong handler).

**Nó bắt được gì:** gõ sai tên biến trong template, quên import component, quên đăng ký plugin, lỗi nổ ngay
lúc mount. Đó là loại lỗi hay xảy ra khi refactor hàng loạt (như chuyển từ `setup()` sang `<script setup>`).

**Nó không bắt được:** logic sai, giao diện xấu, luồng nhiều bước. Nó là lưới an toàn **rẻ** (một file test
cho 30+ component), không thay thế test hành vi.

## 12.7. Những test hiện có trong dự án

| File test | Kiểm tra |
|---|---|
| `shared/api/http.test.js` | token memory, 401 → refresh → retry, không refresh cho login, mất phiên |
| `shared/api/refreshCoordinator.test.js` | single-flight trong tab, hai tab, retry sau lỗi, logout lan truyền |
| `shared/composables/useSessionReset.test.js` | reset mọi store, hook, `except` |
| `shared/i18n/locale.test.js` | thứ tự chọn ngôn ngữ, lazy-load, `<html lang>`, sự kiện `storage` |
| `shared/i18n/locales.test.js` | `vi`/`ja` có đúng cùng khoá với `en` |
| `shared/ui/editorExtensions.test.js` | editor không sinh thứ sanitizer cắt; Link đăng ký một lần |
| `app/router/guards.test.js` | guest/requiresAuth/staff/admin, redirect, 404 |
| `app/mount-smoke.test.js` | mọi SFC mount được |

## 12.8. E2E với Playwright

**Playwright** điều khiển trình duyệt thật (Chromium, Firefox, WebKit) và kiểm tra cả hệ thống: frontend +
backend + DB. Trong dự án, E2E chạy trên stack Docker thật (nginx cổng 8888), **không** phải dev server.

Cấu hình, [`playwright.config.js`](../../frontend/playwright.config.js):

```js
export default defineConfig({
  testDir: './e2e',
  timeout: 30_000,
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [['list']],
  use: {
    baseURL: process.env.E2E_BASE_URL || 'http://localhost:8888',
    locale: 'en-US',
    trace: 'retain-on-failure',
  },
})
```

- `baseURL`: `page.goto('/login')` tự ghép thành `http://localhost:8888/login`.
- `workers: 1`, không song song: các test dùng chung tài khoản/DB.
- `locale: 'en-US'`: giao diện tiếng Anh nên selector theo chữ ổn định.
- `trace: 'retain-on-failure'`: giữ bản ghi (ảnh chụp, mạng, DOM) của test lỗi để xem lại.

### Locator và assertion tự chờ

Điểm khác biệt lớn nhất của Playwright so với test thủ công: **auto-waiting**. Mọi thao tác (`click`,
`fill`) tự chờ phần tử sẵn sàng; assertion `expect(locator)...` **tự thử lại** tới khi đúng hoặc hết giờ.
Một ví dụ nhỏ chạy được (không cần server):

```js
import { test, expect } from '@playwright/test'

test('chào theo tên', async ({ page }) => {
  await page.setContent(`
    <label>Tên <input id="n" /></label>
    <button onclick="setTimeout(() => document.querySelector('#out').textContent = 'Xin chào ' + document.querySelector('#n').value, 300)">Chào</button>
    <p id="out"></p>
  `)
  await page.getByLabel('Tên').fill('An')
  await page.getByRole('button', { name: 'Chào' }).click()
  await expect(page.locator('#out')).toHaveText('Xin chào An') // tự chờ, không cần sleep
})
```

Ưu tiên locator theo cách **người dùng nhìn thấy**: `getByRole('button', { name })`, `getByLabel`,
`getByPlaceholder`, `getByText`. Chỉ dùng CSS (`.tiptap-editor`) khi không còn cách nào khác. **Không**
dùng `waitForTimeout`/sleep: chậm và vẫn chập chờn.

### Test thật của dự án

[`e2e/helpers.js`](../../frontend/e2e/helpers.js) gom các bước lặp:

```js
export async function login(page, username) {
  await page.goto('/login')
  await page.getByPlaceholder('Enter username').fill(username)
  await page.getByPlaceholder('Enter password').fill(users.password)
  await page.getByRole('button', { name: 'Login', exact: true }).click()
  await expect(page).toHaveURL(/\/home$/)
}
```

[`e2e/auth.spec.js`](../../frontend/e2e/auth.spec.js): khách bị đưa tới `/login?redirect=...` rồi quay lại sau
khi đăng nhập; sai mật khẩu ở lại `/login`; phiên **sống sót sau reload** (nhờ refresh cookie, bài 08) và kết
thúc khi logout.

[`e2e/forum.spec.js`](../../frontend/e2e/forum.spec.js) có hai test đáng học:

1. Alice tạo thread, Bob (một **browser context riêng** = như một trình duyệt khác, cookie/storage tách
   biệt) comment; **Alice không reload** mà chuông thông báo vẫn hiện số `1` nhờ WebSocket (bài 10). Một
   test E2E chứng minh cả chuỗi frontend → backend → Kafka/WS → store → giao diện.
2. Logout rồi Bob đăng nhập: không có dữ liệu thông báo của Alice rò sang (kiểm `useSessionReset`, bài 09).

[`e2e/language.spec.js`](../../frontend/e2e/language.spec.js): chọn tiếng Việt, kiểm `<html lang="vi">`,
reload vẫn tiếng Việt (lỗi "quay về tiếng Anh" cũ), và một **context mới** (localStorage trống) đăng nhập
vẫn thấy tiếng Việt vì ngôn ngữ nằm trong tài khoản. Cuối test **trả lại** tiếng Anh để các spec khác không
bị ảnh hưởng — test E2E dùng chung dữ liệu phải tự dọn.

### Nguyên tắc viết E2E bền

- Mỗi test **độc lập**, có thể chạy riêng; tạo dữ liệu riêng (tiêu đề có `Date.now()`).
- Kiểm kết quả người dùng thấy, không kiểm chi tiết nội bộ.
- Ít test, chọn luồng sống còn.
- Test lỗi → mở trace: `npx playwright show-trace test-results/.../trace.zip`.

## 12.9. Chạy test chỉ bằng Docker

Máy bạn không cần cài Node. Có hai đường:

### Unit + lint + build: service `frontend-test`

Trong [`docker/compose.yaml`](../../docker/compose.yaml):

```yaml
frontend-test:
  profiles: [test]
  image: node:24-alpine
  working_dir: /src/frontend
  volumes:
    - ../frontend:/src/frontend
  command: ["sh", "-c", "npm ci && npm run lint && npm test && npm run build"]
```

```bash
cd docker
docker compose --profile test run --rm frontend-test
```

Chuỗi `lint && test && build` dừng ở bước lỗi đầu tiên. `profiles: [test]` nghĩa là service này **không** chạy
khi `docker compose up` bình thường. Lưu ý: thư mục `frontend` được mount vào container nên `npm ci` ghi lại
`node_modules` trên máy bạn (thuộc quyền root nếu Docker chạy bằng root).

### E2E: `npm run e2e` (hoặc `bash e2e/run.sh`)

Script [`e2e/run.sh`](../../frontend/e2e/run.sh) làm theo thứ tự:

1. Đọc phiên bản `@playwright/test` từ `package.json` để chọn đúng image
   `mcr.microsoft.com/playwright:v<version>-noble` (trình duyệt trong image phải khớp thư viện).
2. `docker compose up -d --build` dựng/khởi động stack, với `APP_AUTH_RATE_LIMIT_MULTIPLIER=50` vì bộ test
   đăng nhập rất nhiều lần từ một IP và sẽ vấp rate limit.
3. Chờ container backend `healthy`.
4. Tạo hai tài khoản tạm (`alice`, `bob`) qua API đăng ký thật; vì xác thực email chỉ ghi log, script
   đánh dấu `email_verified` trực tiếp trong MySQL — **chỉ là bước chuẩn bị test**, không phải code ứng
   dụng.
5. Chạy Playwright trong container, `--network host` để tới `localhost:8888`, và `--ipc=host` (Playwright
   khuyến nghị cho Chromium, thiếu nó Chromium có thể hết bộ nhớ và sập).
6. `trap cleanup EXIT`: xoá toàn bộ dữ liệu test (thread, comment, thông báo, token, user) dù test pass hay fail.

Có thể truyền đối số cho Playwright: `bash e2e/run.sh auth.spec.js`.

> Cẩn thận: E2E chạy trên stack và **database thật của máy bạn** (tự dọn dữ liệu nó tạo, nhưng đừng chạy khi
> đang có dữ liệu quan trọng cần giữ nguyên trạng). Với phần giới hạn tốc độ: sau khi chạy xong, khởi động lại
> stack không kèm biến này để quay về giới hạn thật.

### Chạy nhanh một test Vitest

```bash
docker run --rm -v "$PWD/frontend":/src/frontend -w /src/frontend node:24-alpine \
  sh -c "npm ci && npx vitest run src/shared/api"
```

## 12.10. Lỗi hay gặp

| Triệu chứng | Nguyên nhân / cách sửa |
|---|---|
| `vi.mock` factory báo biến "is not defined" | Factory dùng biến ngoài (bị hoist). Khai báo trong factory hoặc dùng `vi.hoisted` |
| `getActivePinia() was called but there was no active Pinia` | Thiếu `setActivePinia(createPinia())` trong `beforeEach` (test store), hoặc `plugins: [pinia]` (mount) |
| `Failed to resolve component: router-link` | Mount thiếu plugin router |
| `useI18n` / `$t` báo chưa cài | Mount thiếu `global.plugins: [i18n]` |
| `IntersectionObserver is not defined` | jsdom thiếu; `vi.stubGlobal` |
| Assert chạy mà DOM chưa đổi | Quên `await` trước `trigger`/`setValue`; hoặc cần `flushPromises()` |
| Test pass khi chạy riêng, đỏ khi chạy cả bộ | Trạng thái module/global rò rỉ giữa các test; reset trong `beforeEach` |
| Timer test treo/đỏ ở test sau | Quên `vi.useRealTimers()` trong `afterEach` |
| Plugin Pinia không chạy trong test | Plugin chỉ chạy khi Pinia đã được `app.use`; dựng app tạm |
| Playwright "strict mode violation: resolved to 2 elements" | Locator khớp nhiều phần tử; làm hẹp hoặc `.first()`/`.last()` |
| E2E chập chờn | Dùng sleep thay assertion tự chờ; test phụ thuộc nhau |
| Chromium sập trong Docker | Thiếu `--ipc=host` |
| `npm ci` lỗi quyền | `node_modules` cũ thuộc root; xoá rồi chạy lại trong container |

## 12.11. Tự kiểm tra

1. Khi nào nên viết unit test, khi nào component test, khi nào E2E? Cho ví dụ từ dự án cho từng tầng.
2. Vì sao `http.test.js` thay `api.defaults.adapter` thay vì mock cả `axios`?
3. Vì sao `vi.mock` hoist lên đầu file, và nó gây ra hạn chế gì?
4. Mount-smoke test bắt được lỗi nào, bỏ lọt lỗi nào?
5. Vì sao test Pinia phải gọi `setActivePinia(createPinia())` trong `beforeEach`?
6. Auto-waiting của Playwright là gì? Vì sao không nên dùng `waitForTimeout`?
7. Vì sao E2E của Alice/Bob dùng hai `browser.newContext()`?
8. `e2e/run.sh` chọn image Playwright theo tiêu chí nào và vì sao?

## 12.12. Bài tập

1. Viết test cho `validatePassword` ([`utils/password.js`](../../frontend/src/shared/utils/password.js)): rỗng,
   7 ký tự, 8 ký tự, 129 ký tự. (Gợi ý: nó dùng `t` toàn cục; hãy `applyLocale('en')` hoặc chỉ kiểm
   `valid`.)
2. Viết test cho `errorMessage`/`fieldErrors` ([`errors.js`](../../frontend/src/shared/api/errors.js)): lỗi có
   `response`, lỗi mạng (không có `response`), `error` là `undefined`.
3. Viết test `ThreadCard`/một component nhỏ bằng VTU: truyền props, kiểm text và `emitted`.
4. Chạy `frontend-test` bằng Docker. Cố ý làm hỏng một test rồi xem kết quả đỏ trông thế nào, sau đó sửa lại.
5. Viết spec Playwright mới (thử ở `e2e/`): đăng nhập rồi vào `/settings/profile`, kiểm tiêu đề trang.
   Dùng `login` từ `helpers.js`.
6. **Thử thách:** thêm vào `mount-smoke.test.js` một kiểm tra: không có `console.error`. Bao nhiêu component
   đỏ? Nguyên nhân là gì?

## 12.13. Liên hệ dự án

- Cấu hình: [`vite.config.js`](../../frontend/vite.config.js) (`test`), [`playwright.config.js`](../../frontend/playwright.config.js).
- Test unit/component: các file `*.test.js` trong [`frontend/src`](../../frontend/src/).
- E2E: thư mục [`frontend/e2e/`](../../frontend/e2e/) và [`run.sh`](../../frontend/e2e/run.sh).
- Chạy chỉ bằng Docker: [`docker/compose.yaml`](../../docker/compose.yaml) (service `frontend-test`).
- Lint đi cùng test trong CI: [bài 13](13-tooling.md).

## Tài liệu tham khảo

- Vitest: <https://vitest.dev/guide/> (Mocking, Fake timers, Environment)
- Vue Test Utils: <https://test-utils.vuejs.org/guide/>
- Playwright: <https://playwright.dev/docs/intro>, Locators, Auto-waiting, Docker: <https://playwright.dev/docs/docker>
- Testing Library (triết lý "test như người dùng"): <https://testing-library.com/docs/guiding-principles/>

Trước: [11. Settings, upload, admin](11-settings-upload-admin.md) | Sau: [13. Tooling](13-tooling.md)
