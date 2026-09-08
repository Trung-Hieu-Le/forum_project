# Documentation Index

Reference guide for forum_project development.

---

## 📋 Quick Navigation

- **Architecture & Design** — System design, components, data flow
- **Code Review Guidelines** — Spring Boot & Vue.js standards
- **API Reference** — Endpoint definitions
- **Skills & Tools** — Development utilities

---

## 📐 Architecture & Design

- **[architecture.md](./architecture.md)** — System design, components, data flow, security layers
- **[roadmap.md](./roadmap.md)** — Implementation phases and current status

---

## 🧪 Testcases

Manual self-test checklists:

- **[testcases/phase-3-thread-comment.md](./testcases/phase-3-thread-comment.md)** — Auth, thread/comment CRUD, visibility
- **[testcases/phase-4-notifications.md](./testcases/phase-4-notifications.md)** — Inbox + WebSocket

---

## 📚 Frameworks

Code review guidelines by technology stack:

### Backend (Spring Boot 3 + Java 21)

- **[frameworks/spring-boot.md](./frameworks/spring-boot.md)** — Backend standards, checklist, security, performance, testing
  - Clean code, comment guidelines
  - Error handling & logging
  - Transaction management
  - Security & authorization (JWT, CORS, Spring Security)
  - Performance & query optimization
  - Data integrity & validation

### Frontend (Vue 3 + Vite)

- **[frameworks/vuejs.md](./frameworks/vuejs.md)** — Frontend standards, checklist, security, performance
  - Clean code, comment guidelines
  - Error handling & debugging
  - State management (Pinia)
  - Performance (v-for keys, lazy loading)
  - Security (XSS, token management, auth)
  - API integration & race conditions

---

## 🔧 API Reference

- **[api/auth.md](./api/auth.md)** — Authentication API endpoints, request/response examples, error codes
- **[api/notifications.md](./api/notifications.md)** — Inbox notifications REST + WebSocket contract

---

## 🛠️ Skills & Tools

Development utilities and automation:

- **[skills/review-code.md](./skills/review-code.md)** — Automated code review tool
  - Usage: `/review-code <file>` or `/review-code --diff`
  - Severity levels & checklist
  - Integration with git workflow

---

## 📖 How to Use This Documentation

1. **Before coding:** Read relevant framework guide (Spring Boot or Vue.js)
2. **During development:** Reference checklist for your layer (Controller/Service, View/Store, etc.)
3. **Before commit:** Run `/review-code <file>` to auto-review
4. **Before PR:** Ensure `/review-code --diff` returns >= 7.0 score
5. **Before merge:** Check all CRITICAL issues are resolved

---

## 🚀 Quick Links

- **Docker setup:** `../docker/README.md`
- **Configuration:** `../docker/CONFIG.md`
- **Project setup:** Root `README.md`

---

**Last Updated:** 2026-08-27
