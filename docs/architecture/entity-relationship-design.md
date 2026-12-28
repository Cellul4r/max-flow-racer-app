# Entity-Relationship Design

> **Status:** Broader PostgreSQL design proposal for review. V1 implements the five graph/configuration tables, V2 the two session tables, V3 the participants table, V4 the three attempt tables, V5 the round timing and round points, V6 the host's absence and the game's end reason, V7 two more end reasons, V8 accounts and their password hashes, V9 the login sessions, V10 the foreign keys of owners and hosts, and V11 the links in emails; the remaining identity model is proposed. It builds on the existing requirements and attempt design; unresolved rules remain open.

The [DBML source](max-flow-racer.dbml) contains the full diagram, keys, indexes, and relationship notes. Paste its contents into the editor at [dbdiagram.io](https://dbdiagram.io/d). DBML supports tables, composite keys, foreign keys, notes, and table groups; see the [official DBML documentation](https://dbml.dbdiagram.io/docs/).

## Implemented migration boundary

[V1](../../backend/src/main/resources/db/migration/V1__create_graph_and_configuration_tables.sql) is authoritative for the implemented `graph_problems`, `graph_nodes`, `graph_edges`, `game_configurations`, and `round_configurations` tables. The overview and DBML below retain the broader proposal's `graph_edge` and `configuration_round` names. V1 uses generated positive `BIGINT` problem/configuration IDs, signed `BIGINT` requested seeds, explicit node/edge ordering, `INTEGER` capacities and minute limits, and `TEXT` enum checks. It includes problem difficulty and owner and omits `validated_at`, diagnostic JSONB, reference traces, and cancellation certificates. Problem creation time defaults in SQL; configuration timestamps come from the application.

V1 enforces row checks, unique ordering/directed connections, at most one source and sink, and composite endpoint membership. Graph-related foreign keys restrict deletion; configuration deletion cascades its rounds. Repeated problem selections and opposite edges are allowed. SQL refuses a blank title or generator version, but sets no text length and allows the same title twice; the length limits are in the domain. The foreign keys of owners came with V10. Complete consecutive rounds, exactly one source/sink, graph suitability, matching difficulty, and immutable snapshots require application/adapter validation without triggers (FR-009, FR-010, FR-013, FR-016, FR-017, FR-024, FR-025). The persistence adapter saves a game with its rounds and new problems in one transaction: see [how saving works](../backend/saved-games.md#how-saving-works). For adding a migration, see [the backend README](../../backend/README.md#change-the-database).

[V2](../../backend/src/main/resources/db/migration/V2__create_session_tables.sql) (LIVE-SESSION LS-1) implements `game_sessions` and `session_rounds`; the overview and DBML below keep the singular `game_session` and `session_round` names. Launching copies the configuration's settings into `game_sessions` and each round's number, problem, and time limit into `session_rounds`, which has its own generated `id` for player attempts to reference (FR-016, FR-018). Settled here:

- Session states `LOBBY`, `IN_ROUND`, `BETWEEN_ROUNDS`, `FINISHED`; round states `PENDING`, `COUNTDOWN`, `ACTIVE`, `ENDED`. A new session is `LOBBY` with every round `PENDING`.
- The join code is a 6-digit PIN stored as `TEXT` (`^[0-9]{6}$`), so a leading 0 is kept. A partial unique index makes it unique only among sessions that are not `FINISHED`; a finished session's code can be reused (FR-030).
- Deleting the source configuration sets `source_configuration_id` to NULL and keeps the session and its rounds. Deleting a problem used by a session round, or a session that has rounds, is restricted (FR-108).
- `host_user_id` is the account of the host who launched the game. Its foreign key came with V10 (below).

Round timing and the session's `ended_at` came with V5, the host's absence and the game's end reason with V6, and two more end reasons with V7 (below). The JPA adapter checks the join code and inserts the session with its rounds in one transaction; a concurrent launch that draws the same code is rejected by the partial unique index.

[V3](../../backend/src/main/resources/db/migration/V3__create_participants_table.sql) (LIVE-SESSION LS-2) implements `participants`, the racer seats; the overview and DBML below keep the singular `participant` name. Settled here:

- A nickname is 1 to 15 characters with no spaces around it (`char_length` counts an emoji as one character, like Java's code points). A partial unique index on `(session_id, lower(nickname))` among rows with no `removed_at` makes it unique per session, ignoring case; removing a player frees it.
- `avatar` is one of 8 shapes: `CIRCLE`, `SQUARE`, `TRIANGLE`, `DIAMOND`, `PENTAGON`, `HEXAGON`, `STAR`, `CROSS`.
- `seat_token_digest` is the unique SHA-256 hex digest of the `mfr_seat` cookie's token; the token itself is never stored (NFR-020, NFR-025).
- `removed_at` marks a seat the host removed; it is never earlier than `joined_at`. Deleting a session that has seats is restricted.

A join locks the session row (`SELECT ... FOR NO KEY UPDATE`), applies the lobby rule (only in `LOBBY`, at most 25 active seats for now, nickname free), and inserts the seat in one transaction, so two players can never both take the last place; the partial unique index is the database's last guard. `user_id` comes with HOST-AUTH, and the `(session_id, id)` key for attempts came with LS-3. A seat has no expiry column: it works while the game is unfinished and for 1 hour after its `ended_at` (`SeatLifetime`, LS-7e). The browser keeps the cookie for 12 hours from joining.

[V5](../../backend/src/main/resources/db/migration/V5__add_round_timing_and_results.sql) (LIVE-SESSION LS-4c) adds round timing, the game's end, and round points. Settled here:

- `session_rounds` gains `countdown_started_at`, `started_at`, `deadline_at`, `ended_at`, and `end_reason` (`TIME_UP`, `HOST`, `ALL_FINISHED`). A `PENDING` round has none of them, a `COUNTDOWN` or `ACTIVE` round the three start times only, and an `ENDED` round all five. The start comes after the countdown start, and the deadline is the start plus the frozen time limit; the countdown's length is not fixed in SQL, so saved rounds keep their own times. A `TIME_UP` round ends at its deadline; `HOST` ends it from the countdown on and `ALL_FINISHED` from the start on, both before the deadline (FR-039, FR-042 to FR-045, FR-048).
- A partial index on `deadline_at` over running rounds (`COUNTDOWN`, `ACTIVE`) serves the deadline job (LS-4f).
- `game_sessions.ended_at` is set exactly when the game is `FINISHED`, never before its launch (FR-047).
- `player_attempts.completion_points` is written when the round ends: `NULL` while `SOLVING`, exactly 0 for `TIMEOUT` and `ENDED_BY_HOST` (FR-080), and 0 to 1000 for a verified finish, which has none until its round ends (owner, 2026-12-15). A live scoreboard works a finisher's points out from the round's times and the attempt's finish, which never change afterwards, so the stored points equal what it showed.
- An attempt has no end time of its own: it closes when its round ends, and the round's `ended_at` is that one fact (owner, 2026-12-15).

Rows saved before V5 (LOBBY or running games with `PENDING` rounds, unscored attempts) leave every new column `NULL` and stay valid. Checks that span rows, such as "an `IN_ROUND` game has exactly one running round" or "a `COMPLETED` game has ended every round", stay in `GameSession` and the locked adapters, without triggers.

[V6](../../backend/src/main/resources/db/migration/V6__add_host_absence_and_game_end_reason.sql) (LIVE-SESSION LS-7b) adds the host's absence and the game's end reason (FR-104 to FR-109). Settled here:

- `game_sessions.host_disconnected_at` starts as the launch time, is cleared when the host first watches the game's host topic, and is set again when their last such subscription ends; it is never before the launch. Starting at the launch means a lobby whose host never opens the live page is still closed and frees its join code (owner, 2026-12-22). Only that moment is stored: the 2-minute grace and the 5-minute suspension are worked out from it in the domain (`HostAbsence`), so saved rows keep working if those lengths change (owner, 2026-12-22).
- `game_sessions.end_reason` is `COMPLETED` (the last round ended) or `HOST_LEFT` (the game closed because its host never came back), set exactly when the game is `FINISHED`. A `HOST_LEFT` game had its host away and closed no earlier than they left; its `ended_at` is the closing. Games already `FINISHED` before V6 are `COMPLETED`.
- A closing never cuts a running round short, so only a `HOST_LEFT` game finishes with rounds it never started. That spans rows, so `GameSession` refuses a stored reason that contradicts the rounds when the game is loaded, and the adapter always writes the reason the domain works out (owner, 2026-12-22).
- A partial index on `host_disconnected_at` over unfinished games whose host is away serves the closing job (LS-7d).

[V7](../../backend/src/main/resources/db/migration/V7__add_game_closing_reasons.sql) (LIVE-SESSION LS-8b) lets a game finish before its last round for two more reasons. It adds no column:

- `game_sessions.end_reason` may also be `ENDED_BY_HOST` (the host ended the game, FR-101) or `OPEN_TOO_LONG` (no round started for 8 hours). V6's rules hold for them too: a reason exactly when the game is `FINISHED`, and `ended_at` is the closing. Neither needs the host to be away.
- The 8 hours count from `launched_at` and start again at each round's `ended_at` (owner, 2026-12-23). They are worked out in the domain (`GameSession.IDLE_LIMIT`) and not stored, like the host's 7 minutes.
- Like `HOST_LEFT`, both finish a game with rounds it never started, and `GameSession` refuses a stored reason that contradicts the rounds.
- A partial index on `launched_at` over games in `LOBBY` or `BETWEEN_ROUNDS` serves the job that closes forgotten games (LS-8c).

[V8](../../backend/src/main/resources/db/migration/V8__create_account_tables.sql) (HOST-AUTH HA-1b) creates `app_users` and `password_credentials` (FR-002). Settled here:

- An account has an email and no display name (owner, 2026-12-24). The email is stored in one form, lower case without spaces around it, so its unique constraint also stops the same email in other letter case. The full email rules are in the domain (`Email`).
- The password hash is a row of its own, so an account can have a password, a Google login, or both. A check refuses text that does not look like a hash, and deleting an account deletes its password.
- Every owner ID in use before V8 gets a reserved account, `owner-<id>@dev.invalid`, without a password, and new IDs continue after the highest one. Without this, the first person to register would get ID 1 and with it somebody's games. A database without games gets none.
- The adapter saves the account and its hash in one transaction with `INSERT ... ON CONFLICT (email) DO NOTHING`, so of two registrations of one email at the same moment only the first is saved.
- The foreign keys from the owner and host columns came with HA-3 (V10, below). When an email was confirmed came with HA-6 (V11, below).

[V9](../../backend/src/main/resources/db/migration/V9__create_login_session_tables.sql) (HOST-AUTH HA-2b) creates `spring_session` and `spring_session_attributes`, where Spring Session keeps who is logged in, so a login survives a restart of the backend. The backend deletes rows itself in one case: changing the password deletes the account's logins in the same transaction (HA-2e). Settled here:

- The columns are the ones of Spring Session's own file for PostgreSQL, because its code writes and deletes the rows. Its row IDs are UUIDs, the one exception to the rule that every table counts its own IDs. Compare them with its file again before a new major version. Spring's automatic table creation is off, so only Flyway changes the database.
- `session_id` is readable, but it is worthless alone: the login cookie also needs a signature that only the backend can make (HA-2c).
- `principal_name` holds the account's ID as text and not the email, which can be longer than its 100 characters. It has no foreign key to `app_users`.
- Expired sessions are deleted every minute by Spring Session, and what a session remembers is deleted with it.

[V10](../../backend/src/main/resources/db/migration/V10__add_owner_foreign_keys.sql) (HOST-AUTH HA-3) connects the owner of a problem, a saved game, and a live game to an account in `app_users`. Settled here:

- An owner who still had no account got a placeholder first, as in V8. Every row kept its owner.
- An account that owns something can't be deleted. What happens to its games is decided when deleting an account becomes a feature.
- In development, the first request of a host without an account creates the same kind of placeholder, so a fresh database works at once. A server without that shortcut never does this.

[V11](../../backend/src/main/resources/db/migration/V11__add_email_links.sql) (HOST-AUTH HA-6) adds `app_users.email_confirmed_at` and creates `email_links`, the links that were sent by email to confirm an address or to choose a new password. Settled here:

- `email_confirmed_at` is empty until the owner opens a link that was sent to the address. An empty one locks nothing (owner, 2026-12-26). Accounts from before V11 start empty.
- Only the SHA-256 digest of a link's secret is saved, as for the players' seats. The secret itself is only in the email.
- A partial unique index allows one open link per account and purpose, so a newer link replaces the older one also when two are asked for at the same moment.
- An ended link stays, because it counts for the limit of 3 an hour per account and purpose. The next link of the same kind deletes the ones older than an hour, so an account has at most three rows of each kind and no cleanup job is needed.

[V12](../../backend/src/main/resources/db/migration/V12__add_google_logins.sql) (HOST-AUTH HA-5) creates `google_logins`, which says which account a person at Google opens. Settled here:

- The person is Google's own number for them (`sub`), as text, and not their email. An email can change at Google or go to somebody else.
- The account's ID is the primary key, so an account has at most one Google login, and a unique constraint gives each person at most one account.
- Nothing else from Google is saved: no name, no photo, no key.
- Adding a Google login locks the account's row. When its email was never confirmed, the same transaction deletes the password, ends the account's logins, and ends its open links.

## Relationship overview

```mermaid
erDiagram
    app_user ||--o| password_credential : logs_in_with
    app_user ||--o| google_login : logs_in_with_google
    app_user ||--o{ email_link : gets_by_email
    app_user ||--o{ game_configurations : owns
    app_user ||--o{ game_session : hosts
    app_user |o--o{ participant : optional_account
    game_configurations ||--|{ configuration_round : configures
    graph_problems ||--o{ configuration_round : selected_for
    graph_problems ||--|{ graph_nodes : contains
    graph_problems ||--|{ graph_edge : contains
    game_configurations |o--o{ game_session : launched_from
    game_session ||--|{ session_round : freezes
    graph_problems ||--o{ session_round : frozen_problem
    game_session ||--o{ participant : seats
    session_round ||--o{ player_attempt : has
    participant ||--o{ player_attempt : solves
    player_attempt ||--o{ augmentation_step : records
    player_attempt ||--o{ attempt_command : deduplicates
    augmentation_step |o--o{ augmentation_step : precedes
```

This overview shows domain relationships. The DBML also includes containment keys, command links, and active-head links. Optional account membership allows guests; the host is a registered user without a racer seat in the session they host.

## Tables and responsibilities

| Area | Tables | Responsibility |
| --- | --- | --- |
| Registered identity | `app_user`, `password_credential` | Stable identity, with an email, for configuration owners, hosts, and optional registered racers, and the hash of its password when it has one (V8). |
| Links in emails | `email_link` | The links to confirm an email or to choose a new password: a digest, until when it works, and whether it ended (V11). |
| Logins | `spring_session`, `spring_session_attributes` | Who is logged in and until when, written by Spring Session (V9). |
| Saved games | `game_configurations`, `configuration_round` | Editable reusable settings and the selected problem/time limit for each round. |
| Original problems | `graph_problems`, `graph_nodes`, `graph_edge` | Complete validated immutable graphs owned by the creating host, generator seed/version, and private reference maximum flow. Ownership survives configuration deletion. |
| Live play | `game_session`, `session_round` | Frozen settings and problem selections alongside authoritative lifecycle timestamps. |
| Racer seats | `participant` | Session-local nickname (unique among active seats, ignoring case) and avatar, optional account link, removal (which frees the nickname and stops the seat cookie), and the private seat token digest. At most 25 active seats per session for now. |
| Solving and round results | `player_attempt` | One racer's position (head and tail), revision, incorrect-final count, status, finish time, and completion points (V5, written when the round ends) per round. |
| Submitted history | `augmentation_step` | Immutable path, entered bottleneck, and edited residual edges exactly as typed. No snapshot is stored: loading rebuilds each from its parent with the step's edits. |
| Command receipts | `attempt_command` | One row per accepted action (augmentations, Undo, Redo, move to a step, restart, final answers) with its reply, for idempotent retries. A final answer is a row here. |

## Saved configurations and frozen sessions

A saved game contains one to three complete rounds, ordered and numbered consecutively from 1. Each round has a positive whole-minute time limit and a required reference to a generated, validated problem. The host configures settings and generates all problems before saving; generated problems can be previewed, and incomplete form state stays in the frontend. Graph validation is automatic and does not require manual host review. The future persistence adapter must atomically persist the complete configuration, rounds, and selected validated problems through the existing application workflow (FR-009, FR-010, FR-016, FR-017).

The `gameconfiguration.domain` records validate positive configuration, owner, and problem IDs; required title, difficulty, and mode; nonnegative revision; timestamp ordering; complete round membership; and immutable round collections. These identifiers use Java `long` and PostgreSQL `bigint`. Owner and problem references use the same numeric types throughout the proposal; other entity ID types remain unchanged. Saved domain records receive assigned IDs; the application supplies timestamps, while the future adapter obtains new configuration/problem IDs from SQL identities. New configurations start at revision 0 with equal creation and update times. The plain Java workflow checks expected revisions and submits atomic repository operations; database rollback and concurrent-update guarantees require the future adapter.

Custom durations use Java `int` and SQL `integer`, accepting 1 through `Integer.MAX_VALUE` minutes without a preset list or additional business maximum. Penalties may be enabled only in Challenge Mode; Guided Mode always has penalties disabled (FR-013). Positive problem IDs are references, not proof of graph existence or validation; the future save use case must verify them.

Launching copies the configuration's title, description, difficulty, mode, penalty setting, and spectating setting into `game_session`, and copies each round's number, problem reference, and time limit into `session_round`. These copied fields are then immutable (FR-018).

Original graph problems, including nodes and edges, are immutable once validated. Regenerating a saved round creates a new problem and replaces that configuration's reference. Existing session rounds retain the old reference. Sharing an immutable problem preserves the session snapshot without duplicating every node and edge at each launch (FR-024, FR-025, FR-027).

Deleting a saved configuration cascades to its editable round slots and clears `game_session.source_configuration_id`. Frozen live settings, graphs, and results remain intact. Referenced problems and live history use restrictive deletion. Full account/data-retention rules need a separate decision.

## Identifiers

Every table with its own `id` uses an auto-increment `bigint` (PostgreSQL `BIGINT GENERATED ALWAYS AS IDENTITY`), as V1 does; no row ID is a UUID, except in Spring Session's own table (V9). Rows the domain must name inside a parent before the database assigns an `id` use a per-parent number: `graph_nodes.node_key`, `graph_edge.id`, and `configuration_round.round_number` as composite keys (implemented in V1), and `augmentation_step.step_number` alongside its own `id`.

The only UUIDs of our own are `client_action_id` idempotency keys. The browser creates one before sending a command, so a retry after a lost reply can be recognised; an auto-increment value only exists after the server inserts a row, so the browser could not know it in advance.

## Graph identity and residual state

Nodes use positive Java `long` identifiers, represented by PostgreSQL `bigint`, with the composite key `(problem_id, node_key)`. Numeric node IDs may be reused in different problems. Edge endpoint foreign keys include `problem_id`, preventing an edge from connecting nodes from different problems. Graph validation must establish exactly one source, one sink, and all suitability conditions before use (FR-020 through FR-026).

Each original directed edge has a positive graph-scoped `long` ID, represented by `bigint` and the composite key `(problem_id, id)`. Edge IDs may be reused in different problems. A residual edge is identified within its problem by `(edge_id, direction)`, using `FORWARD` or `BACKWARD`. Endpoint pairs alone are insufficient when opposite original edges exist. The domain generator uses the versioned acyclic policies in [graph generation](graph-generation.md); general graph types still support opposite original edges.

Original topology is relational because nodes, endpoints, capacities, and problem membership need explicit integrity. Submitted step data uses bounded, versioned JSONB documents because the ordered path, edits, and full residual snapshot are saved and restored together. A capacity row for every residual edge after every move would add substantial diagram and storage complexity without an established query need.

The snapshot stores the complete player-entered capacities, including zero-capacity residual edges and mathematically incorrect Challenge Mode values. Its schema must identify every original edge's forward and backward residual edge. JSONB does not enforce those references: the server must validate membership, completeness, numeric bounds, and schema version without revealing mathematical correctness (FR-054 through FR-062, FR-075).

## Active history, Undo, and restart

`player_attempt` is unique on `(round_id, participant_id)`. Composite foreign keys ensure its round and participant belong to the same session.

Steps are addressed by `(attempt_id, step_number)`. `head_step_number` marks where the player is now and `tail_step_number` the furthest step on the visible line Start → … → tail (null = Start). Steps after the head are undone and can be redone; a new move becomes both head and tail, so undone steps leave the line for good. Each step records its parent step number, which is earlier than its own, and the action ID of the command that made it. Composite foreign keys require the head, the tail, and every parent to belong to the same attempt; the keys between the three attempt tables are checked at commit, because one save writes the attempt, its new command, and its new step together.

```text
A -> B -> C       head=C, tail=C, revision=3
Undo             head=B, tail=C, revision=4   (C undone, can be redone)
Submit D         head=D, tail=D, revision=5
Active chain: A -> B -> D
Stored history also retains C.
```

Undo changes the head and increments the attempt revision. It restores the preceding stored snapshot exactly; a null head restores the initial residual state derived from the immutable original graph. It never deletes steps or reduces incorrect-final counts (FR-063, FR-071 through FR-074, NFR-016 through NFR-018).

The proposed restart representation retains the same logical attempt row, moves its head and tail to the initial state (clearing Redo), and advances its revision while preserving the command history and penalties. Restart eligibility and detailed lifecycle transitions still need refinement; this representation does not define those rules.

## Idempotency, timing, and scoring

`attempt_command` is necessary in this proposal because an idempotency key on an augmentation alone cannot deduplicate Undo or final submissions. It has its own `bigint` ID and is unique on `(attempt_id, client_action_id)` and on `(attempt_id, resulting_revision)`, which is always `expected_revision + 1`. A retry is recognised by comparing the whole command with the saved one (FR-111, NFR-012), so each fact of the command is stored once: Undo, Redo, and restart need only the action ID and expected revision; a Submit's move is its `augmentation_step` row (its expected head is that step's parent); only a move to a step and a final answer keep a `command_payload`. The reply is `resulting_revision` plus `reply_head_step_number` (history actions) or `final_status` and `failed_part` (final answers).

For an accepted command, the receipt, any new step, and the attempt's revision, head, and result updates commit in one transaction. Conditional revision checks and round-state/deadline coordination prevent stale writes and submissions racing round closure. Acknowledgment follows commit. Rejected Guided moves leave the attempt state unchanged. The domain records receipts only for accepted commands, so a rejected command retried with the same action ID is evaluated again and still changes nothing. Duplicate detection must return an already-recorded result even if the original command has since finished the attempt or the round has ended.

A final answer's command row keeps its expected revision and, in `command_payload`, the expected head, the entered flow, the source-side node keys, and the cut edge IDs (FR-060), so later Undo or restart cannot change which solution was evaluated. Its `failed_part`, the first failing part (moves, flow, or cut; null when correct), is the only feedback the player receives. An incorrect evaluated final increments `incorrect_final_submissions` once in the same transaction. Counts remain independent of active history; the enabled deduction is `min(count * 50, 250)` points (FR-078, FR-083). A verified finish earns `max(0, round(1000 * time left / time limit) - deduction)`; within a round, more points rank first, equal points go to the earlier server finish, and exact ties share a rank (FR-077, FR-084, LS-4b, owner 2026-12-15).

`player_attempt` holds the round result, including `VERIFIED_FINISHED`, `TIMEOUT` (the timer ran out), or `ENDED_BY_HOST` (the host ended the round by hand while the player was still solving; formerly `DNF`). `TIMEOUT`, `ENDED_BY_HOST`, and no attempt at all receive zero completion points. Ending a round writes every attempt's `completion_points` and closing status in one transaction. A separate result table is unnecessary. Session totals derive from awarded points across round attempts, rather than maintaining a second authoritative leaderboard (FR-045, FR-048, FR-080 through FR-082).

Round start, deadline, and actual end timestamps are server-owned. Persisted host disconnect/grace/suspension timestamps support recovery without resetting an active round. These fields support FR-042 through FR-049 and FR-104 through FR-112; they do not settle the lifecycle state machine or the transaction/locking protocol.

## Access and transient state

- Store the private seat token's digest (`seat_token_digest`) on the racer seat. An account ID, nickname, seat ID, or public join code alone is not proof of seat ownership (FR-005, FR-103).
- The host's registered identity anchors presenter authorization and recovery. Hosts log in with a password or Google and keep a session cookie; the decisions and steps are under HOST-AUTH in the [feature list](../feature_list.json).
- Do not expose private reference maximum-flow values, future round graphs, other racers' snapshots, or internal validation details through entity serialization. Challenge draft receipts must contain no correctness hints (FR-027, FR-075, FR-091).
- Socket connections, viewer subscriptions/counts, generic activity, and unsubmitted path/residual edits are ephemeral. They do not need authoritative database tables for the current requirements. Durable snapshots remain the recovery boundary (FR-087 through FR-093, FR-110).
- Host/player are session responsibilities rather than permanent roles on `app_user`. Validate that a session's host cannot also be its racer.

## Constraints beyond the diagram

DBML expresses primary/unique keys, foreign keys, and selected checks. It does not by itself enforce all domain rules. Before implementation, migrations and transactional services must additionally ensure:

- Exactly one source and sink, complete graph suitability, immutable validated graphs, and frozen session settings/problem references.
- Atomic saving of complete configurations and selected validated problems; valid launch configuration, session capacity, the join cutoff, host exclusion from racing, and ownership checks.
- Monotonic attempt revisions; parent steps older than their child; head/parent matching the accepted command; and acyclic active history.
- JSON document shape, node/edge membership, complete snapshots, and mode-appropriate validation.
- Atomic agreement between receipts, resulting revisions, final-answer history, counters, finish timestamps, and awarded points.
- Round deadline/closure and attempt writes are coordinated so an ended round cannot accept another mutation.
- Immutable submitted steps, final answers, and completed command receipts.

Indexes cover configuration ownership, session round ordering, racer attempts/results, branch lookup, and command deduplication. PostgreSQL partial indexes or deferred constraints may be useful when implementing cross-row invariants. Index and snapshot-storage choices need measurement; the diagram does not establish capacity.

## Open decisions

- Accounts and passwords are settled by V8, login sessions by V9, links in emails by V11, and Google logins by V12. Issuing the seat token at join is settled by V3; the seat works until 1 hour after the game's `ended_at` (LS-7e), without rotation.
- Restart permissions. Session and round states are settled by V2, round end reasons and timing by V5, host recovery by V6, and the host's own ending and the 8-hour limit by V7.
- Structural numeric bounds for player-entered snapshots; domain generation presets and topology are defined in [graph generation](graph-generation.md).
- Whether one registered account may hold multiple racer seats in a session. Nickname uniqueness is settled by V3.
- Retention, deletion/anonymization, and historical results visibility. The join-code format and reuse are settled by V2.

These remain design questions, not newly approved requirements or a duplicated implementation backlog.

## Related specifications

- [Functional requirements](../requirements/functional-requirements.md)
- [Non-functional requirements](../requirements/non-functional-requirements.md)
- [Attempt versioning and Undo](../requirements/attempt-versioning-and-undo.md)
- [System architecture](system-architecture.md)
