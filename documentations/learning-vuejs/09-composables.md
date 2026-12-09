# 09. Composable: `useLocale`, `useSessionReset` và cách tái sử dụng logic

> Sau bài này bạn sẽ: (1) biết composable là gì và khi nào nên viết, (2) tự viết và **test** được
> composable có state, có vòng đời, có timer, (3) phân biệt state "mỗi lần gọi một bản" với state "dùng
> chung toàn app", (4) đọc hiểu `useLocale`, `useSessionReset`, `useNotification`, `useInfiniteScroll`
> của dự án.
>
> Cần biết trước: `ref`, `computed`, `watch`, vòng đời (`onMounted`...) ở
> [bài 05](05-reactivity-composition-api.md) và Pinia ở [bài 07](07-pinia-state.md).

## 9.1. Composable là gì

**Composable** là một hàm JavaScript dùng API reactivity của Vue (`ref`, `computed`, `watch`, `onMounted`...)
để đóng gói một phần logic **có trạng thái** và trả về những gì component cần. Quy ước đặt tên: bắt đầu
bằng `use` (`useLocale`, `useToggle`).

Phân biệt với những thứ dễ nhầm:

| Thứ | Có state reactive? | Dùng khi |
|---|---|---|
| Hàm tiện ích (`utils/format.js`) | không | tính toán thuần: định dạng ngày, kiểm tra chuỗi |
| **Composable** | có (ref/computed/watch...) | logic có state hoặc vòng đời, dùng ở nhiều component |
| Store Pinia | có, **toàn cục** | dữ liệu thuộc về ứng dụng (user, danh sách thread...) |
| Component | có, kèm giao diện | khi cần cả template |
| Mixin (Vue 2) | có | **không dùng nữa**; composable thay thế (nguồn của biến rõ ràng, không đụng tên) |

Quy tắc chọn nhanh: _có giao diện_ → component; _dữ liệu của cả app, nhiều trang cùng xem_ → store;
_cách làm một việc có state/vòng đời_ → composable; _chỉ tính toán_ → hàm thường.

## 9.2. Composable nhỏ nhất

```js
// useToggle.js
import { ref } from 'vue'

export function useToggle(initial = false) {
  const on = ref(initial)
  const toggle = () => {
    on.value = !on.value
  }
  return { on, toggle }
}
```

Dùng trong `<script setup>`:

```vue
<script setup>
import { useToggle } from '@/shared/composables/useToggle.js'

const { on: showMenu, toggle: toggleMenu } = useToggle()
</script>

<template>
  <button type="button" @click="toggleMenu">Menu</button>
  <ul v-if="showMenu">...</ul>
</template>
```

Mỗi lần gọi `useToggle()` tạo ra **một `ref` mới**, nên hai component dùng nó không ảnh hưởng nhau. Đổi
tên khi destructure (`on: showMenu`) giúp tránh trùng tên khi dùng nhiều composable.

Test không cần component, vì hàm này không dùng vòng đời:

```js
import { expect, it } from 'vitest'
import { useToggle } from './useToggle.js'

it('đảo trạng thái', () => {
  const { on, toggle } = useToggle()
  expect(on.value).toBe(false)
  toggle()
  expect(on.value).toBe(true)
})
```

## 9.3. Composable có vòng đời: dọn dẹp là bắt buộc

Composable có thể gọi `onMounted`, `onBeforeUnmount`... Vue gắn chúng vào **component đang chạy
`setup`**, nên composable phải được gọi **đồng bộ ở top-level của `setup`** (không phải trong `setTimeout`,
trong `if` bất kỳ hay sau một `await`).

Ví dụ: đồng bộ một giá trị với `localStorage` và lắng nghe thay đổi từ tab khác.

```js
// useLocalStorage.js
import { ref, watch, onMounted, onBeforeUnmount } from 'vue'

export function useLocalStorage(key, initial) {
  const raw = localStorage.getItem(key)
  const state = ref(raw === null ? initial : JSON.parse(raw))

  watch(state, (value) => localStorage.setItem(key, JSON.stringify(value)), { deep: true })

  // Sự kiện `storage` chỉ bắn ở các tab KHÁC, không bắn ở tab vừa ghi.
  const onStorage = (event) => {
    if (event.key === key && event.newValue !== null) state.value = JSON.parse(event.newValue)
  }
  onMounted(() => window.addEventListener('storage', onStorage))
  onBeforeUnmount(() => window.removeEventListener('storage', onStorage))

  return state
}
```

Ba điểm: (1) khôi phục từ storage ngay lúc khởi tạo; (2) `watch` ghi ngược; (3) **mỗi thứ đăng ký phải có
chỗ huỷ** (`addEventListener` ↔ `removeEventListener`). Quên huỷ là nguồn rò rỉ bộ nhớ và handler "ma" chạy
sau khi component đã biến mất. Cùng ý tưởng `storage` event này được dự án dùng để đồng bộ ngôn ngữ giữa
các tab (bài 10).

### Test composable có vòng đời: `withSetup`

`onMounted` chỉ hoạt động khi có component. Mẹo chuẩn: dựng một app tạm.

```js
// withSetup.js
import { createApp } from 'vue'

export function withSetup(composable) {
  let result
  const app = createApp({
    setup() {
      result = composable()
      return () => null
    },
  })
  app.mount(document.createElement('div'))
  return { result, unmount: () => app.unmount() }
}
```

```js
import { nextTick } from 'vue'

it('ghi xuống localStorage và nhận thay đổi từ tab khác', async () => {
  const { result: theme, unmount } = withSetup(() => useLocalStorage('theme', 'light'))
  theme.value = 'dark'
  await nextTick() // watch chạy sau khi DOM/queue được flush
  expect(localStorage.getItem('theme')).toBe('"dark"')

  window.dispatchEvent(new StorageEvent('storage', { key: 'theme', newValue: '"blue"' }))
  expect(theme.value).toBe('blue')
  unmount()
})
```

### Ví dụ có timer: debounce

```js
// useDebouncedValue.js
import { ref, watch, onBeforeUnmount } from 'vue'

export function useDebouncedValue(source, delay = 300) {
  const debounced = ref(source.value)
  let timer = null
  watch(source, (value) => {
    clearTimeout(timer)
    timer = setTimeout(() => {
      debounced.value = value
    }, delay)
  })
  onBeforeUnmount(() => clearTimeout(timer))
  return debounced
}
```

Test dùng **fake timers** của Vitest, không phải ngồi chờ 300 ms thật:

```js
import { vi, beforeEach, afterEach } from 'vitest'
import { ref, nextTick } from 'vue'

beforeEach(() => vi.useFakeTimers())
afterEach(() => vi.useRealTimers())

it('chỉ cập nhật sau khi hết delay', async () => {
  const source = ref('a')
  const { result: debounced } = withSetup(() => useDebouncedValue(source, 300))
  source.value = 'ab'
  await nextTick()
  source.value = 'abc'
  await nextTick()
  vi.advanceTimersByTime(299)
  expect(debounced.value).toBe('a')
  vi.advanceTimersByTime(1)
  expect(debounced.value).toBe('abc')
})
```

## 9.4. State dùng chung: khai báo ở đâu quyết định phạm vi

So sánh hai cách đặt `ref`:

```js
// (A) Trong hàm: mỗi lần gọi một bản riêng
export function useCounter() {
  const n = ref(0)
  return { n }
}

// (B) Ngoài hàm (module scope): mọi nơi gọi dùng CHUNG một bản
const n = ref(0)
export function useSharedCounter() {
  return { n }
}
```

Module chỉ được nạp một lần, nên biến ở module scope là **singleton**. Dự án dùng cách (B) cho hệ thống
toast, [`useNotification.js`](../../frontend/src/shared/composables/useNotification.js):

```js
const notifications = ref([])
let idCounter = 0

export function useNotification() {
  const show = (message, type = 'INFO', duration = null) => {
    const id = ++idCounter
    // ...
    notifications.value.push({ id, message, type: type.toUpperCase(), timestamp: Date.now() })
    const timeout = duration || defaultDuration[type.toUpperCase()] || 3000
    setTimeout(() => remove(id), timeout)
    return id
  }
  // success / error / warning / info / remove / clear ...
  const remove = (id) => {
    notifications.value = notifications.value.filter((n) => n.id !== id)
  }
  return { notifications, show, success, error, warning, info, remove, clear }
}
```

Nhờ vậy `useNotification().error('...')` gọi ở **bất kỳ** component hay store nào cũng đẩy vào cùng một
danh sách, và [`AppToaster.vue`](../../frontend/src/shared/ui/AppToaster.vue) (đặt một lần ở `App.vue`) hiển
thị danh sách đó. Hai chi tiết đáng học:

- Xoá theo **`id`** chứ không theo chỉ số mảng: giữa lúc chờ timeout, mảng có thể đã đổi, chỉ số sẽ trỏ nhầm
  thông báo khác.
- Tạo mảng mới bằng `filter` (gán lại `.value`) thay vì `splice` tại chỗ: cả hai đều reactive, nhưng gán lại
  dễ suy luận hơn.

(Kế hoạch refactor gọi nó là `useToast`; tên thật trong code là `useNotification`. Đừng nhầm với
"inbox notification" của feature `notifications` — đó là thông báo lưu ở server.)

Khi nào dùng composable module-scope, khi nào dùng Pinia? Nếu cần devtools, `$reset`, `$patch`, hay dữ liệu
cần bị xoá khi logout → Pinia. Toast là UI tạm thời, không thuộc về người dùng nào → composable là đủ.

## 9.5. `useInfiniteScroll`: tham số là ref, trả về ref để gắn vào template

[`useInfiniteScroll.js`](../../frontend/src/shared/composables/useInfiniteScroll.js):

```js
export function useInfiniteScroll(onLoadMore, canLoadMore, isLoading) {
  const sentinel = ref(null)
  let observer = null

  const observe = () => {
    if (!sentinel.value) return
    observer?.disconnect()
    observer = new IntersectionObserver(
      (entries) => {
        if (entries[0]?.isIntersecting && canLoadMore.value && !isLoading.value) {
          onLoadMore()
        }
      },
      { rootMargin: '120px' }
    )
    observer.observe(sentinel.value)
  }

  onMounted(() => observe())
  watch(sentinel, () => observe())
  onBeforeUnmount(() => {
    observer?.disconnect()
  })

  return { sentinel }
}
```

Cách dùng: đặt `<div ref="sentinel" />` ở cuối danh sách; khi phần tử này lọt vào khung nhìn (cộng thêm 120
px lề), gọi `onLoadMore`. Các điểm đáng học:

- `canLoadMore` và `isLoading` là **ref** (không phải giá trị), để mỗi lần observer chạy đều đọc giá trị
  **mới nhất**. Truyền `true`/`false` trần thì bạn đã "chụp ảnh" giá trị lúc gọi.
- Tên `sentinel` (phần tử canh gác) trong composable khớp với `ref="sentinel"` trong template của component
  gọi — đó là cơ chế template ref cổ điển. Vue 3.5 còn có `useTemplateRef()` (xem bài 05).
- `observer?.disconnect()` ở cả `observe` (trước khi tạo observer mới) và `onBeforeUnmount`.
- Trình duyệt thật có `IntersectionObserver`, còn môi trường test (jsdom) thì không. Vì vậy
  [`mount-smoke.test.js`](../../frontend/src/app/mount-smoke.test.js) dùng `vi.stubGlobal` để thay bằng một
  lớp giả (bài 12).

## 9.6. `useLocale`: một cửa duy nhất để đổi ngôn ngữ

### Vì sao tồn tại

Trước đây ngôn ngữ nằm ở bốn nơi (`localStorage`, `user.preferredLanguage`, locale của vue-i18n, DB) và
nhiều component tự "đồng bộ" trong `onMounted`, nên đổi ngôn ngữ xong lại bị kéo ngược về giá trị cũ. Bài
học tổng quát: **một sự thật phải có một nơi sở hữu**, mọi thay đổi đi qua đúng một hàm.

Code thật, [`useLocale.js`](../../frontend/src/shared/composables/useLocale.js):

```js
export function useLocale() {
  const authStore = useAuthStore()
  const settingStore = useSettingStore()
  const toast = useNotification()

  const setLocale = async (code) => {
    if (!isSupportedLocale(code) || code === currentLocale()) return
    const previous = currentLocale()
    await applyLocale(code)
    if (!authStore.isAuthenticated) return
    try {
      await settingStore.updateSettings({ preferredLanguage: code })
      authStore.user = { ...authStore.user, preferredLanguage: code }
    } catch (error) {
      await applyLocale(previous)
      toast.error(errorMessage(error, t('settings.languageFailed')))
    }
  }

  return { locale: computed(() => currentLocale()), supported: SUPPORTED_LOCALES, setLocale }
}
```

### Đọc từng bước (mẫu "optimistic update")

1. **Validate**: mã không hỗ trợ, hoặc trùng ngôn ngữ hiện tại → bỏ qua.
2. Nhớ `previous` để còn quay lại.
3. **Cập nhật giao diện ngay** (`applyLocale` đổi i18n, `<html lang>`, `localStorage`). Người dùng thấy kết
   quả tức thì, không chờ mạng. Đó là _optimistic_: giả định server sẽ thành công.
4. Nếu chưa đăng nhập thì xong (chỉ lưu trình duyệt).
5. Đã đăng nhập: lưu lên server qua store `setting`, rồi cập nhật `authStore.user` bằng **object mới** (spread).
6. Server lỗi → **rollback** về `previous` và báo toast. Giao diện không bao giờ lệch với dữ liệu thật.

`locale: computed(() => currentLocale())` hoạt động vì `currentLocale()` đọc `i18n.global.locale.value`, một
`ref`, nên `computed` theo dõi được. Component dùng nó như
[`LanguageSelector.vue`](../../frontend/src/features/settings/components/LanguageSelector.vue):

```js
const { locale: currentLanguage, setLocale } = useLocale()

const selectLanguage = async (code) => {
  showMenu.value = false
  await setLocale(code)
}
```

Phần "chọn ngôn ngữ lúc khởi động" (tài khoản → localStorage → trình duyệt → `en`) không nằm trong
composable mà ở `resolveLocale` — xem [bài 10](10-advanced-topics.md).

> Một ghi chú trung thực: docstring của `useLocale` nói đây là cách duy nhất UI đổi ngôn ngữ, nhưng
> `PreferencesPage` (trang lưu cả form tuỳ chọn) tự gọi `applyLocale` sau khi lưu server. Hai đường đều
> tới cùng `applyLocale`, nhưng nếu muốn đúng nguyên tắc "một cửa" thì có thể tách một hàm chung. Đây là
> bài tập 4 bên dưới.

## 9.7. `useSessionReset`: xoá sạch dữ liệu của người dùng cũ

### Vấn đề

Alice đăng xuất, Bob đăng nhập **trên cùng tab**. SPA không tải lại trang nên các store Pinia vẫn giữ
nguyên: thread của Alice, thông báo chưa đọc của Alice, dữ liệu admin... Bob nhìn thấy chúng trong giây
lát (hoặc lâu hơn). Đó là **rò rỉ dữ liệu giữa người dùng**, một lỗi bảo mật thực sự, không chỉ là lỗi
giao diện. (Dự án có hẳn một test E2E cho kịch bản này, xem bài 12.)

Làm thế nào để "reset mọi store" mà không phải nhớ liệt kê từng store ở nơi logout (thêm store mới là quên)?

### Giải pháp: store tự đăng ký vào một registry

[`useSessionReset.js`](../../frontend/src/shared/composables/useSessionReset.js):

```js
const stores = new Set()

/** Pinia plugin: `pinia.use(sessionResetPlugin)`. */
export function sessionResetPlugin({ store }) {
  stores.add(store)
}

/** Reset every registered store except those whose `$id` is listed in `except`. */
export function resetAllStores({ except = [] } = {}) {
  for (const store of stores) {
    if (except.includes(store.$id)) continue
    store.$reset()
    store.onSessionReset?.()
  }
}
```

Nối vào Pinia một lần, ở [`plugins/pinia.js`](../../frontend/src/app/plugins/pinia.js):

```js
export function createAppPinia() {
  const pinia = createPinia()
  pinia.use(sessionResetPlugin)
  return pinia
}
```

**Plugin Pinia** là hàm chạy **mỗi khi một store được tạo** và nhận `{ store }`. Ở đây nó chỉ nhớ store vào
`Set`. Nhờ đó mọi store, kể cả store mới viết sau này, tự động được reset khi logout.

Chi tiết quan trọng:

- **`$reset()` chỉ có sẵn với _options store_** (`defineStore('id', { state, getters, actions })`) — nó
  gọi lại hàm `state()` để lấy trạng thái ban đầu. Với _setup store_ (`defineStore('id', () => {...})`)
  Pinia không tự có `$reset` và sẽ báo lỗi; bạn phải tự viết `$reset`. Dự án dùng toàn options store nên
  gọi chung được.
- **`onSessionReset()`** là hook tuỳ chọn cho thứ `$reset` không với tới (ví dụ biến đếm request ở module
  scope dùng để bỏ qua phản hồi đến muộn).
- **`except`**: store `auth` tự reset mình riêng nên loại mình ra:

  ```js
  clearSession() {
    accessToken.value = null
    this.user = null
    resetAllStores({ except: [this.$id] })
  },
  ```

  ([`auth/store.js`](../../frontend/src/features/auth/store.js). `clearSession` được gọi từ `logout`, từ
  `hydrate` thất bại và từ hook `lost` khi refresh token hết hạn — mọi đường mất phiên đều dọn sạch.)
- `useSessionReset()` trả `{ resetAllStores }` để component/composable khác gọi theo kiểu composable.
- Hàm `clearRegisteredStores()` chỉ để test: mỗi test dùng một Pinia mới nên phải xoá registry cũ.

Test thật,
[`useSessionReset.test.js`](../../frontend/src/shared/composables/useSessionReset.test.js), có một dòng
đáng chú ý:

```js
createApp({}).use(pinia) // plugins only run once Pinia is installed in an app
```

Plugin Pinia chỉ chạy sau khi Pinia được cài vào một app, nên test phải dựng app tạm (giống `withSetup`).

## 9.8. `useInboxSocket`: composable "đồng bộ với phiên"

[`useInboxSocket.js`](../../frontend/src/features/notifications/useInboxSocket.js) gọi một lần ở layout
đã đăng nhập: theo dõi `authStore.token` bằng `watch(..., { immediate: true })`; có token thì mở WebSocket,
mất token thì đóng, token đổi (vừa refresh) thì mở lại; `onUnmounted` đóng kết nối. Chi tiết WebSocket ở
[bài 10](10-advanced-topics.md). Điểm cần học ở đây là **dạng** composable: nó không trả gì cả, chỉ tồn
tại để gắn một hiệu ứng phụ vào vòng đời component, và dọn dẹp khi component biến mất.

## 9.9. Quy tắc viết composable

1. Tên `useXxx`, một file một composable, đặt ở `shared/composables/` (dùng chung) hoặc cạnh feature.
2. Gọi ở top-level của `setup` (trừ khi biết rõ mình đang làm gì).
3. Nhận **ref/getter** nếu cần theo dõi giá trị thay đổi theo thời gian; `toValue()` (Vue 3.3+) giúp chấp
   nhận cả giá trị lẫn ref.
4. Trả về object các ref/hàm để destructure; trả ref chứ không trả `.value`.
5. Mọi side effect (listener, timer, observer, socket) phải có bước huỷ.
6. Đừng giấu việc gọi API trong composable chung: dữ liệu từ server đi qua **store** (bài 07, 08).
7. Viết test; composable không có UI nên là thứ dễ test nhất.

## 9.10. Lỗi hay gặp

| Triệu chứng | Nguyên nhân |
|---|---|
| Cảnh báo "onMounted is called when there is no active component instance" | Gọi composable ngoài `setup` (trong callback, sau `await`) |
| Handler vẫn chạy sau khi rời trang | Quên `removeEventListener`/`clearTimeout`/`disconnect` |
| Hai component thấy hai state khác nhau | Khai báo `ref` trong hàm trong khi cần dùng chung |
| Hai nơi bị "dính" nhau ngoài ý muốn | Khai báo `ref` ở module scope trong khi cần riêng |
| Giá trị truyền vào composable không bao giờ cập nhật | Truyền `.value` thay vì truyền ref |
| `store.$reset is not a function`/lỗi "does not implement $reset()" | Store viết bằng setup syntax mà không tự định nghĩa `$reset` |
| Reset store xong, dữ liệu cũ vẫn hiện | Dữ liệu nằm ở biến module/`ref` ngoài store; cần `onSessionReset` hoặc đưa vào store |
| Test: `useXxx` không phản ứng, plugin không chạy | Chưa `app.use(pinia)`; composable cần vòng đời mà không bọc `withSetup` |

## 9.11. Tự kiểm tra

1. Khác nhau giữa composable, hàm tiện ích và store? Cho một ví dụ trong dự án cho từng loại.
2. Vì sao `useNotification` đặt `notifications` ngoài hàm? Hậu quả nếu đặt trong hàm?
3. Trong `setLocale`, vì sao phải lưu `previous` trước khi `await applyLocale(code)`?
4. Vì sao sự kiện `storage` không bắn ở tab vừa ghi? Hệ quả với code `useLocalStorage`?
5. Vì sao dùng plugin Pinia để thu thập store thay vì liệt kê store trong hàm logout?
6. `except: [this.$id]` trong `clearSession` để làm gì?
7. Tại sao `useInfiniteScroll` nhận `canLoadMore` là ref chứ không phải boolean?

## 9.12. Bài tập

1. Tạo `shared/composables/useToggle.js` như 9.2 và test nó. Dùng nó trong `LanguageSelector.vue` thay
   cho `showMenu` thủ công (chú ý `handleClickOutside`).
2. Viết `useOnlineStatus()` trả `online` (ref boolean) bằng sự kiện `online`/`offline` của `window`, có dọn
   dẹp; test bằng `withSetup` và `window.dispatchEvent(new Event('offline'))`.
3. Viết test cho `resetAllStores`: store A có `onSessionReset`, store B thuộc `except` — mô phỏng lại
   `useSessionReset.test.js` bằng lời của bạn, không nhìn file.
4. **Tái cấu trúc.** `PreferencesPage` gọi `applyLocale` trực tiếp. Hãy đề xuất cách để cả trang này và
   `useLocale` dùng chung một hàm (ví dụ `saveAndApplyLocale`), rồi nêu rủi ro (hành vi rollback khác nhau?).
5. **Thử thách.** Thêm vào `useDebouncedValue` tuỳ chọn `immediate`, và hỗ trợ `source` là getter
   `() => props.q` (gợi ý: `toValue` từ `vue`).

## 9.13. Liên hệ dự án

| Composable | Dùng ở đâu |
|---|---|
| [`useLocale`](../../frontend/src/shared/composables/useLocale.js) | `LanguageSelector.vue` |
| [`useSessionReset`](../../frontend/src/shared/composables/useSessionReset.js) | plugin trong `app/plugins/pinia.js`; `clearSession()` của `auth/store.js` |
| [`useNotification`](../../frontend/src/shared/composables/useNotification.js) | các page/store báo thành công/lỗi; `AppToaster.vue` hiển thị |
| [`useInfiniteScroll`](../../frontend/src/shared/composables/useInfiniteScroll.js) | `ThreadFeed.vue`, `CommentList.vue` |
| [`useInboxSocket`](../../frontend/src/features/notifications/useInboxSocket.js) | `DefaultLayout.vue` (layout đã đăng nhập) |

## Tài liệu tham khảo

- Vue — Composables: <https://vuejs.org/guide/reusability/composables.html>
- Vue — Lifecycle Hooks: <https://vuejs.org/guide/essentials/lifecycle.html>
- Pinia — Plugins và State (`$reset`): <https://pinia.vuejs.org/core-concepts/plugins.html>
- MDN — `storage` event: <https://developer.mozilla.org/en-US/docs/Web/API/Window/storage_event>
- MDN — IntersectionObserver: <https://developer.mozilla.org/en-US/docs/Web/API/Intersection_Observer_API>

Trước: [08. Gọi API với axios](08-api-axios.md) | Sau: [10. Chủ đề nâng cao](10-advanced-topics.md)
