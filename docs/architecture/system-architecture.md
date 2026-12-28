# System Architecture

> **Status:** Initial architecture decision record. Capacity figures are targets awaiting reproducible load testing.

## Scope and capacity target

MaxFlow Racer targets a public platform with **up to 50 simultaneous rooms, each with up to 25 racers**, for up to **1,250 concurrent racers**, plus a non-playing authenticated host per room (NFR-001). The per-room limit follows FR-032 and the lobby's join limit (`Lobby.CAPACITY`); raising one means raising the other and this target with it. The target is a planning figure, not measured capacity.

This document records the system shape and responsibility boundaries. Detailed module ownership and domain state transitions remain upcoming design topics. The broader ERD is a proposal; the initial graph/configuration migration is implemented as described below.

The supporting specifications are:

- [Functional requirements](../requirements/functional-requirements.md): gameplay, identity, session control, and recovery.
- [Non-functional requirements](../requirements/non-functional-requirements.md): correctness, reliability, security, deployment, and performance targets.
- [Attempt versioning and Undo](../requirements/attempt-versioning-and-undo.md): submitted snapshots, active history branches, concurrency, and recovery.

## Components and communication

Use a **React frontend**, a **Java Spring Boot modular monolith**, and **PostgreSQL**. The backend is one deployable application with internal separation of responsibilities, consistent with NFR-046 and NFR-047. This decision does not define the module map or choose frontend libraries.

```mermaid
flowchart LR
    Browser["Browser: React frontend"]
    Backend["Spring Boot modular monolith"]
    Database[("PostgreSQL")]

    Browser -->|HTTPS: HTTP requests| Backend
    Backend -->|HTTPS: HTTP responses and snapshots| Browser
    Browser -->|WSS: connection and subscriptions| Backend
    Backend -->|WSS: live updates| Browser
    Backend -->|SQL: transactional persistence and reads| Database
    Database -->|Committed state and query results| Backend
```

HTTP carries commands, queries, and recovery snapshots. WebSocket connections deliver live lobby, round, leaderboard, activity, and authorized spectator updates. Production uses HTTPS and WSS (NFR-022). Live updates use STOMP over Spring WebSocket at `/api/live`, with Spring's in-memory simple broker serving one topic per game for everyone in it and one for its host; [live events](../api/live-events.md) describes the endpoint, topics, and events. Spectator updates are not designed yet.

A WebSocket notification communicates state; it does not replace a durable command acknowledgment. A disconnected or slow client must not block the room, and update fan-out must be bounded (NFR-005 and NFR-007).

## Responsibility boundaries

| Component | Responsibilities |
| --- | --- |
| Browser | Render graphs and game screens; capture paths, bottlenecks, and manual residual edits; send commands; display server results and connection status; recover from authoritative snapshots. |
| Backend | Authenticate and authorize requests and subscriptions; manage rooms and rounds; generate and validate graphs; validate moves and final solutions according to mode; enforce deadlines; calculate scores; persist accepted changes; distribute permitted live updates. |
| Database | Durably store saved configurations, frozen session graphs and settings, participant and attempt recovery state, immutable submitted augmentation history, player-entered snapshots, revisions, and completed results; enforce transactional consistency and persistence constraints. |

These are system responsibilities, not a table design or assignment of backend module ownership. Browser state and in-memory backend caches cannot be the sole record of acknowledged moves.

### Server authority

The server owns validation, round timing, scoring, and authorization:

- It independently checks solutions against the original graph and active augmentation history, including reverse residual arcs (FR-059 through FR-061; NFR-026 through NFR-031).
- Guided Mode rejects mathematically invalid moves without modifying committed state. Challenge Mode stores tentative player-entered values without revealing mathematical correctness before final submission (FR-064 through FR-075; NFR-032). The browser must preserve the player's entered graph rather than silently correct it (FR-055 and FR-062).
- It enforces the authoritative round deadline, rejects late submissions, and derives completion times and scores from server timestamps and verified results (FR-042, FR-049, FR-076 through FR-084). A browser countdown only displays the server's timing state.
- It checks host control, attempt ownership, and spectator access server-side. Other racers receive generic activity rather than answer-revealing graph details (FR-036, FR-086 through FR-091; NFR-019 through NFR-025).

## Durable moves and reconnection

An accepted completed augmentation or Undo is acknowledged as saved **only after its database transaction commits**. Persist the immutable submitted step and exact player-entered snapshot, active history head, and monotonic attempt revision according to the existing attempt design. Undo restores the previous submitted snapshot, advances the revision, and preserves elapsed time and prior final-submission penalties (FR-056, FR-063, FR-071 through FR-074; NFR-015 through NFR-018).

Conditional writes and idempotency handling prevent stale requests from overwriting newer state or retries from applying a command twice. This applies to Undo and final submissions as well as augmentation submissions (FR-111; NFR-012 and NFR-016). A lost response can leave the client uncertain even when the transaction committed; recovery checks the action identity and current authoritative state before retrying.

On reconnect, the server verifies the private reconnection credential and existing participant identity, restores the same seat, and supplies the current room/round state and attempt revision, active head, and exact player-entered graph snapshot. This includes mathematically incorrect Challenge Mode drafts. Live updates must resume without gaps or obsolete branch events; authorized spectators receive a replacement state after Undo or branching (FR-005, FR-088, FR-093, FR-103, FR-110; NFR-009 and NFR-018).

Unsubmitted selections and edits are ephemeral and have no durability guarantee. Reconnection never reopens an ended round or resets its deadline (FR-102 and FR-112). Host recovery follows the existing grace and suspension policy (FR-104 through FR-109).

## Initial deployment and recovery limits

Initially deploy **one Spring Boot application instance** as a Docker container on **one small Azure virtual machine**, behind an nginx container that serves the frontend and ends HTTPS ([deployment guide](../deploy.md)), with PostgreSQL providing persistence outside the application process. Maintain infrastructure definitions in Terraform (NFR-033, NFR-034, and NFR-041). PostgreSQL runs as Azure Database for PostgreSQL Flexible Server.

One backend instance keeps live connection management and room coordination within one process. It is also a service interruption point: a restart or deployment drops WebSocket connections and loses in-memory timers, the broker's subscriptions, the players' connection list, and ephemeral activity; browsers reconnect, subscribe again, and read the current state over HTTP. This architecture does not promise uninterrupted play or zero-downtime deployments.

Acknowledged moves and completed results must survive expected application recovery (NFR-011 and NFR-015). Persist the authoritative session/round state and deadlines needed to rebuild runtime state. After restart, clients reconnect and fetch snapshots, and the server reconciles elapsed deadlines and ended rounds before accepting further commands. A restart must not reset clocks, reopen ended rounds, or discard acknowledged progress. The detailed recovery procedure and domain transitions remain upcoming design work.

### Future horizontal scaling

Multiple backend replicas will require explicit cross-instance room coordination, WebSocket update routing, and a way to ensure round deadlines and transitions execute consistently. Database revision checks and idempotency remain necessary across replicas; in-process locks alone cannot provide that protection.

Shared messaging, room ownership, reconnect routing, and reliable publication of committed updates require later design. No relay broker, distributed cache, partitioning scheme, or multi-instance deployment is selected here. Two in-memory parts must move together when scaling out: Spring's simple broker (to a relay broker such as RabbitMQ or Redis) and the players' connection list (to a shared store behind `PlayerConnectionsGateway`).

## Budget and capacity verification

Azure infrastructure must fit the **Azure for Students $100 credit** constraint, with spending alerts and measured resource use (NFR-038). Select service tiers, retention, and operating schedules within that budget; this record does not claim that a particular tier can sustain the platform target.

Treat 50 rooms of 25 racers as an **unverified load-testing target**. Run the required reproducible tests with one full room and with 50 full rooms at once (NFR-039), with representative submissions, Undo, reconnects, and spectator traffic. Measure acknowledgment and event latency, database contention, open WebSocket connections, resource use, and cost against NFR-003, NFR-004, NFR-008, and NFR-036 before claiming capacity or increasing replicas.

## Supporting designs

- [Graph generation](graph-generation.md) records the implemented presets, domain boundaries, preview flow, reproducibility, and verification.
- [Initial Flyway migration](../../backend/src/main/resources/db/migration/V1__create_graph_and_configuration_tables.sql) implements `graph_problems`, `graph_nodes`, `graph_edges`, `game_configurations`, and `round_configurations`. It stores original graph data, provenance, reference maximum flow, and reusable settings; diagnostic JSONB, reference traces, and cancellation certificates are omitted. SQL constraints cover row validity, scoped endpoints, ordering, uniqueness, and deletion rules. Complete aggregates, immutable snapshots, transaction boundaries, and concurrency remain application/adapter responsibilities. No JPA adapter or durable save endpoint is implemented.
- [Entity-relationship design](entity-relationship-design.md) and its [DBML diagram](max-flow-racer.dbml) describe the broader proposed identity, session, and attempt schema. V1 is authoritative for the implemented subset; the proposal does not establish durable moves or recovery behavior.

## Upcoming design topics

- Backend module ownership and interfaces within the modular monolith.
- Domain state transitions, including round closure, host recovery, and restart reconciliation.
- Refine the proposed relational schema and implement migrations as individual features require them.
- Production API integration and refinement of the existing React prototype.
