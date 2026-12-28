# What the server does while a game runs

Two small jobs look after live games: one checks that the host is still logged in, and one ends rounds on time (HOST-AUTH HA-4, LIVE-SESSION LS-4, LS-7 and LS-8). What the pages hear about it is described in [live events](../api/live-events.md).

On this page: [The host's live connection](#the-hosts-live-connection) · [The round deadline job](#the-round-deadline-job)

## The host's live connection

A request shows its login each time. The live connection of a host page (`/api/live`) shows it only once, when it opens, and then stays open for hours. So `HostLoginsJob` looks at every open host page every 10 seconds:

- **The login has ended:** the page gets the message `Please log in first.` and its connection closes. It doesn't matter how the login ended: by logging out, by changing the password, or because its time was over. The game goes on under the rules for an absent host, so a host who logs in again in time continues it.
- **The page watches a game that hasn't finished:** this counts as activity, so a host who explains at the board for more than 30 minutes stays logged in. The login still ends after its 8 or 10 hours.

`max-flow-racer.host-logins.check-interval` sets how often it looks (`10s`). Keep it far below 30 minutes. `max-flow-racer.round-timer.enabled=false` switches it off together with the [round deadline job](#the-round-deadline-job).

A browser can be a host's and a player's at the same time, and it sends both cookies with every page. That is why each page says on CONNECT whose it is: see [live events](../api/live-events.md#connecting).

### Try it

Start the backend with `scripts/dev-backend.sh` and the frontend with `npm --prefix frontend run dev`.

1. Register at `http://localhost:5173/register`, or log in at `/login`.
2. In My games, make a game, and click **Host live** and then **Start lobby**.
3. Join it in a private window at `http://localhost:5173/join`. The player appears on the host's page at once.
4. Open My games in another tab of the host's browser, and click **Log out**.

Within 10 seconds the host's page loses its live connection and shows **Log in again to continue**. The player stays in the game. Log in there, and the game goes on.

## The round deadline job

A round ends in one of three ways:

- The host ends it, with `POST /api/sessions/{sessionId}/rounds/{roundNumber}/end`.
- The last player finishes.
- Its time is over, and a scheduled job (`RoundTimerJob`) ends it.

The host can also end the whole game with `POST /api/sessions/{id}/end`, and a running round ends with it.

Each tick of the job does five things, in this order:

- It ends every round past its deadline as `TIME_UP`.
- It saves `ACTIVE` for rounds whose 5-second countdown is over.
- It tells players, once, that their host has been away for 2 minutes (`HOST_AWAY`).
- It closes games whose host has been away for 7 minutes and that have no running round (`GAME_CLOSED`). They finish with end reason `HOST_LEFT`, keep the rounds played, and free their PIN.
- It closes games in which no round has started for 8 hours, counted from the launch or the last round's end, even if their host is there (`GAME_CLOSED`, end reason `OPEN_TOO_LONG`). A running round is never cut short.

### Its settings

They are in `application.properties`:

| Property | Default | Meaning |
| --- | --- | --- |
| `max-flow-racer.round-timer.enabled` | `true` | Runs the job. The full-context tests (`support/PostgresContainerTest`) set it to `false` and call `CloseDueRoundsUseCase` themselves. |
| `max-flow-racer.round-timer.interval` | `1s` | Delay between the end of one tick and the start of the next. A slow tick is never overtaken. |
| `max-flow-racer.close-abandoned-games.enabled` | `true` | Tells players about away hosts and closes their games. A host is present only while their page listens to the game's host topic, so with this on, a game played only through Swagger closes 7 minutes after its launch, or when its running round ends. Set it to `false` for that; rounds still end on time. `hostAwaySince` and `closesAt` in the game views stay the same either way, but with `false` nothing closes the game at that time. The 8-hour limit applies either way. |

The `openapi` profile, which exports the API contract from the dev database, runs no job and doesn't mark hosts away at startup, so an export never changes your dev games.

### Good to know

- **Players can never act late.** The interval only sets how soon a round's results appear after its deadline. Every action is checked against the round's stored deadline, and a save into an ended round is refused.
- **A restart loses nothing.** Deadlines are database columns and not timers in memory, so the first tick after a restart closes the rounds that ran out while the server was down.
- **More than one server may run the job.** Ending a round locks it, so a round never ends twice.
- **At least one server must run**, or nothing ends rounds on time. With the default interval, the job runs about 86,000 small indexed queries a day for each server. That is nothing for PostgreSQL, but it would keep a database awake that pauses when idle.
