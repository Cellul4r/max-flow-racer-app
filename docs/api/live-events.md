# Live events

The backend pushes live updates for a running game over STOMP on a WebSocket (LIVE-SESSION LS-6). This document is the contract for those events, since OpenAPI covers only the HTTP API. Commands (joining, starting and ending rounds, moves, final answers) stay on HTTP. Live events only tell browsers that something changed and carry the new state.

## Connecting

| Item | Value |
| --- | --- |
| Endpoint | `/api/live` (plain WebSocket, no SockJS). It is under `/api` so the `mfr_seat` cookie (`Path=/api`) is sent with the handshake. In production it is `wss://` (NFR-022). |
| Origin | Spring's same-origin check is on, so a page on another site cannot connect with a player's cookie. In development, Vite forwards `/api` (including WebSockets) to the backend. |
| Who it is | A browser can be a host's and a player's at the same time, and it sends both cookies with every page. So each page says on CONNECT whose it is, in the header `as` (HOST-AUTH HA-4). |
| Player | `as: player`. Identified by the seat cookie from the handshake. A connection without `as` counts as a player's too. The cookie lasts 12 hours from joining, so a player who drops out can connect again, also after closing the browser. The server accepts it while the game is unfinished and for 1 hour after it ends (LS-7e). |
| Host | `as: host`. Identified by the login cookie from the handshake. While a host page is subscribed to the host topic of a game that hasn't finished, its host stays logged in without sending requests, but never longer than the 8 or 10 hours of a login. Until the login pages exist, a development backend also accepts the CONNECT header `X-Owner-Id` from someone who isn't logged in. Every other server ignores it. |
| Heartbeats | Every 10 seconds each way (`heart-beat: 10000,10000`), so idle lobbies stay connected behind Azure's ingress. A browser that stops answering is disconnected after missed heartbeats. Our pages send theirs from a background worker, because Chrome slows a hidden tab's own timers too much for this (WEB-9c). |
| SEND frames | Refused: only the server speaks. |
| Limits (WEB-SECURITY SEC-4) | One internet address may open 500 connections at once and then 500 a minute (otherwise the handshake answers 429), and have 500 open at the same time (otherwise the new one is closed with code 1013). CONNECT must come within 10 seconds (otherwise code 1008). One connection may send 30 frames at once and then 1 a second, heartbeats included, and a frame has at most 8 KB. Our pages stay far below, and when they are refused they try again by themselves. The 500 follow `PLAYERS_PER_ADDRESS`: see [How often is too often](../../backend/README.md#how-often-is-too-often). |

A refused frame gets an ERROR frame whose `message` header is a player-facing sentence, and then the connection closes:

| When | `message` |
| --- | --- |
| CONNECT as a player without a valid seat | `You're not in this game. Enter the game PIN to join.` |
| CONNECT as a host without a login. Also on an open host page, at most 10 seconds after its login ended: by logging out, by changing the password, or because its time was over. After a changed password, the browser where it was changed can connect again at once. | `Please log in first.` |
| SUBSCRIBE to a topic the viewer may not hear | `You can't listen to that game.` |
| SEND | `Live updates only go from the server to you.` |
| Far more frames than our pages send (SEC-4) | `Too many messages came from this page.` |
| Anything else that fails | `Live updates stopped. Reload the page to reconnect.` |
| The player leaves the lobby themselves (`DELETE /api/seats/me`, LS-9, FR-113), on each of their connections | `You left this game.` |
| The host removes a player, or the player leaves the lobby by joining another game (on each of that player's connections to the old game) | `You were removed from this game.` |

## Topics

| Topic | Who may subscribe | What it carries |
| --- | --- | --- |
| `/topic/games/{id}` | The game's host and its active players | Lobby and round events, the same for everyone |
| `/topic/games/{id}/host` | The game's host only | The live scoreboard and players' connection status |

A host page subscribes to both topics; a player page to the first only.

## The envelope

Every event has the same shape:

```json
{
  "type": "ROUND_ENDED",
  "gameId": 42,
  "serverTime": "2026-12-22T09:15:30.123Z",
  "data": { }
}
```

- `type` is one of the events below.
- `gameId` is the session ID in the topic.
- `serverTime` is when the server sent the event, as an ISO-8601 instant. Browsers use it to correct their clock, as with `serverTime` in the HTTP views.
- `data` is never null. Where an HTTP response already has the shape, the event reuses that DTO, so a browser handles a pushed value and a fetched one alike. The generated client's types in `frontend/src/api/generated/` describe those DTOs.

## Events

| `type` | Topic | Sent when | `data` |
| --- | --- | --- | --- |
| `PLAYER_JOINED` | game | A player takes a seat (FR-033) | `LobbyPlayerResponse` `{playerId, nickname, avatar}` |
| `AVATAR_CHANGED` | game | A player picks another avatar | `LobbyPlayerResponse` |
| `PLAYER_REMOVED` | game | The host removes a player, or a player leaves the lobby, by themselves (LS-9) or by joining another game from the same browser. That player first gets the ERROR frame above on each of their connections. | `{playerId}` |
| `COUNTDOWN_STARTED` | game | The host, or their page by itself 10 seconds after the last round's results (FR-047), starts a round's 5-second countdown (FR-038, FR-039) | `RoundProgressResponse` `{roundNumber, timeLimitMinutes, state, countdownStartedAt, startedAt, deadlineAt, endedAt, endReason}` |
| `COUNTDOWN_SKIPPED` | game | The host starts the round without waiting for the rest of its countdown (WEB-11a, FR-039). Its start is now, and its deadline a whole time limit later. | `RoundProgressResponse`, with state `ACTIVE` |
| `ROUND_ENDED` | game | A round ends: by the host (`HOST`), on time (`TIME_UP`), or once everyone has finished (`ALL_FINISHED`) (FR-043, FR-044, FR-048) | `RoundResultsResponse` `{sessionId, roundNumber, timeLimitMinutes, endReason, endedAt, myPlayerId, rows}`, with `myPlayerId` always null |
| `GAME_FINISHED` | game | The last round ends, right after its `ROUND_ENDED` (FR-047) | `GameResultsResponse` `{sessionId, title, state, myPlayerId, endedRounds, standings}`, with `myPlayerId` always null |
| `SCOREBOARD_CHANGED` | host | A player gives a final answer, right or wrong, so the running round's board changes (FR-081). A wrong one only raises that row's `wrongFinalAnswers` (WEB-11a). | `ScoreboardResponse` `{sessionId, roundNumber, rows, standings}`. Players still racing are rows with status `RACING` and 0 points. |
| `PLAYER_CONNECTION` | host | A player's first connection opens (`true`) or their last one closes (`false`) (FR-095) | `{playerId, connected}` |
| `HOST_BACK` | game | The host watches the game's host topic again after being away for at least the 2-minute grace, so players had been told to wait (LS-7c, FR-105). A host back within the grace says nothing. | `{}` |
| `HOST_AWAY` | game | The host has been away for the 2-minute grace, so players wait for them (LS-7d, FR-106). Sent once per absence; a running round goes on. | `{hostAwaySince, closesAt}`: `closesAt` is 7 minutes after `hostAwaySince`, when the game closes at the earliest |
| `GAME_CLOSED` | game | The game closed before its last round, and the game view's `endReason` says why: the host never came back (`HOST_LEFT`, LS-7d, FR-106 to FR-109), the host ended it (`ENDED_BY_HOST`, LS-8d, FR-101), or no round started for 8 hours (`OPEN_TOO_LONG`, LS-8c). If the host ends the game during a round, that round's `ROUND_ENDED` comes first; the other two never cut a round short. Ending the game during its last round completes it, so `GAME_FINISHED` is sent instead. | `GameResultsResponse` with the rounds played and the standings so far, with `myPlayerId` always null |

Notes:

- Results events go to everyone at once, so no row is marked as the reader's: `myPlayerId` is null. A player page finds its own row by its `playerId` from `GET /api/seats/me`.
- A player with two tabs open counts as connected once. The host hears `connected: false` only when their last tab closes or stops answering. Connections and disconnects are announced at once, with no grace period, so a page reload may briefly show a player as disconnected.
- A removed player's tabs closing also sends `connected: false` for a player the host has already dropped. The host page ignores players it doesn't list.
- The host is present for a game while at least one of their connections is subscribed to `/topic/games/{id}/host` (owner, 2026-12-22). Being connected without that subscription, for example on the My games page, or using only HTTP, does not count. A launched game counts its host as away from the launch until their first such subscription, so a game whose live page is never opened does not stay open forever. Their last such subscription ending, by UNSUBSCRIBE or by the connection closing, stores when they left. Subscribing again clears it; players hear `HOST_BACK` only if the absence had passed the 2-minute grace. After a server restart every unfinished game counts its host as away until they subscribe again; a host who was already away keeps the earlier time.
- `HOST_AWAY` is followed by `HOST_BACK` or by the game's end (`GAME_CLOSED`, or `GAME_FINISHED` when its last round ends first). It may come once more after a server restart, with the same `hostAwaySince`.
- After `GAME_CLOSED` the game is over and its PIN is free. A `ROUND_ENDED` for the round that ended just before may still arrive after it; it carries that round's results and doesn't reopen the game.
- Each connection receives events in the order the server sent them.

## Missed events: read the HTTP view

Events are not stored or replayed. A browser that connects late, reloads, or loses its connection reads the current state over HTTP and then listens again. Every event has a GET that gives the same state:

| Events | Host reads | Player reads |
| --- | --- | --- |
| `PLAYER_JOINED`, `AVATAR_CHANGED`, `PLAYER_REMOVED`, `PLAYER_CONNECTION` | `GET /api/sessions/{id}/players` (with `connected`) | `GET /api/seats/me` |
| `COUNTDOWN_STARTED`, `COUNTDOWN_SKIPPED`, `ROUND_ENDED`'s round state | `GET /api/sessions/{id}` | `GET /api/seats/me` |
| `ROUND_ENDED` | `GET /api/sessions/{id}/rounds/{n}/results` | `GET /api/seats/me/rounds/{n}/results` |
| `GAME_FINISHED`, `GAME_CLOSED` | `GET /api/sessions/{id}/results` | `GET /api/seats/me/results` |
| `SCOREBOARD_CHANGED` | `GET /api/sessions/{id}/rounds/{n}/scoreboard` | (host only) |
| `HOST_AWAY`, `HOST_BACK` | `GET /api/sessions/{id}`: `hostAwaySince`, `closesAt` | `GET /api/seats/me`: `hostAwaySince`, `closesAt` |
| `GAME_CLOSED`'s reason | `GET /api/sessions/{id}`: `endReason` | `GET /api/seats/me`: `endReason` |

Both views have `null` for `hostAwaySince` and `closesAt` while the host is there and once the game is `FINISHED`, and for `endReason` until then (`COMPLETED`, `HOST_LEFT`, `ENDED_BY_HOST`, or `OPEN_TOO_LONG`). The host's view also has `openUntil` (LS-8d): when the game closes if no round starts, 8 hours after the launch or after the last round's end. It is `null` while a round runs and once the game is `FINISHED`. No event announces it beforehand. They differ on purpose during the 2-minute grace: the host's view shows the absence from its start, while the player's stays `null` until players are told, so it always matches `HOST_AWAY` (LS-7f). A host page reads its game before it subscribes, so it may see its own absence; it should show that only while its live connection is down.

To avoid missing an event between the GET and the subscription, subscribe first, then fetch. If an event arrives while the fetch is in flight, fetch again or keep the newer state.

A live event is a notification, not an acknowledgment. A command's HTTP response is what confirms it. Sends that fail on the server are logged and never fail the command.

## Limits

- **One backend instance.** Spring's simple broker, the players' connection list (`InMemoryPlayerConnections`), and who watches each game's host topic (`InMemoryHostWatchers`) live in the backend's memory. That's enough for the target (NFR-001: up to 50 rooms of 25 racers at once, 1,250 racers): the list holds a few connection IDs per player, under about 1 MB in all, and each event goes only to its own game's topic. Moves over HTTP to Postgres and the open sockets' memory are the larger costs to load-test (NFR-039). A restart clears them, but every connection drops at the same moment, and each browser is counted again when it reconnects.
- **Scaling out** to several instances needs both to move together: a relay broker (for example RabbitMQ or Redis) so every instance's subscribers hear every event, and the connection list in a shared store behind the same `PlayerConnectionsGateway`. Moving only one of them is not enough.
- **Host presence relies on one instance too.** Who watches is lost on a restart, so every unfinished game's host counts as away until they subscribe again; a second instance starting up would mark watching hosts as away.
- **Spectating** and player-activity animations (FR-085 to FR-093) are the separate SPECTATE feature and are not sent.
- **Browser client:** the STOMP client in the frontend comes with the lobby and round screens. LS-6 is proven by full-context tests with Spring's `WebSocketStompClient`; `LiveWholeGameIntegrationTest` plays a whole game while a host and two players listen.
