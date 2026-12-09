# 04. Component và Single File Component

> Mục tiêu: viết được một component hoàn chỉnh (props, emit, slot, v-model), đặt tên đúng quy ước,
> và biết **đặt file ở đâu** trong cấu trúc `features/` của dự án.
>
> File dự án để đối chiếu: [`ThreadCard.vue`](../../frontend/src/features/threads/components/ThreadCard.vue),
> [`BasePagination.vue`](../../frontend/src/shared/ui/BasePagination.vue),
> [`RichTextEditor.vue`](../../frontend/src/shared/ui/RichTextEditor.vue).
>
> Tài liệu gốc: [Components Basics](https://vuejs.org/guide/essentials/component-basics.html),
> [Props](https://vuejs.org/guide/components/props.html), [Events](https://vuejs.org/guide/components/events.html),
> [Style Guide](https://vuejs.org/style-guide/).

## 4.1. Component là gì, và vì sao chia component

### Khái niệm

Component là một **mảnh giao diện có tên, có dữ liệu đầu vào (props), có sự kiện đầu ra (emit)**,
dùng như một thẻ HTML tự đặt: `<ThreadCard :thread="thread" />`.

### Vì sao

- **Tái sử dụng**: `ThreadCard` dùng ở trang chủ, danh sách thread, mà chỉ viết một lần.
- **Dễ hiểu**: file 100 dòng làm một việc dễ đọc hơn file 1000 dòng làm tất cả.
- **Dễ sửa, dễ test**: component nhận props và phát sự kiện thì test chỉ cần "đưa vào gì, ra gì" (bài 12).

Chia khi một mảnh giao diện **lặp lại**, hoặc **có trách nhiệm riêng** (một hộp thoại, một dòng
bình luận). Đừng chia chỉ vì template dài: một template dài nhưng chỉ dùng một chỗ, không có logic
riêng, để nguyên vẫn tốt.

## 4.2. Cấu trúc file `.vue`

Single File Component (SFC) gồm ba khối:

```vue
<template>
  <!-- giao diện -->
</template>

<script setup>
  // logic
</script>

<style scoped>
  /* kiểu dáng, chỉ áp dụng cho component này */
</style>
```

Dự án đặt theo thứ tự **template, script, style**, và mọi file đều như vậy (thứ tự không ép buộc, nhưng
nhất quán là quan trọng).

### `scoped` làm gì

Trình biên dịch SFC (`@vue/compiler-sfc`, chạy qua `@vitejs/plugin-vue` trong Vite) gắn một thuộc tính
duy nhất vào mỗi phần tử của component và thêm nó vào selector:

```css
.thread-card { }                        /* bạn viết */
.thread-card[data-v-7a3b2c] { }         /* thực tế sinh ra */
```

Nên `.btn` trong `ThreadCard.vue` không ảnh hưởng `.btn` ở component khác. Gần như mọi component nên
`scoped`. Ngoại lệ là `App.vue` (CSS reset toàn cục) và [`assets/styles/base.css`](../../frontend/src/assets/styles/base.css)
(import trong `main.js`).

Lưu ý: gốc của component con **chịu cả CSS scoped của cha** (để cha chỉnh được khung ngoài của con),
nhưng phần tử bên trong con thì không.

## 4.3. `<script setup>`

### Khái niệm

`<script setup>` là cú pháp biên dịch (compile-time sugar) cho Composition API. Mọi thứ khai báo ở cấp
cao nhất (biến, hàm, import) **tự động dùng được trong template**:

```vue
<script setup>
import { computed } from 'vue'
import ThreadCard from '@/features/threads/components/ThreadCard.vue'   // dùng được ngay: <ThreadCard />

const props = defineProps({ thread: { type: Object, required: true } })
const emit = defineEmits(['edit', 'delete'])

const isHidden = computed(() => props.thread.visibility === 'PRIVATE')
</script>
```

So với cách viết cũ (`export default { components, props, emits, setup() { ...; return {...} } }`):

| | `<script setup>` | `export default { setup() }` |
|---|---|---|
| Phải `return` để template dùng | không | **có** (quên là lỗi rất hay gặp) |
| Phải khai báo `components: {}` | không, import là đủ | có |
| Số dòng | ít hơn | nhiều hơn |
| Hiệu năng build | tốt hơn (template và script biên dịch cùng nhau) | |

Vue khuyến nghị `<script setup>` cho code mới. **Dự án dùng nó cho 100% component.** Đừng trộn hai
kiểu trong cùng một file.

### Macro biên dịch

`defineProps`, `defineEmits`, `defineModel`, `defineExpose` **không cần import**: chúng là macro,
trình biên dịch xử lý chúng lúc build và chỉ dùng được trong `<script setup>`. Tham số của chúng được
"nhấc" ra ngoài hàm `setup`, nên **không** tham chiếu được biến khai báo bên trong `<script setup>`
(import thì được).

## 4.4. Props: dữ liệu từ cha xuống con

### Khái niệm và ví dụ

```vue
<!-- ThreadCard.vue (script) -->
<script setup>
const props = defineProps({
  thread: {
    type: Object,
    required: true,
  },
  isLoading: {
    type: Boolean,
    default: false,
  },
})
</script>
```

Cha truyền vào:

```vue
<ThreadCard
  v-for="thread in threads"
  :key="thread.id"
  :thread="thread"
  :is-loading="threadStore.loading"
/>
```

### Quy ước đặt tên

Trong JS dùng `camelCase` (`isLoading`), trong template dùng `kebab-case` (`:is-loading`). Vue tự
chuyển (HTML không phân biệt hoa thường). Dự án làm đúng như vậy.

### Khai báo đầy đủ, không viết tắt

`type`, `required`, `default` giúp Vue cảnh báo trong console khi cha truyền sai: bắt lỗi sớm lúc phát
triển. Dự án dùng dạng object, không dùng `defineProps(['thread'])` (viết tắt, mất kiểm tra). Vì dự án
là JavaScript (không TypeScript), đây là **cách duy nhất** để có kiểm tra props.

Kiểu có thể là mảng khi chấp nhận nhiều kiểu. Ví dụ thật trong `CommentItem.vue`: id có thể là
chuỗi (từ route) hoặc số (từ API):

```js
threadId: {
  type: [String, Number],
  required: true,
},
rootCommentId: {
  type: [String, Number],
  default: null,
},
```

Với `Object` hoặc `Array`, giá trị mặc định phải là **hàm** (factory):

```js
topics: { type: Array, default: () => [] }        // ThreadCreateModal.vue
```

nếu không, mọi thể hiện của component sẽ chia sẻ chung một mảng.

### Props là một chiều và chỉ đọc

Dữ liệu chảy từ cha xuống con. **Không sửa props trong con**: Vue cảnh báo, và sửa đổi trên prop kiểu
object còn làm đổi cả state của cha mà cha không hay biết.

```js
props.thread.title = 'x'      // SAI
```

Muốn thay đổi: con **báo lên** cha bằng emit (mục 4.5), hoặc copy prop vào state cục bộ làm giá trị
khởi đầu (`const draft = ref(props.value)`).

### Destructure props (Vue 3.5+)

Từ Vue 3.5, **destructure kết quả của `defineProps` vẫn giữ reactive** vì trình biên dịch chép lại thành
`props.x`:

```js
const { thread, isLoading = false } = defineProps({ thread: Object, isLoading: Boolean })
const isHidden = computed(() => thread.visibility === 'PRIVATE')    // OK: thành props.thread...
```

Nhưng truyền riêng biến đó vào `watch` thì phải bọc getter: `watch(() => thread, ...)` (truyền thẳng
`thread` là truyền một giá trị tĩnh). Dự án dùng dạng `const props = defineProps(...)` rồi `props.x`,
tường minh và không có ngoại lệ: **hãy theo dạng này khi mới học**.

Bẫy khác: `const { thread } = props` (destructure biến `props` đã tạo) **làm mất reactive**, vì đó là
JavaScript thường. Bài 05 bàn kỹ.

## 4.5. Emit: báo sự kiện từ con lên cha

### Khai báo và phát

```vue
<script setup>
const props = defineProps({ thread: { type: Object, required: true } })
const emit = defineEmits(['edit', 'delete', 'toggle-visibility'])

const confirmDelete = () => {
  if (window.confirm(t('threadsUi.card.confirmDelete'))) {
    emit('delete', props.thread.id)
  }
}
</script>

<template>
  <button @click="$emit('toggle-visibility', thread.id)">...</button>
  <button @click="$emit('edit', thread)">...</button>
  <button @click="confirmDelete">...</button>
</template>
```

Trong template dùng `$emit(...)` (có sẵn); trong script dùng biến `emit` trả về từ `defineEmits`.

Vì sao `delete` đi qua hàm còn `edit` thì phát thẳng? Vì xoá cần **xác nhận** trước. Logic đó thuộc
về hành vi nên viết trong script, không nhồi vào template.

Dạng object để **kiểm tra tham số** (có ích khi có nhiều sự kiện phức tạp):

```js
const emit = defineEmits({
  delete: (id) => typeof id === 'number',      // trả false -> cảnh báo ở dev
})
```

### Cha lắng nghe

```vue
<ThreadCard
  :thread="thread"
  @edit="editThread"
  @delete="deleteThread"
  @toggle-visibility="toggleVisibility"
/>
```

Tên sự kiện dùng **kebab-case** (`toggle-visibility`, `comment-count-changed`): `@toggle-visibility`
trong template khớp với `emit('toggle-visibility')`.

### Nguyên tắc: con báo cáo, cha quyết định

`ThreadCard` **không tự gọi API xoá**. Nó chỉ nói "người dùng muốn xoá id này". Cha
(`ThreadFeed.vue`) mới gọi `threadStore.deleteThread`. Nhờ vậy `ThreadCard` dùng lại được ở nhiều nơi,
mỗi nơi xử lý sự kiện theo cách riêng.

Tuy nhiên đây là nguyên tắc, không phải luật: `ThreadCreateModal.vue` tự gọi `threadStore.createThread`
rồi `emit('submit')`, vì cả hộp thoại là một quy trình trọn vẹn (nhập, kiểm tra, gửi, báo lỗi). Phân biệt:

- **component "trình bày" (presentational)**: props vào, emit ra, không biết store. `BasePagination`.
- **component "có nghiệp vụ"**: gắn với store của feature. `ThreadCreateModal`, `CommentList`.

### Chuyển sự kiện qua nhiều tầng

`CommentItem.vue` là component **đệ quy** (render chính nó cho các reply) và phải chuyển tiếp sự kiện
lên từng tầng:

```vue
<CommentItem
  v-for="reply in comment.replies"
  :key="reply.id"
  :comment="reply"
  @reply="$emit('reply', $event)"
  @delete="$emit('delete', $event)"
/>
```

Component tự gọi chính nó theo tên file (`CommentItem`), không cần đăng ký gì. Việc chuyển tiếp lặp lại
như trên là dấu hiệu "prop/event drilling"; khi chuỗi dài hơn 2-3 tầng, cân nhắc store, hoặc
`provide/inject` (bài 10).

## 4.6. `v-model` trên component

`v-model="x"` trên component là cú pháp rút gọn cho prop `modelValue` và sự kiện `update:modelValue`:

```vue
<RichTextEditor v-model="formData.body" />
<!-- tương đương -->
<RichTextEditor :model-value="formData.body" @update:model-value="formData.body = $event" />
```

`RichTextEditor.vue` của dự án viết theo cách "thủ công" đó:

```js
const props = defineProps({ modelValue: { type: String, default: '' } /* ... */ })
const emit = defineEmits(['update:modelValue'])
// ...
onUpdate: ({ editor: instance }) => {
  const html = instance.isEmpty ? '' : sanitizeHtml(instance.getHTML())
  emit('update:modelValue', html)
},
```

Từ Vue 3.4 có macro **`defineModel()`** làm gọn việc này. Ví dụ ô nhập có nút xoá:

```vue
<!-- ClearableInput.vue -->
<script setup>
const model = defineModel({ type: String, default: '' })   // một ref hai chiều với cha
</script>

<template>
  <input v-model="model" />
  <button type="button" @click="model = ''">Xoá</button>
</template>
```

Dùng: `<ClearableInput v-model="keyword" />`. Gán `model.value = ...` trong con thì cha tự cập nhật.
`RichTextEditor` giữ cách thủ công vì nó cần `watch` và so sánh nội dung đã sanitize (để tránh vòng
lặp cập nhật), nên điều khiển từng bước là hợp lý. Với ô nhập đơn giản, ưu tiên `defineModel`.

Nhiều model: `defineModel('title')` + `v-model:title="x"`.

## 4.7. Slot: cha truyền giao diện vào con

Props truyền **dữ liệu**; slot truyền **mảnh giao diện**.

```vue
<!-- BaseModal.vue -->
<template>
  <div class="modal">
    <header><slot name="header">Tiêu đề mặc định</slot></header>
    <div class="body"><slot /></div>           <!-- slot mặc định -->
    <footer><slot name="footer" /></footer>
  </div>
</template>
```

```vue
<BaseModal>
  <template #header><h3>Tạo bài viết</h3></template>
  <p>Nội dung bất kỳ</p>
  <template #footer><button @click="save">Lưu</button></template>
</BaseModal>
```

`#header` là viết tắt của `v-slot:header`. Phần nằm trong thẻ `<slot>` là **nội dung dự phòng**
khi cha không truyền gì.

**Scoped slot**: con truyền dữ liệu ngược lại cho phần giao diện của cha.

```vue
<!-- List.vue -->
<ul><li v-for="item in items" :key="item.id"><slot :item="item" /></li></ul>

<!-- dùng -->
<List :items="threads"><template #default="{ item }">{{ item.title }}</template></List>
```

Dự án **hiện chưa dùng slot**: `ThreadCreateModal` điều khiển bằng prop `isOpen` và nhận `topics`
qua props. Slot đáng cân nhắc khi bạn làm component khung (modal, card, bảng) mà nội dung bên trong
thay đổi theo nơi dùng.

## 4.8. Quy ước đặt tên

| Loại | Quy ước | Ví dụ trong dự án |
|---|---|---|
| Component và tên file | **PascalCase, ít nhất 2 từ** | `ThreadCard.vue`, `NotificationBell.vue` |
| Component trang (gắn với route) | hậu tố **`Page`** | `LoginPage.vue`, `ThreadDetailPage.vue` |
| Component khung | hậu tố **`Layout`** | `DefaultLayout.vue`, `AdminLayout.vue` |
| Component UI chung, không nghiệp vụ | tiền tố **`Base`** | `BasePagination.vue` |
| Component chỉ có một thể hiện trong app | tiền tố **`App`** | `AppToaster.vue` |
| Composable | `useXxx.js` | `useInfiniteScroll.js`, `useInboxSocket.js` |
| Hàm khởi tạo store | `useXxxStore` | `useThreadStore` |
| Prop (JS) / prop (template) | `camelCase` / `kebab-case` | `isLoading` / `:is-loading` |
| Sự kiện | `kebab-case` | `toggle-visibility` |

### Vì sao tên component phải từ hai từ trở lên

HTML đã có (và sẽ có thêm) các thẻ một từ: `<header>`, `<table>`, `<button>`, `<form>`. Component
tên `Header` hay `Table` có thể **đụng** với thẻ gốc hiện tại hoặc tương lai. Hai từ trở lên
(`AppHeader`, `ThreadCard`) thì không bao giờ đụng.

Dự án ép luật này bằng ESLint: trong [`eslint.config.js`](../../frontend/eslint.config.js) có dòng
`'vue/multi-word-component-names': 'error'`. Đặt tên `Home.vue` là `npm run lint` đỏ. Đó chính là
lý do trang chủ tên `HomePage.vue`, không phải `Home.vue`.

Các điểm thường nhầm:

- Hậu tố `Page`/`Layout` **không** phải ép buộc của Vue, mà là quy ước của dự án, giúp nhìn tên file biết
  "nó gắn với route" hay "nó là mảnh tái sử dụng".
- Thẻ trong template: component của bạn viết **PascalCase** (`<ThreadCard />`); thành phần có sẵn của
  Vue Router có thể viết kebab (`<router-view />`, `<router-link>`). Cả hai đều hợp lệ; dự án dùng
  `router-view`/`router-link` kiểu kebab.
- Tên file khớp với tên dùng trong template (`ThreadCard.vue` -> `<ThreadCard />`).

## 4.9. Cấu trúc thư mục và cấu trúc một feature

```
frontend/src/
├── app/                      main.js, App.vue, router/, plugins/pinia.js, pages/ErrorPage.vue
├── layouts/                  AuthLayout, DefaultLayout, AdminLayout, SettingsLayout
├── features/
│   ├── auth/
│   │   ├── api.js            gọi HTTP (authService)
│   │   ├── store.js          Pinia store (useAuthStore)
│   │   ├── components/       GoogleSignInButton.vue
│   │   └── pages/            LoginPage, RegisterPage, ForgotPasswordPage, ResetPasswordPage,
│   │                         ResendVerificationPage, VerifyEmailPage, AuthCallbackPage
│   ├── threads/
│   │   ├── api.js  store.js
│   │   ├── components/       ThreadCard, ThreadCreateModal, ThreadFeed
│   │   └── pages/            HomePage, ThreadListPage, ThreadDetailPage
│   ├── comments/             api.js, store.js, components/{CommentItem, CommentList}
│   ├── notifications/        api.js, store.js, useInboxSocket.js, components/NotificationBell
│   ├── search/               api.js, store.js, pages/SearchPage
│   ├── topics/               api.js, store.js
│   ├── settings/             api.js, store.js, components/{AvatarUpload, LanguageSelector},
│   │                         pages/{ProfilePage, PasswordPage, PreferencesPage}
│   └── admin/                api.js, store.js, pages/{DashboardPage, ModerationPage, TopicsPage, UsersPage}
├── shared/
│   ├── api/                  http.js, session.js, errors.js, wsClient.js, refreshCoordinator.js
│   ├── ui/                   AppToaster, BasePagination, RichTextEditor, editorExtensions.js
│   ├── composables/          useInfiniteScroll, useLocale, useNotification, useSessionReset
│   ├── utils/                string, html, format, user, navigation, password
│   ├── constants/            pagination.js
│   └── i18n/                 index.js, locales/{en,vi,ja}.json
└── assets/styles/            base.css
```

Không phải feature nào cũng có đủ thư mục: `topics` chỉ có `api.js` và `store.js` (giao diện quản lý
topic nằm ở trang admin), `comments` không có trang vì bình luận hiển thị trong trang chi tiết thread.
**Chỉ tạo thư mục khi cần.**

### Một feature gồm những gì

| Thành phần | Trách nhiệm | Quy tắc |
|---|---|---|
| `api.js` | một object (`threadService`) gom các hàm gọi HTTP | không đụng state, không xử lý lỗi (bài 08) |
| `store.js` | state của feature, và là nơi **duy nhất** gọi `api.js` | bài 07 |
| `components/` | mảnh giao diện dùng trong feature | nhận props, phát sự kiện |
| `pages/*Page.vue` | component gắn với route, ghép store + components | gọi store, không gọi `api.js` |
| `useXxx.js` ở gốc feature | composable riêng của feature | `useInboxSocket.js` |

Quy tắc đã được kiểm chứng trong code: **không file `.vue` nào import `api.js` hay `http.js`**.
Kiểm tra bất kỳ lúc nào bằng:

```bash
grep -rln "api.js\|http.js" frontend/src --include=*.vue     # phải ra rỗng
```

### Quy tắc phụ thuộc

```
pages  ->  components, store  ->  api.js  ->  shared/api/http.js
                    \_____________________________/
                              shared/*  (utils, ui, i18n, composables)
```

- `shared/` **không** import từ `features/` (hiện còn một ngoại lệ là `useLocale.js`, xem README).
- Feature được phép dùng store/component của feature khác khi có lý do rõ ràng, ví dụ
  `ThreadDetailPage` dùng `useCommentStore` và `useTopicStore`. Tránh **vòng** (A dùng B, B dùng A).
- Một thứ được **hai feature trở lên** cần thì chuyển sang `shared/`. Đừng chuyển sớm "phòng khi cần".

### Đặt file ở đâu: cây quyết định

1. Gắn trực tiếp với một URL? -> `features/<x>/pages/XxxPage.vue` (hoặc `app/pages/` nếu không thuộc
   feature nào, như `ErrorPage`).
2. Là khung bao quanh nhiều trang (header, sidebar)? -> `layouts/`.
3. Chỉ một feature dùng? -> `features/<x>/components/`.
4. Nhiều feature dùng và không biết gì về nghiệp vụ? -> `shared/ui/` (hoặc `shared/composables/`,
   `shared/utils/` nếu không phải component).

## 4.10. Đọc trọn vẹn `ThreadCard.vue`

```js
const props = defineProps({
  thread: { type: Object, required: true },
  isLoading: { type: Boolean, default: false },
})
const emit = defineEmits(['edit', 'delete', 'toggle-visibility'])

const { t } = useI18n()
const authStore = useAuthStore()

const isOwnerOrAdmin = computed(() => {
  return isSameUser(authStore.currentUser?.id, props.thread.createdBy?.id) || authStore.isStaff
})

const isHidden = computed(() => props.thread.visibility === 'PRIVATE')

const excerpt = computed(() => {
  const plain = stripHtml(props.thread.body || '')
  return truncateText(plain, 200)
})
```

Ba điểm đáng học:

1. **`isSameUser`** ([`shared/utils/user.js`](../../frontend/src/shared/utils/user.js)): so id an toàn.
   Id từ route là chuỗi, từ API là số; `1 === '1'` cho `false`. Gom việc so sánh vào một hàm dùng chung.
2. **`excerpt`**: `stripHtml` bỏ thẻ HTML **rồi mới** cắt ngắn. Cắt trước thì có thể cắt giữa một thẻ
   và sinh HTML hỏng.
3. **`isOwnerOrAdmin` chỉ điều khiển giao diện.** Ẩn nút Xoá **không phải** bảo mật: người dùng vẫn gọi
   API trực tiếp được. Quyền thật do backend quyết định. Frontend chỉ làm giao diện gọn.

## 4.11. Lỗi hay gặp

| Triệu chứng | Nguyên nhân |
|---|---|
| Cảnh báo "Extraneous non-props attributes" hoặc thuộc tính rơi xuống thẻ gốc ngoài ý muốn | truyền attribute không khai báo là prop; Vue gắn vào phần tử gốc của con (`inheritAttrs`) |
| Cảnh báo "Missing required prop" | cha quên `:thread="..."` (hoặc thiếu dấu `:` nên truyền chuỗi) |
| `@delete` ở cha không bao giờ chạy | con không `emit('delete')`, hoặc tên sự kiện lệch (`toggleVisibility` vs `toggle-visibility`) |
| Prop kiểu Number nhận chuỗi `"5"` | quên `:` (`page="5"` là chuỗi; phải `:page="5"`) |
| Sửa `props.x = ...` báo "readonly" | props không sửa được; emit hoặc copy vào state cục bộ |
| `npm run lint` báo `vue/multi-word-component-names` | tên component một từ (`Home.vue`) |
| Component dùng `useAuthStore()` mà test báo lỗi "getActivePinia" | component nghiệp vụ cần Pinia trong test (bài 12) |

## Tự kiểm tra

**1.** Viết lại `BasePagination.vue` bằng cách thêm một prop `disabled` (Boolean, mặc định `false`) để
khoá cả hai nút.

<details><summary>Đáp án</summary>

```js
defineProps({
  page: { type: Number, required: true },
  totalPages: { type: Number, required: true },
  disabled: { type: Boolean, default: false },
})
```
và trong template `:disabled="disabled || page <= 0"`, `:disabled="disabled || page + 1 >= totalPages"`.
</details>

**2.** Vì sao `delete` cần `confirmDelete()` còn `edit` thì emit thẳng trong template?

<details><summary>Đáp án</summary>

Xoá cần xác nhận (`window.confirm`) trước khi báo cho cha; đó là hành vi nên đặt trong script.
`edit` chỉ chuyển thông tin lên, không có điều kiện.
</details>

**3.** Nếu `ThreadCard` tự gọi `threadStore.deleteThread(id)` thay vì emit, component khó tái sử dụng ở
chỗ nào? Một tình huống cụ thể.

<details><summary>Đáp án</summary>

Ở trang chi tiết thread, sau khi xoá phải `router.push('/home')`; ở trang danh sách chỉ cần bỏ phần tử
khỏi list. Nếu card tự xoá, nó phải biết mình đang ở ngữ cảnh nào, hoặc mỗi nơi dùng đều bị ép chung một
hành vi.
</details>

**4.** Người dùng sửa DevTools để hiện nút Xoá trên bài của người khác rồi bấm. Điều gì xảy ra, tầng nào
chặn?

<details><summary>Đáp án</summary>

Frontend gửi `DELETE /api/threads/{id}`, backend kiểm tra quyền sở hữu/vai trò từ access token đã ký và
trả 403. Giao diện chỉ là tiện ích, không phải rào bảo mật.
</details>

**5.** Đổi tên `HomePage.vue` thành `Home.vue`, chạy `npm run lint` (trong Docker). Thấy lỗi gì? Vì sao
luật này tồn tại?

<details><summary>Đáp án</summary>

`vue/multi-word-component-names`: tên component phải có từ hai từ trở lên để không đụng với phần tử HTML
hiện có hoặc tương lai.
</details>

**6.** Viết component `CounterButton.vue` dùng `defineModel` để làm một nút bấm tăng một biến của cha
(`v-model="count"`). Thử trên https://play.vuejs.org.

<details><summary>Đáp án</summary>

```vue
<script setup>
const count = defineModel({ type: Number, default: 0 })
</script>
<template><button @click="count++">Bấm {{ count }}</button></template>
```
</details>

## Liên hệ dự án

- Đọc [`BasePagination.vue`](../../frontend/src/shared/ui/BasePagination.vue): 20 dòng, đủ props + emit +
  i18n. Component "trình bày" mẫu.
- So sánh [`ThreadCard.vue`](../../frontend/src/features/threads/components/ThreadCard.vue) (nhận props, phát
  emit) với [`ThreadCreateModal.vue`](../../frontend/src/features/threads/components/ThreadCreateModal.vue)
  (có nghiệp vụ, gọi store).
- [`CommentItem.vue`](../../frontend/src/features/comments/components/CommentItem.vue): component đệ quy và
  chuỗi chuyển tiếp emit.

---

Trước: [03. Vue cơ bản](03-vue-basics.md) | Tiếp: [05. Reactivity và Composition API](05-reactivity-composition-api.md)
