# Non-Functional Requirements

> **Status:** Working requirements baseline (review before implementation).
> **Source:** `MaxFlow Racer.docx` supplied by the project owner, plus explicitly agreed refinements in this conversation.

The metrics below are proposed engineering acceptance targets for the Java Spring Boot / Azure implementation, not performance results already achieved.

## Performance and Scalability

- **NFR-001** — Support up to 50 rooms running at the same time on one backend instance, each with up to 50 racers plus one host (2,500 racers and 50 hosts in all). 50 is the most racers a game currently lets join (`Lobby.CAPACITY`); raising it raises this target with it.

- **NFR-002** — All racers can maintain independent graph states and perform actions without cross-player interference.

- **NFR-003** — p95 server acknowledgment below 300 ms under a documented representative load.

- **NFR-004** — Target p95 spectator-event delivery latency below 500 ms in the test environment.

- **NFR-005** — Use bounded or throttled updates to avoid broadcasting detailed graph actions to every racer in a room.

- **NFR-006** — Target p95 successful graph generation and validation within 1 second under normal test conditions.

- **NFR-007** — A slow or disconnected WebSocket client must not block processing for the entire room.

- **NFR-008** — The system shall remain responsive with 50 full rooms (NFR-001) whose racers are all submitting, undoing, and reconnecting under a documented representative test workload.

## Reliability and Availability

- **NFR-009** — Reconnecting players recover the latest preserved state without obtaining a duplicate seat.

- **NFR-010** — Presenter controls and current session state are restored without restarting the room.

- **NFR-011** — Completed results and accepted authoritative moves must survive expected application recovery scenarios.

- **NFR-012** — Duplicate gameplay requests must not apply an augmentation or final submission twice.

- **NFR-013** — Individual participant connection failures must not terminate the shared room.

- **NFR-014** — The system shall handle WebSocket disconnects, database errors, and interrupted requests without corrupting game state.

- **NFR-015** — An acknowledged submitted augmentation or Undo shall be durable and recoverable according to the documented persistence guarantees.

- **NFR-016** — Every attempt mutation shall advance a monotonic revision and enforce optimistic concurrency, so stale clients cannot overwrite newer state.

- **NFR-017** — After Undo followed by a different augmentation, the restored attempt shall reference the new active branch rather than the abandoned future branch.

- **NFR-018** — State recovery shall reproduce the student's **own submitted** residual network, including incorrect Challenge Mode values, without automatic correction.

## Security

- **NFR-019** — Host commands and registered-user operations require valid authentication.

- **NFR-020** — Participants may modify only their own allowed game state; spectator access is checked server-side.

- **NFR-021** — Validate graph data, augmentation values, room codes, player identities, and all client-originated events.

- **NFR-022** — Use HTTPS and secure WebSocket connections (wss://) in production.

- **NFR-023** — Implement rate limits for joining, messaging, and repeated submissions.

- **NFR-024** — Application credentials and cloud secrets shall not be hardcoded or committed to source control.

- **NFR-025** — Each augmentation, Undo, recovery, and final-submission request shall be authorized for the requesting participant's own attempt and room.

## Algorithmic Correctness

- **NFR-026** — Correctly verify all supported valid flow sequences and reject invalid ones.

- **NFR-027** — Verify source/sink partition requirements and cut capacity against the original graph.

- **NFR-028** — The system shall independently verify all submitted residual-capacity changes, including reverse arcs, using the original graph and the complete augmentation history.

- **NFR-029** — Replaying the same original graph and player actions shall deterministically reproduce every expected intermediate residual state and final result.

- **NFR-030** — Automatically test generated graphs against a reference Max Flow algorithm and structural constraints.

- **NFR-031** — The server shall independently validate the full **active history branch** for final Challenge Mode verification; abandoned Undo branches shall not count as the current submitted solution.

- **NFR-032** — Challenge Mode persistence responses and state transitions shall not reveal mathematical correctness before final submission.

## Cloud Deployment and DevOps

- **NFR-033** — The Spring Boot backend shall run as a Docker container.

- **NFR-034** — Deploy backend services to Microsoft Azure, initially as Docker containers on one small virtual machine that is always on.

- **NFR-035** — Automatically run tests, build the application, create a container image, and deploy approved changes.

- **NFR-036** — Collect application logs, error rates, active room counts, WebSocket connections, and latency metrics.

- **NFR-037** — Expose application readiness and liveness indicators for deployment health monitoring.

- **NFR-038** — Configure spending alerts and select infrastructure appropriate to the Azure for Students $100 credit.

- **NFR-039** — Run reproducible load tests with one full room (50 racers) and with 50 full rooms at the same time (2,500 racers).

- **NFR-040** — Maintain documented environment configuration and repeatable infrastructure/deployment steps.

- **NFR-041** — Infrastructure definitions shall be maintained with **Terraform** as the project's preferred infrastructure-as-code tool.

## Usability and Maintainability

- **NFR-042** — Support current desktop Chrome, Firefox, and Edge.

- **NFR-043** — Nodes, directions, capacities, selections, and residual edges must be visually distinguishable.

- **NFR-044** — Host screens must remain readable when displayed on a classroom projector.

- **NFR-045** — Errors and status messages must explain what happened without revealing forbidden Challenge Mode hints.

- **NFR-046** — Separate graph algorithms, validation, game lifecycle, authentication, persistence, and WebSocket handling into well-defined Spring Boot modules.

- **NFR-047** — Core Max Flow algorithms and scoring logic must be testable independently of Spring Boot and network infrastructure.

---

## Interpretation notes

- **Shall** denotes required behavior; performance numbers are targets until measured.
- The host is a **non-playing authenticated presenter**; participants may be guests.
- AI tutoring and custom graph editors/imports are outside the initial multiplayer scope.
- See [`game-rules.md`](game-rules.md) and [`../architecture/attempt-versioning-and-undo.md`](../architecture/attempt-versioning-and-undo.md) for normative details on currently approved rules.
