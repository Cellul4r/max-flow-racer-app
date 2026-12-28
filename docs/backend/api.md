# The HTTP API

Controllers and their request and response classes define the API, and Springdoc writes its description (OpenAPI) from them. The frontend's client is generated from that description.

On this page: [Read the API](#read-the-api) · [Errors](#errors) · [A new network](#a-new-network) · [Update the frontend's client](#update-the-frontends-client)

Live updates don't use HTTP: see [live events](../api/live-events.md).

## Read the API

With a backend from `scripts/dev-backend.sh`:

- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- OpenAPI YAML: `http://localhost:8080/v3/api-docs.yaml`
- Swagger UI: `http://localhost:8080/swagger-ui.html`

They exist only in the `dev` profile, and in the `openapi` profile that exports the API. Every other profile, also a real server, has them switched off in `application.properties`.

## Errors

Every error has the same small JSON body: a `message`, and for wrong fields also `errors` with a `field` and a `message` for each. The HTTP status says what kind of error it is. This is our own format, and not RFC 9457 (Problem Details).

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

| What went wrong | Answer |
| --- | --- |
| A required value is missing or `null` | 400, with the sentence under its field |
| A value that isn't one of the allowed ones | 400, with the allowed ones listed under its field. The list comes from the Java enum by itself. Nested fields look like `items[0].format`. |
| Broken JSON, no body, or a wrong type of value | 400 with only a `message` |
| Something that nobody expected | 500 with a general `message`. The real error is only in the server's log. |

An `IllegalArgumentException` counts as unexpected, so it answers 500 and not 400.

`$` stands for the whole request when an error has no field.

`shared/presentation/error/ApiExceptionHandler` writes the general errors, also Spring's own, such as 405 and 415. Errors that a module expects are mapped in that module's own handler, such as `GameConfigurationExceptionHandler`. The domain and the use cases know nothing about HTTP.

## A new network

`POST /api/problem-previews` makes a network without saving it, for the playground and the game editor. It needs no login. The body is `{"difficulty":"EASY"}`, `MEDIUM` or `HARD`.

The server chooses a random seed. The answer has the network, its difficulty, the seed as a string, and the generator's version, and never the right answer. How networks are made is described in [graph generation](../architecture/graph-generation.md).

## Update the frontend's client

After changing a controller or its request and response classes, run this from the repository root, with the [development database](../../backend/README.md#start-it) running:

```bash
npm --prefix frontend run api:sync     # export the API and generate the client again
npm --prefix frontend run api:check    # only checks that both are up to date
```

Commit `frontend/openapi.json` and `frontend/src/api/generated/` together with your change. Nobody edits those files by hand.

- The export starts a backend of its own, so the ports 18080 (HTTP) and 19001 (JMX) must be free. It uses the database and settings of `.env.dev`, and runs new migrations in it, as `scripts/dev-backend.sh` does.
- The export runs no tests and no [round deadline job](live-games.md#the-round-deadline-job), so it never changes your development games.
- The client has one folder for each module, named after the controller's `@Tag`.

### Without the frontend scripts

```bash
SPRING_CONFIG_IMPORT="file:$PWD/.env.dev[.properties]" mvn -B -f backend/pom.xml -Popenapi -DskipTests verify
```

This writes `backend/target/openapi.json`. When it fails, its backend can go on running. Stop it with:

```bash
mvn -f backend/pom.xml -Popenapi spring-boot:stop
```
