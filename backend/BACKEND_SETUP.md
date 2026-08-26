# Forum Backend - Setup & API Documentation

## 📁 New Backend Implementation

**Backend Stack:**
- Spring Boot 3.x (Java 21)
- JPA/Hibernate (ORM)
- MySQL 8.0
- JWT Authentication

**Entities Created:**
- ✅ Topic (Forum categories)
- ✅ Thread (Forum posts)
- ✅ Comment (Post replies + nested)

---

## 🏗️ Architecture

### Layer Structure
```
Controller (REST endpoints)
    ↓
Service (Business logic)
    ↓
Repository (Data access)
    ↓
Entity (Database models)
```

### Package Organization
```
com.forum/
├── controller/          ThreadController, CommentController, TopicController
├── service/             Interface definitions
├── service/impl/        Service implementations + mappers
├── repository/          JPA repositories
├── entity/              JPA entities (Thread, Comment, Topic)
├── dto/                 Request/Response DTOs
├── enums/               ThreadStatus, Visibility
├── exception/           Global exception handler
├── security/            JWT, SecurityUtils
└── util/                MessageUtil, Constants
```

---

## 🔧 Database Schema

### Topics Table
```sql
CREATE TABLE topics (
    id BIGINT PRIMARY KEY,
    name VARCHAR(255) UNIQUE NOT NULL,
    description LONGTEXT,
    icon VARCHAR(255),
    thread_count INT DEFAULT 0,
    comment_count INT DEFAULT 0,
    created_at TIMESTAMP,
    updated_at TIMESTAMP
);
```

### Threads Table
```sql
CREATE TABLE threads (
    id BIGINT PRIMARY KEY,
    title VARCHAR(255) NOT NULL,
    body LONGTEXT NOT NULL,
    user_id BIGINT NOT NULL (FK → users.id),
    topic_id BIGINT NOT NULL (FK → topics.id),
    status ENUM('ACTIVE', 'LOCKED', 'ARCHIVED', 'DELETED'),
    visibility ENUM('PUBLIC', 'PRIVATE'),
    comment_count BIGINT DEFAULT 0,
    view_count BIGINT DEFAULT 0,
    created_at TIMESTAMP,
    updated_at TIMESTAMP
);
```

### Comments Table
```sql
CREATE TABLE comments (
    id BIGINT PRIMARY KEY,
    body LONGTEXT NOT NULL,
    thread_id BIGINT NOT NULL (FK → threads.id),
    user_id BIGINT NOT NULL (FK → users.id),
    parent_comment_id BIGINT (FK → comments.id - for nested replies),
    deleted BOOLEAN DEFAULT false,
    created_at TIMESTAMP,
    updated_at TIMESTAMP
);
```

---

## 🔌 API Endpoints

### Thread Endpoints
```
GET     /api/threads?page=0&size=10&sortBy=createdAt&sortDir=DESC
GET     /api/threads/{id}
POST    /api/threads                    (Requires auth)
PUT     /api/threads/{id}               (Owner or Admin only)
DELETE  /api/threads/{id}               (Owner or Admin only)
GET     /api/threads/search?q=keyword
GET     /api/threads/user/{userId}
```

### Comment Endpoints
```
GET     /api/threads/{threadId}/comments?page=0&size=10
POST    /api/threads/{threadId}/comments             (Requires auth)
PUT     /api/comments/{id}                           (Owner or Admin only)
DELETE  /api/comments/{id}                           (Owner or Admin only)
```

### Topic Endpoints
```
GET     /api/topics
GET     /api/topics/{id}
GET     /api/topics/{id}/threads?page=0&size=10
```

---

## 📊 Request/Response Format

### Create Thread Request
```json
POST /api/threads
{
    "title": "How to learn Spring Boot?",
    "body": "I'm new to Spring Boot. Where should I start?",
    "topicId": 1,
    "visibility": "PUBLIC"
}
```

### Thread Response
```json
{
    "status": "success",
    "message": "Thread created successfully",
    "data": {
        "id": 1,
        "title": "How to learn Spring Boot?",
        "body": "I'm new to Spring Boot. Where should I start?",
        "createdBy": {
            "id": 1,
            "username": "john",
            "email": "john@example.com",
            "fullname": "John Doe",
            "avatar": null
        },
        "topic": {
            "id": 1,
            "name": "General Discussion",
            "description": "General forum discussion",
            "icon": "💬",
            "threadCount": 5,
            "commentCount": 12
        },
        "visibility": "PUBLIC",
        "commentCount": 0,
        "viewCount": 1,
        "createdAt": "2024-01-01T10:00:00",
        "updatedAt": "2024-01-01T10:00:00"
    }
}
```

### Create Comment Request
```json
POST /api/threads/{threadId}/comments
{
    "body": "Great question! Start with the official tutorial."
}
```

### Comment Response
```json
{
    "id": 1,
    "body": "Great question! Start with the official tutorial.",
    "createdBy": { ... },
    "createdAt": "2024-01-01T10:05:00",
    "updatedAt": "2024-01-01T10:05:00",
    "replies": []
}
```

---

## 🔐 Security Rules

### Auth Required
```
POST   /api/threads           ✅ User, Admin
PUT    /api/threads/{id}      ✅ Owner or Admin
DELETE /api/threads/{id}      ✅ Owner or Admin
POST   /api/threads/{id}/comments    ✅ User, Admin
```

### Ownership Check
```java
// In ServiceImpl
if (!entity.getCreatedBy().getId().equals(userId) && !isAdmin(userId)) {
    throw new ValidationException("Only owner or admin can perform this action");
}
```

---

## ⚙️ Implementation Details

### 1. Service Layer Pattern

**ThreadService.java:**
```java
public interface ThreadService {
    Page<ThreadResponse> getThreads(Pageable pageable);
    ThreadResponse getThreadById(Long id);
    ThreadResponse createThread(ThreadCreateRequest request, Long userId);
    ThreadResponse updateThread(Long id, ThreadUpdateRequest request, Long userId);
    void deleteThread(Long id, Long userId);
}
```

**ThreadServiceImpl.java:**
- Handles business logic
- Validates permissions
- Updates related entities (e.g., topic thread count)
- Uses mappers for DTO conversion
- Transactional for data consistency

### 2. Repository Optimization

**N+1 Query Prevention:**
```java
@EntityGraph(attributePaths = {"createdBy", "topic"})
Page<Thread> findByStatus(ThreadStatus status, Pageable pageable);
```

**Search with Keyword:**
```java
@Query("SELECT t FROM Thread t WHERE ... LOWER(t.title) LIKE LOWER(CONCAT('%', :keyword, '%'))")
Page<Thread> searchByKeyword(@Param("keyword") String keyword, ...);
```

### 3. Validation

**Request DTOs:**
```java
@NotBlank(message = "{thread.title.notBlank}")
@Size(min = 3, max = 255, message = "{thread.title.size}")
private String title;
```

**Messages (i18n):**
```properties
thread.title.notBlank=Thread title is required
thread.title.size=Thread title must be between 3 and 255 characters
```

### 4. Error Handling

**Global Exception Handler:**
```java
@ControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse> handleNotFound(...) {
        return ResponseEntity.status(404).body(ApiResponse.error(...));
    }
}
```

---

## 🧪 Testing

### Unit Test Example
```java
@Test
public void testCreateThread() {
    ThreadCreateRequest request = new ThreadCreateRequest(...);
    ThreadResponse response = threadService.createThread(request, userId);
    
    assertNotNull(response.getId());
    assertEquals(request.getTitle(), response.getTitle());
}
```

### Integration Test
```bash
mvn test
```

---

## 📝 Code Review Checklist (per spring-boot.md)

✅ **Applied:**
- Single Responsibility (Service ≠ Controller ≠ Repository)
- Transaction management (`@Transactional`)
- N+1 query prevention (`@EntityGraph`)
- Permission checks (ownership validation)
- Error handling (custom exceptions)
- i18n messages
- Clean naming conventions
- Logging (SLF4J)

---

## 🚀 Running Locally

### Prerequisites
```bash
Java 21+
MySQL 8.0+
Maven 3.9+
```

### Setup Database
```sql
CREATE DATABASE forum_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'forum_user'@'localhost' IDENTIFIED BY 'password';
GRANT ALL PRIVILEGES ON forum_db.* TO 'forum_user'@'localhost';
FLUSH PRIVILEGES;
```

### Run Backend
```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=dev
# http://localhost:8080
```

### Test Endpoint
```bash
curl http://localhost:8080/api/threads
```

---

## 📚 Files Created

| File | Purpose |
|------|---------|
| `enums/ThreadStatus.java` | Thread states |
| `enums/Visibility.java` | Public/Private |
| `entity/Topic.java` | Topic model |
| `entity/Thread.java` | Thread model |
| `entity/Comment.java` | Comment model |
| `dto/request/ThreadCreateRequest.java` | Create thread DTO |
| `dto/request/ThreadUpdateRequest.java` | Update thread DTO |
| `dto/request/CommentCreateRequest.java` | Create comment DTO |
| `dto/response/ThreadResponse.java` | Thread response DTO |
| `dto/response/CommentResponse.java` | Comment response DTO |
| `dto/response/TopicResponse.java` | Topic response DTO |
| `repository/ThreadRepository.java` | Thread data access |
| `repository/CommentRepository.java` | Comment data access |
| `repository/TopicRepository.java` | Topic data access |
| `service/ThreadService.java` | Thread service interface |
| `service/impl/ThreadServiceImpl.java` | Thread service impl |
| `service/mapper/ThreadMapper.java` | Thread DTO mapper |
| `service/CommentService.java` | Comment service interface |
| `service/impl/CommentServiceImpl.java` | Comment service impl |
| `service/mapper/CommentMapper.java` | Comment DTO mapper |
| `service/TopicService.java` | Topic service interface |
| `service/impl/TopicServiceImpl.java` | Topic service impl |
| `controller/ThreadController.java` | Thread REST API |
| `controller/CommentController.java` | Comment REST API |
| `controller/TopicController.java` | Topic REST API |
| `security/SecurityUtils.java` | Get current user |
| `i18n/messages_en.properties` | English messages |
| `i18n/messages_vi.properties` | Vietnamese messages |

**Total: 28 new files**

---

## 🔗 Integration with Frontend

Frontend expects responses in this format:
```json
{
    "status": "success",
    "message": "...",
    "data": { ... }
}
```

All endpoints handled by frontend services:
- `threadService.fetchThreads()` → GET /api/threads
- `threadService.createThread()` → POST /api/threads
- `commentService.createComment()` → POST /api/threads/{id}/comments

---

## ⚠️ Important Notes

1. **User Authentication:** Secured by `@PreAuthorize` annotations
2. **Soft Deletes:** Threads/Comments marked as deleted, not removed
3. **Pagination:** All list endpoints paginated (page, size parameters)
4. **Entity Relationships:** Uses `@EntityGraph` to prevent N+1 queries
5. **Validation:** Bean Validation + custom business logic
6. **Transactions:** Services marked `@Transactional` for consistency

---

## 📖 Next Steps

1. **Initialize Database:** Run flyway/liquibase migrations
2. **Seed Data:** Add sample topics via DataInitializer
3. **Test API:** Use Postman/Insomnia collections
4. **Frontend Integration:** Connect to running backend
5. **Deploy:** Docker or server deployment

---

**Backend ready for integration! 🎉**
