# 10. Chủ đề nâng cao: i18n, WebSocket + STOMP, TipTap và chống XSS

> Sau bài này bạn sẽ: (1) dựng được đa ngôn ngữ với vue-i18n kể cả lazy-load, hiểu thứ tự chọn ngôn ngữ
> của dự án, (2) hiểu WebSocket thuần và STOMP chạy trên nó, vì sao bỏ SockJS, (3) hiểu vì sao trình soạn
> thảo (TipTap) và bộ lọc HTML (DOMPurify) phải **khớp nhau**, (4) biết XSS là gì và cách `v-html` được
> dùng an toàn.
>
> Cần biết trước: [bài 08](08-api-axios.md) (token, `Accept-Language`) và
> [bài 09](09-composables.md) (`useLocale`, `useInboxSocket`).

---

## 10.1. Đa ngôn ngữ (i18n) với vue-i18n

### Khái niệm

- **Locale**: mã ngôn ngữ (`en`, `vi`, `ja`).
- **Message**: bản dịch theo khoá: `nav.login` → "Login" / "Đăng nhập".
- **Fallback locale**: ngôn ngữ dùng khi thiếu khoá ở ngôn ngữ hiện tại.
- **Interpolation**: chèn biến, `t('hello', { name: 'An' })` với message `"Hello {name}"`.

Thư viện: **vue-i18n** (dự án dùng bản 11). Dùng ở **Composition API** (`legacy: false`) để
`locale` là một `ref`.

### Ví dụ nhỏ chạy được

```js
import { createI18n } from 'vue-i18n'

const i18n = createI18n({
  legacy: false,
  locale: 'en',
  fallbackLocale: 'en',
  messages: { en: { hi: 'Hello {name}', only: 'EN only' } },
})
const t = i18n.global.t

t('hi', { name: 'An' }) // 'Hello An'
i18n.global.availableLocales // ['en']

// Nạp ngôn ngữ khi cần
i18n.global.setLocaleMessage('vi', { hi: 'Xin chào {name}' })
i18n.global.locale.value = 'vi'
t('hi', { name: 'An' }) // 'Xin chào An'
t('only') // 'EN only'  (thiếu ở vi -> rơi về en, kèm cảnh báo console)
t('missing.key') // 'missing.key' (không có ở đâu -> trả lại chính khoá)
```

Trong component dùng `useI18n()`:

```vue
<script setup>
import { useI18n } from 'vue-i18n'
const { t } = useI18n()
</script>
<template>
  <button>{{ t('nav.login') }}</button>
</template>
```

Cấu hình thật của dự án,
[`shared/i18n/index.js`](../../frontend/src/shared/i18n/index.js):

```js
export const SUPPORTED_LOCALES = ['en', 'vi', 'ja']
export const DEFAULT_LOCALE = 'en'
export const LOCALE_STORAGE_KEY = 'language'

// English is bundled (it is the fallback); vi/ja are fetched on demand.
const loaders = {
  vi: () => import('@/shared/i18n/locales/vi.json'),
  ja: () => import('@/shared/i18n/locales/ja.json'),
}

const i18n = createI18n({
  legacy: false,
  locale: DEFAULT_LOCALE,
  fallbackLocale: DEFAULT_LOCALE,
  messages: { en },
})
```

### Dịch bên ngoài component

`useI18n()` chỉ gọi được trong `setup`. Store, composable, util không có component nên dùng instance toàn
cục:

```js
export const t = (key, ...args) => i18n.global.t(key, ...args)
```

Vì thế `auth/store.js` viết `t('authPages.login.failed')` được. Trong component, ưu tiên `useI18n()`.

### Lazy-load: chỉ tải ngôn ngữ khi dùng

Gói tiếng Anh nằm sẵn trong bundle (vì là fallback). `vi`/`ja` dùng **dynamic import**
(`import('...json')`): Vite tách mỗi file thành chunk riêng, chỉ tải khi người dùng chọn.

```js
export async function applyLocale(code, { persist = true } = {}) {
  const next = normalize(code) || DEFAULT_LOCALE
  if (loaders[next] && !i18n.global.availableLocales.includes(next)) {
    const messages = await loaders[next]()
    i18n.global.setLocaleMessage(next, messages.default)
  }
  i18n.global.locale.value = next
  document.documentElement.lang = next
  if (persist) localStorage.setItem(LOCALE_STORAGE_KEY, next)
  return next
}
```

Thứ tự **quan trọng**: nạp message **xong** rồi mới đổi `locale`. Đổi trước thì giao diện hiện khoá thô
(`nav.login`) trong lúc chờ tải. `availableLocales` cho biết ngôn ngữ nào đã nạp nên không tải hai lần.
`document.documentElement.lang` cập nhật `<html lang>` (trình đọc màn hình, công cụ dịch, kiểu gõ của
trình duyệt dùng nó).

### Chọn ngôn ngữ lúc khởi động

```js
export function resolveLocale(userPreference) {
  const saved =
    typeof localStorage !== 'undefined' ? localStorage.getItem(LOCALE_STORAGE_KEY) : null
  const browser = typeof navigator !== 'undefined' ? navigator.language : null
  return normalize(userPreference) || normalize(saved) || normalize(browser) || DEFAULT_LOCALE
}
```

Thứ tự ưu tiên: **tài khoản → localStorage → `navigator.language` → `en`**. `normalize` đổi `en-US` thành
`en` và trả `null` với giá trị không hỗ trợ, nên `fr-FR` rơi tiếp xuống `en`. Vì sao tài khoản đứng đầu?
Người dùng đổi ngôn ngữ trên máy này, mở máy khác (localStorage trống) vẫn thấy đúng ngôn ngữ của mình.

Hàm này chỉ chạy **lúc khởi động và sau đăng nhập**, không chạy trong `onMounted` của component. Đây là
bài học từ lỗi cũ: nhiều component cùng "đồng bộ" ngôn ngữ trong `onMounted` đã cãi nhau và kéo ngôn ngữ
về giá trị cũ. Xem [`main.js`](../../frontend/src/app/main.js):

```js
// The first navigation hydrates the session, so the user's saved language is known by now.
router.isReady().then(async () => {
  const { user } = useAuthStore()
  await applyLocale(resolveLocale(user?.preferredLanguage), { persist: false })
  app.mount('#app')
})
```

App chỉ `mount` **sau khi** đã biết ngôn ngữ và nạp xong message: người dùng không thấy "nháy" từ tiếng Anh
sang tiếng Việt. `persist: false` vì đây là việc _chọn_ chứ chưa phải việc _người dùng chủ động đổi_.

### Đồng bộ giữa các tab

```js
export function watchLocaleAcrossTabs() {
  window.addEventListener('storage', (event) => {
    if (event.key !== LOCALE_STORAGE_KEY) return
    const next = normalize(event.newValue)
    if (next && next !== currentLocale()) applyLocale(next, { persist: false })
  })
}
```

Khi tab A ghi `localStorage.language`, trình duyệt bắn sự kiện `storage` ở **các tab khác**. Tab B áp dụng
với `persist: false`: không ghi lại, vì giá trị đã có trong storage; nếu ghi lại sẽ phát sinh thêm sự kiện
và có thể thành vòng lặp ping-pong.

### `Accept-Language` và định dạng ngày/số

- Mỗi request gắn `Accept-Language: <currentLocale()>` ở interceptor (bài 08) để server trả lỗi đúng ngôn
  ngữ.
- Ngày, số nên dùng `Intl` theo locale hiện tại thay vì tự ghép chuỗi:

  ```js
  new Intl.NumberFormat('vi').format(1234567.5) // '1.234.567,5'
  new Intl.DateTimeFormat('ja', { dateStyle: 'long', timeZone: 'UTC' }).format(new Date(0)) // '1970年1月1日'
  ```

### Giữ ba file ngôn ngữ đồng bộ bằng test

[`locales.test.js`](../../frontend/src/shared/i18n/locales.test.js) làm phẳng khoá của `en` rồi khẳng định
`vi` và `ja` có **đúng cùng** tập khoá. Thêm khoá vào `en.json` mà quên hai file kia là test đỏ, thay vì để
người dùng tiếng Nhật thấy chữ tiếng Anh.

### Lỗi hay gặp (i18n)

| Triệu chứng | Nguyên nhân |
|---|---|
| Thấy `nav.login` thay vì chữ | Sai tên khoá, hoặc đổi `locale` trước khi nạp message |
| Cảnh báo `Not found 'x' key in 'vi' locale` | Thiếu khoá ở `vi.json` (có fallback `en` nên không vỡ) |
| `useI18n` báo "Need to install with app.use" | Component được mount mà chưa cài plugin i18n (test cần `global.plugins: [i18n]`) |
| Đổi ngôn ngữ xong reload lại quay về cũ | Có chỗ khác ghi đè ngôn ngữ lúc mount; chỉ giữ **một** nơi quyết định |
| Hai tab lệch ngôn ngữ | Không lắng nghe `storage` |
| Gọi `useI18n()` trong store báo lỗi | Dùng `t` toàn cục từ `shared/i18n/index.js` |

### Tự kiểm tra và bài tập (i18n)

1. Giải thích vì sao `applyLocale` `await` import trước khi gán `locale`.
2. Vì sao tab nhận sự kiện `storage` gọi `applyLocale(..., { persist: false })`?
3. `resolveLocale('xx')` trả gì khi `localStorage` trống và trình duyệt là `fr-FR`?
4. **Bài tập:** thêm tiếng Hàn `ko`: cần sửa những file nào? Test nào sẽ đỏ trước khi bạn dịch đủ khoá?
5. **Bài tập:** viết hàm `formatDate(date)` trong `shared/utils/format.js` dùng `Intl.DateTimeFormat` với
   `currentLocale()`, kèm test với `vi` và `ja`.

---

## 10.2. WebSocket native và STOMP

### Vì sao cần realtime

HTTP là hỏi-đáp: client hỏi thì server mới trả lời. Muốn biết "có thông báo mới không" bằng HTTP thuần phải
**polling** (hỏi liên tục), vừa tốn vừa trễ. **WebSocket** mở một kết nối TCP hai chiều, giữ lâu dài, để
**server chủ động đẩy** dữ liệu xuống.

### WebSocket thuần (API có sẵn của trình duyệt)

```js
const ws = new WebSocket('wss://example.com/ws') // ws:// = không mã hoá, wss:// = TLS

ws.addEventListener('open', () => ws.send('hello'))
ws.addEventListener('message', (event) => console.log('server nói:', event.data))
ws.addEventListener('close', (event) => console.log('đóng', event.code))
ws.addEventListener('error', () => console.log('lỗi'))
```

Bắt tay: client gửi một request HTTP có `Upgrade: websocket`; server đồng ý (101 Switching Protocols), từ
đó cùng một kết nối truyền **các khung (frame)** hai chiều. Giới hạn khi dùng thuần:

- Chỉ truyền chuỗi/nhị phân: bạn tự quy ước định dạng, tự phân kênh ("đây là thông báo, kia là chat").
- Không có tự kết nối lại, không có heartbeat.
- **API trình duyệt không cho đặt header tuỳ ý** (như `Authorization`) khi mở WebSocket.

### STOMP chạy trên WebSocket

**STOMP** là giao thức nhắn tin văn bản đơn giản, đặt lên trên WebSocket, cho bạn các khái niệm:
`CONNECT` (kèm header), `SUBSCRIBE destination`, `SEND`, `MESSAGE`, `DISCONNECT`. "Destination" như
`/user/queue/notifications` là tên kênh. Backend Spring có sẵn broker STOMP; thư viện phía client là
`@stomp/stompjs`. STOMP giải quyết chính các thiếu sót ở trên: phân kênh, header xác thực (trong khung
`CONNECT`), heartbeat, tự kết nối lại.

### Vì sao bỏ SockJS

SockJS là thư viện dự phòng cho trình duyệt cũ không có WebSocket (nó giả lập bằng long-polling...). Mọi
trình duyệt hiện đại đều có WebSocket nên dự án dùng **WebSocket native** (`brokerURL`), bỏ SockJS và cả
đoạn cấu hình "hack" `global` mà SockJS đòi hỏi. Ít phụ thuộc, ít lớp trung gian, gỡ lỗi dễ hơn.

### Code thật: `wsClient.js`

[`shared/api/wsClient.js`](../../frontend/src/shared/api/wsClient.js):

```js
/** `/ws` (relative, from .env) -> `ws(s)://host/ws`. Native WebSocket needs an absolute URL. */
function brokerUrl() {
  const url = new URL(import.meta.env.VITE_WS_URL || '/ws', window.location.href)
  url.protocol = url.protocol === 'https:' ? 'wss:' : 'ws:'
  return url.toString()
}

export function connectInboxSocket(token, handlers = {}) {
  const { onMessage, onConnected } = handlers
  disconnectInboxSocket()
  if (!token) return

  client = new Client({
    brokerURL: brokerUrl(),
    connectHeaders: {
      Authorization: `Bearer ${token}`,
    },
    reconnectDelay: 5000,
    heartbeatIncoming: 10000,
    heartbeatOutgoing: 10000,
    onConnect: () => {
      client.subscribe('/user/queue/notifications', (message) => {
        if (!message.body) return
        try {
          onMessage?.(JSON.parse(message.body))
        } catch (error) {
          console.error('Failed to parse inbox notification', error)
        }
      })
      onConnected?.()
    },
    onStompError: (frame) => {
      console.error('STOMP error', frame.headers['message'], frame.body)
    },
  })

  client.activate()
}

export function disconnectInboxSocket() {
  if (!client) return
  const current = client
  client = null
  current.deactivate()
}
```

Đọc kỹ:

- `brokerUrl()`: `new URL('/ws', location.href)` biến đường dẫn tương đối thành tuyệt đối, đổi
  `https:` → `wss:`, `http:` → `ws:`. Dùng `/ws` tương đối nên cùng origin: nginx (Docker) hay Vite proxy
  (`ws: true` trong `vite.config.js`) chuyển tiếp.
- Token đi qua `connectHeaders` (khung STOMP `CONNECT`), vì WebSocket thuần không cho đặt header. Backend
  kiểm tra token ở bước này.
- `reconnectDelay: 5000`: mất kết nối thì thử lại sau 5 giây. `heartbeat*`: hai bên "gõ nhẹ" mỗi 10 giây để
  phát hiện kết nối chết.
- `client.activate()` bắt đầu kết nối; `deactivate()` đóng gọn gàng (gửi `DISCONNECT`). Hàm
  `connectInboxSocket` gọi `disconnectInboxSocket()` trước để **không bao giờ có hai kết nối** cùng lúc.
- `JSON.parse` bọc `try/catch`: dữ liệu từ mạng không bao giờ được tin là đúng định dạng.

### Nối với phiên đăng nhập: `useInboxSocket`

```js
watch(
  () => authStore.token,
  (token) => {
    if (!token) {
      disconnectInboxSocket()
      return
    }
    connectInboxSocket(token, {
      onMessage: (payload) => inboxStore.prependFromSocket(payload),
      onConnected: () => inboxStore.fetchUnreadCount().catch(/* ... */),
    })
  },
  { immediate: true }
)
onUnmounted(disconnectInboxSocket)
```

Vì token cố định **lúc kết nối**, khi access token được làm mới (bài 08) thì `watch` thấy `token` đổi và mở
lại kết nối với token mới; logout thì token thành `null` → đóng. Mỗi tin nhắn đến được đẩy vào store
`inbox` (`prependFromSocket`) và store tự chặn trùng theo `id`, rồi giao diện (chuông, số chưa đọc) tự cập
nhật nhờ reactivity — **WebSocket chỉ là kênh đẩy sự kiện vào store**, không phải nơi giữ state.

`onConnected` gọi `fetchUnreadCount()`: tin nhắn có thể đã đến lúc bị mất kết nối, nên sau mỗi lần nối (kể
cả nối lại) ta đồng bộ lại số chưa đọc từ server thay vì tin con số cục bộ.

Composable được gọi **một lần** ở `DefaultLayout.vue`. Layout là _parent route_ nên không bị mount lại
khi chuyển trang — trước đây mỗi trang tự bọc layout nên socket bị ngắt rồi nối lại liên tục và làm mất
thông báo.

### Lỗi hay gặp (WebSocket)

| Triệu chứng | Nguyên nhân |
|---|---|
| Kết nối `101` không thành, đóng ngay | Proxy (nginx) thiếu cấu hình `Upgrade`/`Connection` cho `/ws`; Vite thiếu `ws: true` |
| `Failed to construct 'WebSocket': The URL 'ws' is invalid` | Truyền đường dẫn tương đối `/ws` thay vì URL tuyệt đối |
| Hai thông báo cho một sự kiện | Hai kết nối cùng lúc (quên `deactivate`, hoặc layout bị mount lại) |
| Hết hạn token mà socket vẫn "sống" với quyền cũ | Không nối lại khi token đổi |
| Dev chạy được, production thì không | `ws://` trên trang `https://` bị chặn (mixed content); cần `wss://` |
| Quên dọn khi rời trang | Thiếu `onUnmounted(disconnect)` |

### Tự kiểm tra và bài tập (WebSocket)

1. Vì sao không thể gửi `Authorization` bằng `new WebSocket(...)` thuần, và STOMP giải quyết bằng cách nào?
2. Vì sao `connectInboxSocket` gọi `disconnectInboxSocket()` ở đầu hàm?
3. Điều gì xảy ra với số chưa đọc nếu bỏ `onConnected`?
4. **Bài tập:** mở DevTools → Network → WS → chọn kết nối `/ws`, xem khung `CONNECT`, `SUBSCRIBE`, `MESSAGE`.
   Ghi lại destination.
5. **Bài tập:** viết một "WebSocket giả" bằng lớp tự tạo có `send/close` và dùng nó trong test để kiểm tra
   logic parse JSON lỗi không làm sập handler (gợi ý: tách phần xử lý `message.body` thành hàm riêng).

---

## 10.3. Trình soạn thảo TipTap và bộ lọc HTML phải khớp nhau

### TipTap là gì

**TipTap** là bộ khung (headless) soạn thảo văn bản giàu định dạng, xây trên **ProseMirror**. Nó không có
giao diện sẵn: bạn tự dựng toolbar bằng các lệnh. Các khái niệm:

- **Extension**: một khả năng của editor (đậm, danh sách, tiêu đề, link...).
- **StarterKit**: gói extension phổ biến (bản 3 đã gồm cả Link và Underline).
- **`useEditor`** (tạo editor reactive) và **`EditorContent`** (vẽ vùng soạn thảo) từ `@tiptap/vue-3`.
- Nội dung xuất ra HTML bằng `editor.getHTML()`.

### Mẫu `v-model` cho editor

Component [`RichTextEditor.vue`](../../frontend/src/shared/ui/RichTextEditor.vue):

```js
const editor = useEditor({
  content: props.modelValue || '',
  editable: !props.disabled,
  extensions: createEditorExtensions(props.placeholder),
  editorProps: { attributes: { class: 'tiptap-editor rich-content' } },
  onUpdate: ({ editor: instance }) => {
    const html = instance.isEmpty ? '' : sanitizeHtml(instance.getHTML())
    emit('update:modelValue', html)
  },
})

watch(
  () => props.modelValue,
  (value) => {
    if (!editor.value) return
    const current = editor.value.isEmpty ? '' : editor.value.getHTML()
    if ((value || '') !== current) {
      editor.value.commands.setContent(value || '', { emitUpdate: false })
    }
  }
)
```

Hai chiều dữ liệu và cách tránh vòng lặp:

- **Editor → cha**: `onUpdate` phát `update:modelValue`. HTML đi qua `sanitizeHtml` _ngay khi phát ra_.
- **Cha → editor**: `watch` thấy `modelValue` đổi từ bên ngoài (ví dụ form được reset) thì `setContent`.
  Chỉ làm vậy khi giá trị **khác** nội dung hiện tại, và truyền `{ emitUpdate: false }` để lệnh này không
  kích `onUpdate` nữa — nếu không sẽ có vòng lặp vô tận: editor phát → cha cập nhật → watch → setContent
  → editor phát...
- Editor rỗng trả `<p></p>`, nên code coi `isEmpty` là chuỗi `''` để việc kiểm tra "body trống" ở form dễ.

Dùng như một input thường: `<RichTextEditor v-model="body" :disabled="loading" />`.

### Nguyên tắc: _thứ editor tạo ra phải sống sót qua sanitizer_

Có hai bên cùng quyết định "HTML nào hợp lệ":

- Editor (TipTap): HTML nào **có thể sinh ra**.
- Sanitizer (DOMPurify ở client, jsoup ở server): HTML nào **được giữ lại**.

Nếu editor cho phép chèn `code`/`pre`/`hr` mà sanitizer cắt chúng, người dùng soạn bài có khối code, bấm
đăng, và khi xem lại khối code **biến mất** — lỗi im lặng, rất khó chẩn đoán. Cách phòng: coi sanitizer
là _nguồn sự thật_, và **tắt trong editor** mọi thứ sanitizer không cho phép.
[`editorExtensions.js`](../../frontend/src/shared/ui/editorExtensions.js):

```js
export function createEditorExtensions(placeholder = '') {
  return [
    StarterKit.configure({
      heading: { levels: [2, 3] },
      code: false,
      codeBlock: false,
      horizontalRule: false,
      link: {
        openOnClick: false,
        protocols: ['http', 'https'],
        HTMLAttributes: { rel: 'noopener noreferrer', target: '_blank' },
      },
    }),
    Placeholder.configure({ placeholder }),
  ]
}
```

Danh sách thẻ của sanitizer ở [`utils/html.js`](../../frontend/src/shared/utils/html.js) là
`p, br, strong, em, u, s, a, ul, ol, li, blockquote, h2, h3`; heading chỉ `h2`/`h3` ↔ `levels: [2, 3]`;
link chỉ `http/https`.

Lưu ý thiết kế: **StarterKit 3 đã bao gồm Link và Underline.** Nếu bạn `import Link` và thêm vào mảng
`extensions` lần nữa, TipTap có hai extension cùng tên (cảnh báo, hành vi khó đoán). Cấu hình qua
`StarterKit.configure({ link: ... })`.

### Biến nguyên tắc thành test

[`editorExtensions.test.js`](../../frontend/src/shared/ui/editorExtensions.test.js) dựng một editor thật
(không cần trình duyệt) với một đoạn HTML mẫu có đủ thứ, lấy `getHTML()`, và khẳng định: danh sách thẻ sau
`sanitizeHtml` **bằng** danh sách thẻ trước đó, không có `code|pre|hr`; và `link` chỉ đăng ký một lần.

```js
const tags = (s) => [...s.matchAll(/<\/?([a-z0-9]+)/g)].map((m) => m[1]).sort()
expect(tags(sanitizeHtml(html))).toEqual(tags(html))
```

Sau này ai thêm một nút "code" vào editor mà quên sanitizer sẽ thấy test đỏ ngay.

### Link an toàn

`RichTextEditor.vue` còn kiểm URL do người dùng nhập trước khi gắn:

```js
const isSafeUrl = (url) => {
  try {
    const parsed = new URL(url, window.location.origin)
    return parsed.protocol === 'http:' || parsed.protocol === 'https:'
  } catch {
    return false
  }
}
```

`javascript:alert(1)` không phải `http(s)`, bị từ chối. Đây là lớp phòng thủ **thứ nhất** (UX); lớp
**bắt buộc** là sanitizer (mục 10.4) vì kẻ tấn công có thể gửi HTML thẳng lên API mà không qua editor.

### Tự kiểm tra và bài tập (TipTap)

1. Vì sao `setContent` phải truyền `{ emitUpdate: false }`?
2. Nếu thêm `Image` extension vào editor mà không động tới sanitizer, điều gì xảy ra với ảnh đã đăng?
3. Vì sao không `import Link` riêng mà cấu hình qua `StarterKit.configure`?
4. **Bài tập:** thêm `<code>` inline cho cả editor lẫn sanitizer: sửa `ALLOWED_TAGS`, bỏ `code: false`,
   thêm nút toolbar. Test `editorExtensions.test.js` giúp bạn biết đã làm đủ chưa? (Nhớ cả
   `HtmlSanitizer.java` ở backend.)
5. **Bài tập:** thêm một test: HTML có `<script>` đưa vào `sanitizeHtml` không còn `<script>`.

---

## 10.4. XSS và DOMPurify

### XSS là gì

**XSS (Cross-Site Scripting)**: kẻ tấn công làm cho trang của bạn chạy mã JavaScript **của hắn** trong
trình duyệt nạn nhân, với quyền của nạn nhân (đọc dữ liệu, gọi API thay họ). Diễn biến điển hình trong
diễn đàn: hắn đăng bài chứa `<img src=x onerror="...">`; bài lưu vào DB (_stored XSS_); mọi người mở bài thì
`onerror` chạy.

Vue mặc định **an toàn**: `{{ text }}` luôn được escape thành chữ thường. Nguy hiểm bắt đầu khi bạn dùng
**`v-html`** (chèn HTML thô) — mà diễn đàn có nội dung giàu định dạng nên bắt buộc phải dùng.

### Quy tắc vàng

> Mọi chuỗi HTML đến từ người dùng/server phải đi qua sanitizer **trước khi** vào `v-html`. Và sanitize
> ở **cả hai phía**: client (DOMPurify) cho phần hiển thị, server (jsoup) cho phần lưu trữ.

Client không phải ranh giới tin cậy (mọi thứ ở client có thể bị bỏ qua); server là hàng rào thật, client là
hàng rào thứ hai (phòng khi dữ liệu cũ trong DB chưa sạch).

### DOMPurify hoạt động thế nào

```js
import DOMPurify from 'dompurify'

const dirty =
  '<p>Hi</p><img src=x onerror="alert(1)"><script>alert(2)</script><a href="javascript:alert(3)">x</a>'
DOMPurify.sanitize(dirty, { ALLOWED_TAGS: ['p', 'a'], ALLOWED_ATTR: ['href'] })
// '<p>Hi</p><a>x</a>'
```

Kết quả khi chạy thử: `<img>` (không trong danh sách) bị bỏ, `<script>` bị bỏ, và `href="javascript:..."`
bị **gỡ thuộc tính** nên link còn lại vô hại. Cách tiếp cận là **allowlist** (liệt kê cái được phép), tốt hơn
denylist (liệt kê cái cấm) vì không bao giờ liệt kê đủ cái nguy hiểm.

Cấu hình thật của dự án, [`utils/html.js`](../../frontend/src/shared/utils/html.js):

```js
const PURIFY_CONFIG = {
  ALLOWED_TAGS: ['p', 'br', 'strong', 'em', 'u', 's', 'a', 'ul', 'ol', 'li', 'blockquote', 'h2', 'h3'],
  ALLOWED_ATTR: ['href', 'target', 'rel'],
}

DOMPurify.addHook('afterSanitizeAttributes', (node) => {
  if (node.tagName === 'A' && node.getAttribute('target') === '_blank') {
    node.setAttribute('rel', 'noopener noreferrer')
  }
})

export function sanitizeHtml(html) {
  if (!html) return ''
  return DOMPurify.sanitize(html, PURIFY_CONFIG)
}
```

**Hook `afterSanitizeAttributes`** chạy sau khi thuộc tính đã được lọc. Ở đây ép mọi link `target="_blank"`
phải có `rel="noopener noreferrer"`. Nếu thiếu, trang được mở ra có thể dùng `window.opener` để điều hướng
tab gốc sang trang lừa đảo (_reverse tabnabbing_). Chạy thử hook cho kết quả
`<a href="https://a.b" target="_blank" rel="noopener noreferrer">x</a>`.

### Dùng `v-html` đúng cách

```vue
<!-- eslint-disable-next-line vue/no-v-html -- passed through sanitizeHtml (DOMPurify) -->
<div class="thread-body rich-content" v-html="sanitizedBody"></div>
```

```js
const sanitizedBody = computed(() => sanitizeHtml(currentThread.value?.body || ''))
```

(Trích từ [`ThreadDetailPage.vue`](../../frontend/src/features/threads/pages/ThreadDetailPage.vue); cùng
mẫu ở `CommentItem.vue`.) Quy tắc ESLint `vue/no-v-html` nằm trong cấu hình khuyến nghị và **cố ý** buộc
bạn viết dòng `eslint-disable-next-line` kèm lý do — mỗi chỗ dùng `v-html` đều lộ ra trong code review.
`computed` vừa tránh sanitize lại ở mỗi lần render, vừa là chỗ duy nhất đi qua sanitizer.

### Các lớp phòng thủ khác (đọc thêm)

- **Access token trong memory** (bài 08): XSS khó đánh cắp phiên dài hạn.
- **Cookie HttpOnly** cho refresh token: JS không đọc được.
- **CSP (Content-Security-Policy)**: header chặn script inline/nguồn lạ; là lưới an toàn bổ sung.
- Backend: `HtmlSanitizer` (jsoup Safelist) lọc nội dung trước khi lưu.

### Lỗi hay gặp (XSS)

| Sai lầm | Hậu quả |
|---|---|
| `v-html` với dữ liệu thô | XSS |
| Chỉ sanitize ở client | Gọi API trực tiếp vẫn lưu được HTML độc hại |
| Dùng denylist (cấm `script`) | Quên `onerror`, `svg`, `javascript:`... |
| Cấu hình cho phép `style`, `iframe`, `on*` | Mở lại cửa tấn công |
| Sanitize rồi **sửa chuỗi** tiếp bằng regex | Có thể làm hỏng kết quả đã sạch; sanitize là bước **cuối** |
| `target="_blank"` không `rel` | Reverse tabnabbing |

### Tự kiểm tra và bài tập (XSS)

1. Vì sao `{{ }}` an toàn còn `v-html` thì không?
2. Allowlist khác denylist thế nào? Vì sao allowlist tốt hơn?
3. Hook `afterSanitizeAttributes` sửa lỗi gì? `rel="noopener"` bảo vệ khỏi điều gì?
4. **Bài tập:** viết test cho `sanitizeHtml` với năm payload: `<script>`, `onerror`, `javascript:`, `<iframe>`,
   `<svg onload>`; khẳng định kết quả không chứa chúng.
5. **Bài tập:** `grep -rn "v-html" frontend/src` — mỗi chỗ có đi qua `sanitizeHtml` không? Có dòng
   `eslint-disable` kèm lý do không?

---

## 10.5. Hiệu năng và build (tóm tắt)

- **Lazy route**: mọi trang trong [`routes.js`](../../frontend/src/app/router/routes.js) viết
  `component: () => import('...')`, Vite tách mỗi trang thành chunk tải khi cần (bài 06). Tương tự, locale
  `vi`/`ja` lazy-load như 10.1.
- **`computed` thay vì tính trong template/method** để tránh làm lại việc mỗi lần render.
- **Danh sách dài**: cuộn vô hạn (`useInfiniteScroll`, bài 09) hoặc phân trang (`BasePagination`).
- **`v-once`, `v-memo`, `shallowRef`**: tối ưu có chủ đích sau khi đo, không dùng "cho chắc".
- **Build**: `npm run build` → `dist/` do nginx phục vụ; biến `VITE_*` được nướng vào bundle lúc build
  (xem [bài 13](13-tooling.md)).
- **Gỡ lỗi**: Vue Devtools (component, Pinia, router), tab Network (tab _WS_ cho WebSocket), `console`
  cảnh báo của Vue và vue-i18n (đọc kỹ, chúng thường chỉ thẳng lỗi).

## 10.6. Hướng học tiếp

- Kiểm thử mọi thứ ở bài này: [bài 12](12-testing.md).
- Công cụ (ESLint, Prettier, `.env`, alias): [bài 13](13-tooling.md).
- TypeScript: [bài 14](14-typescript-doc-them.md).

## Tài liệu tham khảo

- vue-i18n — Lazy loading: <https://vue-i18n.intlify.dev/guide/advanced/lazy.html>
- MDN — WebSocket: <https://developer.mozilla.org/en-US/docs/Web/API/WebSockets_API>
- STOMP spec: <https://stomp.github.io/stomp-specification-1.2.html>; `@stomp/stompjs`: <https://stomp-js.github.io/>
- TipTap — Vue 3: <https://tiptap.dev/docs/editor/getting-started/install/vue3>
- DOMPurify: <https://github.com/cure53/DOMPurify>
- OWASP — XSS Prevention Cheat Sheet: <https://cheatsheetseries.owasp.org/cheatsheets/Cross_Site_Scripting_Prevention_Cheat_Sheet.html>

Trước: [09. Composable](09-composables.md) | Sau: [11. Settings, upload, admin](11-settings-upload-admin.md)
