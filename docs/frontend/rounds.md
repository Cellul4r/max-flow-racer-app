# Playing a real round

In a game, the player's round opens on `/lobby` after the countdown. It has [the same screen as the playground](playing.md), but here the server checks and saves everything. After the round, players can watch their own moves again.

On this page: [Saving](#saving) · [When a move is wrong](#when-a-move-is-wrong) · [The time](#the-time) · [The replay](#the-replay) · [Try it](#try-it) · [In the code](#in-the-code)

## Saving

The server saves every move, Undo, Redo, Restart and final answer before the next one can start. The connection in a classroom can be bad, so:

- Every action gets an ID of its own.
- When no answer comes, the page sends the same action with the same ID again: after 1, 2 and 4 seconds, and then every 5. The server counts it once, even if it had already saved it.
- When an answer takes longer than a second, the button says "Saving…".

The page reads the player's round again after a refresh, when they come back to the tab, and after a lost connection. So they always go on from the exact position, wrong numbers included.

## When a move is wrong

In Guided Mode, the server says which step is wrong, and the page opens it. The browser has [the same rules](playing.md#the-rules), but uses them only to find the field to mark. In Challenge Mode it doesn't even do that, because the player must not learn anything before the final answer.

## The time

The time follows the server's clock, and not the phone's. At 0:00 the board closes, also in the middle of a move, and the server ends the round about a second later.

After the right answer the network is gone, and the player sees their time. Until then the phone's screen stays on, if the browser allows it. That needs HTTPS, so in development it works only with [`dev:phone`](../../frontend/README.md#joining-from-a-phone).

## The replay

**Watch replay** plays the player's own moves again. In a game it is there:

- between two rounds, for the round that has just ended, until the next countdown starts
- after the game, for every round in which the player made a move, for one hour

The playground has it too, after the right answer.

- A move takes 2 seconds, however long its path is. The player can pause, and go one move back or on.
- Undone moves are left out.
- Wrong numbers of Challenge Mode stay as they were typed. The replay never says whether a move was right.
- For players who want less motion, it waits at the first move and shows each one as a still picture.

## Try it

You need the backend and the website, as in [Get started](../../README.md#get-started).

1. Log in at `http://localhost:5173/login`, make a game, and click **Host live** and then **Start lobby**.
2. Join with the PIN at `http://localhost:5173/join` in another tab, and start the round on the host's page.
3. Save a move, and refresh the player's page. The move is still there.

A second player needs a private window, because a browser has only one seat.

## In the code

Paths start in `frontend/`.

| File | What it does |
| --- | --- |
| `src/features/player-round/PlayerRound.tsx` | The round's page |
| `src/features/player-round/useRoundAttempt.ts` | Sends each action, again if needed, and reads the round |
| `src/features/player-round/roundAttempt.ts` | Builds every network from what the player typed |
| `src/features/player-round/RoundTimer.tsx` | The time left |
| `src/features/player-round/WatchReplay.tsx` | The button, and reading the round once more |
| `src/features/gameplay/replay/replay.ts` | Turns the moves into a list of pictures, without React or a clock |
| `src/features/gameplay/replay/useReplay.ts` | Turns the pages: play, pause, back and on |
| `src/features/gameplay/replay/ReplayBoard.tsx` | The replay's page |

`src/test/roundServer.ts` plays the server in the browser tests. The server's side is described in [live events](../api/live-events.md) and in [what the server does while a game runs](../backend/live-games.md).
