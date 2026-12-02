# Player Attempt State, Versioning, Undo, and Branch Replacement

> **Design decision (recommended MVP):** Persist the original problem graph and a complete **player-entered residual-graph snapshot after each submitted augmentation**, plus an immutable step record. Maintain a monotonic attempt revision and a pointer to the **active history head**.

This is not Git branching in the user interface; it is a simple append-only audit trail with an active pointer. It is safe when a player Undoes Step 3 and submits an alternative Step 3.

## Why a version number alone is insufficient

Consider the player's actions:

```text
Initial graph: G0, active head = null, revision 0
    |
Step A: path P1, bottle b1, player snapshot G1
    |                                  revision 1, head A
Step B: path P2, bottle b2, player snapshot G2
    |                                  revision 2, head B
Step C: path P3, bottle b3, player snapshot G3
                                       revision 3, head C

UNDO Step C
    -> do NOT delete G2 or derive the mathematical solution
    -> set active head back to B      revision 4, head B, visible graph G2

New Step D: different path P3', bottle b3', player snapshot G3'
    -> parent_step_number = B         revision 5, head D, visible graph G3'

Old Step C remains in audit history, but is NOT on the active branch.
No redo from C is allowed after submitting D.
```

**Key idea:** `attempt_revision` never goes backward, even when Undo moves the graph back to an older snapshot. `head_step_number` selects the current step and `tail_step_number` the end of the active line.

## Suggested persistence model

### `player_attempt`

| Field | Purpose |
| --- | --- |
| `id`, `round_id`, `participant_id` | Owner of one player's round attempt |
| `attempt_revision` | Monotonically increasing integer; increment for every accepted mutation |
| `head_step_number` | Where the player is now; null at G0 |
| `tail_step_number` | Furthest step on the active line; steps after the head are undone and can be redone; null at G0 |
| `status` | `SOLVING`, `VERIFIED_FINISHED`, `TIMEOUT`, `ENDED_BY_HOST` (host ended the round by hand; formerly `DNF`) |
| `incorrect_final_submissions` | Counts score penalties independent of Undo |
| `updated_at` | Server-side timestamp |

### `augmentation_step` (immutable)

| Field | Purpose |
| --- | --- |
| `id`, `attempt_id`, `step_number`, `parent_step_number` | Unique step and its active predecessor |
| `created_revision` | Revision at which the step was created |
| `selected_residual_edges` | Exact ordered path (edge identity + direction) |
| `entered_bottleneck` | User-entered exact bottleneck |
| `entered_residual_changes` | Edited capacities entered by player |
| `player_graph_snapshot` | Full resulting user-entered residual state |
| `client_action_id` | Unique idempotency key |
| `server_created_at` | Persistence timestamp |

Optional immutable `attempt_event` audit rows can record `UNDO`, `RESTART`, `FINAL_SUBMISSION_FAILED` and other actions. No separate table is required in the first implementation if a transactionally updated attempt row plus immutable steps provides enough traceability.

## Request and response contract (illustrative)

**Submit a new augmentation**

```json
{
  "type": "SUBMIT_AUGMENTATION",
  "attemptId": "attempt-123",
  "expectedRevision": 4,
  "clientActionId": "1d04b16f-unique",
  "parentStepId": "B",
  "pathArcIds": ["e1:+", "e4:-", "e9:+"],
  "bottleneck": 2,
  "residualUpdates": [
    {"arcId": "e1:+", "capacity": 3},
    {"arcId": "e1:-", "capacity": 5}
  ],
  "playerGraphSnapshot": {"arcCapacities": {"e1:+": 3, "e1:-": 5}}
}
```

The abbreviated graph snapshot is illustrative; production payloads must have a complete, consistent snapshot schema or the server must reconstruct the **user-entered** state from submitted changes. A server may reject *structurally malformed* payloads without revealing mathematical correctness.

**Accepted Challenge-mode save**

```json
{
  "type": "DRAFT_SAVED",
  "attemptId": "attempt-123",
  "revision": 5,
  "headStepId": "D",
  "saved": true
}
```

Never return `correct`, `expectedBottleneck`, `expectedResidual`, or other mathematical hints in Challenge Mode.

**Undo**

```json
{
  "type": "UNDO_AUGMENTATION",
  "attemptId": "attempt-123",
  "expectedRevision": 5,
  "clientActionId": "ddc9d6f5-unique"
}
```

Server atomically changes `head_step_number` to the previous active step and increments `attempt_revision`. The response includes the new revision, head step ID, and saved **player-entered graph snapshot** (or a snapshot reference).

## Transaction algorithm

```text
submitAugmentation(command):
    verify participant owns attempt; round active; attempt not finished
    begin transaction
      lock attempt row (or CAS UPDATE with expectedRevision)
      if clientActionId already processed: return previous result
      if attempt.revision != command.expectedRevision: reject STALE_REVISION
      if command.parentStepId != attempt.headStepId: reject STALE_PARENT
      validate message shape and bounded values

      if mode == GUIDED:
          mathematically validate path + exact bottleneck + manual residual edits
          reject incorrect moves without changing committed state
      else:
          DO NOT give mathematical validation feedback
          store player-entered step as tentative

      insert immutable augmentation_step(parent = current head)
      attempt.headStepId = newly inserted step
      attempt.revision += 1
    commit transaction
    notify owner and authorized spectators with ordered new state

undoAugmentation(command):
    verify participant owns attempt; round active; attempt not finished
    begin transaction
      lock attempt row
      idempotency check; expectedRevision check
      if headStepId == null: reject NOTHING_TO_UNDO
      prior = currentHead.parentStepId
      attempt.headStepId = prior
      attempt.revision += 1
    commit transaction
    send authoritative player-entered snapshot of prior (or original G0)

finalSubmission(command):
    lock/verify active attempt and round deadline
    walk parentStepId from head to original; reverse order
    independently validate ONLY this active chain
    verify feasible final flow and min-cut witness
    record correct finish or incorrect-final-submission count
```

## Rules for Undo and new path

1. Undo is allowed only while the player is solving, not after verified finish or round close.
2. Undo restores the exact prior **player-entered** state, even if mathematically wrong.
3. Each Undo increments revision and changes the active head pointer.
4. The next augmentation's `parent_step_number` is the current head, **not** the abandoned step.
5. Abandoned steps may remain for auditing/replays; they are excluded from final validation and active graph rendering.
6. If redo is implemented, it is available only until a different new augmentation is submitted; after branching, clear the redo path.
7. Undo does not change the timer or decrease incorrect final submission count.
8. A repeated command with the same `clientActionId` must never create an extra step.
9. Stale clients receive a conflict and recover via a fresh authoritative snapshot; don't silently merge racing attempts.

## Spectator and reconnection synchronization

- Every durable state mutation has an attempt revision and server-assigned sequence.
- On joining/rejoining, fetch `{attemptRevision, headStepId, playerGraphSnapshot}` then subscribe to updates after that revision.
- On Undo, send a **full state replacement** (or clear instruction) to all authorized spectators. Do not try to animate an obsolete branch as if it remained active.
- In-progress cursor/node selection is ephemeral; it does not need to survive disconnects.
- Save the full player-entered state after each acknowledged submitted augmentation. Only **acknowledged complete steps** are guaranteed recoverable for MVP.

## Implementation choices for Spring Boot

- Apply the submit/undo mutation within a single database transaction (`@Transactional`) using an optimistic `@Version` field or explicit version conditional update. If other application-side locks are used, they must not replace database concurrency control.
- Use a database uniqueness constraint on `(attempt_id, client_action_id)` for idempotency; capture idempotency for Undo too (via command record).
- Keep a single owner of each per-player attempt's ordering; don't allow multiple browser tabs to overwrite it without revision checks.
- Reconnect after a lost acknowledgment by checking the idempotency key and fetching the current attempt revision.
- For small educational graphs and at most 100 racers per room, storing complete residual snapshots per acknowledged augmentation is a sensible initial trade-off; benchmark and optimize only when needed.

## Acceptance checks

- [ ] After Step A → B → C, Undo restores the exact snapshot after B.
- [ ] Undo increments the attempt revision (3 → 4) rather than decrementing it to 2.
- [ ] After Undo and new Step D, active chain is `A → B → D`; `C` remains inactive.
- [ ] A new final submission validates `A → B → D` only.
- [ ] Challenge Mode accepts saved malformed-*mathematical* values as tentative state without hinting correctness; invalid JSON/security inputs are still rejected.
- [ ] Guided Mode rejects a wrong manual residual update and leaves its last valid state unchanged.
- [ ] Two simultaneous updates with the same expected revision cannot both succeed.
- [ ] Resending the same client action ID does not create duplicate state changes.
- [ ] Reconnect restores exactly the latest acknowledged user graph state.
- [ ] Spectators see the new state after Undo and cannot see stale-branch updates.
- [ ] Undo / restart never reset the clock or refund earlier failed-final penalties.
