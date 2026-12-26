# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

`AGENTS.md` is the single source of truth for project structure, commands, stack rules, prototype guidelines, coding style, testing, and commit conventions. Follow it exactly; it is imported here:

@AGENTS.md

## Running a Single Test

Run from the repository root:

```bash
# Frontend (Vitest): filter by file path and/or test name
npm --prefix frontend run test:run -- src/features/gameplay/moves.test.ts
npm --prefix frontend run test:run -- -t "undo"

# Frontend (Playwright): one spec, one browser
npm --prefix frontend run test:e2e -- e2e/playground.spec.ts --project=chromium

# Backend (Maven Surefire): one class or one method
mvn -f backend/pom.xml test -Dtest=OpenApiContractTest
mvn -f backend/pom.xml test -Dtest='OpenApiContractTest#methodName'
```

## Backend Layout

Backend packages under `backend/src/main/java/io/github/cellul4r/max_flow_racer/` are organized by feature module (`problem`, `gameconfiguration`, `gameplay`, `livesession`, `account`), each split into `domain`, `application` (use cases and gateways; `livesession` keeps its player-facing errors in `application/error`, `gameplay` in `application/exception`), `infrastructure` (persistence adapters and JPA entities), `presentation` (controllers), and `framework/config` (`@Configuration` classes that register the use cases and adapters as `@Bean`s; no `@Component`/`@Service` scanning). Inside `livesession`, the crowded layers are grouped by topic, with the same names in each: `game` (launch, the game itself, its PIN and host-absence rules), `player` (joining, seats, lobby), `round` (start, end, deadlines), `results` (scores, standings, scoreboard), and in `application` also `host` (the host's presence, closing games) and `live` (who may listen). So a round's use cases are in `application/round`, their gateways in `application/gateway/round`, their errors in `application/error/round`, and their domain types in `domain/round`. The six sealed error categories stay in `application/error` itself, because Java keeps a sealed type and its subclasses in one package; the adapters that implement gameplay's ports are in `infrastructure/persistence/gameplay`. Shared test fakes and fixtures for the use cases are in the test package `livesession/application/support`. Put a new class in its topic, not beside the topic folders. `gameplay` has its attempt persistence adapter, `GameplayConfiguration`, and the player's attempt endpoints in `GameplayController` (LS-5), whose `GameplayExceptionHandler` maps its errors (its own and the domain's) to 400, 401, 404, and 409. It reaches `livesession` only through ports that `livesession` implements, so it never depends on it: `RoundProblemGateway` (a round's graph and mode), `ActiveRoundGateway` (whether a round has started and is open), `RoundDoorGateway` (saves held against the round ending), `PlayerFinishedGateway` (after each verified finish: the host's live board, then the end of the round once everyone has finished), `WrongFinalAnswerGateway` (after each wrong final answer: the host's live board, which counts it), and `PlayerRoundGateway` (the seat cookie and round number to the player's own attempt). The seat cookie's name lives in `shared/presentation/PlayerSeatCookie` for both modules; in the other direction, `livesession`'s end-round transaction reads and closes a round's attempts through gameplay's `RoundAttemptsGateway` (LS-4f), and its results pages read them the same way (LS-4g), so only gameplay touches `player_attempts`. `livesession` (named apart from Spring's HTTP sessions) launches sessions from saved configurations and lets players join their lobby; it depends on `gameconfiguration`, never the other way round. Its errors extend one of five sealed categories (invalid input, seat required, not found, conflict, unavailable), which `LiveSessionExceptionHandler` maps to 400, 401, 404, 409, and 503, so a new error needs no handler change. Its live updates (LS-6) live in `livesession/presentation/live`: `LiveAccessInterceptor` checks STOMP's CONNECT (seat cookie or `X-Owner-Id`) and each SUBSCRIBE, `LiveTopics` names the game and host topics, and `StompLiveUpdatesPublisher` implements the `LiveUpdatesGateway` port that livesession's use cases call after their change is committed (a gameplay finish reaches it through `PlayerFinishedGateway`); `LiveConnectionListener` passes Spring's connect and disconnect events to `TrackPlayerConnectionUseCase`, which keeps players' connections in `infrastructure/live/InMemoryPlayerConnections` behind `PlayerConnectionsGateway`, and host-topic subscriptions to `TrackHostPresenceUseCase`, which stores since when a game's host is away. Host recovery (LS-7): the rules live in the domain's `HostAbsence` (2-minute grace, 5-minute suspension) and `GameSession`; each `RoundTimerJob` tick runs `CloseAbandonedGamesUseCase`, which tells players and closes games, and then `CloseIdleGamesUseCase`, which closes games in which no round has started for 8 hours (LS-8, `GameSession.IDLE_LIMIT`); `EndGameByHostUseCase` is the host's "End game", and `JpaRoundEndingAdapter` ends the running round and the game in one transaction; every early closing is a `GameClosing` (when and why); `HostPresenceLocks` keeps one game's "away" and "back" in order. `SeatLifetime` holds how long a seat works after its game, and `ParticipantJpaRepository.findWorkingSeat` is the only lookup by seat token. `LiveUpdatesConfiguration` registers the endpoint, broker, and publisher; the event contract is in `docs/api/live-events.md`. `account` (HOST-AUTH) registers hosts: `RegisterAccountUseCase` checks the email and password with the domain's `Email` and `Password`, hashes the password through the `PasswordHasher` port before any database work, and saves both through `CreateAccountGateway`; `infrastructure/security` has `Argon2PasswordHasher` and, around it, `LimitedPasswordHasher`, which lets only a few hashes run at once. No other module depends on it yet, and saved games have no foreign key to accounts until HA-3. Never put a typed password in an error, a log, or a `toString()`. Application-wide beans such as the `Clock` live in `config/`. So does `SecurityConfiguration`, Spring Security's filter chain in front of every controller, which lets every request through until HOST-AUTH HA-3 closes the URLs that are not listed as open; Spring Session keeps logins in the tables of V9. Cross-cutting HTTP error handling lives in `shared/presentation/error`. Keep domain code free of Spring/JPA dependencies and add new features following the same layering.

## Local Database

The backend persists to PostgreSQL with Spring Data JPA and Flyway migrations in `backend/src/main/resources/db/migration/`, and tests it with Testcontainers.

- Copy `.env.dev.example` to `.env.dev`, then start Postgres (and pgAdmin on `127.0.0.1:5050`) with `docker compose --env-file .env.dev up -d`.
- Run the backend against it with `scripts/dev-backend.sh`, which imports `.env.dev` and activates the `dev` Spring profile.
- The application always runs with a database. Persistence tests and the full-context tests (via `support/PostgresContainerTest`) need a running Docker daemon for Testcontainers; API export/check needs `.env.dev` and the dev Postgres.
- Schema changes go in new `V<n>__description.sql` Flyway migrations; never edit an applied migration. Keep `docs/architecture/entity-relationship-design.md` and `max-flow-racer.dbml` consistent with the schema.

## Project Skills

Skills are maintained in `.agents/skills/` (pinned in `skills-lock.json`) and exposed to Claude Code through the `.claude/skills -> ../.agents/skills` symlink. Edit skills in `.agents/skills/`, not through the symlink path.

- [frontend-design](.agents/skills/frontend-design/SKILL.md): visual direction and typography for new or reshaped UI. Respect `docs/design/color-system.md` tokens.
- [ui-ux-pro-max](.agents/skills/ui-ux-pro-max/SKILL.md): searchable UI/UX guidance on layout, accessibility, palettes, and charts.
- [vercel-react-best-practices](.agents/skills/vercel-react-best-practices/SKILL.md): React performance patterns. Ignore Next.js-specific rules; this is a Vite SPA.
- [tanstack-query-best-practices](.agents/skills/tanstack-query-best-practices/SKILL.md): server-state, caching, and mutation patterns. Use the existing single `QueryClient` and the generated hooks in `src/api/generated/`.
- [grilling](.agents/skills/grilling/SKILL.md) / [grill-me](.agents/skills/grill-me/SKILL.md): interview-style stress test of a plan or design. `grill-me` is user-invoked only.
- [test-driven-development](.agents/skills/test-driven-development/SKILL.md): red-green-refactor for features and bug fixes; see its `writing-good-tests.md`. Use the repository's test commands above (Vitest, Maven), not the skill's generic `npm test` examples.
- [java-springboot](.agents/skills/java-springboot/SKILL.md): Spring Boot 4 controllers, validation, Spring Data JPA, transactions, and configuration. Project rules take precedence: verify with `./mvnw verify` from `backend/` (or installed `mvn -f backend/pom.xml verify`), keep the feature-module layering above, and follow each application gateway's documented transaction ownership (for example, `GameConfigurationRepository` writes run in an adapter-owned transaction). Use cases depend only on the narrow role gateways they call, such as `LoadGameConfigurationGateway`, not on the aggregate repository.
- [modern-web-guidance](.agents/skills/modern-web-guidance/SKILL.md): modern HTML/CSS/client-side JS patterns for frontend work only. Its search/retrieve workflow runs `npx -y modern-web-guidance@latest` and needs network access; the bundled `guides/` can be read offline.
