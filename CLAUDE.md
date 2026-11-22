# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

`AGENTS.md` is the single source of truth for project structure, commands, stack rules, prototype guidelines, coding style, testing, and commit conventions. Follow it exactly; it is imported here:

@AGENTS.md

## Running a Single Test

Run from the repository root:

```bash
# Frontend (Vitest): filter by file path and/or test name
npm --prefix frontend run test:run -- src/features/playground/model.test.ts
npm --prefix frontend run test:run -- -t "undo"

# Frontend (Playwright): one spec, one browser
npm --prefix frontend run test:e2e -- e2e/playground.spec.ts --project=chromium

# Backend (Maven Surefire): one class or one method
mvn -f backend/pom.xml test -Dtest=OpenApiContractTest
mvn -f backend/pom.xml test -Dtest='OpenApiContractTest#methodName'
```

## Backend Layout

Backend packages under `backend/src/main/java/io/github/cellul4r/max_flow_racer/` are organized by feature module (`problem`, `gameconfiguration`), each split into `domain`, `application` (use cases and ports), `infrastructure` (persistence adapters and JPA entities), and `presentation` (controllers). Cross-cutting HTTP error handling lives in `shared/presentation/error`. Keep domain code free of Spring/JPA dependencies and add new features following the same layering.

## Local Database (Work in Progress)

The working tree is adding PostgreSQL persistence (Spring Data JPA, Flyway migrations in `backend/src/main/resources/db/migration/`, Testcontainers-based tests). This supersedes the "persistence is not implemented" note in `AGENTS.md` once committed.

- Copy `.env.dev.example` to `.env.dev`, then start Postgres (and pgAdmin on `127.0.0.1:5050`) with `docker compose --env-file .env.dev up -d`.
- Run the backend against it with `scripts/dev-backend.sh`, which imports `.env.dev` and activates the `dev` Spring profile.
- Persistence tests need a running Docker daemon for Testcontainers.
- Schema changes go in new `V<n>__description.sql` Flyway migrations; never edit an applied migration. Keep `docs/architecture/entity-relationship-design.md` and `max-flow-racer.dbml` consistent with the schema.

## Project Skills

Skills are maintained in `.agents/skills/` (pinned in `skills-lock.json`) and exposed to Claude Code through the `.claude/skills -> ../.agents/skills` symlink. Edit skills in `.agents/skills/`, not through the symlink path.

- [frontend-design](.agents/skills/frontend-design/SKILL.md): visual direction and typography for new or reshaped UI. Respect `docs/design/color-system.md` tokens.
- [ui-ux-pro-max](.agents/skills/ui-ux-pro-max/SKILL.md): searchable UI/UX guidance on layout, accessibility, palettes, and charts.
- [vercel-react-best-practices](.agents/skills/vercel-react-best-practices/SKILL.md): React performance patterns. Ignore Next.js-specific rules; this is a Vite SPA.
- [tanstack-query-best-practices](.agents/skills/tanstack-query-best-practices/SKILL.md): server-state, caching, and mutation patterns. Use the existing single `QueryClient` and the generated hooks in `src/api/generated/`.
- [grilling](.agents/skills/grilling/SKILL.md) / [grill-me](.agents/skills/grill-me/SKILL.md): interview-style stress test of a plan or design. `grill-me` is user-invoked only.
