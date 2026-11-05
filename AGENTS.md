# Repository Guidelines

## Project Structure & Module Organization

- This repository currently contains specifications only; application source, tests, and assets have not been added.
- `docs/functional-requirements.md` defines gameplay and identity requirements using stable `FR-###` identifiers.
- `docs/non-functional-requirements.md` defines correctness, security, deployment, and performance targets using `NFR-###` identifiers.
- `docs/attempt-versioning-and-undo.md` describes attempt persistence, immutable augmentation steps, concurrency, and Undo behavior.
- The planned stack is Java Spring Boot, Docker, Azure Container Apps, and Terraform. Treat these as requirements, not installed tooling.

## Build, Test, and Development Commands

- No package manager, build scripts, test runner, or local application entry point is configured yet.
- Use `rg --files docs` to list specifications and `rg 'FR-071|NFR-016' docs` to locate requirements.
- When introducing implementation tooling, document exact setup, build, run, and test commands alongside its configuration. Do not assume Maven, Gradle, or a frontend framework is already selected.

## Coding Style & Naming Conventions

- Follow the existing Markdown style: descriptive headings, hyphen bullets, and fenced code blocks with language labels.
- Use lowercase, hyphen-separated documentation filenames, such as `attempt-versioning-and-undo.md`.
- Preserve existing requirement IDs; reference them in design changes and implementation notes.
- No source-code indentation rules, formatter, or linter are configured. Establish those conventions with the first implementation.

## Testing Guidelines

- No automated tests or coverage threshold exist yet. For documentation changes, verify requirement references, relative links, and consistency across specifications.
- Future tests should cover reference maximum-flow validation, reverse arcs, active-branch replay, Undo snapshots, stale revisions, duplicate requests, and Challenge Mode feedback restrictions.
- Treat latency and concurrency figures as acceptance targets until reproducible measurements demonstrate them.

## Commit & Pull Request Guidelines

- No Git metadata is present, so historical commit conventions cannot be inferred. Use concise, imperative subjects, for example `docs: clarify undo revision semantics`.
- Describe the change, reference affected requirement IDs or issues, and state validation performed. Include screenshots for future UI changes.
- Identify AI co-authors when applicable. Keep unrelated requirement changes separate and explicitly flag unresolved design decisions.
