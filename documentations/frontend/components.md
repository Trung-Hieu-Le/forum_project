# Frontend Component Catalog

Map các component Vue theo feature: `frontend/src/features/<feature>/components/` và `frontend/src/shared/ui/`. Tất cả dùng `<script setup>` (Composition API).

---

## Thread

### `features/threads/components/ThreadCard.vue`
Hiển thị một thread trong feed.

| Prop | Type | Description |
|------|------|-------------|
| `thread` | Object | ThreadResponse (id, title, body snippet, createdBy, topic, …) |
| `isLoading` | Boolean | Disable action buttons |

Title / "view" là `router-link` tới `/thread/:id`. Emits: `edit` (thread), `delete` (id), `toggle-visibility` (id) — nút hiện theo quyền (`auth` store).

### `features/threads/components/ThreadFeed.vue`
Danh sách thread có phân trang, load more.

| Prop | Type | Description |
|------|------|-------------|
| `title` | String | Heading (default `Forum Posts`) |
| `createLabel` | String | Create button label (default `Create Post`) |
| `searchPlaceholder` | String | Search box placeholder |

Uses `thread` Pinia store for fetch/pagination (tự quản lý danh sách, không nhận `threads` qua prop).

### `features/threads/components/ThreadCreateModal.vue`
Modal tạo / sửa thread.

| Prop | Type | Description |
|------|------|-------------|
| `isOpen` | Boolean | Show/hide modal (required) |
| `editingThread` | Object | Thread đang sửa (`null` = tạo mới) |
| `topics` | Array | Topic list for dropdown |

Emits: `submit` (sau khi lưu qua `thread` store), `close`.

---

## Comment

### `features/comments/components/CommentList.vue`
Danh sách comment của một thread (paginated).

| Prop | Type | Description |
|------|------|-------------|
| `threadId` | String \| Number | Thread ID |
| `commentCount` | Number | Initial count |

Emits: `comment-count-changed` (total). Uses `comment` store.

### `features/comments/components/CommentItem.vue`
Một comment + nested replies.

| Prop | Type | Description |
|------|------|-------------|
| `comment` | Object | CommentResponse |
| `threadId` | String \| Number | Parent thread |
| `isNested` | Boolean | Đang render như reply |
| `rootCommentId` | String \| Number | Top-level comment id (reply chỉ lồng 1 cấp) |

Emits: `update`, `reply`, `delete`, `toggle-visibility`. Actions: reply, edit, delete, hide (owner/staff).

---

## Notification

### `features/notifications/components/NotificationBell.vue`
Icon bell + unread badge + dropdown inbox.

Uses `inbox` store; click item → `/thread/:threadId`. WebSocket (`wsClient.js`) được kết nối trong `layouts/DefaultLayout.vue`, không phải trong component này.

### `shared/ui/AppToaster.vue`
Toast container, render danh sách từ composable `useNotification` (`shared/composables/useNotification.js`).

---

## Settings

### `features/settings/components/AvatarUpload.vue`
Upload avatar via `POST /api/files/avatar` (multipart).

| Prop | Type | Description |
|------|------|-------------|
| `avatar` | String | Current avatar URL |
| `username` | String | Fallback initials |

Emits: `uploaded` (new path, hoặc `null, error` khi lỗi).

### `features/settings/components/LanguageSelector.vue`
Icon ⚙️ dropdown: chọn locale (en/vi/ja), đường kẻ phân cách, rồi link Settings (khi đã login). Dùng trong `DefaultLayout` và `AuthLayout`.

Không emit event. Đổi vue-i18n locale + `localStorage.language`; nếu đã login thì lưu qua `setting` store (`PUT /api/settings` với `preferredLanguage`).

### `features/auth/components/DisabledBanner.vue`
Banner trong `DefaultLayout` khi `authStore.isDisabled`: nút "Bật lại tài khoản" (tự disable) hoặc "Xin gỡ hạn chế" (admin disable, 1 lần/24h).

### `features/follows/components/FollowButton.vue`
Nút Follow/Unfollow cho thread hoặc user (prop `type`, `targetId`), gọi `features/follows/api.js`.

### `shared/ui/UserLink.vue`
Avatar nhỏ (tùy chọn) + tên, `router-link` tới `/users/:id`. Dùng ở ThreadCard, ThreadDetailPage, CommentItem, FollowingPage.

---

## Editor

### `shared/ui/RichTextEditor.vue`
Rich text editor (TipTap) cho thread body / comment.

| Prop | Type | Description |
|------|------|-------------|
| `modelValue` | String | HTML content |
| `disabled` | Boolean | Read-only |
| `placeholder` | String | Placeholder text |

Emits: `update:modelValue`. Output sanitized with DOMPurify (backend còn sanitize bằng jsoup) on render.

---

## Shared UI

### `shared/ui/BasePagination.vue`
Reusable pagination UI.

| Prop | Type | Description |
|------|------|-------------|
| `page` | Number | Current page (0-based) |
| `totalPages` | Number | Total pages |

Emits: `prev`, `next`.

---

## Auth

### `features/auth/components/GoogleSignInButton.vue`
Nút "Continue with Google" trên `LoginPage.vue`.

Không có prop/emit. Khi mount gọi `GET /api/auth/config`; chỉ render khi `googleEnabled = true` (backend set `GOOGLE_CLIENT_ID`). Render link `<a href="/oauth2/authorization/google">` (Authorization Code + PKCE); callback về `AuthCallbackPage.vue`. Không tải script Google.

---

## Pages (route → file)

Page nằm ở `features/<feature>/pages/`; layout (`layouts/`) là route cha nên giữ nguyên khi chuyển trang.

| Page | Route | Description |
|------|-------|-------------|
| `auth/LoginPage.vue` | `/login` | Login + Google + link resend verification |
| `auth/RegisterPage.vue` | `/register` | Sign up |
| `auth/ForgotPasswordPage.vue` | `/forgot-password` | Request reset link |
| `auth/ResetPasswordPage.vue` | `/reset-password` | Set new password (`?token=`) |
| `auth/VerifyEmailPage.vue` | `/verify-email` | Verify email (`?token=`) |
| `auth/ResendVerificationPage.vue` | `/resend-verification` | Resend verification email |
| `auth/AuthCallbackPage.vue` | `/auth/callback` | Sau Google login: `POST /api/auth/refresh` lấy access token |
| `threads/HomePage.vue` | `/home` | Main feed |
| `threads/ThreadListPage.vue` | `/threads` | Thread list |
| `threads/ThreadDetailPage.vue` | `/thread/:id` | Thread + comments |
| `search/SearchPage.vue` | `/search` | Elasticsearch results |
| `users/UserProfilePage.vue` | `/users/:id` | Hồ sơ công khai (tab Threads/Comments, Follow) |
| `follows/FollowingPage.vue` | `/following` | Thread / user đang theo dõi |
| `settings/ProfilePage.vue` | `/settings/profile` | Profile + avatar |
| `settings/PasswordPage.vue` | `/settings/password` | Change password |
| `settings/PreferencesPage.vue` | `/settings/preferences` | Language prefs + tự disable tài khoản (danger zone) |
| `admin/DashboardPage.vue` | `/admin` | Stats dashboard |
| `admin/ModerationPage.vue` | `/admin/moderation` | Moderation queue |
| `admin/TopicsPage.vue` | `/admin/topics` | Topic CRUD |
| `admin/UsersPage.vue` | `/admin/users` | User management |
| `app/pages/*` | `/error/403\|404\|500` | Error page |

---

## Stores (Pinia, mỗi feature một `store.js`)

| Store | File | Used by |
|-------|------|---------|
| `auth` | `features/auth/store.js` | Guards, user info, `isAdmin`, `isStaff`, access token trong memory |
| `thread` | `features/threads/store.js` | ThreadFeed, ThreadCreateModal, ThreadDetailPage |
| `comment` | `features/comments/store.js` | CommentList, CommentItem |
| `inbox` | `features/notifications/store.js` | NotificationBell, `useInboxSocket` |
| `setting` | `features/settings/store.js` | LanguageSelector, settings pages |
| `admin` | `features/admin/store.js` | Admin pages |
| `search` | `features/search/store.js` | SearchPage |
| `topic` | `features/topics/store.js` | ThreadCreateModal, admin Topics |
