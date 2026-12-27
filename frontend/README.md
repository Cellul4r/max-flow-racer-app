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
| `/lobby` | The player's lobby with its Leave button, the countdown, the round to play, and the replays of rounds that are over, found from the seat cookie |
| `/playground` | Fixture-backed practice playground |
| `/host/games` | My games, with the game editor under `new` and `:gameId/edit` |
| `/host/sessions/:sessionId` | The projector lobby, then each round's network, countdown, live ranking, and the fastest player and changes in the top 5, after which the next round starts by itself, with End game and Exit in the top bar |

## Playing a round

A round on `/lobby` uses the playground's board (`GameBoard.tsx` and `useBoard.ts` in `src/features/gameplay/`). What only a real round has is in `src/features/player-round/`:

- The server checks and saves every action. `useRoundAttempt.ts` gives each action its own ID and sends one at a time. If no answer comes, it sends the same action with the same ID again, after 1, 2, 4 and then every 5 seconds, and the server counts it once. After a second the button says "Saving…".
- The attempt is read again after a refresh, when the player comes back to the tab, and after a lost connection. `roundAttempt.ts` builds every network from the player's own saved entries, wrong ones too.
- A wrong Guided move opens the step the server names. The browser's copy of the rules only finds the field to mark, and never in Challenge Mode.
- The time follows the server's clock. At 0:00 the board closes, also in the middle of a move, and the server ends the round about a second later.
- After the right answer the network is gone and the player sees their time. The phone's screen stays on until then, if the browser can do it (it needs HTTPS, as in `dev:phone`).

Once a round is over, the player can watch their own moves again (`WatchReplay.tsx`): between two rounds the one that has just ended, until the next countdown starts, and after the game every round in which they made a move. The attempt is read from the server once more, which gives it until one hour after the game.

The replay itself is in `src/features/gameplay/`, because the playground has it too:

- `replay.ts` turns an attempt into a list of pictures, without React or a clock. Undone moves are left out, and wrong Challenge numbers stay as they were typed. A move takes 2 seconds, however long its path is.
- `useReplay.ts` turns the pages: play, pause, and whole moves with "Previous" and "Next". For players who want less motion it waits at the first move and shows each one as a still picture.
- `ReplayBoard.tsx` is the page. It never says whether a move was right.

To try it alone, start the database, the backend and the site, the last two each in a terminal of its own:

```bash
docker compose --env-file .env.dev up -d
scripts/dev-backend.sh
npm --prefix frontend run dev
```

Open `http://localhost:5173/host/games`, create a game, press "Host live" and "Start lobby". Then join with the PIN at `http://localhost:5173/join` in another tab, and start the round on the host's page. A second player needs a private window, because a browser has one seat.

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

- The page fills the window (`src/features/gameplay/BoardFrame.tsx`). On a phone it is a slim bar with the page's name, the network, and a sheet at the bottom with the move editor. The sheet is two lines high while the player picks a path, and grows over the network for the numbers; the network never moves. From 768px on, the editor is a column on the right. The bar has a place for a timer: the playground's stopwatch, or the time left in a real round. On a phone narrower than 430px the time takes the place of the page's name, and so does a time with a button beside it from 768 to 819px.
- A move has three steps: Path, Bottleneck, and Residuals. Tap S, then connected nodes up to T. A capacity on the board selects exactly that edge. Tapping a node on the path, on the board or in the strip that draws the path, takes it and everything after it off. The edges that can come next are dotted, from the player's displayed capacities only.
- The Bottleneck step shows the path with its capacities, because the phone's keyboard covers the network. In the Residuals step each field starts at its current value; nothing is calculated or corrected for the player. Enter goes to the next field, and in the last one it checks the move. Back and Next keep what was typed, and a new path asks before it clears it.
- `useMove` (`src/features/gameplay/useMove.ts`) holds the move being entered and doesn't know who checks it: the playground checks it in the browser, and a real round asks the server. `useKeyboardSpace` keeps the sheet above a phone's keyboard, and the bar on the screen.
- Guided Mode checks a move before it saves it. A wrong one opens the step to fix, with the reason on top and the cursor in the field; both shake once, also for the same mistake again, unless the player asked for less motion. Challenge Mode saves the exact numbers, right or wrong, and looks and reads the same for both: only a number that is not allowed shakes.
- Forward edges follow the original direction. Backward edges point the other way and let flow that was already sent be taken back; they are amber with long dashes. Edges with capacity 0 are hidden by default and can be shown, as thin lines with an empty arrowhead and a gray 0. On a phone the legend and this choice are behind "Edges".
- "Submit solution" opens three more steps in place of the move editor (`FinalAnswerEditor.tsx`): type the maximum flow, tap the nodes S can still reach, then tap the original edges of a minimum cut. Nothing is suggested or added up. S is always chosen, while T can be chosen too. The current move must be saved or cleared first, and the answers survive further moves, Undo, and looking back.
- The nodes and edges are chosen on the network, so on a phone those two steps are a sheet two lines high and the network keeps its size. There a tap up to 22px from an edge's number chooses the closest edge, because the numbers are much smaller than a finger. It goes by where the finger came down: Chrome moves the click that follows. A mouse chooses exactly the line under it.
- "Submit final answer" shows a summary first, and only "Submit" there has it checked: first the moves, then the flow, then the cut. A wrong answer names only the first part that is wrong, keeps everything, and leads to that part or back to the moves. Any minimum cut is accepted, not only the one next to S. Like `useMove`, `useFinalAnswer` doesn't know who checks it.
- A right answer shows the maximum flow, the number of moves, the time if the stopwatch was used, "Try this one again", and "New network" (`src/features/playground/PracticeResult.tsx`), with the player's flow moving through the original network. The dots stand still when the player asked for less motion.
- "Your moves" lists the original network and every saved move as stops on one line (`MoveList.tsx`): under the editor on a computer, behind "Moves" on a phone. Undo and Redo go one move back or on, with the exact numbers the player typed. Undone moves stay in the list, with a dashed circle and "Undone", until a new move is saved.
- Tapping a row shows the network as it was after that move, with its path, and changes nothing. `MovePreview.tsx` then takes the editor's place, and `EditorPlace` keeps the editor waiting with everything typed in it. "Continue from here" makes that move the current one, and asks first when typed numbers would be lost. After the end the moves can still be opened, but not changed.
- Changing the mode or "Start again" asks first when there is something to lose. A time alone is not.
- "New network" (`NewNetwork.tsx`) asks for a level and gets the network from `POST /api/problem-previews`, so it needs the backend. The current one stays until the new one is here, and also when none comes. A network that arrives after the window was closed is dropped. The mode stays the same.
- The stopwatch is optional. `stopwatch.ts` keeps when it started and not how far it is, so a refresh or a sleeping phone can't make it wrong. A right answer stops it, and every new try sets it back to 0:00, where it waits. "Reset timer" does only that and keeps the moves; it is beside the time on a computer and in the menu on a phone.
- One finger or the mouse drags the network, two fingers zoom, and swiping down never reloads the page. "Fit" shows the whole network again; + and − are only on boards from 640px wide. A whole move works with the keyboard alone, and a node or number that gets the focus outside the view moves into it.

The rules are pure functions in `src/features/gameplay/`. They take the API's generated types (an edge ID plus `FORWARD` or `BACKWARD`), work on any network, and give the backend's answers in the backend's words. Both test suites read the same examples from `backend/src/test/resources/gameplay/rule-examples.json`, so a rule or sentence changed on one side only fails a test.

The board in the same folder (`FlowCanvas.tsx`, with its places from `boardLayout.ts`) draws every network the game can generate:

- A board narrower than 640px runs from S at the top to T at the bottom, a wider one from left to right. It is the same drawing turned a quarter, and the same one as on the big screen (`src/components/network/layout.ts`).
- An edge alone runs along the middle. Once both of its directions have capacity they run side by side, each with its own number, and nothing else moves.
- No number covers a node or another number, whichever edges show. While every edge shows one direction, no line runs through another edge's number either. With all 30 lines of a Hard network showing, usually one does on a phone, and at worst six.
- The whole network fits its frame, and each node has at least 44px to tap on phones from 320 x 658. On a lower screen, such as an iPhone SE (375 x 553), a Hard network's nodes have 38px and the player can zoom in.

The playground opens with the network of the start page (`src/features/playground/network.ts`). `savedPractice.ts` keeps the network, mode, moves, stopwatch, and a solved result in `sessionStorage`, so they survive a refresh and a visit to another page, until the tab is closed. A path, numbers, or a final answer still being typed are not kept. What it finds is checked with Zod first, and a damaged practice starts over.

All moves and final answers are checked in the browser. Practice has no scoring, login, or other players, and nothing of it is sent to the server.

The selected **Cobalt & Slate** palette uses cool neutral surfaces, cobalt actions and selected forward paths, amber backward edges, and semantic status colors. Gold is reserved for future achievement/rank accents. The exact light/dark pairs and usage rules are documented in the [color system](../docs/design/color-system.md).

Light mode remains the default. The switch in the bar, or in a phone's menu, turns on dark mode and remembers it in the browser; the system's own setting is not followed. It only sets `.dark` on the root `<html>` element. CSS variables control the graph, SVG arrowheads, forms, dialogs, and shared buttons, so changing the theme does not touch the attempt.

Direction is also encoded with opposite legend arrowheads, forward/backward labels, and distinct line patterns. Hover uses small theme-based tonal changes and link underlines; pressed and keyboard-focus states remain distinct. Color is not the only cue. Geist is retained for compact graph labels, with tabular numerals for capacities; reduced-motion preferences are respected.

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

Copy `.env.local.example` to `.env.local` if configuration is needed. `VITE_API_BASE_URL` is a public build-time value, never a secret. Empty means the frontend origin. In development, leave it empty: the Vite dev server forwards `/api` to the backend at `http://localhost:8080` (start it first with `scripts/dev-backend.sh`), so the browser sees one origin and cookies such as the player's `mfr_seat` seat cookie are kept and sent without CORS. In production the site and the API share one address too, so leave it empty there as well: the backend lets no other website read its answers (see [Nor read our answers](../backend/README.md#nor-read-our-answers)).

Until the login pages exist (WEB-12), `apiFetch` sends every request with the header `X-Owner-Id`, taken from `VITE_DEV_OWNER_ID` (empty or unset means `1`). Only a development backend (`scripts/dev-backend.sh`) accepts it, and then you are that host without a login. Any other server answers 401 on the host pages. See [Host 1 in development](../backend/README.md#host-1-in-development). To act as another host, set a different number in `.env.local` and restart the dev server.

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
