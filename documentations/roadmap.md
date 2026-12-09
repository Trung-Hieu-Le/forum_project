# Roadmap — Forum Project

Kế hoạch chi tiết: [plans/refactor-plan-2026.md](./plans/refactor-plan-2026.md).

## Tính năng gốc (Phase 1–9): hoàn thành

| Phase | Phạm vi | Trạng thái |
|-------|---------|-----------|
| 1 | Setup, Docker, JWT, Vue scaffold | Done |
| 2 | Auth & user (login/register/password, email verification, Google sign-in) | Done |
| 3 | Thread & Comment, visibility, phân trang | Done |
| 4 | Inbox notification + WebSocket STOMP (qua Kafka) | Done |
| 5 | Search (Elasticsearch) + Kafka + Redis cache | Done |
| 6 | Settings & i18n | Done |
| 7 | Admin dashboard (users, moderation, stats) | Done |
| 8 | Tests & tối ưu | Done (qua refactor P2–P6) |
| 9 | Docs & deployment | Done |

Self-test: [testcases/](./testcases/). API: [api/](./api/README.md). Thiết kế: [design/](./design/README.md).

## Refactor 2026 (P0–P8): hoàn thành

| Giai đoạn | Nội dung |
|-----------|----------|
| P0 Baseline | Chốt trạng thái hiện tại, thêm `.editorconfig`, `.nvmrc`, dọn `.dockerignore` |
| P1 Hotfix bảo mật | Bỏ seed mật khẩu mặc định, siết JWT secret, rate limit sau nginx, lock thread, xoá topic, cổng dịch vụ |
| P2 Nâng nền tảng | Java 25, Spring Boot 4.1, springdoc 3, chỉ Jackson 3, Flyway + `ddl-auto=validate`, `@ConfigurationProperties` |
| P3 Auth | Access token trong bộ nhớ + refresh cookie HttpOnly (rotation/reuse detection), Argon2id (nâng cấp từ bcrypt), test luồng auth |
| P4 Cấu trúc backend | Package-by-feature, record DTO, problem+json, outbox + retry, reindex theo yêu cầu, auth cho WebSocket |
| P5 Tooling frontend | Vite, Pinia 3, ESLint flat + Prettier, Vitest, alias `@` |
| P6 Cấu trúc frontend | Layout là parent route, feature folders, `<script setup>`, đồng bộ TipTap/sanitizer, i18n đầy đủ, bỏ SockJS |
| P7 Docker/k8s | Compose dev/prod, healthcheck, quy trình build/test chỉ bằng Docker, k8s sample |
| P8 Documentations | Đồng bộ docs với code, gộp `frameworks/` vào `skills/`, xoá file lỗi thời |

## Google login

Authorization Code + PKCE: trình duyệt đi tới `/oauth2/authorization/google`, backend xử lý callback và đặt refresh cookie; không còn Google Identity Services / `POST /api/auth/google`. Xem [architecture.md](./architecture.md) và [deployment.md](./deployment.md).
