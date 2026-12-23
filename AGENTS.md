# Repository Guidelines

## Project Structure & Current State

- `frontend/` contains a React 19, TypeScript, and Vite application managed with npm and `package-lock.json`. `src/App.tsx` routes the pages (`WEB-APP` in the feature list): `/` introduces MaxFlow Racer; `/playground` is the local, fixture-backed single-player max-flow playground (path selection, manual residual editing, Undo, staged final answers). On the real API, `/host/games` is the host's My games page with the game editor, `/host/sessions/:sessionId` is the host's projector lobby with the join QR code, `/join` lets a player join with the game PIN (also from `/join?pin=042719`) and a nickname, and `/lobby` is the player's lobby, avatar picker, Leave button (only before round 1, WEB-10), countdown, and round status. When the live connection drops, both live pages count down to the next try and show 'Reconnected' once it is back; the host also sees when the game would close without them, and a tab left on an old game says that the player joined another one (WEB-8). The host can end the game for everyone from the top bar and is warned 10 minutes before a game closes after 8 hours without a round, both pages say why a game ended, and a hidden tab stays connected (WEB-9). `apiFetch` sends the temporary `X-Owner-Id` header from `VITE_DEV_OWNER_ID` (default 1) until HOST-AUTH. Playing a round on the real API is not implemented yet (WEB-7). In development, Vite forwards `/api` to the backend on port 8080, so the browser sees one origin; `npm --prefix frontend run dev:phone` does the same over HTTPS on the local network, so a phone can join.
- `backend/` contains a Java 21 / Spring Boot 4.1 Maven application with domain graph generation, PostgreSQL persistence (Spring Data JPA, Flyway), the problem preview and saved-problem endpoints (`/api/problem-previews`, `/api/problems/{id}`), game configuration CRUD (`/api/game-configurations`), launching and reading live sessions with 6-digit join codes (`/api/sessions`, the `livesession` module, LIVE-SESSION LS-1), players joining the lobby with the game PIN and a nickname, their lobby view and avatar change, leaving the lobby for good (`DELETE /api/seats/me`, LS-9, FR-113), and the host's player list and removal (`/api/join-codes`, `/api/seats`, `/api/sessions/{id}/players`, LS-2), the host starting each round's 5-second countdown, with round times and `serverTime` in the host's and players' views (`/api/sessions/{id}/rounds/{n}/start`, LS-4e), and ending rounds by the host, by a scheduled deadline job, or once everyone has finished, which closes and scores the attempts and finishes the game after its last round (`/api/sessions/{id}/rounds/{n}/end`, LS-4f), each round's results and the game's standings and final results for the host and for players (`/api/sessions/{id}/rounds/{n}/results`, `/api/sessions/{id}/results`, `/api/seats/me/rounds/{n}/results`, `/api/seats/me/results`, LS-4g), shared HTTP error handling, and Springdoc OpenAPI. Hosts are identified by a temporary `X-Owner-Id` header until HOST-AUTH; players are identified by the `mfr_seat` seat cookie, whose token is stored only as a digest; it lasts 12 hours, and the server accepts it until 1 hour after the game ends (LS-7e), so a player who drops out gets the same seat and exact position back. The gameplay module has the player-attempt domain and use cases (GAMEPLAY-CORE), saves attempts in Postgres (LS-3: Flyway V4, found by round and player, with conditional saves), and lets a seated player play their round over HTTP (LS-5): `GET /api/seats/me/rounds/{n}/attempt` gives the round's graph and the player's exact position, but only once the round's countdown is over, and `POST .../attempt/{moves, undo, redo, move-to-step, restart, final-answer}` act on it, with retries answered from their recorded reply even after the round ends; a verified finish ends the round once every active player has finished (ALL_FINISHED). Rounds also end on time through the deadline job (LS-4f). Live updates go out over STOMP on a WebSocket at `/api/live` (LS-6): players joining, changing avatar, and being removed, each round's countdown and end with its results, and the game's final results reach the host and the players; the host alone also hears the live scoreboard after each verified finish and which players are connected. When no live page of the host watches the game (LS-7), a running round goes on; players are told after 2 minutes, and after 7 minutes, once no round is running, the game closes as `FINISHED` with end reason `HOST_LEFT`, keeping its results and freeing its PIN. The host can also end the game at any moment (`POST /api/sessions/{id}/end`, LS-8, FR-101), which ends and scores a running round with it (`ENDED_BY_HOST`, or `COMPLETED` if that was the last round), and a game in which no round has started for 8 hours since its launch or its last round's end closes by itself (`OPEN_TOO_LONG`). Both game views (`GET /api/sessions/{id}`, `GET /api/seats/me`) carry `hostAwaySince`, `closesAt`, and `endReason`; the host's also has `openUntil`, when those 8 hours are over. Moves stay on HTTP. The event contract is in `docs/api/live-events.md`. Authentication and the multiplayer gameplay screen are not implemented.
- `docs/requirements/functional-requirements.md` defines gameplay and identity requirements using stable `FR-###` identifiers.
- `docs/requirements/non-functional-requirements.md` defines correctness, security, deployment, and performance targets using `NFR-###` identifiers.
- `docs/requirements/attempt-versioning-and-undo.md` describes submitted snapshots, immutable augmentation history, concurrency, and Undo behavior.
- `docs/architecture/entity-relationship-design.md` and `docs/architecture/max-flow-racer.dbml` describe the database design; keep them consistent with the Flyway migrations.
- `docs/feature_list.json` tracks the features in planned order and the one currently in development: its `FR-###`/`NFR-###` IDs, agreed decisions, open questions, and per-step status and acceptance criteria. Read it before continuing feature work, and update a task's status and criteria when a step is finished or a decision changes.
- `docs/design/color-system.md` defines the Cobalt & Slate light/dark tokens, interaction states, and accessibility checks. Light remains the default; a theme switch is not implemented. `docs/design/stitch-prompts.md` holds the Google Stitch prompts and UI rules for the design mockups.
- `docs/architecture/system-architecture.md` records the React / Spring Boot modular monolith / PostgreSQL architecture and Azure deployment direction. Capacity remains an unverified target.
- User stories and acceptance criteria are maintained by the project owner in Jira. Do not duplicate that backlog in repository documents unless requested. Refine backend boundaries and domain transitions as each story needs them.

## Build, Test, and Development Commands

Use Node.js 24, npm 11, Java 21, and Maven 3.8.7 or newer. Run the following commands from the **repository root**; there is no root `package.json`.

| Command | Purpose |
| --- | --- |
| `npm --prefix frontend ci` | Install frontend dependencies from the lockfile |
| `npm --prefix frontend run dev` | Start the frontend, normally at `http://localhost:5173` |
| `npm --prefix frontend run build` | Type-check and build the frontend |
| `npm --prefix frontend run lint` | Run frontend ESLint checks |
| `npm --prefix frontend run test:run` | Run Vitest unit/component tests once |
| `npm --prefix frontend test` | Run Vitest in watch mode |
| `npm --prefix frontend run test:e2e` | Run Playwright journeys in Chromium and Firefox |
| `npm --prefix frontend run api:sync` | Export the backend contract and regenerate frontend API code |
| `npm --prefix frontend run api:generate` | Generate from the saved contract without a running backend |
| `npm --prefix frontend run api:check` | Detect backend-contract and generated-code drift |
| `npm --prefix frontend run api:test` | Verify generated types/hooks using a temporary fixture |
| `mvn -f backend/pom.xml test` | Run backend tests |
| `mvn -f backend/pom.xml package` | Build the backend artifact |
| `mvn -f backend/pom.xml spring-boot:run` | Start the backend, normally on port 8080 |

Alternatively, `cd frontend` before using plain `npm run ...`. Install browser binaries from that directory with `npx playwright install chromium firefox`.

- API export/check needs Java, Maven, free localhost ports 18080 (HTTP) and 19001 (JMX), `.env.dev`, and the dev Postgres running (`docker compose --env-file .env.dev up -d`). The script starts and stops its own backend; ordinary frontend development does not need API export.
- The Maven wrapper (`backend/mvnw`, configured in `backend/.mvn/wrapper/maven-wrapper.properties`) downloads the pinned Maven 3.10.0 on first use; from `backend/`, `./mvnw verify` runs the full build. Installed `mvn -f backend/pom.xml ...` commands remain equivalent.
- With the `dev` profile (`scripts/dev-backend.sh`), Swagger UI is at `http://localhost:8080/swagger-ui.html` and the JSON contract is at `/v3/api-docs`. API docs are off by default in every other profile.
- See [frontend setup](frontend/README.md) and [backend setup](backend/README.md) for environment configuration, generation, and troubleshooting.

## Frontend Stack & Code Organization

- Use React Router for declarative routing and the existing single TanStack Query provider in `frontend/src/main.tsx`. Do not introduce another router or duplicate QueryClient providers.
- Use TanStack Query for HTTP server state, React state or `useReducer` for local selections and unsubmitted graph edits, and React Hook Form with Zod / `zodResolver` for forms and structural validation.
- Use Tailwind CSS v4 through its Vite plugin, existing CSS theme variables, shadcn/ui with Radix primitives, and Lucide React icons. Reuse `frontend/src/components/ui/`; add further shadcn components as needed from `frontend/` with `npx shadcn add <component>`.
- React Flow (`@xyflow/react`) and its stylesheet are installed. The prototype uses it for residual/original graph views, ordered path selection, manual final-answer selection, and snapshot replacement; browser journeys cover its current fixture-backed behavior.
- Keep shared UI in `src/components/`, group feature-specific code with its feature as it grows, and keep handwritten transport logic in `src/api/http.ts`. Avoid placing the entire prototype in `App.tsx`.
- `@/` imports resolve to `frontend/src/` in TypeScript, Vite, and Vitest.
- `frontend/openapi.json` and `frontend/src/api/generated/` are generated artifacts. Do not hand-edit them or invent backend endpoints to populate them. Change backend controllers/DTOs, run `api:sync`, and commit the contract and generated output together. The client is generated one folder per backend module, named by each controller's `@Tag` (`problems`, `game-configurations`, `live-sessions`, `gameplay`); a new controller declares its module's tag, which `OpenApiContractTest` enforces.
- Generated types are compile-time contracts, not runtime validation. WebSocket event definitions remain separate from OpenAPI: `docs/api/live-events.md` describes the live events, whose data reuses the generated response types.

## Frontend Prototype Guidelines

- Work follows the feature order in `docs/feature_list.json`. For frontend prototype screens, implement the requested screens and interactions incrementally; do not expand a frontend task into backend, authentication, database, or cloud deployment work without corresponding scope.
- Use deterministic fixtures and local simulated state where backend capabilities are missing. Keep them separate from production API integration, and document which interactions are simulated. Do not claim real multiplayer, durable storage, authentication, or reconnection from a local demonstration.
- MSW is currently configured for Node-based tests only. If browser API mocking is needed, configure it explicitly for development; do not enable request interception unconditionally in production.
- Preserve manually entered residual capacities; do not silently correct the displayed graph (FR-055, FR-062). Undo restores the exact prior player-entered snapshot, including incorrect Challenge Mode values (FR-071, FR-072).
- Challenge Mode must not reveal mathematical correctness before final submission (FR-075). Keep structural form validation distinct from solution validation.
- The backend remains authoritative over deadlines, scoring, authorization, correctness, and durable acknowledgments. Prototype timers or simulated saves do not establish those guarantees (FR-042, NFR-015).
- Make direction, capacity, selection, and forward/backward residual edges visually distinguishable. Support keyboard interaction and visible focus; host views should remain readable on a projector (NFR-043, NFR-044, NFR-045).
- Do not settle unresolved gameplay rules, domain transitions, or API contracts through incidental UI choices. Keep assumptions explicit and preserve existing requirement IDs.

## Coding Style & Naming Conventions

- Use TypeScript, two-space indentation, single quotes, and no semicolons in handwritten frontend code. Preserve shadcn CLI source conventions where appropriate.
- Use Java 21, four-space indentation, and standard Java naming in new backend source.
- Terminology: never use the word "arc". A residual edge is a **forward edge** (same direction as the original edge, `ResidualDirection.FORWARD`) or a **backward edge** (opposite direction, `BACKWARD`); "residual edge" covers both. Use this in identifiers, messages, tests, and documentation. Player-facing messages write `Edge a->b` in the direction the edge points, with S and T for the source and sink, and never say "reverse". Older prototype code and documents that still say "arc" are renamed only as a scheduled refactor.
- ESLint is configured for the frontend; no repository-wide formatter is configured. Keep configuration changes scoped to the tools being used.
- Follow the existing Markdown style: descriptive headings, hyphen bullets, fenced code blocks with language labels, and lowercase hyphen-separated documentation filenames.
- Keep package and lockfile updates together. Check installed library APIs rather than assuming older major-version examples apply; for example, MSW 3 uses `onUnhandledFrame` in its test-server options.

## Testing Guidelines

- Vitest discovers `frontend/src/**/*.test.ts` and `*.test.tsx`, using jsdom, React Testing Library, user-event, and jest-dom. Shared cleanup and MSW lifecycle setup live in `frontend/src/test/setup.ts`; per-test handlers use `server.use(...)` from `src/test/server.ts`.
- Playwright discovers specs under `frontend/e2e/` and starts Vite at `http://127.0.0.1:4173`. Persistent fixture-backed journeys cover graph interactions, three-step final answers, light/dark contrast, restrained hover, and responsive layouts. Touch-specific journeys run in Chromium and are explicitly skipped in Firefox; these checks do not establish real backend behavior.
- Add meaningful interaction tests alongside implemented behavior: form feedback, path selection, manual capacity edits, Undo snapshots, and Challenge Mode feedback restrictions. Test browser interactions in real browsers where graph geometry matters.
- For frontend changes, run lint, build, and relevant Vitest tests. Run relevant Playwright journeys when added; distinguish fixture-backed UI checks from tests against real backend behavior.
- When API contracts or generation change, run `api:test` and `api:check`. Run backend tests when backend code changes.
- Backend CI (`.github/workflows/backend-ci.yml`) runs `./mvnw -B -ntp verify` on every pull request into `main` or `dev`. `verify` runs the tests (Testcontainers needs Docker) and `jacoco:check`, which fails when backend line or branch coverage is below `coverage.minimum` (0.80) in `backend/pom.xml`; the job summary shows the coverage table, and on pull requests from this repository `madrapps/jacoco-report` comments the overall and changed-file coverage (instruction coverage, for information only; `jacoco:check` remains the gate). Run `./mvnw verify` locally before opening a pull request.
- The gameplay domain and use-case tests cover maximum-flow and minimum-cut checking, backward edges, active-branch replay, stale revisions, and duplicate requests, using in-memory gateway fakes. `JpaPlayerAttemptPersistenceAdapterTest` checks attempt persistence against PostgreSQL: exact round trips, retries after a reload, racing saves, and rows that never change. `GameplayControllerTest` checks the HTTP contract and error statuses with mocked use cases, and `GameplayApiIntegrationTest` plays a Guided round end to end over HTTP against PostgreSQL: players join with the PIN, read the graph, play the reference solver's moves, finish, see the round end as ALL_FINISHED, and get a retried answer's recorded verdict after the end. Treat latency and concurrency figures as acceptance targets until reproducibly measured.
- For documentation-only changes, verify requirement references, relative links, and consistency; application tests are unnecessary.

## Commit & Pull Request Guidelines

- AI agents commit only when the user explicitly asks in their message. This covers anything that creates, amends, or rewrites commits, including merges and fast-forwards. Approving a plan, finishing a step, or passing tests is not a request to commit: report the finished work, optionally propose a commit message, and ask first.
- Use concise, imperative subjects with a relevant scope, such as `feat(frontend): prototype the player graph view` or `docs: update development instructions`.
- Describe the behavior changed, reference affected requirement IDs or Jira stories when available, and state validation performed. Include screenshots for UI changes.
- Identify AI co-authors when applicable. Keep unrelated changes separate, preserve existing user work, and explicitly flag simulated behavior and unresolved design decisions.
