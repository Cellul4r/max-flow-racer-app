# Domain graph generation

## Scope and package boundaries

The backend implements difficulty-driven problem generation (FR-011, FR-019 through FR-028, NFR-030), a preview application use case, and a stateless `POST /api/problem-previews` endpoint. Saving a generated graph happens when a host saves a game: see [saved games](../backend/saved-games.md#how-saving-works). The preview endpoint is described in [the HTTP API](../backend/api.md#a-new-network).

- `problem.domain.graph` owns the original graph and positive numeric node/edge identities.
- `problem.domain.residual` owns residual identities, capacities, directions, and initial residual construction. It depends on `graph`.
- `problem.domain.generation` owns presets, candidate construction, reference analysis, cancellation certification, bounded retries, and fallback. Its presets are in `generation.settings`, and the reference analysis and cancellation certificates in `generation.reference`. It depends on `graph` and `residual`.
- `problem.application` coordinates preview generation using a caller-provided seed. Spring wiring is in `problem.framework.config`.
- `problem.presentation` and `problem.dto` expose the graph through HTTP; the controller supplies a random seed. Shared HTTP error handling stays in `shared.presentation.error`.

All domain code is independent of Spring. Package-private collaborators keep candidate graphs and mutable solver state inside generation. General `FlowNetwork` validity remains broader than generated-problem suitability: empty/disconnected graphs and opposite original edges remain representable for analysis and tests.

## Versioned presets

Generator version: **`dag-v1`**. Changes to presets, seed consumption, ID/adjacency ordering, candidate construction, analysis, or the fallback catalog that affect reproducibility require a version bump. Node counts include source and sink, and all numeric ranges are inclusive.

| Difficulty | Nodes | Original edges | Capacities | Reference augmentation count | Cancellation policy |
| --- | --- | --- | --- | --- | --- |
| Easy | 5 | 6 | 1–9 | 2–3 | Reference trace contains no backward edge; other player choices may create a trap. |
| Medium | 7 | 10 | 1–15 | 3–5 | Cancellation is allowed but not guaranteed. |
| Hard | 9 | 15 | 1–20 | 4–6 | A verified cancellation-trap prefix is required. |

The host-facing design uses presets only. These counts measure the deterministic reference trace, not a minimum or a promise about every player's number of moves. Mode and round duration are separate game settings.

Every generated original graph is a DAG, has every node on a directed source-to-sink path, and excludes self-loops, same-direction parallel edges, opposite original edges, and direct source-to-sink edges. Original capacities are positive `int` values; total flow uses `long` arithmetic.

## Numeric identity

`NodeId` and `EdgeId` wrap positive Java `long` values, from 1 through `Long.MAX_VALUE`. Their identity is local to the graph; another graph can reuse the same values. Required references to these wrappers still need null validation. Source/sink roles and display labels are separate from identifier values. This stage adds no network identity.

The generator assigns node IDs 1 through the node count, with source 1 and sink equal to the count. Edge IDs follow insertion order starting at 1. Algorithms use typed map keys rather than indexing arrays by the numeric ID. Residual identity is `(EdgeId, FORWARD|BACKWARD)` within the original graph.

## Candidate construction and reference analysis

A requested seed initializes `java.util.Random`. Each attempt consumes one `nextLong()` and initializes a fresh candidate RNG. Construction first inserts the ordered chain through every node. Hard also inserts `1→2`, `1→3`, `2→3`, `2→sink`, and `3→sink`, retaining existing connections and insertion order.

Eligible forward connections are enumerated in numeric topological order, excluding existing connections and the direct source-to-sink connection. Explicit Fisher–Yates shuffling selects enough to reach the exact edge count. Hard's five motif connections share one sampled capacity; remaining capacities are sampled independently within preset bounds. Construction is deliberately structured, not uniform sampling of all DAGs.

Edmonds–Karp uses BFS, stable adjacency order from the initial residual factory, and the full current bottleneck for every augmentation. Its immutable trace records actual residual identities, including backward steps. Mutable capacities remain local to a computation, and the original graph is unchanged.

For Hard certification, first push the full bottleneck along `1→2→3→sink`, then perform forward-only BFS augmentations until blocked. A certificate is accepted only if this legal prefix stops below the reference maximum with no remaining forward-only augmenting path. The prefix can be independently replayed. Some better path choices may avoid the trap entirely. DAG topology alone neither guarantees nor prevents cancellation.

## Bounded retries and fallback provenance

Generation rejects unsuitable candidates and tries at most **64**. After exhaustion it selects one of three frozen, prevalidated snapshots per difficulty using `floorMod(requestedSeed, 3)`. The catalog was materialized from the first successful requested seeds in ascending order: 0, 1, and 2 for every preset. Snapshots are constants; runtime fallback does not perform another random-generation search.

The selected fallback is revalidated using the same structural, analysis, and certificate rules. Missing, incomplete, or unsuitable fallback data raises an internal error instead of returning an unchecked graph.

`GeneratedProblem` records the selected graph, exact preset, reference analysis, optional Hard certificate, and provenance. Provenance distinguishes an accepted candidate seed and attempt count from exhausted generation followed by a specific catalog entry; it retains the fallback snapshot's original requested and candidate seeds. Repeat requests with the same difficulty, seed, and implementation version return equal domain results.

To generate a graph in Java:

```java
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

var problem = new GraphGenerator().generate(Difficulty.HARD, 42L);
var graph = problem.graph();
```

Reference flow values, traces, and cancellation certificates are private backend data. The preview response omits them and returns only the graph, difficulty, requested seed as decimal text, and generator version. Future gameplay transport must preserve player-entered residual snapshots under FR-055, FR-062, and FR-075. Neither domain generation nor the preview endpoint establishes durable storage.

## Verification

Run from the repository root:

```bash
mvn -B -ntp -f backend/pom.xml clean test
```

Tests cover ID boundaries, preset boundaries, deterministic construction, reference replay, backward augmentation, large IDs and total flows, every fallback, forced rejection/exhaustion, and invalid catalog data. A sweep of 256 fixed requested seeds per difficulty verifies outputs against an independent exhaustive minimum-cut oracle and independently replays traces/certificates. Extreme signed seeds are also covered.

JaCoCo reports are generated at `backend/target/site/jacoco/index.html`. No project-wide coverage threshold is imposed. The NFR-006 one-second p95 generation target remains an unmeasured performance target until a separate benchmark establishes it.
