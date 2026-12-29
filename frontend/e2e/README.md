# Browser tests

Run `npm run test:e2e` from `frontend/`. It uses one worker (`workers: 1` in `playwright.config.ts`) so Chromium and Firefox never run side by side; pass `--workers=2` only on a machine with room for both.
Playwright starts Vite and runs the Chromium and Firefox projects.

`play.ts` has the words and steps of a move, such as `enterMove` and `save`, for every spec that plays one. Change a label there, not in each spec.

`playground.spec.ts` covers:

- A move in its three steps, with exact edges and backward edges, on 320px and 390px phones, a 768px tablet, and a 1440px desktop.
- A wrong Guided move that shakes and leads to its field, and right and wrong Challenge moves that look and read the same.
- Undo right after a move, and the final answer with its checks.
- A whole move with the keyboard alone, without losing the focus, and one by touch.
- Typed numbers that survive the steps, and the questions before something is cleared.
- "Submit solution", which waits for the move, and the page's name and "Join game" in the bar.
- Arrowheads that stay clear of the nodes, and separate places to tap for an edge's two directions.
- Panning with one finger and the limits of a pinch, also when touch starts after the page has loaded. Touch-specific cases are skipped in Firefox, whose mobile emulation is not used.

`board.spec.ts` covers the board and its frame, on the playground's own network and an Easy, a Medium, and a Hard example, at 320 x 658, 360 x 640, 390 x 664, 768 x 1024, and 1440 x 900:

- S at the top and T at the bottom on phones, left and right on wider screens, with at least 44px to tap on every node, and a page that never scrolls.
- With every edge showing, no node or number is covered or cut off, also not by the small sheet, and no line runs under the board's buttons.
- The sheet grows over the network, which stays where it is. The longest path shows all its capacities.
- The field and its button stay above a phone's keyboard, and the bar stays on the screen. The browsers have no such keyboard, so the test only reports a smaller `visualViewport`; check changes to this on a real phone.
- After a move both directions of an edge show side by side and nothing else moves.
- Dragging, zooming, pinching, "Fit", and moving a node into view when it gets the keyboard focus.
- Line styles that differ by more than color.

`move-history.spec.ts` covers the list of moves and looking back, on a phone and a computer:

- A move's exact numbers and its whole path, while the network and the list stay in place and nothing changes.
- "Continue from here", Undo and Redo, undone moves that stay until a new move is saved, and moves that only open after the end.
- An unsaved move and a started final answer that are still there after looking back.
- A right and a wrong Challenge move that give the same list and the same look back.
- 15 moves at 320px, 390px, 768px, and 1440px in both themes, a look back with the keyboard alone, and one by touch.

`final-answer.ts` has the words and steps of the final answer, such as `enterFinalAnswer` and `sendFinalAnswer`, in the same way as `play.ts`.

`final-submission.spec.ts` covers the final answer and the result:

- The three steps on the right network, with only S chosen at the start, and everything kept on the way back to the moves.
- The summary before anything is sent, and each wrong part (moves, flow, cut) with its own sentence and the way to fix it.
- The result on a phone and a computer: dots only on the edges that carry flow, still with less motion, moves that can still be opened, and another try.
- The network keeps its place from the first step to a wrong answer, on all four networks at 320px, 360px, 390px, 768px, and 1440px, with at least 44px to tap on every node and button.
- A whole answer by touch and one with the keyboard alone. On a phone, taps beside the small numbers of a Hard network choose the closest edge, and dragging chooses none. With a mouse the line under it counts.
- Dotted edges that can come next, and the lines of the path strip.

`practice.spec.ts` covers what only the playground has. The specs answer `POST /api/problem-previews` themselves, so no backend is needed:

- A new network in the same mode, with everything of the old one cleared, and the old one with its moves when there is no connection.
- The timer with the browser's clock moved on: start, stop, going on, a wrong and a right answer, "Reset timer" without losing a move, and back to 0:00 with every new try.
- A refresh in the middle, with undone moves, with wrong Challenge numbers, and on the result; another tab, a damaged practice, and the way over the start page.
- Room in the bar at eleven widths from 320px to 1440px, before and after the timer's first start, and everything with the keyboard alone.

`round.spec.ts` covers a real round on `/lobby`. The server is simulated: `src/test/roundServer.ts` answers the attempt's endpoints with the browser's copy of the rules, and `live-helpers.ts` plays the live connection:

- The bar with the longest time a round can have, the network, and the messages under the bar at 320px, 390px, 768px, and 1440px in both themes.
- A Guided round with a wrong move, undone moves and a refresh in the middle, up to "You finished!", and a Challenge round with wrong numbers, a wrong answer and what it costs, and "Restart", on a phone and a computer.
- An answer that gets lost: the same action goes out again with the same ID and is saved once.
- The colors of the last minute and the last 10 seconds, and 0:00 in the middle of a move.
- The fields above a phone's keyboard under a message, a move with the keyboard alone, and one by touch.

`replay.spec.ts` covers "Watch replay", after practice and, with a simulated server, in a real game:

- Every move and the end at 320px, 390px, 768px, and 1440px in both themes, with the network where the result had it.
- Playing by itself, in real time: the path from S to T, then the new numbers and the total, about 2 seconds for each move.
- The longest path of a Hard network on the smallest phone, and dots on a backward edge.
- Less motion, the keyboard alone, and by touch.
- Between two rounds until the next countdown, with a wrong Challenge number as it was typed, and every round after the game.

`openBoard(page, graph)` in `board.ts` opens another network by leaving it in the tab's saved practice, as a player would.

`theme.spec.ts` checks both palettes at 320px, 390px, 768px, and 1440px: the contrast of every text in all three steps of a move, a mistake, every step of the final answer, its summary, a wrong and a right one, the timer and the window for a new network, and a phone's menu, moves and legend, arrowhead fills, primary hover/pressed states, the borders of focused and wrong fields, questions, restrained hover feedback, and live theme changes without losing Challenge entries or final answers. Chromium captures representative light/dark phone and desktop screenshots in its test output directories.

`host-lobby.spec.ts`, `live-board.spec.ts`, `podium.spec.ts`, `player-lobby.spec.ts`, and `player-results.spec.ts` cover the simulated live game experience: host QR lobby & sound toggle, countdown/live ranking/2-stage between-rounds reveals/final-round freeze/podium & confetti/Play again, and phone waiting room/avatar picker/leave flow/between-rounds & final results with spoiler gating and contrast checks.

`real-game.spec.ts` is skipped unless `REAL_BACKEND=1` is set; with a running Spring Boot + PostgreSQL backend on port 8080 (`./scripts/dev-backend.sh`), it launches a temporary 2-round Easy Guided game, joins a real browser phone player plus an HTTP player, solves both rounds end-to-end against PostgreSQL, and asserts exact rank and total-point parity between the host podium and player phone before cleaning up the temporary configuration.

`REAL_SITE=https://maxflow.localhost:8443` plays the same game on the real site's images behind nginx ([deployment guide](../../docs/deploy/first-setup.md#try-them-on-your-own-computer)), with no dev server. It also fails when the browser blocks anything because of nginx's security headers, and checks both cookies:

```bash
REAL_SITE=https://maxflow.localhost:8443 npm --prefix frontend run test:e2e -- e2e/real-game.spec.ts
```

These tests exercise deterministic local data except `real-game.spec.ts` under `REAL_BACKEND=1`. Screenshots and traces are written under ignored test-artifact directories. Add further journeys alongside new behavior and use separate browser contexts for future host/player scenarios.
