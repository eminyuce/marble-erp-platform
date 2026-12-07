# Agent instructions

These rules are tool-agnostic. Cursor, Claude, GitHub Copilot, and any other assistant follow the same documents. This file is the entry point; it does not replace the linked standards.

- Development standards (12 mandatory rules and the feature checklist): [docs/DEVELOPMENT_STANDARDS.md](docs/DEVELOPMENT_STANDARDS.md)
- Architecture and clean-code rules: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)
- UI/UX design system and page inventory: [docs/UI_UX_STANDARDS.md](docs/UI_UX_STANDARDS.md)

## Agent references

Read these two directories before changing this repository. They are the project rules for agents.

### [`.agents`](.agents)

Skills and the shared Java rule:

- [`.agents/skills/erp-ui-standards/SKILL.md`](.agents/skills/erp-ui-standards/SKILL.md) — UI, lists, Tabulator, and field language
- [`.agents/skills/erp-page-crud-protocol/SKILL.md`](.agents/skills/erp-page-crud-protocol/SKILL.md) — full-page create and edit; no modal forms
- [`.agents/skills/form-error-preservation/SKILL.md`](.agents/skills/form-error-preservation/SKILL.md) — keep submitted values when a form fails
- [`.agents/skills/java-clean-code/SKILL.md`](.agents/skills/java-clean-code/SKILL.md) — Java clean code
- [`.agents/rules/java-clean-code.md`](.agents/rules/java-clean-code.md) — same clean-code rule, short form
- [`.agents/skills/playwright-e2e/SKILL.md`](.agents/skills/playwright-e2e/SKILL.md) — Playwright end-to-end tests
- [`.agents/skills/e2e-page-audit-repair/SKILL.md`](.agents/skills/e2e-page-audit-repair/SKILL.md) — page audit, console errors, and repair
- [`.agents/skills/pr-release-protocol/SKILL.md`](.agents/skills/pr-release-protocol/SKILL.md) — checklist before a pull request
- [`.agents/skills/local-approval-gate/SKILL.md`](.agents/skills/local-approval-gate/SKILL.md) — local test and user approval before pushing to `main`
- [`.agents/skills/tdk-number-format/SKILL.md`](.agents/skills/tdk-number-format/SKILL.md) — TDK number format for screens, Excel, PDF, and other output

### [`.cursor`](.cursor)

Cursor rules that always apply:

- [`.cursor/rules/architecture.mdc`](.cursor/rules/architecture.mdc) — stack, layers, schema, money, and tests
- [`.cursor/rules/version-bump.mdc`](.cursor/rules/version-bump.mdc) — one patch bump per pull request

## Development standards

Every change must follow [docs/DEVELOPMENT_STANDARDS.md](docs/DEVELOPMENT_STANDARDS.md). The 12 mandatory rules and the per-feature checklist in that document are required for UI, API, and data changes.

## Version bump

A version change must never ride along in a feature commit. Pull requests and direct pushes to `main` leave the version lines untouched, so a bump cannot conflict with them.

Code lands on `main` in either of two ways: a pull request is merged, or a developer pushes straight to `main`. Both are normal. Neither one edits the version by hand.

- Source of truth: `pom.xml` `<version>` (`major.minor.patch`). `app.version` in `src/main/resources/application.yml` is that same value. `app.asset-version` stays `${app.version}`.
- `.github/workflows/version-bump.yml` is the only writer of those two lines. After a push to `main` whose tip did not already change the version, the workflow increases the patch by one and pushes that as its own commit. A pull request that changes either line is rejected.
- Do not set `<project><version>`, `app.version`, a template fallback, or a test expectation to a new number. Do not change the Spring Boot parent version for this rule.
- The workflow commit message ends with `[skip version]`, so the bump does not bump itself. If that push races with another landing, the workflow resets to the latest `main` and bumps that tip once. It edits only the two version lines, which feature work does not edit.
- Patch is the default. A landing commit whose message contains `Version: minor` or `Version: major` makes the workflow bump that component instead and reset the lower components. Do not request a major or minor bump unless that release was explicitly asked for.
- Image builds and Docker tags read `pom.xml`. Runtime version comes from Spring Boot `build-info` (`/actuator/info`, system health, deployment console), which the `spring-boot-maven-plugin` `build-info` goal generates from `pom.xml`.

## Architecture

The full rules are in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). In short:

- Stay on Java 25, Spring Boot 4.2.x, Security 7, Hibernate 7, PostgreSQL 16, Flyway 12, and Testcontainers 2. Do not downgrade. UI stays server-rendered Thymeleaf, Tailwind, HTMX, and Alpine.
- Package by layer under `com.ozerler.marble`. Constructor injection only. Business logic and transactions stay in services.
- Schema changes are Flyway only. Money is `BigDecimal`. Do not return JPA entities from services.
- YAML profiles only. No `.env` and no `.properties`. Do not change Spring Session.
- The production Postgres volume name `docker_postgres_data` and the RustFS host path `RUSTFS_DATA_DIR` stay attached to existing data.

## UI/UX

User-visible text is Turkish. New and changed screens follow [docs/UI_UX_STANDARDS.md](docs/UI_UX_STANDARDS.md): shared page layout, the shared DataGrid for interactive business lists, and the documented tokens and components. Do not invent a second design language or a second grid.
