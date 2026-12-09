# Documentation Index

Reference guide for forum_project development.

---

## Quick Navigation

- **Learning Tracks** — Java/Spring Boot, Vue.js, Docker (bám code dự án)
- **Design (SRS / BD / DD)** — [design/](./design/) — đặc tả & thiết kế as-built
- **Architecture & Design** — System design, components, data flow
- **API Reference** — Markdown + Swagger UI
- **User Guide** — End-user and admin usage
- **Deployment** — Production Docker Compose + K8s samples
- **Frontend Components** — Component catalog
- **Code Review Checklists** — [skills/](./skills/README.md)
- **Testcases** — Manual self-test checklists (Phase 3–8)
- **Refactor plan 2026** — [plans/refactor-plan-2026.md](./plans/refactor-plan-2026.md)

---

## Learning Tracks

- **[learning-java-springboot/](./learning-java-springboot/README.md)** — 16 bài: Java → Spring Boot → Kafka/Redis/ES
- **[learning-vuejs/](./learning-vuejs/README.md)** — 14 bài: JavaScript → Vue 3 → Settings/Admin → TypeScript
- **[learning-docker/](./learning-docker/README.md)** — 9 bài: Docker basics → vận hành thực tế → build/test bằng Docker

---

## Design Documentation (SRS / Basic / Detail)

- **[design/README.md](./design/README.md)** — Index, traceability, module map
- **[design/SRS.md](./design/SRS.md)** — Software Requirements Specification
- **Basic Design:** BD01–BD17 under `design/` (functions, database, integration, nonfunctional)
- **Detail Design:** `design/functions/*/DD-backend-*.md`, `DD-frontend-*.md`

## Architecture & Design

- **[architecture.md](./architecture.md)** — Full stack design (MySQL, ES, Kafka, Redis)
- **[roadmap.md](./roadmap.md)** — Implementation phases and status

---

## API Reference

- **[api/](./api/README.md)** — Markdown endpoint docs
- **Swagger UI:** `http://localhost:8080/swagger-ui` (backend chạy native; nginx 8888 không proxy `/swagger-ui`, `/v3/api-docs`)

---

## User & Deployment

- **[user-guide.md](./user-guide.md)** — How to use the forum (user, moderator, admin)
- **[deployment.md](./deployment.md)** — Production deployment guide (env, SMTP, Google sign-in)
- **[frontend/components.md](./frontend/components.md)** — Vue component catalog

---

## Testcases

- [phase-3-thread-comment.md](./testcases/phase-3-thread-comment.md)
- [phase-4-notifications.md](./testcases/phase-4-notifications.md)
- [phase-5-search.md](./testcases/phase-5-search.md)
- [phase-6-settings-i18n.md](./testcases/phase-6-settings-i18n.md)
- [phase-7-admin.md](./testcases/phase-7-admin.md)
- [phase-8-profile-follow.md](./testcases/phase-8-profile-follow.md)

---

## Skills & Tools

- **[skills/review-code.md](./skills/review-code.md)** — `/review-code` skill
- **[skills/checklist-spring-boot.md](./skills/checklist-spring-boot.md)** — checklist backend
- **[skills/checklist-vue.md](./skills/checklist-vue.md)** — checklist frontend

---

## Plans

- **[plans/refactor-plan-2026.md](./plans/refactor-plan-2026.md)** — Kế hoạch refactor 2026 (P0–P8)

---

## Quick Links

- **Docker setup:** `../docker/README.md`
- **Configuration:** `../docker/CONFIG.md`
- **K8s samples:** `../docker/k8s/`
- **Project README:** `../README.md`

---

**Last Updated:** 2026-12-09
