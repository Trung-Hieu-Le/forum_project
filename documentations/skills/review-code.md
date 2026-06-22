# Skill: review-code

Auto-review code theo Spring Boot + Vue.js guidelines.

---

## Tổng quan

Skill `review-code` tự động review code dựa trên 2 guideline chính:

- **[frameworks/spring-boot.md](../frameworks/spring-boot.md)** — Backend (Java/Spring Boot)
- **[frameworks/vuejs.md](../frameworks/vuejs.md)** — Frontend (Vue 3)

---

## Cách sử dụng

### Review file cụ thể

```bash
# Backend file
/review-code backend/src/main/java/com/forum/controller/AuthController.java

# Frontend file
/review-code frontend/src/views/auth/Login.vue

# Multiple files
/review-code backend/src/main/java/com/forum/service/UserService.java frontend/src/stores/auth.js
```

### Review git diff (PR/commit)

```bash
# Review pending changes
/review-code --diff

# Review specific commit
/review-code --commit <commit_hash>
```

### Review thư mục

```bash
# Backend folder
/review-code backend/src/main/java/com/forum/

# Frontend folder
/review-code frontend/src/
```

---

## Output Format

Skill trả output theo định dạng sau:

```
## File: <file_path>

### Finding #1
- **Severity:** CRITICAL | MAJOR | MINOR
- **Layer:** Controller/Service/Repository/View/Store/Service
- **Issue:** <mô tả vấn đề>
- **Impact:** <tác động>
- **Fix:** <cách sửa>

---

## Summary
- Critical: X ❌
- Major: Y ⚠️
- Minor: Z ℹ️

## Scoring
- Security/Auth: X/10
- Performance: X/10
- Error Handling: X/10
- **Overall:** X.X/10

## Verdict
🚫 Needs Fix (Critical/Major issues found)
✅ Ready to Merge (No critical, score >= 7.0)
```

---

## Severity Levels

### CRITICAL (Phải fix, chặn merge)

- Auth/Authorization bypass
- Lộ password/token/secret
- SQL Injection, XSS
- Data integrity violation
- Transaction bug gây mất data

### MAJOR (Khuyến cáo fix)

- Logic bug rõ, regression cao
- N+1 query, memory leak
- Missing @Transactional
- Information disclosure (partial)
- Race condition

### MINOR (Code quality, không chặn)

- Convention, naming
- Style, unused import
- Non-critical maintainability

---

## Checklist khi review

### Backend (Spring Boot)

- [ ] **Security**
  - [ ] Auth/Authorization endpoints
  - [ ] JWT validation
  - [ ] CORS config
  - [ ] SQL injection prevention

- [ ] **Data Integrity**
  - [ ] @Transactional trên write operations
  - [ ] Exception handling
  - [ ] Validation (Bean Validation)

- [ ] **Performance**
  - [ ] N+1 queries
  - [ ] Pagination
  - [ ] Query optimization

- [ ] **Code Quality**
  - [ ] No hardcoded secrets
  - [ ] Logging (SLF4J)
  - [ ] Naming conventions
  - [ ] Method length <= 100 lines

### Frontend (Vue 3)

- [ ] **Security**
  - [ ] No v-html with user input
  - [ ] Token refresh logic
  - [ ] Route guards

- [ ] **State Management**
  - [ ] Pinia store proper usage
  - [ ] localStorage sync
  - [ ] No direct mutation

- [ ] **Performance**
  - [ ] v-for with stable :key
  - [ ] Lazy loading
  - [ ] Avoid v-if + v-for

- [ ] **Code Quality**
  - [ ] No console.log debug
  - [ ] Proper error handling
  - [ ] API service abstraction
  - [ ] Naming conventions

---

## Workflow tích hợp

### Trước khi commit

```bash
# Review code trước commit
/review-code <file_thay_đổi>

# Fix issues, sau đó:
git add <files>
git commit -m "Fix code review issues"
```

### Trước khi tạo PR

```bash
# Review toàn bộ diff
/review-code --diff

# Ensure score >= 7.0 trước khi push
git push origin feature-branch
```

### CI/CD Integration

```bash
# In CI script
/review-code backend/ frontend/
# Exit with error nếu critical issues found
```

---

## FAQ

**Q: Skill có chạy tests không?**  
A: Không. Skill chỉ review code logic + security. Vẫn cần chạy `./mvnw test` và `npm run build` riêng.

**Q: Có thể ignore findings nào không?**  
A: Có, nhưng phải nêu lý do trong code comment. Khôngignore CRITICAL.

**Q: Skill review N+1 queries không?**  
A: Có, nó check JPA queries cho @EntityGraph, JOIN FETCH, pagination.

**Q: Workflow nào để review cùng lúc backend + frontend?**  
A: Dùng `/review-code --diff` để review toàn bộ pending changes.

---

**Status:** ✅ Ready to use  
**Last Updated:** 2026-06-19
