# Functional Requirements

> **Status:** Working requirements baseline (review before implementation).
> **Source:** `MaxFlow Racer.docx` supplied by the project owner, plus explicitly agreed refinements in this conversation.

This specification groups user-visible behavior by feature area. Each `FR-###` ID is unique within this repository; IDs are freshly assigned from the supplied DOCX and should remain stable after this baseline.

## User and Identity Management

- **FR-001** — The system shall allow players to participate as guests without creating an account.

- **FR-002** — The system shall allow users to optionally register, log in, and log out.

- **FR-003** — Guest players shall join a session in two steps: first submit the join code, which the system shall check before continuing, then provide a nickname. The system shall give each joined player a provided avatar, which the player may change in the lobby before the first round starts.

- **FR-004** — The system shall distinguish between Host and Player roles.

- **FR-005** — The system shall allow disconnected users to resume their existing session using a valid private reconnection credential.

- **FR-006** — Hosts shall be authenticated before they can create, save, modify, duplicate, or delete reusable game configurations.

## Game Configuration Management

- **FR-007** — The host shall be able to create a new game configuration.

- **FR-008** — The host shall be able to provide a game title and optional description.

- **FR-009** — The host shall be able to configure between 1 and 3 rounds.

- **FR-010** — The host shall be able to choose a custom positive whole-minute time limit for each round; zero, negative, and untimed rounds shall not be offered.

- **FR-011** — The host shall be able to set the difficulty level of the game.

- **FR-012** — The host shall be able to select Guided Mode or Challenge Mode.

- **FR-013** — The host shall be able to enable or disable incorrect final-submission score penalties in Challenge Mode. Penalties shall be disabled in Guided Mode.

- **FR-014** — The host shall be able to enable or disable spectating after a player finishes.

- **FR-015** — The host shall be able to save, edit, duplicate, and delete game configurations.

- **FR-016** — The host shall be able to launch a live session from a saved, valid game configuration.

- **FR-017** — A reusable game configuration shall be saved only when all configured rounds have generated, system-validated problems. Saving shall atomically persist the complete configuration, rounds, and selected problems **before** launching the live lobby; incomplete setup shall remain unsaved.

- **FR-018** — Launching a live session shall freeze a session-specific snapshot of the saved settings and round graphs; subsequent edits to the saved game shall not affect that session.

## Problem Generation and Management

- **FR-019** — The system shall generate directed flow networks according to configured difficulty levels.

- **FR-020** — Generated networks shall contain a designated source, sink, nodes, directed edges, and positive integer capacities.

- **FR-021** — The system shall automatically validate graph structure and suitability before a problem can be used.

- **FR-022** — The system shall calculate and store the reference maximum-flow value of every generated problem.

- **FR-023** — The host shall be able to preview each generated graph before hosting.

- **FR-024** — The host shall be able to regenerate individual problems without changing the other rounds.

- **FR-025** — The system shall save the complete validated graph, generation seed, and generator version for reproducibility.

- **FR-026** — The system shall reject unsuitable generated problems and use a prevalidated fallback if generation repeatedly fails.

- **FR-027** — All players in the same round shall receive the identical, previously selected graph; later round graphs shall remain hidden from racers until their round starts. The one exception is the host's big screen, which shows a round's graph to the whole class at once, during that round's countdown (owner, 2026-12-23).

- **FR-028** — Manually reviewed graph selection is optional for the host; the system shall automatically validate each generated graph.

## Live Session and Lobby Management

- **FR-029** — The host shall be able to launch a live session from a saved game.

- **FR-030** — The system shall generate a unique join code for each live session.

- **FR-031** — Players shall be able to join using the session code and a nickname or authenticated identity.

- **FR-032** — The system shall support up to 30 racers in one session, excluding the host.

- **FR-033** — The system shall display joining participants to the host and other lobby participants in real time.

- **FR-034** — The host shall be able to remove individual participant from the lobby.

- **FR-035** — The host shall be able to start the first round when ready.

- **FR-036** — Only the authorized host shall be able to issue session-control commands.

- **FR-037** — The system shall prevent new participants from joining as racers after the first round has started, while permitting valid reconnections.

- **FR-113** — A player shall be able to leave the lobby through a confirmed action, which frees their place and nickname.

- **FR-038** — All participants shall receive synchronized session and round-state updates.

## Game Session and Round Lifecycle

- **FR-039** — The system shall display a synchronized countdown before each round begins. It runs by itself, and the host may skip the rest of it for everyone; the round then still has its full time limit (owner, 2026-12-23).

- **FR-040** — All players in a round shall receive the same original graph.

- **FR-041** — Each player shall maintain an independent graph-solving state.

- **FR-042** — The system shall maintain a server-authoritative timer for every round.

- **FR-043** — The system shall automatically end a round when its configured time limit expires.

- **FR-044** — The system shall end a round early only when **all admitted, still-eligible racers** have verified correct finishes; disconnected, unfinished racers remain eligible and prevent this automatic early ending.

- **FR-045** — Players who fail to complete the problem before expiration shall receive a TIMEOUT result.

- **FR-046** — The system shall display round results before transitioning to the next round.

- **FR-047** — The next round shall start by itself, 10 seconds after the host's page shows the results of the round before it, and after the last round's summary the final podium also starts by itself 10 seconds later (immediately for one-round games or games ended between rounds). The host may pause either countdown or advance at once (`Start round N` / `Show final results`), and no next round starts by itself while the host's page is closed, hidden or disconnected (owner, 2026-12-23, updated WEB-11d). The system shall display final results after the last round.

- **FR-048** — The host shall be able to end an active round manually; unfinished racers shall receive a non-completion result, distinct from a timer-driven `TIMEOUT`.

- **FR-049** — The server shall use an authoritative round deadline and reject final submissions received after the round has ended.

## Max Flow Gameplay

- **FR-050** — Players shall be able to interact with a directed flow network.

- **FR-051** — Players shall manually select an augmenting path from source to sink using residual arcs.

- **FR-052** — Players shall manually enter the exact bottleneck value of the selected path.

- **FR-053** — Players shall manually update the residual capacities affected by their chosen augmentation.

- **FR-054** — The interface shall allow players to edit both forward and reverse residual capacities.

- **FR-055** — The interface shall display the player's manually entered residual network without automatically correcting its values.

- **FR-056** — The system shall persist each **completed augmentation submission**, including the ordered residual-arc path, manually entered exact bottleneck, manually entered residual changes, and the resulting **player-entered graph snapshot**.

- **FR-057** — Guided Mode shall validate the path, exact bottleneck, and manual residual updates after the player submits the complete move.

- **FR-058** — Challenge Mode shall allow tentative residual updates without revealing mathematical correctness before final submission.

- **FR-059** — The backend shall independently reconstruct the expected residual network from the original graph and recorded augmentations.

- **FR-060** — Players shall submit a final maximum-flow value, the minimum-cut source-side vertex set, and the cut edges for verification.

- **FR-061** — A player shall finish only when the augmentation sequence, manual residual updates, resulting flow, and submitted minimum cut are verified as correct.

- **FR-062** — After an augmentation is submitted, the displayed residual network shall be based on the **player's entered values**, not a silently corrected calculation.

- **FR-063** — Each completed step shall have an immutable unique identifier and a reference to the immediately preceding active step.

## Validation Modes

- **FR-064** — Guided Mode shall validate each augmentation immediately.

- **FR-065** — Guided Mode shall explain invalid moves, including incorrect bottleneck amounts or invalid residual paths.

- **FR-066** — Guided Mode shall prevent invalid augmentations from modifying committed graph state.

- **FR-067** — Challenge Mode shall allow players to record tentative moves without receiving immediate mathematical correctness feedback.

- **FR-068** — Challenge Mode shall validate the complete recorded solution when the player submits their final answer.

- **FR-069** — After a failed final submission, Challenge Mode shall allow the player to retry or restart.

- **FR-070** — Challenge Mode shall allow players to undo tentative moves while preserving the official round timer.

- **FR-071** — Both validation modes shall allow a player to undo the most recently submitted augmentation while the round remains active and the player has not been verified finished.

- **FR-072** — Undo shall restore the exact **player-entered** graph snapshot preceding the undone step, even when a Challenge Mode snapshot is mathematically incorrect.

- **FR-073** — After Undo, submitting a different augmentation shall create a new active history branch; previously undone future steps shall not reappear in the current attempt.

- **FR-074** — Undo shall not reset or pause the server-controlled round timer, and shall not erase any prior incorrect-final-submission penalty.

- **FR-075** — Challenge Mode shall acknowledge successful draft storage without disclosing the mathematical correctness of the augmentation, bottleneck, or residual edits.

## Scoring and Leaderboards

- **FR-076** — The system shall award completion points only for server-verified correct solutions.

- **FR-077** — Scores for correct solutions shall depend on completion time and the optional incorrect final-submission penalty.

- **FR-078** — Each incorrect final submission shall deduct 50 points when penalties are enabled, capped at 250 points per round.

- **FR-079** — Invalid intermediate Guided Mode moves shall not incur final-submission penalties.

- **FR-080** — Players who time out without a verified solution shall receive zero completion points for that round.

- **FR-081** — The system shall update the leaderboard in real time using server-authoritative results.

- **FR-082** — The system shall calculate overall scores by accumulating points across completed rounds.

- **FR-083** — The system shall store the total number of incorrect **final** submissions independently from the editable augmentation history.

- **FR-084** — The system shall determine completion time using server-authoritative timestamps; exact tie-breaking rules remain to be specified.

## Spectator Mode and Player Activity

- **FR-085** — Spectating shall be available only when enabled in the host's saved game configuration.

- **FR-086** — Only an admitted participant who has successfully finished the current round may spectate another player.

- **FR-087** — Spectators shall be able to observe the selected player's live node-by-node path selection and graph changes.

- **FR-088** — The system shall send a current graph snapshot when spectating begins and order updates afterward.

- **FR-089** — The watched player shall see spectator presence notifications and a current viewer count.

- **FR-090** — Spectators shall not be able to change or submit moves on behalf of the watched player.

- **FR-091** — Other racers shall see generic player-activity animations without receiving answer-revealing graph details.

- **FR-092** — Spectating shall stop when the round ends, the target becomes unavailable, or the session ends.

- **FR-093** — After an Undo or replacement augmentation, authorized spectators shall receive a versioned state replacement or new snapshot so obsolete branch updates are not displayed.

## Host Dashboard and Presentation Controls

- **FR-094** — The host shall have a lobby screen displaying the join code and live participant list.

- **FR-095** — The host shall be able to view the total number of participants and their connection status.

- **FR-096** — The host shall have a live round screen displaying the current round, timer, and problem overview.

- **FR-097** — The host shall see aggregated numbers of solving, finished, timed-out, and disconnected players.

- **FR-098** — The host shall have access to a full searchable participant list with scores and status. A session has at most 30 racers (FR-032), who are all listed on the live board, so there is no search box (owner, 2026-12-23).

- **FR-099** — The host shall be able to display a presentation-friendly results screen with top players and round statistics.

- **FR-100** — The host shall be able to advance from round results to the next round.

- **FR-101** — The host shall be able to intentionally end a session through a confirmed action.

## Disconnection and Session Recovery

- **FR-102** — A temporary player disconnection shall not stop the round or affect other participants.

- **FR-103** — Reconnecting players shall be able to recover their existing seat and preserved game progress.

- **FR-104** — A host disconnection shall not terminate an active round, reset the timer, or disconnect players.

- **FR-105** — A disconnected host shall be able to reclaim presenter controls through their existing session identity.

- **FR-106** — The system shall apply a 2-minute host reconnection grace period, followed by a recoverable suspension window before graceful session closure.

- **FR-107** — If the host remains unavailable after a round ends, the system shall not automatically start another round requiring presenter control.

- **FR-108** — The system shall preserve completed round results when a live session is closed or interrupted.

- **FR-109** — The host recovery policy shall provide a **2-minute grace period** followed by up to **5 minutes of recoverable suspension** before graceful closure, without resetting an active round.

- **FR-110** — Each player shall recover the last server-acknowledged **completed augmentation** and its player-entered residual graph snapshot, including tentative incorrect changes in Challenge Mode.

- **FR-111** — The server shall use monotonically increasing attempt revisions and conditional writes to reject stale or duplicated augmentation and Undo commands.

- **FR-112** — A round that has ended shall not be reopened by an offline player's reconnect or delayed submission.

---

## Interpretation notes

- **Shall** denotes required behavior; performance numbers are targets until measured.
- The host is a **non-playing authenticated presenter**; participants may be guests.
- AI tutoring and custom graph editors/imports are outside the initial multiplayer scope.
- See [`game-rules.md`](game-rules.md) and [`../architecture/attempt-versioning-and-undo.md`](../architecture/attempt-versioning-and-undo.md) for normative details on currently approved rules.
