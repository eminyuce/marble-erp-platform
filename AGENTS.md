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
- [`.agents/skills/verify-before-github/SKILL.md`](.agents/skills/verify-before-github/SKILL.md) — `./mvnw -B -ntp clean verify` must pass before commit and before push
- [`.agents/skills/tdk-number-format/SKILL.md`](.agents/skills/tdk-number-format/SKILL.md) — TDK number format for screens, Excel, PDF, and other output
- `C:\Users\eminy\LogiLink\wmsai\.agents\skills\turkish-number-spelling\skill.md` — mandatory Turkish number spelling for every page

### [`.cursor`](.cursor)

Cursor rules that always apply:

- [`.cursor/rules/architecture.mdc`](.cursor/rules/architecture.mdc) — stack, layers, schema, money, and tests
- [`.cursor/rules/version-bump.mdc`](.cursor/rules/version-bump.mdc) — one patch bump per pull request

## Development standards

Every change must follow [docs/DEVELOPMENT_STANDARDS.md](docs/DEVELOPMENT_STANDARDS.md). The 12 mandatory rules and the per-feature checklist in that document are required for UI, API, and data changes.

## Quality gate

AI coding agents must successfully complete verification before committing and pushing source code to GitHub. The skill is [`.agents/skills/verify-before-github/SKILL.md`](.agents/skills/verify-before-github/SKILL.md).

`./mvnw -B -ntp clean verify` is that verification. Run it from the repository root. The change is not done, and it is not committed or pushed, until the command exits 0. A narrower test filter does not replace it. Checkstyle warnings and errors stay in the log. The Maven exit code decides the gate.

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

## Notes and description

Every `notes` and `description` field uses the shared TinyMCE HTML editor and accepts HTML.

- Field names: `notes`, `saleNotes`, any name ending in `Notes`, `description`, and any name ending in `Description`. The shared binder is `src/main/resources/static/js/editor-setup.js` with `vendor/tinymce/tinymce.min.js`. A prepared host uses `data-html-notes`.
- The value stored and posted is the editor HTML. Edit screens load that HTML back into TinyMCE. Plain text already in the database still loads.
- Images inside that HTML are uploaded to `/api/v1/media/tinymce/upload` and stored as `/api/v1/media/{id}/content`. Do not persist Base64 or presigned RustFS URLs.
- Detail, print, and other read-only views render it with `notesHtml.render` (`th:utext`). Do not show the raw tags as escaped text.
- `NotesHtml` keeps the editor marks (`p`, `br`, `strong`, `em`, lists, headings, links) and drops script and other unsafe markup.
- Line-item cells inside a `<table>` or `<template>` stay plain inputs. A `select` named `description` stays a select.

## Turkish number spelling

`C:\Users\eminy\LogiLink\wmsai\.agents\skills\turkish-number-spelling\skill.md` is mandatory on every page: list, detail, edit, print, Excel, PDF, e-mail, and other human-readable output. Read that file before changing a screen that shows a number, money amount, date, percent, or measurement. The in-repo summary is [`.agents/skills/tdk-number-format/SKILL.md`](.agents/skills/tdk-number-format/SKILL.md). Where they differ, the skill file above wins.

Apply all of these:

- Thousands are grouped with a dot: `4.567`, `1.250.000`. `999` has no dot.
- The decimal mark is a comma: `15,2`, `1.500,00`. Money shows two fraction digits.
- The percent and per-mille signs sit against the number: `%25`, `‰50`. Do not write `25%` or `% 25`.
- Clock times, money, measures, and statistics use digits. Multi-word numbers written as words stay separate (`iki yüz`), except on invoices, checks, and notes, where the amount in words is closed up: `650,35 (altıyüzelliTL,otuzbeşkr.)`.
- Ordinals written with a suffix have no extra dot: `8'inci`, not `8.'inci`. Distributives are words: `ikişer`, not `2'şer`.
- Do not start a sentence with a digit unless the field is a code, a time, or a measure.
- Dates shown to people are `gg.aa.yyyy` (`11.12.2026`).
- What the person sees is Turkish. The posted form value, JSON, and SQL stay machine format: decimal point, no grouping (`12500.50`), and dates as `yyyy-MM-dd`. `turkish-inputs.js` does that for money, number, and date inputs. Java output goes through `TurkishNumbers`.
