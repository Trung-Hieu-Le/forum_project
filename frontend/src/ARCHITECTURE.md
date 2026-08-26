# Forum Frontend Architecture

## 📁 Project Structure

```
frontend/src/
├── components/
│   ├── Thread/
│   │   ├── ThreadCard.vue          # Individual thread display
│   │   └── ThreadCreateModal.vue   # Create/Edit thread modal
│   └── Comment/
│       ├── CommentItem.vue         # Individual comment with edit/delete
│       └── CommentList.vue         # Comments list with form
├── views/
│   ├── auth/                       # Auth pages
│   ├── thread/
│   │   ├── ThreadList.vue          # Main thread list with pagination & search
│   │   └── ThreadDetail.vue        # Thread detail + comments
│   └── Home.vue, Admin.vue
├── stores/
│   ├── auth.js                     # Authentication state
│   ├── thread.js                   # Thread CRUD & list state
│   └── comment.js                  # Comment CRUD state
├── services/
│   ├── api.js                      # Axios instance + interceptors
│   ├── authService.js              # Auth API calls
│   ├── threadService.js            # Thread API calls
│   └── commentService.js           # Comment API calls
├── utils/
│   └── string.js                   # String utilities (format, truncate)
└── layout/
    └── MainLayout.vue              # Main layout wrapper
```

---

## 🏗️ Architecture Principles

### 1. **Separation of Concerns**
- **Views** (pages): Only layout & composition, no API calls
- **Components**: Reusable UI elements, receive props, emit events
- **Services**: API layer, encapsulate endpoint calls
- **Stores**: Centralized state management via Pinia
- **Utils**: Pure utility functions

### 2. **Data Flow**
```
View → Store Action → Service API Call → Response → State Update → Component Re-render
```

### 3. **Component Hierarchy**
```
ThreadList (View)
├── ThreadCard (Component)
│   └── Emits: @edit, @delete
├── ThreadCreateModal (Component)
│   └── Handles: create & edit
└── Pagination controls
```

---

## 📝 Key Features Implementation

### Thread List with Infinite Scroll
- **ThreadList.vue**: Main page component
- **threadStore.threads**: Array of threads
- **loadMoreThreads()**: Appends to existing threads
- **hasNextPage**: Computed getter to check if more pages available

### Create/Edit Modal
- **ThreadCreateModal.vue**: Reusable for both operations
- **Props**: `isOpen`, `editingThread`, `topics`
- **Emit**: `@submit`, `@close`
- Validates required fields before submit
- Loading state during submission

### Comments System
- **CommentList.vue**: Parent container, handles list + form
- **CommentItem.vue**: Individual comment with nested replies support
- **Edit/Delete**: Check ownership via `isOwnerOrAdmin`
- **Reply**: Toggle reply form (backend integration ready)

---

## 🔑 Key Store Patterns

### Thread Store (Pinia)
```javascript
// State
threads[]              // Current page threads
currentThread          // Detail view
pagination             // { page, size, totalElements, totalPages }

// Actions
fetchThreads()         // Fetch with pagination
loadMoreThreads()      // Append to list (infinite scroll)
createThread()         // POST new thread
updateThread()         // PUT existing thread
deleteThread()         // DELETE thread
searchThreads()        // Search with query

// Getters
hasNextPage            // Boolean
totalPages             // Number
```

### Comment Store (Pinia)
```javascript
// State
commentsByThreadId{}   // Keyed by threadId

// Actions
fetchComments()        // Load for specific thread
createComment()        // Add new
updateComment()        // Edit
deleteComment()        // Remove

// Getters
getCommentsByThreadId(id)  // Get comments for thread
```

---

## 🔐 Security Patterns

### XSS Prevention
- ✅ Use `{{ expression }}` for text interpolation (auto-escapes)
- ❌ Avoid `v-html` with user content
- ✅ Sanitize in utils if needed

### Auth Tokens
- Store JWT in `localStorage` (checked in axios interceptor)
- Auto-add `Authorization: Bearer ${token}` to all requests
- 401 → Clear token & redirect to login
- ✅ Never log tokens in console

### Role-Based Access
- Router guards check `meta.requiresAuth`, `meta.requiresAdmin`
- Backend verifies authorization (client-side is UX only)
- UI hides edit/delete buttons if not owner/admin

---

## 🚀 API Contract Alignment

### Thread API
```javascript
GET /api/threads?page=0&size=10&sortBy=createdAt&sortDir=DESC
→ { status, data: { content[], pageable, totalElements, totalPages } }

GET /api/threads/{id}
POST /api/threads
PUT /api/threads/{id}
DELETE /api/threads/{id}
```

### Comment API
```javascript
GET /api/threads/{threadId}/comments?page=0&size=10
POST /api/threads/{threadId}/comments
PUT /api/comments/{id}
DELETE /api/comments/{id}
```

---

## 🎨 Component Design Rules

### Props
- Always define `type` and `required`
- Use `default` for optional props
- Document complex structures

### Emits
- Emit specific events (not generic `@update`)
- Include payload: `@delete="deleteThread"` vs `@delete="deleteThread(id)"`
- Parent handles business logic

### Composition
- Extract logic to composables if reused
- Use `setup()` with reactive state
- Cleanup on unmount (`onBeforeUnmount`)

---

## 🧪 Testing Strategy

### Unit Tests (for stores)
```javascript
// threadStore.test.js
test('fetchThreads appends pagination data', async () => {
  const store = useThreadStore()
  await store.fetchThreads(0, 10)
  expect(store.threads).toHaveLength(10)
})
```

### Component Tests
```javascript
// ThreadCard.test.js
test('emits delete when button clicked', () => {
  const wrapper = mount(ThreadCard, { props: { thread: {...} } })
  wrapper.find('.delete-btn').trigger('click')
  expect(wrapper.emitted('delete')).toBeDefined()
})
```

---

## 📋 Implementation Checklist

- [x] Service layer (threadService, commentService)
- [x] Pinia stores (thread, comment)
- [x] Components (ThreadCard, CommentItem, etc.)
- [x] Views (ThreadList, ThreadDetail)
- [x] Router setup
- [ ] Backend API endpoints (Spring Boot)
- [ ] E2E tests with Cypress
- [ ] Performance optimization (lazy loading images)
- [ ] i18n for UI strings (vue-i18n)

---

## 🔍 Debugging Tips

### In DevTools (Vue)
```javascript
// Access store
const threadStore = useThreadStore()
threadStore.threads  // View current threads

// Watch state changes
this.$watch(() => threadStore.threads, (newVal) => {
  console.log('Threads updated:', newVal)
})
```

### Network Debugging
- Check XHR requests in Network tab
- Verify `Authorization: Bearer ...` headers
- Validate response shape matches store expectations

---

## 📚 Resources

- [Vue 3 Docs](https://vuejs.org/)
- [Pinia Store Management](https://pinia.vuejs.org/)
- [Vue Router](https://router.vuejs.org/)
- [Axios](https://axios-http.com/)
