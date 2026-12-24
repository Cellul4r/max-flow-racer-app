# MaxFlow Racer frontend

## Prerequisites and setup

Use Node.js 24 and npm 11 (verified with Node 24.12.0 and npm 11.6.2).
Java 21 and Maven 3.8.7 or newer are also needed for backend API export.

From the repository root:

```bash
cd frontend
npm ci
npx playwright install chromium firefox
npm run dev
```

On Linux, if browser system libraries are missing, install the dependencies listed by Playwright (`npx playwright install-deps chromium firefox`).
Vite prints the development URL, normally `http://localhost:5173`.

## Pages

| Address | Page |
| --- | --- |
| `/` | Introduction to MaxFlow Racer |
| `/join` | Join a game with its PIN and a nickname. `/join?pin=042719` fills in the PIN; the QR code in the host lobby opens this link |
| `/lobby` | The player's lobby with its Leave button, countdown and round status, found from the seat cookie. Rounds can't be played here yet (WEB-7) |
| `/playground` | Fixture-backed practice playground |
| `/host/games` | My games, with the game editor under `new` and `:gameId/edit` |
| `/host/sessions/:sessionId` | The projector lobby, then each round's network, countdown, live ranking, and the fastest player and changes in the top 5, after which the next round starts by itself, with End game and Exit in the top bar |

## Joining from a phone

The player's seat cookie is `Secure`, so a phone that opens `http://192.168.x.x:5173` can't join. Use this mode instead, with the backend running:

```bash
npm --prefix frontend run dev:phone
```

It serves the site to your local network over HTTPS. Open the host page on your computer at the `Network` address that Vite prints, not at `localhost`, because the QR code uses the address the page was opened at. Then scan the code with the phone.

- The certificate is self-signed, so each browser shows a warning once. Accept it only for your own computer's address.
- Until host login exists (HOST-AUTH), anyone on that network can act as a host. Use this mode only on a network you trust, and stop it afterwards.
- The proxy changes the `Origin` header only when it matches this site's own address, so the backend still refuses live connections from other sites.

## Graph playground prototype

`/playground` contains a single-player graph playground. Run it from the repository root with:

```bash
npm --prefix frontend run dev
```

- Tap source S, then connected nodes to build an ordered path to T. Capacity labels select exactly that edge, which matters when two edges lead to the same node. Tapping a selected node (or its path chip) unselects that node and everything after it, preserving the earlier prefix. The edges that can come next have dotted strokes and their nodes/labels have dashed outlines based only on the player’s displayed capacities.
- Enter the bottleneck, then edit the forward and backward edge of each path edge. Each field starts at its current value; changing the bottleneck never fills or corrects capacities. Completed step buttons and Back/Next navigation preserve typed entries; changing or clearing a path asks before discarding edited fields.
- Forward edges follow the original direction. Backward edges point the other way and let flow that was already sent be taken back; they are amber with a longer dashed pattern. Eligible next edges use round dotted lines, and selected forward edges become thick solid lines. Edges with capacity 0 are hidden by default and can be shown with the checkbox, as thin lines with an empty arrowhead and a gray 0.
- Guided Mode checks a completed move before recording it, and names the edge and step to fix. Challenge Mode stores the exact entered draft, including mathematical mistakes, without correctness feedback. Submit solution sits directly below MoveEditor. It opens a three-step panel in place of MoveEditor: enter maximum flow, manually select residual-reachable nodes, then manually select original minimum-cut edges. S is fixed as selected, while T remains selectable. The last step shows all original edges with original capacities, including edges hidden at zero residual capacity. Only Submit final answer checks correctness: first the moves, then the flow, then the cut, naming only the first part that is wrong. Any minimum cut is accepted, not only the one next to S. Back/Next and Back to solving preserve entries and restore the player’s exact residual view. The current move must be recorded or cleared before starting. Final answers survive recording and Undo, while stale check results disappear. Reset clears all attempt fields and results, including before the first recorded move, while retaining view preferences.
- Undo restores the exact previous entered snapshot. Recording after Undo creates a replacement active branch; abandoned steps remain in the local audit history. Switching modes or resetting an attempt asks before clearing progress.
- Phones have the graph above an expandable staged editor. The editor sits beside the graph from 960px wide. One-finger canvas dragging and two-finger pinch zoom work even when browser touch emulation is enabled after load; gestures outside the canvas scroll the page. "Fit" shows the whole network again; + and − are only on boards from 640px wide. Everything works with the keyboard, and a node or number that gets the focus outside the view moves into it. Red errors appear above the graph and link to the relevant field. A path with no next edge offers a Back one node action without judging Challenge calculations.

The rules are pure functions in `src/features/gameplay/`. They take the API's generated types (an edge ID plus `FORWARD` or `BACKWARD`), work on any network, and give the backend's answers in the backend's words. Both test suites read the same examples from `backend/src/test/resources/gameplay/rule-examples.json`, so a rule or sentence changed on one side only fails a test.

The board in the same folder (`FlowCanvas.tsx`, with its places from `boardLayout.ts`) draws every network the game can generate:

- A board narrower than 640px runs from S at the top to T at the bottom, a wider one from left to right. It is the same drawing turned a quarter, and the same one as on the big screen (`src/components/network/layout.ts`).
- An edge alone runs along the middle. Once both of its directions have capacity they run side by side, each with its own number, and nothing else moves.
- No number covers a node or another number, whichever edges show. While every edge shows one direction, no line runs through another edge's number either. With all 30 lines of a Hard network showing, usually one does on a phone, and at worst six.
- The whole network fits the board's width, and each node has at least 44px to tap from 320px wide. The board is as tall as the network needs, up to 70% of the screen.

The playground still opens one fixed six-node network (`src/features/playground/network.ts`). In development, `/playground?network=easy`, `medium`, or `hard` opens an example of that size (`src/features/playground/exampleNetwork.ts`); the browser tests use it, and a production build leaves it out.

All progress, move checks, and final verification are simulated locally. Refreshing discards the attempt. There are no real timers, scoring, authentication, multiplayer, durable acknowledgments, or reconnection guarantees.

The selected **Cobalt & Slate** palette uses cool neutral surfaces, cobalt actions and selected forward paths, amber backward edges, and semantic status colors. Gold is reserved for future achievement/rank accents. The exact light/dark pairs and usage rules are documented in the [color system](../docs/design/color-system.md).

Light mode remains the default. The matching dark styling is prepared behind `.dark` on the root `<html>` element for verification; there is no theme switch, automatic OS-theme selection, or saved preference yet. CSS variables control the graph, SVG arrowheads, forms, dialogs, and shared buttons, so changing the class does not replace gameplay state. In a local development browser, preview it using `document.documentElement.classList.toggle('dark')` in the console.

Direction is also encoded with opposite legend arrowheads, forward/backward labels, and distinct line patterns. Path chips use centered SVG arrows. Hover uses small theme-based tonal changes and link underlines; pressed and keyboard-focus states remain distinct. Color is not the only cue. Geist is retained for compact graph labels, with tabular numerals for capacities; reduced-motion preferences are respected.

## Commands

Run these commands inside `frontend/`.

| Command | Purpose |
| --- | --- |
| `npm run dev` | Start Vite with hot reload |
| `npm run dev:phone` | Start Vite over HTTPS on the local network, to join from a phone |
| `npm run build` | Type-check application and tool configuration, then build `dist/` |
| `npm run lint` | Lint handwritten source and configuration |
| `npm test` | Watch unit/component tests |
| `npm run test:run` | Run unit/component tests once |
| `npm run test:e2e` | Run story journeys in Chromium and Firefox; automatically start Vite |
| `npm run api:export` | Start a temporary backend and export its normalized OpenAPI contract |
| `npm run api:generate` | Generate types, fetch functions, and TanStack Query hooks from the saved contract |
| `npm run api:sync` | Export the backend contract, then regenerate frontend API output |
| `npm run api:check` | Export to build output and fail if the saved contract or generated files are outdated |
| `npm run api:test` | Verify query/mutation generation, DTO compilation, repeatability, and stale-file detection with a temporary fixture |

The E2E suite covers the introduction, host, join and player lobby pages with simulated HTTP answers and live events, and the local graph playground, including Guided/Challenge feedback, backward edges, Undo, keyboard selection, and responsive widths. It does not establish backend or multiplayer correctness.

## Frontend conventions

- Use TypeScript, two-space indentation, single quotes, and no semicolons in handwritten frontend files. Keep shadcn source conventions where generated by its CLI.
- Imports beginning with `@/` resolve to `src/` in TypeScript, Vite, and Vitest.
- React Router provides declarative routing. One QueryClient provider owns server-state caching.
- Use TanStack Query for HTTP server state, React state or `useReducer` for local interaction state, and React Hook Form with `zodResolver` for form state and structural input validation.
- Tailwind v4 uses the Vite plugin and CSS theme variables. shadcn/ui uses the Radix Nova preset, neutral colors, and Lucide icons. Button, Input, Label, Card, Badge, Alert Dialog, Dropdown Menu, and Skeleton live in `src/components/ui/`; the Alert Dialog overlay uses the `--overlay` token without blur; add components with `npx shadcn add <component>`.
- React Flow (`@xyflow/react`) and its stylesheet are installed. The playground exercises residual-edge rendering, path selection, manual editing, and Undo snapshots with real-browser tests.
- Client validation must preserve Challenge Mode feedback restrictions. The backend remains authoritative over mathematical correctness, deadlines, authorization, and durable acknowledgments (FR-042, FR-075, NFR-015).

## HTTP configuration and generated code

Copy `.env.local.example` to `.env.local` if configuration is needed. `VITE_API_BASE_URL` is a public build-time value, never a secret. Empty means the frontend origin. In development, leave it empty: the Vite dev server forwards `/api` to the backend at `http://localhost:8080` (start it first with `scripts/dev-backend.sh`), so the browser sees one origin and cookies such as the player's `mfr_seat` seat cookie are kept and sent without CORS. A separately hosted API requires backend CORS configuration for the frontend origin; this setup does not introduce an authentication or CORS policy.

Until host login exists (HOST-AUTH), `apiFetch` sends every request with the temporary host identity header `X-Owner-Id`, taken from `VITE_DEV_OWNER_ID` (empty or unset means `1`). It only chooses whose saved games the host pages show and is not authentication. To act as another host, set a different number in `.env.local` and restart the dev server.

`VITE_PUBLIC_JOIN_URL` is the site address the host lobby shows to players and puts in the QR code, for example `https://race.example.com`. Empty means the address the host page was opened at.

Springdoc derives `openapi.json` from backend HTTP controllers and DTOs. Give new operations stable operation IDs and document success/error responses as each story introduces endpoints. WebSocket events need separate contracts.

Run `npm run api:sync` after changing an API. Commit `openapi.json`, `src/api/generated/`, the generator configuration, and relevant lockfile changes together. Do not edit generated files. Generation owns and may replace everything under `src/api/generated/`; handwritten code belongs elsewhere. The client is split by backend module: each module's hooks are in `src/api/generated/<module>/<module>.ts`, the types are in `src/api/generated/models/` (one file per type, re-exported by `models/index.ts`), and `src/api/generated/index.ts` re-exports every module. The module folder comes from the `@Tag` on the backend controller.

`src/api/http.ts` is the handwritten fetch adapter. It preserves request options and AbortSignals, supports empty responses, and throws `ApiError` with status/body for non-successful HTTP responses. It does not automatically retry commands. Authentication behavior can be added here when the relevant story defines it. Generated types provide compile-time checking; they do not automatically validate runtime payloads.

The generated modules are `problems`, `game-configurations`, `live-sessions`, and `gameplay`. Operations that use the player's seat cookie do not take it as a parameter: the browser sends it by itself.

Export requires free localhost ports 18080 (HTTP) and 19001 (JMX), plus `.env.dev` and the dev Postgres running (`docker compose --env-file .env.dev up -d` from the repository root), because the backend always starts with a database. `api:check` does not rewrite the saved frontend contract or generated files. Both export and check write Maven build output, and Maven is stopped after export, including a cleanup attempt on failure. `api:generate` needs neither Java nor a running backend.

## Automated tests

Vitest discovers only `src/**/*.test.ts` and `src/**/*.test.tsx`; jsdom, Testing Library cleanup, and jest-dom matchers are configured in `src/test/setup.ts`.
MSW runs only in tests, rejects unhandled requests, resets handlers between cases, and closes afterward. Add each story's handlers through `server.use(...)`. The transport tests cover successful requests, error responses, empty bodies, and cancellation. Playground rule and form tests also cover exact manual values, moves over backward edges, branch replacement, and Challenge Mode restrictions.

Playwright discovers `e2e/*.spec.ts` separately and starts Vite at `http://127.0.0.1:4173`. The current journeys check 320px, 390px, 768px, and 1440px widths. Touch/mobile input is emulated in Chromium; Firefox covers responsive desktop contexts. These checks do not claim validation on physical phones. Use independent browser contexts for future host/player journeys. It retains traces on failure; test artifacts are ignored. API generation fixtures are temporary and removed after verification.

For CI, run `npm ci`, `npm run lint`, `npm run build`, `npm run test:run`, `npm run api:test`, and `npm run api:check` with Java/Maven and a reachable Postgres (configured through `.env.dev`) available. Run `npm run test:e2e` after installing the browser binaries; it runs one worker at a time (`workers: 1` in `playwright.config.ts`). No deployment workflow is introduced here.

See [functional requirements](../docs/requirements/functional-requirements.md) and [non-functional requirements](../docs/requirements/non-functional-requirements.md) for the behavioral baseline.
