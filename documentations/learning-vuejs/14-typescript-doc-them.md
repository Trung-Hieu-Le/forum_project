# 14. TypeScript cho người muốn học tiếp (đọc thêm, tuỳ chọn)

> **Dự án này dùng JavaScript, không dùng TypeScript** (đó là quyết định có chủ đích: chất lượng giữ bằng
> ESLint, Prettier, Vitest và JSDoc). Bài này **không bắt buộc**: nó dành cho bạn muốn biết TypeScript giải
> quyết điều gì, trông ra sao ở một dự án Vue 3 như dự án này, và cách chuyển dần nếu sau này cần.
>
> Mọi đoạn code ở đây không nằm trong repo; các ví dụ đã được biên dịch thử bằng `tsc`/`vue-tsc` trong Docker
> (ngoại trừ phần nêu rõ).
>
> Cần biết trước: toàn bộ JavaScript ([bài 01](01-javascript-basics.md)), Vue
> `<script setup>` ([bài 05](05-reactivity-composition-api.md)), Pinia ([bài 07](07-pinia-state.md)), axios
> ([bài 08](08-api-axios.md)).

## 14.1. TypeScript là gì, để làm gì

**TypeScript (TS)** là JavaScript cộng thêm **hệ thống kiểu tĩnh**. Bạn mô tả "hình dạng" dữ liệu bằng kiểu;
trình biên dịch kiểm tra **trước khi chạy** và báo lỗi nếu bạn dùng sai. Sau đó kiểu bị xoá, ra JavaScript
thuần — **trình duyệt không biết TS tồn tại**.

Một lỗi quen thuộc trong dự án JS này:

```js
const response = await authService.getCurrentUser()
this.setUser(response.data.data.user) // nếu backend đổi thành data.profile? chỉ biết khi chạy
```

Gõ sai tên field (`user.fulname`), quên một lớp `.data`, truyền `'0'` thay vì `0` cho `page`: JS chỉ phát hiện
khi code chạy đến đó (có thể là trên máy người dùng). TS phát hiện **lúc bạn gõ**.

| | JavaScript | TypeScript |
|---|---|---|
| Phát hiện lỗi kiểu | lúc chạy | lúc biên dịch/trong editor |
| Gợi ý code (autocomplete) | hạn chế | rất mạnh (biết mọi field) |
| Tài liệu sống | cần JSDoc/đọc code | kiểu chính là tài liệu |
| Chi phí | thấp | phải viết/duy trì kiểu, thêm bước kiểm tra |
| Refactor lớn | rủi ro | an toàn hơn nhiều |

Cái giá: đường cong học, thêm cấu hình, và kiểu viết sai/quá phức tạp còn gây phiền hơn lợi. TS **không thay
thế test**: nó chỉ biết về hình dạng dữ liệu, không biết logic đúng hay sai, và không kiểm dữ liệu thật mà
server trả về.

## 14.2. Kiểu cơ bản

```ts
let count: number = 0
const name: string = 'An'
const done: boolean = false
const ids: number[] = [1, 2, 3]
let maybe: string | null = null // union: hoặc string hoặc null

function double(n: number): number {
  return n * 2
}
double('3') // lỗi biên dịch: 'string' không gán được cho 'number'
```

Phần lớn kiểu được **suy luận** (_inference_), bạn không phải viết: `const n = 0` đã là `number`. Chỉ ghi kiểu
ở ranh giới: tham số hàm, giá trị trả về của hàm công khai, dữ liệu từ bên ngoài.

### `interface` / `type`: mô tả hình dạng object

```ts
type Locale = 'en' | 'vi' | 'ja' // chỉ nhận đúng ba chuỗi này

interface User {
  id: number
  username: string
  role: 'USER' | 'MODERATOR' | 'ADMIN'
  avatar?: string // dấu ? = có thể không có (undefined)
  preferredLanguage?: Locale
}

const u: User = { id: 1, username: 'a', role: 'USER' }
const bad: User = { id: 1, username: 'a', role: 'BOSS' } // lỗi: 'BOSS' không thuộc union
u.avatar.length // lỗi (strict): 'u.avatar' có thể là undefined
```

Lưu ý hai tính năng đáng giá nhất với người mới: **union của chuỗi** (`'USER' | 'MODERATOR' | 'ADMIN'`) biến
"giá trị ma thuật" thành thứ trình biên dịch kiểm tra; và **chế độ `strict`** (bật `null`/`undefined` kiểm
tra) bắt cả lỗi "Cannot read properties of undefined" kinh điển.

### Generic: kiểu có tham số

Backend của dự án bọc dữ liệu trong envelope `{ success, message, data }` và phân trang theo `Page`.
Generic `<T>` cho phép mô tả "envelope chứa T" một lần:

```ts
interface ApiResponse<T> {
  success: boolean
  message: string
  data: T
}

interface Page<T> {
  content: T[]
  number: number
  totalPages: number
  totalElements: number
}

// ApiResponse<Page<User>> = envelope chứa một trang người dùng
```

### Type guard: thu hẹp kiểu

```ts
const SUPPORTED_LOCALES = ['en', 'vi', 'ja'] as const

function isLocale(code: string): code is Locale {
  return (SUPPORTED_LOCALES as readonly string[]).includes(code)
}

function setLocale(code: string) {
  if (!isLocale(code)) return
  // Từ đây trình biên dịch biết `code` là Locale
}
```

Đây chính là hàm `isSupportedLocale` của [`shared/i18n/index.js`](../../frontend/src/shared/i18n/index.js),
nhưng ở bản TS thì nó còn **dạy** trình biên dịch về kiểu của `code` sau khi kiểm tra.

## 14.3. TS trong tầng API (axios)

```ts
import axios from 'axios'

export async function fetchUsers(page = 0): Promise<Page<User>> {
  const res = await axios.get<ApiResponse<Page<User>>>('/api/admin/users', { params: { page } })
  return res.data.data // đã biết là Page<User>, autocomplete .content, .totalPages
}
```

`axios.get<T>` khai báo kiểu của `res.data`. Mọi nơi dùng `fetchUsers` sau đó đều biết kết quả.

**Lưu ý quan trọng:** kiểu này là **lời hứa của bạn** với trình biên dịch, không phải sự thật. Nếu server trả
dữ liệu khác, TS không biết — ranh giới giữa mạng và code vẫn cần kiểm tra lúc chạy (với dự án lớn người ta
dùng thư viện schema như Zod để vừa kiểm tra vừa sinh kiểu).

Chuẩn hoá lỗi (so với [`errors.js`](../../frontend/src/shared/api/errors.js)): trong TS, thứ bắt được trong
`catch` là `unknown`, nên phải thu hẹp trước khi dùng:

```ts
export function errorMessage(error: unknown, fallback: string): string {
  if (axios.isAxiosError<{ message?: string }>(error)) {
    return error.response?.data?.message ?? fallback
  }
  return fallback
}
```

Trình biên dịch **buộc** bạn xử lý trường hợp `error` không phải lỗi axios — điều JS dự án đạt được nhờ
`?.`, nhưng TS kiểm tra hộ.

## 14.4. TS trong Vue `<script setup>`

Thêm `lang="ts"`:

```vue
<script setup lang="ts">
import { ref, computed } from 'vue'

const props = defineProps<{ page: number; totalPages: number }>()
const emit = defineEmits<{ prev: []; next: [page: number] }>()

const selected = ref<string | null>(null) // ref có kiểu tường minh
const isLast = computed(() => props.page + 1 >= props.totalPages) // kiểu suy luận: boolean

function goNext() {
  if (!isLast.value) emit('next', props.page + 1) // emit('next', 'x') sẽ báo lỗi
}
</script>
```

So với bản JS ở [`BasePagination.vue`](../../frontend/src/shared/ui/BasePagination.vue):

```js
defineProps({
  page: { type: Number, required: true },
  totalPages: { type: Number, required: true },
})
defineEmits(['prev', 'next'])
```

Với TS, props và emits khai báo **bằng kiểu** (`defineProps<{...}>()`): ngắn hơn, kiểm tra cả lúc dùng
component (`<BasePagination :page="'0'" />` bị báo lỗi). Điều đáng nhớ là kiểm tra này nằm trong **editor và
`vue-tsc`** chứ không phải trong Vite lúc build (xem 14.6).

Composable có kiểu:

```ts
import { ref, type Ref } from 'vue'

export function useToggle(initial = false): { on: Ref<boolean>; toggle: () => void } {
  const on = ref(initial)
  const toggle = () => {
    on.value = !on.value
  }
  return { on, toggle }
}
```

Pinia: store viết theo kiểu **setup store** (`defineStore('id', () => {...})`) được suy luận kiểu rất tốt.
Dự án này dùng _options store_ vì `$reset()` có sẵn (bài 09); nếu chuyển sang setup store bạn phải tự viết
`$reset` (cũng là điều bài 09 đã lưu ý). _(Phần Pinia + TS ở đây là mô tả khái niệm, chưa được biên dịch thử
như các ví dụ khác.)_

## 14.5. Chuyển dần từ JavaScript sang TypeScript

Không cần "đại phẫu". Có ba mức, đi tuần tự:

**Mức 1: JSDoc + `// @ts-check` (vẫn là file `.js`).** Chính dự án đã dùng JSDoc (xem chú thích `@param` trong
[`useInfiniteScroll.js`](../../frontend/src/shared/composables/useInfiniteScroll.js) và
[`wsClient.js`](../../frontend/src/shared/api/wsClient.js)). Thêm `// @ts-check` ở đầu file là editor/`tsc`
bắt đầu kiểm tra kiểu theo JSDoc:

```js
// @ts-check

/**
 * @typedef {'en' | 'vi' | 'ja'} Locale
 * @typedef {{ id: number, username: string, preferredLanguage?: Locale }} User
 */

/**
 * @param {User} user
 * @param {Locale} code
 * @returns {User}
 */
export function withLanguage(user, code) {
  return { ...user, preferredLanguage: code }
}

withLanguage({ id: 1, username: 'an' }, 'fr') // lỗi: 'fr' không thuộc Locale
```

Khi chạy `tsc --noEmit --allowJs --checkJs`, một file `.js` cố ý sai `double('3')` (hàm nhận `number`) báo
`error TS2345: Argument of type 'string' is not assignable to parameter of type 'number'`. Đây là cách ít tốn
kém nhất để nếm TS mà không đổi đuôi file.

**Mức 2: đổi dần sang `.ts`.** Cho phép hai loại file cùng tồn tại (`allowJs: true` trong `tsconfig.json`),
đổi từng file nhỏ, ít phụ thuộc trước: `shared/constants`, `shared/utils`, rồi `api.js`, rồi store.

**Mức 3: `.vue` dùng `lang="ts"`** và bật `vue-tsc` trong CI.

Các bước kỹ thuật để thêm TS vào dự án Vite + Vue này:

1. `npm install -D typescript vue-tsc`
2. Tạo `tsconfig.json` (gồm `strict`, `moduleResolution: "bundler"`, `paths` cho alias `@/*`, `include` các thư
   mục `src`). `vue-tsc` dùng cấu hình này.
3. Thêm script: `"typecheck": "vue-tsc --noEmit"` và chạy trong CI cùng `lint`/`test`.
4. Đổi tên file dần; dùng `import type { ... }` cho import chỉ để lấy kiểu.
5. Cập nhật ESLint nếu cần: `eslint-plugin-vue` cần parser TS cho `<script lang="ts">`, và dự án đang tắt
   `vue/block-lang` — ghi chú đó nhắc rằng đây là chỗ phải xem lại. (Phần cấu hình ESLint này chưa được thử.)

## 14.6. Hiểu đúng "Vite có hỗ trợ TS"

Vite **chuyển** TS sang JS (xoá kiểu) rất nhanh nhưng **không kiểm tra kiểu**. Nghĩa là `npm run build` có thể
thành công dù code có lỗi kiểu. Muốn kiểm tra kiểu phải chạy riêng `tsc --noEmit` / `vue-tsc --noEmit`
(thêm vào CI). Vitest cũng chạy TS mà không kiểm tra kiểu.

## 14.7. Khi nào nên (và chưa nên) chuyển

Nên cân nhắc khi: nhóm đông, dự án sống lâu, nhiều người sửa cùng một phần, hay xảy ra lỗi "sai tên field/sai
kiểu"; hoặc dùng nhiều thư viện có kiểu tốt (Pinia, Vue Router, axios).

Chưa cần khi: dự án nhỏ/thử nghiệm, nhóm đang học nền tảng (Vue, async, Pinia) — học TS cùng lúc dễ làm
nản. Dự án này giữ JS chính vì lý do đó, cộng với ESLint/Prettier/Vitest/JSDoc đã giữ được chất lượng ở mức cần
thiết.

## 14.8. Lỗi hay gặp khi mới học TS

| Triệu chứng | Nguyên nhân / cách xử lý |
|---|---|
| Dùng `any` khắp nơi cho yên | Mất toàn bộ lợi ích; dùng `unknown` rồi thu hẹp |
| Ép kiểu `as User` để "hết đỏ" | Che giấu lỗi; chỉ ép khi bạn chắc hơn trình biên dịch |
| `Object is possibly 'undefined'` | Đúng là có thể `undefined`; kiểm tra (`if`, `?.`, `??`) |
| `catch (e)` mà `e.message` đỏ | `e` là `unknown`; kiểm `e instanceof Error` hoặc `axios.isAxiosError` |
| Build qua mà vẫn lỗi kiểu | Vite không kiểm kiểu; chạy `vue-tsc --noEmit` |
| Import kiểu làm bundle phình | Dùng `import type` |
| Tin kiểu của dữ liệu server | Kiểu chỉ là lời hứa; kiểm tra lúc chạy ở biên (schema) |

## 14.9. Tự kiểm tra

1. Kiểu bị xoá sau khi biên dịch — vậy TS bảo vệ bạn ở giai đoạn nào, và không bảo vệ ở giai đoạn nào?
2. `string | null` khác `string` ở điểm nào khi bật `strict`?
3. Vì sao `axios.get<ApiResponse<Page<User>>>` là "lời hứa" chứ không phải bảo đảm?
4. `vite build` có kiểm tra kiểu không? Lệnh nào kiểm tra?
5. `// @ts-check` + JSDoc đem lại gì mà không cần đổi đuôi `.ts`?

## 14.10. Bài tập (làm trên bản sao, không sửa dự án)

1. Tạo thư mục thử, `npm init`, cài `typescript`, chép các định nghĩa `ApiResponse`, `Page`, `User` ở trên vào
   `types.ts`; viết `fetchUsers` và cố ý gõ sai một field để xem lỗi.
2. Thêm `// @ts-check` và JSDoc (`@param`, `@returns`, `@typedef`) cho một file `shared/utils/*.js` của dự án
   (trên bản sao); chạy `npx tsc --noEmit --allowJs --checkJs <file>` và sửa các lỗi kiểu thật sự phát hiện
   được.
3. Viết lại `BasePagination.vue` bằng `lang="ts"` với `defineProps<...>()`, `defineEmits<...>()`; kiểm bằng
   `vue-tsc --noEmit`.
4. Viết kiểu `Thread` dựa trên một phản hồi thật (xem tab Network của DevTools) và dùng nó cho một hàm
   `formatThread(thread: Thread)`.
5. **Thử thách:** viết `ApiError` (class) với `status` và `fieldErrors: Record<string, string>`, và hàm
   `toApiError(error: unknown): ApiError` thay cho cặp `errorMessage`/`fieldErrors` — ưu và nhược so với bản JS?

## 14.11. Liên hệ dự án

- Dự án giữ JavaScript; điểm gần nhất với TS là JSDoc ở
  [`useInfiniteScroll.js`](../../frontend/src/shared/composables/useInfiniteScroll.js) và
  [`wsClient.js`](../../frontend/src/shared/api/wsClient.js).
- Các "hình dạng dữ liệu" nên được mô tả kiểu: envelope `ApiResponse` (xem
  [`features/auth/store.js`](../../frontend/src/features/auth/store.js): `response.data.data`), `Page` (xem
  [`features/admin/store.js`](../../frontend/src/features/admin/store.js)), `User` có các getter `isAdmin`,
  `isStaff`.
- Lint và test đã có ([bài 13](13-tooling.md), [bài 12](12-testing.md)) vẫn cần dù có TS.

## Tài liệu tham khảo

- TypeScript Handbook: <https://www.typescriptlang.org/docs/handbook/intro.html>
- TypeScript — Type checking JavaScript files (`checkJs`, JSDoc): <https://www.typescriptlang.org/docs/handbook/intro-to-js-ts.html>
- Vue — TypeScript with Composition API: <https://vuejs.org/guide/typescript/composition-api.html>
- Vue — Overview (TS tooling, `vue-tsc`): <https://vuejs.org/guide/typescript/overview.html>
- Pinia — TS: <https://pinia.vuejs.org/cookbook/>

Trước: [13. Tooling](13-tooling.md) | Về: [README](README.md)
