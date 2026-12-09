# [Module 02] Home & Thread feed

| Mục | Nội dung |
|-----|----------|
| Module | 02-home-thread-feed |
| Phiên bản | 2.0 |
| Ngày | 2026-12-08 |
| Trace | F-HOME-01…03; SCR-005, SCR-010; API-HOME-01, API-THR-01, API-THR-07 |
| Code | `backend/src/main/java/com/forum/thread/`, `com/forum/user/HomeController`; `frontend/src/features/threads/` |

## Lịch sử thay đổi

| Phiên bản | Ngày | Nội dung |
|-----------|------|----------|
| 1.0 | 2026-09-29 | Tạo mới (6 file BD03/04/06/07 + DD) |
| 2.0 | 2026-12-08 | Gộp thành một file; cập nhật theo package-by-feature, feed gồm thread `ACTIVE` + `LOCKED`, cache evict, cấu trúc `features/threads` |

---

## 1. Chức năng (BD03)

| Function ID | Mô tả | Screen | API |
|-------------|-------|--------|-----|
| F-HOME-01 | Feed trang chủ phân trang (infinite scroll, sort) | SCR-005 | GET /api/threads |
| F-HOME-02 | Danh sách thread | SCR-010 | GET /api/threads |
| F-HOME-03 | Thread theo user | — (chỉ API, frontend chưa gọi) | GET /api/threads/user/{userId} |

*Ghi chú: `GET /api/home` (`HomeController`) chỉ trả thông tin user hiện tại + message chào mừng, không trả feed; frontend không gọi endpoint này.*

### F-HOME-01 flow

```mermaid
flowchart TD
    R[GET /api/threads page,size,sortBy,sortDir] --> C{Cache threadFeed hit?}
    C -->|Yes| Redis[(Redis)]
    C -->|No| DB[(MySQL findVisibleThreads)]
    DB -->|put| Redis
    Redis --> JSON[Page ThreadResponse]
    DB --> JSON
```

| Rule | Mô tả |
|------|--------|
| V-01 | `size` mặc định 10, tối đa 50 (`PageableFactory` cắt về 50) |
| V-02 | `sortBy` ∈ {createdAt, updatedAt, title, viewCount, commentCount}, mặc định createdAt; `sortDir` ∈ {ASC, DESC}, mặc định DESC; sai → 400 `thread.sort.invalid` |
| V-03 | Chỉ thread có status trong `ThreadStatus.LISTED` (`ACTIVE` và `LOCKED`) và (`visibility = PUBLIC` hoặc của chính user hoặc user là staff). Thread `LOCKED` vẫn hiển thị, chỉ đóng ghi với người không phải staff; `ARCHIVED` và `DELETED` không hiển thị |
| V-04 | Cache `threadFeed` TTL 5 phút, key `{userId hoặc "staff"}:{page}:{size}:{sort}`; evict toàn bộ khi tạo/sửa/xóa/đổi visibility thread và khi moderation đổi status. Tạo/xóa comment cũng evict feed (card hiển thị số comment); đổi hồ sơ/avatar, admin sửa/xóa user cũng evict |
| V-05 | `GET /api/threads/user/{userId}` (F-HOME-03): user không tồn tại → 404; áp dụng cùng quy tắc hiển thị V-03, không cache |

## 2. Màn hình (BD04)

### SCR-005 Home

| UI-ID | Element | Mô tả |
|-------|---------|--------|
| UI-005-01 | threadCardList | Danh sách thread feed (`ThreadCard`) |
| UI-005-02 | pagination | Infinite scroll (sentinel, `useInfiniteScroll`); hết dữ liệu hiển thị "No more posts" |
| UI-005-03 | navSearch | Ô search + nút Search/Clear — Enter/Search chuyển SCR-012 `/search?q=` |
| UI-005-04 | navThreads | *(Không có trên Home; SCR-010 chỉ được link từ SCR-016)* |
| UI-005-05 | sortSelect | Newest (createdAt) / Recently Updated (updatedAt) / Title (A-Z) |
| UI-005-06 | btnCreate | "+ Create Post" — mở `ThreadCreateModal` (F-THR-02) |

Page: `features/threads/pages/HomePage.vue` → `features/threads/components/ThreadFeed.vue`. `ThreadCard` hiển thị title (link SCR-011), topic badge, badge Hidden (PRIVATE), author, ngày tạo, comment count, excerpt 200 ký tự (đã bỏ HTML); owner/staff có nút ẩn/hiện, sửa, xóa (có confirm).

### SCR-010 Thread list

Page: `features/threads/pages/ThreadListPage.vue` — dùng chung `ThreadFeed` (tiêu đề mặc định), cùng thành phần/hành vi như SCR-005; không có filter topic.

## 3. I/O màn hình (BD06)

### SCR-005 / SCR-010

| Field | I/O | Kiểu |
|-------|-----|------|
| page | In | int |
| size | In | int (10) |
| sortBy | In | string |
| sortDir | In | string (DESC) |
| content[] | Out | ThreadResponse[] |
| number, size, totalElements, totalPages, first, last | Out | `PageResponse` |

Mapping API: `ThreadController.getThreads` → `ThreadQueryService.getThreads` (SCR-005 và SCR-010 giống nhau).

## 4. Action màn hình (BD07)

| Action | Trigger | API |
|--------|---------|-----|
| ACT-005-01 | mount Home | GET /api/topics (cho modal) + GET /api/threads?page=0&size=10&sortBy&sortDir |
| ACT-005-02 | click thread card | router /thread/:id |
| ACT-010-01 | mount ThreadList | GET /api/threads (như ACT-005-01) |
| ACT-005-03 | cuộn tới cuối danh sách | GET /api/threads?page=n+1 (append) |
| ACT-005-04 | đổi sortSelect | GET /api/threads?page=0&sortBy= |
| ACT-005-05 | Enter / click Search | router `/search?q=` (SCR-012) |

## 5. Detail design — Backend

| Class | Vai trò |
|-------|---------|
| `HomeController` | GET /api/home — trả user hiện tại + message chào mừng (không phải feed) |
| `ThreadController` | GET /api/threads, /user/{userId} |
| `ThreadQueryService` | Feed `getThreads`, `getUserThreads`; cache qua `CacheManager` (`threadFeed`) |
| `ThreadPolicy` | `isStaff(userId)` để quyết định phạm vi hiển thị |
| `ThreadSortFields` | Whitelist `sortBy`/`sortDir` |
| `ThreadRepository` | JPA queries (`findVisibleThreads`, `findVisibleThreadsByCreatedBy`) |

```mermaid
sequenceDiagram
    participant H as ThreadController
    participant T as ThreadQueryService
    participant C as Redis (threadFeed)
    participant R as ThreadRepository

    H->>T: getThreads(pageable, userId)
    T->>C: get(feedCacheKey)
    alt cache hit
        C-->>T: ThreadFeedCacheValue
    else miss
        T->>R: findVisibleThreads(LISTED, PUBLIC, userId, isStaff, pageable)
        R-->>T: Page ForumThread
        T->>C: put(ThreadFeedCacheValue)
    end
    T-->>H: Page ThreadResponse
```

Cache `threadFeed` (TTL 5 phút, prefix `v2::`): key `{userId|staff}:{page}:{size}:{sort}`; `@CacheEvict(allEntries)` khi create/update/delete/toggle visibility thread (`ThreadService`, phía ghi) và khi moderation đổi status thread (`AdminModerationService.updateThreadStatus`). Entity: `ForumThread` — [BD10](../database/BD10-table-definition.md).

## 6. Detail design — Frontend

| Page | Store / component |
|------|-------------------|
| `HomePage.vue` | `features/threads/components/ThreadFeed.vue` → store `thread` |
| `ThreadListPage.vue` | `features/threads/components/ThreadFeed.vue` → store `thread` |

| Action | File |
|--------|------|
| fetchThreads / loadMoreThreads | `features/threads/store.js` → `features/threads/api.js` (`GET /threads`) |
| setSortBy | `features/threads/store.js` |
| openThread | `<router-link :to="/thread/${id}">` trong `ThreadCard` |
| search | `router.push({ path: '/search', query: { q } })` trong `ThreadFeed` |

Store `thread` bỏ qua response cũ bằng bộ đếm request (`listRequestSeq`) nên đổi sort nhanh không ghi đè kết quả mới; `ThreadFeed` còn nạp `topic` store để cấp danh sách topic cho modal tạo thread. Components: `DefaultLayout` (header), `ThreadFeed`, `ThreadCard`, `ThreadCreateModal`, composable `useInfiniteScroll` (xem [components.md](../../frontend/components.md)).
