# MaxFlow Racer backend

## Prerequisites and commands

Use Java 21 and Maven 3.8.7 or newer. The existing Maven wrapper scripts expect `.mvn/wrapper/maven-wrapper.properties`, but the checked-in configuration is currently under `wrapper/`; use the installed `mvn` command until wrapper setup is addressed separately.

Run these commands from the repository root:

```bash
mvn -f backend/pom.xml test
mvn -f backend/pom.xml package
mvn -f backend/pom.xml spring-boot:run
```

The development backend normally listens at `http://localhost:8080`.

- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- OpenAPI YAML: `http://localhost:8080/v3/api-docs.yaml`
- Swagger UI: `http://localhost:8080/swagger-ui.html`

Springdoc 3.2.0 is configured for the existing Spring Boot 4.1 backend. Controllers and request/response DTOs define the HTTP contract; annotations supplement response schemas, errors, and stable operation IDs. The preview endpoint below generates a graph without saving it or creating a room.

## Preview API and error responses

`POST /api/problem-previews` accepts a body such as `{"difficulty":"EASY"}`. Supported presets are `EASY`, `MEDIUM`, and `HARD`. The server chooses a random seed and returns its decimal string with the graph, difficulty, and generator version. Reference answers and cancellation certificates are excluded. This endpoint does not implement room configuration, persistence, or host authorization.

HTTP errors use a compact project JSON convention: `message` and, for field errors, an optional `errors` array containing `field` and `message`. The HTTP status carries the status code; the body uses `application/json`. `shared.presentation.error.ApiExceptionHandler` extends Spring's `ResponseEntityExceptionHandler` so framework errors such as 405 and 415 retain their status and headers while using the same response shape. Domain and application code remain independent of HTTP and Spring MVC.

- Missing or null difficulty returns 400 with the DTO constraint message against `difficulty`.
- Unsupported JSON enum values return 400 with a field message listing allowed constants, derived from the target enum rather than hardcoded for each field. Nested field paths such as `items[0].format` are supported.
- Malformed JSON, missing bodies, and incompatible JSON types return 400 with only `message`.
- Unexpected exceptions are logged on the server and return 500 with only a generic `message`. Internal exception messages and stack traces are excluded; `IllegalArgumentException` is not globally treated as a client error.

`$` denotes the request root for errors without a field path. Future expected application failures should receive explicit mappings in the presentation layer when introduced. The compact response is a project convention rather than the RFC 9457 Problem Details format.

Example for `{"difficulty":"MEDIMUM"}` (HTTP 400):

```json
{
  "message": "One or more request fields are invalid.",
  "errors": [
    {
      "field": "difficulty",
      "message": "Must be one of: EASY, MEDIUM, HARD."
    }
  ]
}
```

## Tests and coverage

Run `mvn -f backend/pom.xml test` from the repository root. Maven Surefire writes test results to `backend/target/surefire-reports/`, and JaCoCo generates coverage reports:

- [HTML coverage report](target/site/jacoco/index.html): open in a browser to inspect coverage by package, class, and source line.
- `backend/target/site/jacoco/jacoco.xml`: machine-readable coverage for tooling.

The report includes line and branch coverage for backend production code. Domain tests use plain JUnit without starting Spring; the application context test still starts Spring separately. Coverage measures executed code, so a high percentage does not establish that all behavior is correct. No minimum coverage threshold is enforced.

## Exporting the frontend contract

```bash
mvn -B -f backend/pom.xml -Popenapi -DskipTests verify
```

The `openapi` Maven profile compiles/packages the backend, starts it with the `openapi` Spring profile, exports `backend/target/openapi.json`, and stops it. It uses localhost HTTP port 18080 and JMX port 19001; both must be free. Tests are intentionally skipped by this export command; run the test command above separately.

The recommended frontend workflow handles normalization, generation, and failure cleanup:

```bash
cd frontend
npm run api:sync
npm run api:check
```

The frontend script removes a stale build export before running Maven, normalizes object-key order and the generation server origin, and versions the resulting `frontend/openapi.json`. It does not change response schemas or array order. If Maven export fails, the frontend script attempts `spring-boot:stop` because Maven may not reach its normal shutdown phase. For direct Maven invocation, stop a failed export process with:

```bash
mvn -f backend/pom.xml -Popenapi spring-boot:stop
```

The saved contract and generated frontend code are committed together. Frontend code can then be generated without starting the backend. `api:check` detects contract/output drift without rewriting those frontend files.

The OpenAPI Spring profile configures only temporary generation ports and development restart behavior. It does not require Docker or a database in the current starter application. Future stories that introduce infrastructure must also keep this export profile reproducible.

## Domain graph generation

The pure-Java domain supports versioned Easy, Medium, and Hard presets. Types are grouped under `problem.domain.graph`, `problem.domain.residual`, and `problem.domain.generation`.

```java
import io.github.cellul4r.max_flow_racer.problem.domain.generation.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;

var problem = new GraphGenerator().generate(Difficulty.HARD, 42L);
var graph = problem.graph();
```

| Preset | Nodes including source/sink | Original edges | Capacity range | Reference augmentations |
| --- | --- | --- | --- | --- |
| Easy | 5 | 6 | 1–9 | 2–3 |
| Medium | 7 | 10 | 1–15 | 3–5 |
| Hard | 9 | 15 | 1–20 | 4–6 |

Generated graphs are useful DAGs without direct source-to-sink edges. Hard includes a replayable cancellation-trap certificate; a player can still avoid the trap with other path choices. Generation uses at most 64 candidates before selecting from three frozen, validated fallback graphs per difficulty. Positive `long` node/edge IDs are graph-scoped; no network ID is introduced.

The application use case and preview HTTP endpoint expose generated graphs. Persistence and host UI integration remain separate work. Reference answers and certificates are private backend data. See [graph generation](../docs/architecture/graph-generation.md) for exact policies, reproducibility, provenance, and testing.

## Persistence design

The [entity-relationship design](../docs/architecture/entity-relationship-design.md) includes a Mermaid overview and a [full DBML diagram](../docs/architecture/max-flow-racer.dbml). It is a PostgreSQL design proposal covering saved configurations, immutable graphs, sessions, and attempt history. JPA adapters, migrations, and durable storage are not implemented.

## Source conventions

Use Java 21, four-space indentation, and standard Java naming in new backend files. Keep API DTOs separate from persistence concerns as endpoints are introduced. WebSocket event contracts, domain transitions, database schema, authentication, and CORS behavior are designed through their respective user stories.

See the [frontend README](../frontend/README.md) for client generation and testing, and the [requirements](../docs/requirements/non-functional-requirements.md) for correctness and deployment targets.
