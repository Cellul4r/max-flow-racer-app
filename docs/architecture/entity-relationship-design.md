# Entity-Relationship Design

> **Status:** Initial PostgreSQL design proposal for review. This is a logical model, not implemented persistence or an approved migration. It builds on the existing requirements and attempt design; unresolved rules remain open.

The [DBML source](max-flow-racer.dbml) contains the full diagram, keys, indexes, and relationship notes. Paste its contents into the editor at [dbdiagram.io](https://dbdiagram.io/d). DBML supports tables, composite keys, foreign keys, notes, and table groups; see the [official DBML documentation](https://dbml.dbdiagram.io/docs/).

## Relationship overview

```mermaid
erDiagram
    app_user ||--o{ game_configuration : owns
    app_user ||--o{ game_session : hosts
    app_user |o--o{ participant : optional_account
    game_configuration ||--o{ configuration_round : configures
    graph_problem ||--o{ configuration_round : selected_for
    graph_problem ||--|{ graph_node : contains
    graph_problem ||--|{ graph_edge : contains
    game_configuration |o--o{ game_session : launched_from
    game_session ||--|{ session_round : freezes
    graph_problem ||--o{ session_round : frozen_problem
    game_session ||--o{ participant : admits
    session_round ||--o{ player_attempt : has
    participant ||--o{ player_attempt : solves
    player_attempt ||--o{ augmentation_step : records
    player_attempt ||--o{ attempt_command : deduplicates
    player_attempt ||--o{ final_submission : evaluates
    augmentation_step |o--o{ augmentation_step : precedes
```

This overview shows domain relationships. The DBML also includes containment keys, command links, and active-head links. Optional account membership allows guests; the host is a registered user without a racer seat in the session they host.

## Tables and responsibilities

| Area | Tables | Responsibility |
| --- | --- | --- |
| Registered identity | `app_user` | Stable identity for configuration owners, hosts, and optional registered racers. Authentication details are deferred. |
| Saved games | `game_configuration`, `configuration_round` | Editable reusable settings and the selected problem/time limit for each round. |
| Original problems | `graph_problem`, `graph_node`, `graph_edge` | Complete validated immutable graphs, generator seed/version, and private reference maximum flow. |
| Live play | `game_session`, `session_round` | Frozen settings and problem selections alongside authoritative lifecycle timestamps. |
| Racer seats | `participant` | Session-local nickname/avatar, optional account link, removal, and private reconnect credential digest. |
| Solving and round results | `player_attempt` | One racer's active branch, revision, incorrect-final count, status, completion time, and awarded points per round. |
| Submitted history | `augmentation_step` | Immutable ordered path, entered bottleneck, residual changes, and exact player-entered graph snapshot. |
| Command receipts | `attempt_command` | Durable idempotency for augmentations, Undo, restart, and final submissions. |
| Final answers | `final_submission` | Immutable evaluated final answers tied to the revision and branch that were checked. |

## Saved configurations and frozen sessions

A saved game has up to three round slots. Draft configurations can be incomplete; launch requires one to three contiguous rounds with permitted time limits and validated problems (FR-009, FR-010, FR-016, FR-017).

Launching copies the configuration's title, description, difficulty, mode, penalty setting, and spectating setting into `game_session`, and copies each round's number, problem reference, and time limit into `session_round`. These copied fields are then immutable (FR-018).

Original graph problems, including nodes and edges, are immutable once validated. Regenerating a saved round creates a new problem and replaces that configuration's reference. Existing session rounds retain the old reference. Sharing an immutable problem preserves the session snapshot without duplicating every node and edge at each launch (FR-024, FR-025, FR-027).

Deleting a saved configuration cascades to its editable round slots and clears `game_session.source_configuration_id`. Frozen live settings, graphs, and results remain intact. Referenced problems and live history use restrictive deletion. Full account/data-retention rules need a separate decision.

## Graph identity and residual state

Nodes use positive Java `long` identifiers, represented by PostgreSQL `bigint`, with the composite key `(problem_id, node_key)`. Numeric node IDs may be reused in different problems. Edge endpoint foreign keys include `problem_id`, preventing an edge from connecting nodes from different problems. Graph validation must establish exactly one source, one sink, and all suitability conditions before use (FR-020 through FR-026).

Each original directed edge has a positive graph-scoped `long` ID, represented by `bigint` and the composite key `(problem_id, id)`. Edge IDs may be reused in different problems. A residual edge is identified within its problem by `(edge_id, direction)`, using `FORWARD` or `BACKWARD`. Endpoint pairs alone are insufficient when opposite original edges exist. The domain generator uses the versioned acyclic policies in [graph generation](graph-generation.md); general graph types still support opposite original edges.

Original topology is relational because nodes, endpoints, capacities, and problem membership need explicit integrity. Submitted step data uses bounded, versioned JSONB documents because the ordered path, edits, and full residual snapshot are saved and restored together. A capacity row for every arc after every move would add substantial diagram and storage complexity without an established query need.

The snapshot stores the complete player-entered capacities, including zero-capacity arcs and mathematically incorrect Challenge Mode values. Its schema must identify every original edge's forward and reverse residual arc. JSONB does not enforce those references: the server must validate membership, completeness, numeric bounds, and schema version without revealing mathematical correctness (FR-054 through FR-062, FR-075).

## Active history, Undo, and restart

`player_attempt` is unique on `(round_id, participant_id)`. Composite foreign keys ensure its round and participant belong to the same session.

`head_step_id` selects the current history tip. Each step records its parent and creation revision. Composite foreign keys require both the head and every parent to belong to the same attempt.

```text
A -> B -> C       head=C, revision=3
Undo             head=B, revision=4
Submit D         head=D, revision=5
Active chain: A -> B -> D
Stored history also retains C.
```

Undo changes the head and increments the attempt revision. It restores the preceding stored snapshot exactly; a null head restores the initial residual state derived from the immutable original graph. It never deletes steps or reduces incorrect-final counts (FR-063, FR-071 through FR-074, NFR-016 through NFR-018).

The proposed restart representation retains the same logical attempt row, moves its head to the initial state, and advances its revision while preserving final-submission history and penalties. Restart eligibility and detailed lifecycle transitions still need refinement; this representation does not define those rules.

## Idempotency, timing, and scoring

`attempt_command` is necessary in this proposal because an idempotency key on an augmentation alone cannot deduplicate Undo or final submissions. Its primary key is `(attempt_id, client_action_id)`. A request digest distinguishes an identical retry from reuse of the same action ID with a different payload (FR-111, NFR-012).

For an accepted command, the receipt, any new step/final answer, and attempt revision/head/result updates commit in one transaction. Conditional revision checks and round-state/deadline coordination prevent stale writes and submissions racing round closure. Acknowledgment follows commit. Rejected Guided moves leave the attempt state unchanged; a receipt can retain the rejection response. Duplicate detection must return an already-recorded result even if the original command has since finished the attempt or the round has ended.

Final submissions identify both `submitted_revision` and `head_step_id`, so later Undo or restart cannot change which solution was evaluated. An incorrect evaluated final increments `incorrect_final_submissions` once in the same transaction. Counts remain independent of active history; the enabled deduction is `min(count * 50, 250)` points (FR-078, FR-083). The completion-point formula and tie-breaking remain unresolved (FR-077, FR-084).

`player_attempt` holds the round result, including `VERIFIED_FINISHED`, `TIMEOUT`, or `DNF`. Timeout receives zero completion points; other non-completion scoring and interruption classifications need explicit rules. A separate result table is unnecessary initially. Session totals derive from awarded points across round attempts, rather than maintaining a second authoritative leaderboard (FR-045, FR-048, FR-080 through FR-082).

Round start, deadline, and actual end timestamps are server-owned. Persisted host disconnect/grace/suspension timestamps support recovery without resetting an active round. These fields support FR-042 through FR-049 and FR-104 through FR-112; they do not settle the lifecycle state machine or the transaction/locking protocol.

## Access and transient state

- Store the private reconnection credential's digest on the racer seat. An account ID, nickname, seat UUID, or public join code alone is not proof of seat ownership (FR-005, FR-103).
- The host's registered identity anchors presenter authorization and recovery. The authentication mechanism and credential lifecycle still need design.
- Do not expose private reference maximum-flow values, future round graphs, other racers' snapshots, or internal validation details through entity serialization. Challenge draft receipts must contain no correctness hints (FR-027, FR-075, FR-091).
- Socket connections, viewer subscriptions/counts, generic activity, and unsubmitted path/residual edits are ephemeral. They do not need authoritative database tables for the current requirements. Durable snapshots remain the recovery boundary (FR-087 through FR-093, FR-110).
- Host/player are session responsibilities rather than permanent roles on `app_user`. Validate that a session's host cannot also be its racer.

## Constraints beyond the diagram

DBML expresses primary/unique keys, foreign keys, and selected checks. It does not by itself enforce all domain rules. Before implementation, migrations and transactional services must additionally ensure:

- Exactly one source and sink, complete graph suitability, immutable validated graphs, and frozen session settings/problem references.
- Valid launch configuration, session capacity, admission cutoff, host exclusion from racing, and ownership checks.
- Monotonic attempt revisions; parent steps older than their child; head/parent matching the accepted command; and acyclic active history.
- JSON document shape, node/edge membership, complete snapshots, and mode-appropriate validation.
- Atomic agreement between receipts, resulting revisions, final-answer history, counters, finish timestamps, and awarded points.
- Round deadline/closure and attempt writes are coordinated so an ended round cannot accept another mutation.
- Immutable submitted steps, final answers, and completed command receipts.

Indexes cover configuration ownership, session round ordering, racer attempts/results, branch lookup, and command deduplication. PostgreSQL partial indexes or deferred constraints may be useful when implementing cross-row invariants. Index and snapshot-storage choices need measurement; the diagram does not establish capacity.

## Open decisions

- Authentication method, account credential schema, and reconnect credential issue/rotation/expiry policy.
- Concrete session/round states, round end reasons, host recovery transitions, and restart permissions.
- Completion-point formula, tie-breaking, and interruption/non-completion scoring.
- Structural numeric bounds for player-entered snapshots; domain generation presets and topology are defined in [graph generation](graph-generation.md).
- Nickname uniqueness and whether one registered account may hold multiple racer seats in a session.
- Join-code format/reuse, retention, deletion/anonymization, and historical results visibility.

These remain design questions, not newly approved requirements or a duplicated implementation backlog.

## Related specifications

- [Functional requirements](../requirements/functional-requirements.md)
- [Non-functional requirements](../requirements/non-functional-requirements.md)
- [Attempt versioning and Undo](../requirements/attempt-versioning-and-undo.md)
- [System architecture](system-architecture.md)
