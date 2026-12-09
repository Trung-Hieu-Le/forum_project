# Skills & Development Tools

Automated tools for development workflow in forum_project.

---

## review-code Skill

**File:** [review-code.md](./review-code.md)

Automated code review tool that analyzes code according to:
- Spring Boot standards ([checklist-spring-boot.md](./checklist-spring-boot.md))
- Vue.js standards ([checklist-vue.md](./checklist-vue.md))

### Quick Start

```bash
# Review a file
/review-code backend/src/main/java/com/forum/auth/AuthController.java

# Review pending changes (PR/commit)
/review-code --diff

# Review multiple files
/review-code backend/src/main/java/com/forum/ frontend/src/
```

### Output

Returns severity score and checklist:
- **Critical** — Blocks merge (auth bypass, data loss, XSS)
- **Major** — Recommend fix (logic bug, N+1 query)
- **Minor** — Code quality (naming, style)

Overall score: 0-10 (merge allowed if >= 7.0 and no Critical)

### Integration

- **Before commit** — `/review-code <file>` to catch issues early
- **Before PR** — `/review-code --diff` to ensure score >= 7.0
- **CI/CD** — Run in pipeline to auto-enforce standards

---

## Adding New Skills

When adding development tools:
1. Create new file in `skills/`
2. Document usage, integration, and examples
3. Link from this README
4. Reference in parent documentation/README.md

---

**Last Updated:** 2026-12-09
