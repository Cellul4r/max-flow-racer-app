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

Springdoc 3.2.0 is configured for the existing Spring Boot 4.1 backend. Controllers and request/response DTOs define the HTTP contract; annotations supplement response schemas, errors, and stable operation IDs. No business endpoints have been introduced.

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

## Source conventions

Use Java 21, four-space indentation, and standard Java naming in new backend files. Keep API DTOs separate from persistence concerns as endpoints are introduced. WebSocket event contracts, domain transitions, database schema, authentication, and CORS behavior are designed through their respective user stories.

See the [frontend README](../frontend/README.md) for client generation and testing, and the [requirements](../docs/requirements/non-functional-requirements.md) for correctness and deployment targets.
