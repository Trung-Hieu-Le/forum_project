# Code Review Guidelines

Code standards and checklists for each framework in forum_project.

---

## Spring Boot (Backend)

**File:** [spring-boot.md](./spring-boot.md)

Comprehensive checklist for Java/Spring Boot code:
- Clean code & conventions
- Error handling & logging
- Transaction management
- Security (Auth, Authorization, JWT, CORS)
- Performance (N+1 queries, pagination)
- Data integrity & validation
- Concurrency & idempotency
- Testing

**Use when:**
- Reviewing backend PRs
- Before committing controller/service/repository changes
- Setting up new endpoints

**Key sections:**
- Severity levels (Critical, Major, Minor)
- Merge blocking rules
- Anti-noise guidelines

---

## Vue.js (Frontend)

**File:** [vuejs.md](./vuejs.md)

Comprehensive checklist for Vue 3 + Vite code:
- Clean code & conventions
- Error handling & debugging
- State management (Pinia)
- Performance (v-for keys, lazy loading, watchers)
- Security (XSS, token management, auth)
- API integration & race conditions
- Form validation & i18n
- Composition API best practices

**Use when:**
- Reviewing frontend PRs
- Before committing view/store/service changes
- Setting up new components or routes

**Key sections:**
- Severity levels (Critical, Major, Minor)
- Merge blocking rules
- Reactivity & composition patterns
- Anti-noise guidelines

---

## How to Use

1. **Read once before coding** — Understand standards for your framework
2. **Reference during review** — Check against relevant sections
3. **Auto-review before commit** — Use `/review-code <file>` to get instant feedback

---

**Last Updated:** 2026-06-19
