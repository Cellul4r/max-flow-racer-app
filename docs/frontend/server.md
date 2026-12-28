# Talking to the server

Pages get their data over HTTP, with hooks that are generated from the backend. During a game, a live connection tells them what has changed. Paths on this page start in `frontend/`.

On this page: [Get and change data](#get-and-change-data) · [The generated client](#the-generated-client) · [Errors](#errors) · [Who is asking](#who-is-asking) · [When a host's login ends](#when-a-hosts-login-ends) · [The live connection](#the-live-connection)

## Get and change data

There is a hook for each URL of the API. It uses [TanStack Query](https://tanstack.com/query), which keeps the answer, so two parts of a page can ask for the same thing.

```tsx
import { useListGameConfigurations } from '@/api/generated/game-configurations/game-configurations'

const games = useListGameConfigurations()
// games.isPending, games.isError, games.data
```

- After a change, tell TanStack Query which data is old, with `invalidateQueries` and the generated `get...QueryKey()`. `DeleteGameDialog.tsx` is a short example.
- There is one `QueryClient`, in `src/main.tsx`. Don't make another one.
- What only the page knows, such as an open window or a chosen node, stays in React state.

## The generated client

Everything in `src/api/generated/` comes from `openapi.json`, which comes from the backend's controllers. The next run replaces it, so nobody edits it by hand.

| Folder | What is in it |
| --- | --- |
| `accounts`, `game-configurations`, `gameplay`, `live-sessions`, `problems` | The hooks, one folder for each module of the backend |
| `models` | The types of requests and answers, in the same folders. A type that several modules use is in `models` itself. |

| Command | What it does |
| --- | --- |
| `npm --prefix frontend run api:sync` | After a change in the backend: reads its API and generates the client again |
| `npm --prefix frontend run api:check` | Only checks that both are up to date |
| `npm --prefix frontend run api:generate` | Generates from the saved `openapi.json`. Needs no Java and no backend. |
| `npm --prefix frontend run api:test` | Checks the generator itself, with an example of its own |

What the first two need, and what to commit, is described in [the HTTP API](../backend/api.md#update-the-frontends-client).

Import every type from `@/api/generated/models`, whatever folder it is in. The types are only a help while you write code. They don't check what the server really sends.

## Errors

Every request goes through `apiFetch` in `src/api/http.ts`. An answer that isn't a success throws an `ApiError` with its `status` and `body`. The server's message is a sentence for the user, so show `body.message` when it helps.

| Case | What to do |
| --- | --- |
| 429, too often | `tooOften(error)` in `src/api/tooOften.ts` gives the server's sentence, which says how long to wait |
| A field is wrong | The answer names the field: see [errors](../backend/api.md#errors) |
| No answer at all | A change is never sent again by itself. Only a [real round](rounds.md#saving) does that, because its actions have an ID. |

## Who is asking

Two cookies say who somebody is: one for a host's login, and one for a player's seat. The browser sends them by itself, and no code can read them. So no hook asks for a host's or a player's ID.

`RequireHostAuth` stands in front of every `/host` page. Without a login it leads to `/login`, and after logging in back to the page that the host wanted.

## When a host's login ends

A login can end while a host is typing, and nothing they typed may be lost. So the page stays open, and a window on top asks for the password:

1. A request gets the answer 401, or the live connection closes with `Please log in first.`
2. `HostSessionAuthProvider` opens `ReauthDialog`.
3. After logging in, `apiFetch` sends the same request once more, and the live connection opens again.

`http.ts` has the list of URLs for which this happens (`PROTECTED_HOST_PATH`). A new URL for hosts belongs there too.

While the host is active, `useActivityPing` tells the server every 5 minutes, so that the login doesn't end during work. 10 minutes before the login's last moment, the page offers **Stay logged in**. How long a login lasts is described in [accounts and logging in](../backend/accounts.md).

## The live connection

`src/api/live.ts` opens it, with `createHostLiveClient` or `createPlayerLiveClient`. It only brings news: everything that a page wants to change goes over HTTP. All events are listed in [live events](../api/live-events.md).

- The page subscribes first and then reads the game over HTTP. So it misses nothing in between.
- A lost connection is tried again after 1, 2, 4 and 8 seconds, and then every 10. After that the page reads the game again.
- Both sides send a sign of life every 10 seconds. Ours comes from a worker, because Chrome slows down the timers of a hidden tab.
- After some messages a new try makes no sense, for example when the host has removed the player. Then it stops.

`useHostSessionLive.ts` and `usePlayerLobbyLive.ts` use it for the two live pages.
