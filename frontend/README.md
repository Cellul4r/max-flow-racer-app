# MaxFlow Racer frontend

The website of MaxFlow Racer: the big screen for the class, the game on each player's phone, and the pages where hosts prepare their games. It is written in React 19 and TypeScript, and built with Vite.

[Start it](#start-it) • [Everyday commands](#everyday-commands) • [Find your way in the code](#find-your-way-in-the-code) • [Add a page](#add-a-page) • [Easy to break](#easy-to-break) • [Test](#test) • [Settings](#settings) • [Read more](#read-more)

> [!TIP]
> New here? Start it, play a move at `/playground`, and then read [Find your way in the code](#find-your-way-in-the-code). Run all commands from the repository's root folder. How to send in your change is described in [Contributing](../CONTRIBUTING.md).

## Start it

You need Node.js 24 and npm 11.

```bash
npm --prefix frontend ci         # once, and after package-lock.json has changed
npm --prefix frontend run dev    # start the website; it shows your changes right away
```

Open `http://localhost:5173`. The start page and the playground work right away. To log in, host, or join a game, [start the backend](../backend/README.md#start-it) too. Vite passes everything under `/api` on to it, at port 8080.

### Joining from a phone

A phone can't join at `http://192.168.x.x:5173`, because browsers keep the player's cookie only over HTTPS. Use this instead, with the backend running:

```bash
npm --prefix frontend run dev:phone
```

1. On your computer, open the `Network` address that Vite prints, and not `localhost`. The QR code uses the address that the host's page was opened at.
2. Log in, open a lobby, and scan the QR code with the phone.

Each browser warns about the certificate once, because your computer made it itself. Accept it only for your own computer's address.

> [!CAUTION]
> Everybody in the same network can open your site in this mode. Use it only in a network that you trust, and stop it afterwards.

## Everyday commands

| Command | What it does |
| --- | --- |
| `npm --prefix frontend run dev` | Starts the website |
| `npm --prefix frontend test` | Runs the unit tests again after every change |
| `npm --prefix frontend run test:run -- src/features/gameplay/rules/moves.test.ts` | Runs one test file. `-- -t "undo"` runs the tests with that word in their name. |
| `npm --prefix frontend run test:run` | Runs all unit tests once |
| `npm --prefix frontend run test:e2e` | Runs the tests in real browsers |
| `npm --prefix frontend run lint` | Looks for mistakes in the code |
| `npm --prefix frontend run build` | Checks all types, and builds the site into `dist/` |
| `npm --prefix frontend run api:sync` | Updates the API's client [after a change in the backend](../docs/backend/api.md#update-the-frontends-client) |

## Find your way in the code

| Folder | What is in it |
| --- | --- |
| `src/App.tsx` | All pages and their addresses |
| `src/features/` | The pages, one folder for each part of the site. The big ones, `host-session`, `gameplay` and `auth`, have a folder for each topic. |
| `src/components/` | What several parts use. `ui/` has the buttons, windows and fields, from [shadcn/ui](https://ui.shadcn.com). |
| `src/api/` | Talking to the server. `generated/` is made from the backend, so nobody edits it. |
| `src/lib/` | Small helpers, such as the server's clock |
| `src/test/` | Helpers for the tests |
| `e2e/` | The tests in real browsers |
| `public/` | Avatars, logos and sounds |

In the code, `@/` means `src/`.

### Pages

| Address | What it is | Folder in `src/features/` |
| --- | --- | --- |
| `/` | The start page | `home` |
| `/playground` | Practice alone | `playground` |
| `/join` | Join with a PIN and a nickname. The QR code opens `/join?pin=042719`. | `join` |
| `/lobby` | The player's page for the whole game: waiting, each round, and results | `player-lobby`, `player-round` |
| `/login`, `/register`, `/forgot-password` | Logging in, for hosts | `auth` |
| `/new-password`, `/confirm-email` | Where the links in our emails lead | `auth` |
| `/host/games` | My games | `host-games` |
| `/host/games/new`, `/host/games/:gameId/edit` | The game editor | `game-editor` |
| `/host/sessions/:sessionId` | The big screen: lobby, rounds, ranking and podium | `host-session` |
| `/host/account` | The host's password | `auth` |
| `/privacy`, `/terms` | Privacy policy and terms of use | `legal` |

Two more folders belong to several pages: `gameplay` has the board and the rules of a move, for the playground and real rounds, and `results` has the ranking.

### Follow one page

A host opens My games, at `/host/games`:

1. `App.tsx` finds the page. It is inside `RequireHostAuth`, which asks the server who is logged in, and leads everybody else to `/login`.
2. `features/host-games/MyGamesPage.tsx` calls `useListGameConfigurations()`. This hook is generated from the backend's API.
3. The hook sends the request through `apiFetch` in `api/http.ts`, and TanStack Query keeps the answer.
4. Meanwhile the page shows gray placeholders. Then it shows the games, or an error with a button to try again.
5. When the host deletes a game, `DeleteGameDialog.tsx` tells TanStack Query that the list is old, and it is read again.

`MyGamesPage.test.tsx` tests the page with made-up answers, and `e2e/my-games.spec.ts` looks at it in a real browser.

## Add a page

1. **Address:** add it to `App.tsx`, with `lazy` like the others. A page for hosts goes inside `RequireHostAuth`.
2. **Folder:** put it into `src/features/`. What a second part of the site needs too belongs in `src/components/` or `src/lib/`. In a feature with topic folders, only what several topics use stays on top. A test is always beside its file.
3. **Data:** use the generated hooks, and never call `fetch` yourself. More: [talking to the server](../docs/frontend/server.md).
4. **Forms:** use React Hook Form, and describe the fields with Zod. `features/join/PinForm.tsx` is a short example.
5. **Look:** use the parts in `components/ui/`. Get a new one with `npx shadcn add <component>`, inside `frontend/`. Take colors from the theme, such as `bg-card`, and look at the page in light and dark. More: [color system](../docs/design/color-system.md).
6. **Everybody can use it:** it works from 320px wide and with the keyboard alone, everything to tap has at least 44px, and color is never the only sign.
7. **Tests:** add them for what the page does. More: [test](#test).
8. **Documentation:** add the page to the table above. Details belong in [`docs/frontend/`](../docs/frontend), and not in this README.

## Easy to break

- **The server decides.** In a real round it says what is right, how much time is left, and how many points it brings. The browser only shows it.
- **Challenge Mode tells nothing** before the final answer. A right and a wrong move must look, read and feel the same.
- **Typed numbers stay as they are**, wrong ones too, also after Undo and a refresh. Never correct them.
- **The real site is stricter than your computer.** It blocks inline scripts, `eval`, and everything from other websites. Try a new library [on the real site's images](e2e/README.md) before you trust it.

## Test

| What you test | How | Example |
| --- | --- | --- |
| A rule or a helper | Vitest | `src/features/gameplay/rules/moves.test.ts` |
| A page or a form | Vitest with Testing Library. MSW gives the server's answers. | `src/features/join/JoinPage.test.tsx` |
| Sizes, touch, the keyboard, colors | Playwright, in Chromium and Firefox | `e2e/board.spec.ts` |
| A whole game with the real backend | Playwright | `e2e/real-game.spec.ts`, only [when you ask for it](e2e/README.md) |

The tests in real browsers need their browsers once:

```bash
(cd frontend && npx playwright install chromium firefox)
```

On Linux, `npx playwright install-deps chromium firefox` adds system libraries that may be missing.

- `renderWithProviders` in `src/test/render.tsx` shows a page in a test. Give each test its answers with `server.use(...)`. A request without an answer fails the test.
- Playwright starts the website by itself, on port 4173. Run one file with `npm --prefix frontend run test:e2e -- e2e/board.spec.ts --project=chromium`.
- These browsers only act like phones. Try a change for phones on a real one too.
- What each file in `e2e/` covers is described in [browser tests](e2e/README.md).

## Settings

You need none of them in development. To change one, copy `frontend/.env.local.example` to `frontend/.env.local`, and start the website again.

| Setting | What it is for |
| --- | --- |
| `VITE_PUBLIC_JOIN_URL` | The address that the lobby shows, and that its QR code opens. Empty: the address that the host's page was opened at. |
| `VITE_CONTACT_EMAIL` | The contact address on `/privacy` and `/terms`. Empty: a general note instead. |
| `VITE_API_BASE_URL` | Leave it empty, also on a real server. The site and the API share one address, because [no other website may read our answers](../docs/backend/security.md#nor-read-our-answers). |

> [!WARNING]
> These values are built into the site, and everybody can read them there. Never put a secret into one.

## Code style

- Indent with two spaces, use single quotes, and no semicolons. Files from shadcn/ui keep their own style.
- Use short, everyday sentences on the pages, so that everybody understands them.

## Read more

| I want to know about | Page |
| --- | --- |
| The steps of a move, the final answer, and the playground | [Playing on a network](../docs/frontend/playing.md) |
| How a network is drawn, and tapping on it | [The board](../docs/frontend/board.md) |
| Saving in a real round, the time, and the replay | [Playing a real round](../docs/frontend/rounds.md) |
| Hooks, errors, logins that end, and live updates | [Talking to the server](../docs/frontend/server.md) |
| Colors, light and dark | [Color system](../docs/design/color-system.md) |
| What each browser test covers | [Browser tests](e2e/README.md) |
| Messages on the live connection | [Live events](../docs/api/live-events.md) |
| What the game must do | [Functional](../docs/requirements/functional-requirements.md) and [non-functional requirements](../docs/requirements/non-functional-requirements.md) |
| Putting the site online | [Deployment](../docs/deploy.md) |
