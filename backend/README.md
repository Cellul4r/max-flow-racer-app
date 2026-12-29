# MaxFlow Racer backend

The server of MaxFlow Racer. It makes the networks, runs the live games, checks every move, and keeps the hosts' accounts and saved games. It is one Spring Boot 4.1 application in Java 21, with a PostgreSQL database.

[Start it](#start-it) • [Everyday commands](#everyday-commands) • [Find your way in the code](#find-your-way-in-the-code) • [Add an endpoint](#add-an-endpoint) • [Change the database](#change-the-database) • [Test](#test) • [Settings](#settings) • [Read more](#read-more)

> [!TIP]
> New here? Start it, and then read [Find your way in the code](#find-your-way-in-the-code). Run all commands from the repository's root folder. How to send in your change is described in [Contributing](../CONTRIBUTING.md).

## Start it

You need Docker, Java 21, and Maven 3.8.7 or newer.

```bash
cp -n .env.dev.example .env.dev                    # once: your own settings, which Git ignores
docker compose --env-file .env.dev up -d --wait    # the database, and a test inbox for emails
./scripts/dev-backend.sh                           # the backend
```

It works when `http://localhost:8080/actuator/health` says `"status":"UP"`. These pages help you while you work:

| Address | What it is |
| --- | --- |
| `http://localhost:8080/swagger-ui.html` | Every URL of the API, to read and to try |
| `http://localhost:8025` | Mailpit: every email that your backend sends |
| `http://localhost:5050` | pgAdmin: look into the database. The login is in `.env.dev`. |

> [!NOTE]
> Always start it with the script. A plain `mvn spring-boot:run` doesn't start, because it has no database: only the script switches on the `dev` profile and reads `.env.dev`.

Is port 8080 taken? Add `-Dspring-boot.run.arguments=--server.port=8081`.

## Everyday commands

| Command | What it does |
| --- | --- |
| `./scripts/dev-backend.sh` | Starts the backend |
| `mvn -f backend/pom.xml test` | Runs all tests |
| `mvn -f backend/pom.xml test -Dtest=LobbyTest` | Runs one test class. Add `#methodName` for one test. |
| `cd backend && ./mvnw verify` | The full check, the same as on GitHub: all tests, and at least 80% coverage |
| `npm --prefix frontend run api:sync` | Updates the frontend's client [after a change of the API](../docs/backend/api.md#update-the-frontends-client) |

`mvnw` is the Maven wrapper: it downloads the right Maven by itself the first time.

## Find your way in the code

The code is in `src/main/java/io/github/cellul4r/max_flow_racer/`, in one folder for each module:

| Module | What it does |
| --- | --- |
| `problem` | Makes the networks and knows their right answers |
| `gameconfiguration` | The games that a host prepares and saves |
| `livesession` | Live games: PIN, lobby, rounds, scores, and live updates |
| `gameplay` | One player's round: moves, Undo, and the final answer |
| `account` | Hosts: registering, logging in, and emails |
| `config`, `shared` | What all modules use, such as security, limits, and the format of errors |

Every module has the same layers:

| Layer | What belongs there |
| --- | --- |
| `domain` | The rules of the game. Plain Java, without Spring and without a database. |
| `application` | Use cases: one class for each thing that somebody can do. What they need from outside, such as the database, is an interface in `gateway`. |
| `infrastructure` | The classes behind those interfaces: database, emails, password hashing |
| `presentation` | Controllers, their request and response classes, and the module's errors as HTTP answers |
| `framework/config` | Puts the parts together: each use case and adapter is a `@Bean` here. We don't use `@Service` or `@Component`. |

### Follow one request

A host saves a new game with `POST /api/game-configurations`. In the module `gameconfiguration`:

1. `presentation/GameConfigurationController` gets the request. Before it, `config/SecurityConfiguration` has checked that somebody is logged in.
2. `application/CreateGameConfigurationUseCase` does the work. It checks the rules of `domain/GameSettings` and `domain/RoundSchedule`, and makes the networks.
3. It hands the game to the interface `application/gateway/CreateGameConfigurationGateway`, and doesn't know what is behind it.
4. `infrastructure/persistence/JpaGameConfigurationPersistenceAdapter` saves it in PostgreSQL, in one transaction.
5. When a rule is broken, `presentation/GameConfigurationExceptionHandler` turns the exception into a 400 with a sentence for the host.

`framework/config/GameConfigurationConfiguration` connects them. The other modules work the same way.

### Which module may use which

- `livesession` uses `gameconfiguration`, and never the other way round.
- `gameplay` asks `livesession` only through interfaces of its own, and `livesession` implements them.
- No module needs `account`. A controller gets the host's ID with `@AccountId`, and passes it on.

## Add an endpoint

1. **Use case:** write it in `application`, with its test, and register it as a `@Bean` in `framework/config`.
2. **Controller:** give it the `@Tag` of its module and an `operationId`. Take the host from `@AccountId long hostId`, and never from the request.
3. **Login:** your URL needs one already. For an open URL, add it to `SecurityConfiguration` and to the list in `SecurityIntegrationTest`. More: [security](../docs/backend/security.md).
4. **`GET` only reads.** Everything that changes something is a `POST`, `PUT` or `DELETE`.
5. **Limits:** could somebody use it to guess, to spam, or to keep the server busy? Then give it a row in `config/limits/Limits`. More: [limits](../docs/backend/limits.md).
6. **Errors:** map new ones in the module's `...ExceptionHandler`. More: [errors](../docs/backend/api.md#errors).
7. **Frontend:** run `npm --prefix frontend run api:sync`, and commit what it generates.
8. **Documentation:** describe it on its page in [`docs/backend/`](../docs/backend), and not in this README.

## Change the database

Flyway changes the tables when the backend starts, with the files in `src/main/resources/db/migration/`.

- Add a new file with the next number, such as `V13__add_something.sql`.
- Change the JPA entity too. Hibernate only compares it with the tables, and the backend doesn't start when they differ.
- Update the [database design](../docs/architecture/entity-relationship-design.md) and its [diagram](../docs/architecture/max-flow-racer.dbml).

> [!WARNING]
> Never edit a file that is already merged. The backend refuses to start on every database that has run the old version.

## Test

| What you test | How | Example |
| --- | --- | --- |
| A rule or a use case | Plain JUnit, with fakes or mocks instead of the database | `LobbyTest`, `CreateGameConfigurationUseCaseTest` |
| A controller | MockMvc, with mocked use cases | `GameConfigurationControllerTest` |
| Saving and migrations | A real PostgreSQL | `JpaGameConfigurationPersistenceAdapterTest`, `AccountTablesMigrationTest` |
| The whole application | A real PostgreSQL and a test inbox. Extend `support/PostgresContainerTest`. | `GameConfigurationApiIntegrationTest` |

- The last two need Docker, and fail without it. They start a database of their own, so they never touch your development data.
- The folder `support` has helpers, such as `LoggedIn` for a request from a host, and `PretendGoogle` instead of the real Google.
- After a test run, open `target/site/jacoco/index.html` to see which lines were tested. A high number doesn't prove that the code is right.
- The rules of a move exist here and in the frontend. Both run the examples in `src/test/resources/gameplay/rule-examples.json`, so change a rule in both places and in that file.

## Settings

They are environment variables. In development they are in your `.env.dev`, where the first five have a value already and the others are optional.

| Setting | What it is for | On a real server |
| --- | --- | --- |
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | The development database | `SPRING_DATASOURCE_...` [instead](../docs/deploy/first-setup.md#6-secrets-and-settings) |
| `PGADMIN_DEFAULT_EMAIL`, `PGADMIN_DEFAULT_PASSWORD` | The login of pgAdmin | No |
| `LOGIN_COOKIE_SECRET` | [Signs the login cookie](../docs/backend/accounts.md#the-login-secret) | **Needed** |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | [The email service](../docs/backend/emails.md#on-a-real-server) | **Needed**, except the port |
| `SITE_URL` | The address of the site, for links in emails | **Needed** |
| `MAIL_MOST_PER_HOUR`, `PLAYERS_PER_ADDRESS` | [Limits](../docs/backend/limits.md#settings) | Optional |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | [Logging in with Google](../docs/backend/google-login.md#turn-it-on) | Optional |
| `DEV_HOST_EMAIL`, `DEV_HOST_PASSWORD` | [Host 1 in development](../docs/backend/accounts.md#host-1-in-development) | No |

## Code style

- Indent with four spaces, and use the usual Java names.
- Use short, everyday words in names and messages, so that everybody understands them.

## Read more

| I want to know about | Page |
| --- | --- |
| The format of errors, and updating the frontend's client | [The HTTP API](../docs/backend/api.md) |
| Registering, logging in, and passwords | [Accounts and logging in](../docs/backend/accounts.md) |
| Logging in with Google | [Logging in with Google](../docs/backend/google-login.md) |
| Sending emails, and reading them in development | [Emails](../docs/backend/emails.md) |
| Which URLs need a login, CSRF, and CORS | [Security](../docs/backend/security.md) |
| Answers with 429 or 413 | [Limits](../docs/backend/limits.md) |
| Saving a game, and its rules | [Saved games](../docs/backend/saved-games.md) |
| How rounds and games end by themselves | [While a game runs](../docs/backend/live-games.md) |
| Messages on the live connection | [Live events](../docs/api/live-events.md) |
| How networks are made | [Graph generation](../docs/architecture/graph-generation.md) |
| How moves and Undo are saved | [Attempts and Undo](../docs/requirements/attempt-versioning-and-undo.md) |
| Putting the site online | [Deployment](../docs/deploy.md) |
