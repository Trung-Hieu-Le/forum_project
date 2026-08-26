# Forum Frontend - Implementation Notes

## 📌 Overview

Phần frontend được xây dựng theo nguyên tắc **Clean Architecture** và **Feature-based Organization** với Vue 3 + Pinia + Vite.

**Đã hoàn thành:**
- Thread list với infinite scroll pagination
- Thread detail & comments
- Create/Edit thread modal với form validation
- Comment CRUD + nested replies (UI ready)
- Complete store management (Pinia)
- Service layer API abstraction

---

## 🛠️ Development Setup

### Prerequisites
```bash
Node.js 18+
npm 9+
```

### Installation
```bash
cd frontend
npm install
```

### Development Server
```bash
npm run dev
# http://localhost:5173
```

### Build for Production
```bash
npm run build
npm run preview
```

---

## 🎯 Key Implementation Details

### 1. Infinite Scroll Pagination

**File:** `stores/thread.js` & `views/thread/ThreadList.vue`

```javascript
// Store action
async loadMoreThreads(page, size) {
  const response = await threadService.fetchThreads(page, size, ...)
  // Append to existing, don't replace
  this.threads = [...this.threads, ...content]
}

// View
<button v-if="threadStore.hasNextPage" @click="loadMoreThreads">
  Load More
</button>
```

**Why append instead of replace:**
- User sees existing threads while loading
- No blank screen during pagination

### 2. Modal Reusability

**File:** `components/Thread/ThreadCreateModal.vue`

```vue
<script>
// Single modal for both create & edit
watch(() => props.isOpen, (newVal) => {
  if (newVal && props.editingThread) {
    // Edit mode: prefill form
    formData.title = props.editingThread.title
  } else {
    // Create mode: reset form
    resetForm()
  }
})
</script>
```

**Usage:**
```vue
<!-- Create -->
<ThreadCreateModal :isOpen="true" />

<!-- Edit -->
<ThreadCreateModal :isOpen="true" :editingThread="thread" />
```

### 3. Nested Comments Architecture

**File:** `components/Comment/CommentItem.vue`

```vue
<!-- Supports recursive rendering -->
<CommentItem
  v-for="reply in comment.replies"
  :key="reply.id"
  :comment="reply"
/>
```

**State Management:**
```javascript
commentsByThreadId: {
  123: [{ id: 1, body: '...', replies: [...] }]
}
```

### 4. Authorization Patterns

**Ownership Check:**
```javascript
const isOwnerOrAdmin = computed(() => {
  return (
    authStore.currentUser?.id === comment.createdBy?.id ||
    authStore.isAdmin
  )
})

// Hide buttons conditionally
v-if="isOwnerOrAdmin"
```

---

## 📋 Form Validation Patterns

### Backend-Driven Validation
```javascript
try {
  await threadStore.createThread(payload)
} catch (error) {
  error.response?.data?.data  // Field errors: { title: [...], body: [...] }
  error.response?.data?.message  // General error message
}
```

### Display Field Errors
```vue
<div v-if="fieldErrors.title" class="field-error">
  {{ fieldErrors.title[0] }}
</div>
```

---

## 🔌 API Integration Points (Backend Ready)

### Expected Endpoints

| Method | Endpoint | Request | Response |
|--------|----------|---------|----------|
| GET | `/api/threads?page=0&size=10` | - | `{ data: { content[], pageable, totalElements, totalPages } }` |
| GET | `/api/threads/{id}` | - | `{ data: { id, title, body, ... } }` |
| POST | `/api/threads` | `{ title, body, topicId }` | `{ data: { id, ... } }` |
| PUT | `/api/threads/{id}` | `{ title, body, topicId }` | `{ data: { id, ... } }` |
| DELETE | `/api/threads/{id}` | - | `{ status: "success" }` |
| GET | `/api/threads/{id}/comments` | - | `{ data: { content[], pageable, ... } }` |
| POST | `/api/threads/{id}/comments` | `{ body }` | `{ data: { id, body, ... } }` |
| PUT | `/api/comments/{id}` | `{ body }` | `{ data: { id, body, ... } }` |
| DELETE | `/api/comments/{id}` | - | `{ status: "success" }` |

### Response Format (Expected)
```json
{
  "status": "success",
  "message": "Operation successful",
  "data": {
    "id": 1,
    "title": "Thread Title",
    "body": "Content",
    "createdBy": { "id": 1, "username": "john" },
    "topic": { "id": 1, "name": "General" },
    "createdAt": "2024-01-01T10:00:00Z",
    "updatedAt": "2024-01-01T10:00:00Z"
  }
}
```

---

## 🧪 Testing Scenarios

### 1. Thread List
- [ ] Load threads on mount
- [ ] Load more threads on scroll/button click
- [ ] Search threads by keyword
- [ ] Sort by date/title
- [ ] Open create modal
- [ ] Delete thread (with confirmation)

### 2. Thread Detail
- [ ] Load single thread
- [ ] Display all comments
- [ ] Post new comment
- [ ] Edit own comment
- [ ] Delete own comment
- [ ] Reply to comment

### 3. Auth Flow
- [ ] Verify token attached to requests
- [ ] Handle 401 → redirect to login
- [ ] Verify ownership checks work
- [ ] Verify admin can edit/delete any thread

---

## 🔍 Common Issues & Fixes

### Issue: Comments not updating after create
**Cause:** Store not synced with backend response
**Fix:**
```javascript
await commentStore.createComment(threadId, payload)
// Store automatically updates commentsByThreadId[threadId]
```

### Issue: Modal appears empty
**Cause:** `isOpen` prop changed, but `editingThread` not passed
**Fix:**
```javascript
<ThreadCreateModal
  :isOpen="isCreateModalOpen"
  :editingThread="editingThread"  // Must pass both
/>
```

### Issue: Infinite scroll duplicates threads
**Cause:** Using same page number repeatedly
**Fix:**
```javascript
currentPage.value += 1  // Increment after each load
await loadMoreThreads(currentPage.value, 10)
```

---

## 📦 Dependencies & Versions

```json
{
  "vue": "^3.4.0",
  "pinia": "^2.1.0",
  "vue-router": "^4.2.0",
  "axios": "^1.6.0",
  "vite": "^5.0.0"
}
```

**Rich text editor (TipTap):**
```bash
npm install @tiptap/vue-3 @tiptap/starter-kit @tiptap/extension-link @tiptap/extension-placeholder
```

---

## 🚀 Performance Optimizations

### 1. Lazy Load Components
```javascript
// In ThreadList.vue
components: {
  ThreadCard: () => import('...')  // Already using dynamic imports
}
```

### 2. Memoize Computed Properties
```javascript
// Already optimized with Vue 3 computed()
const isOwnerOrAdmin = computed(() => { ... })
```

### 3. Virtual Scrolling (for large lists)
Consider for >1000 items:
```bash
npm install vue-virtual-scroller
```

---

## 🔐 Security Checklist

- [x] JWT token in Authorization header
- [x] No console.log of sensitive data
- [x] Text interpolation for user content (no v-html)
- [x] CORS handled by axios interceptors
- [x] 401 response clears auth & redirects
- [x] Role checks on protected routes
- [ ] CSP headers (backend responsibility)
- [ ] Rate limiting (backend responsibility)

---

## 📝 Code Style Rules (per @forum_project/documentations/frameworks/vuejs.md)

✅ **DO:**
```vue
<!-- Good: clear naming -->
<ThreadCard :thread="thread" @edit="handleEdit" />

<!-- Good: service layer -->
await threadService.fetchThreads(0, 10)

<!-- Good: reactive state with ref/computed -->
const isLoading = ref(false)
const isOwner = computed(() => user.id === item.createdBy?.id)
```

❌ **DON'T:**
```vue
<!-- Bad: v-html with user content -->
<div v-html="thread.body"></div>

<!-- Bad: direct API calls in component -->
axios.get('/api/threads')

<!-- Bad: duplicate state in multiple stores -->
store1.token = ...  // Also in store2.token
```

---

## 🎓 Learning Resources

- [Vue 3 Composition API](https://vuejs.org/guide/extras/composition-api-faq.html)
- [Pinia State Management](https://pinia.vuejs.org/core-concepts/)
- [Vue Router Guards](https://router.vuejs.org/guide/advanced/navigation-guards.html)
- [Axios Interceptors](https://axios-http.com/docs/interceptors)

---

## 📞 Support & Questions

For issues or questions:
1. Check this document first
2. Review the ARCHITECTURE.md
3. Check the code comments in component files
4. Refer to @forum_project/documentations/frameworks/vuejs.md
