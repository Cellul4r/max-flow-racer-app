# Saved games

A host prepares a game once and can host it many times: a title, the difficulty, the mode, and 1 to 3 rounds with a network each. In the code and the API it is called a **game configuration** (FR-007 to FR-017, FR-024).

On this page: [The API](#the-api) · [Choosing a round's network](#choosing-a-rounds-network) · [The rules](#the-rules) · [Two tabs at once](#two-tabs-at-once) · [How saving works](#how-saving-works)

## The API

The owner is whoever is logged in, and without a login every request answers 401.

| Operation | Request | Success | Errors |
| --- | --- | --- | --- |
| List the owner's configurations | `GET /api/game-configurations` | 200, array in creation order (`[]` when none) | |
| Get one | `GET /api/game-configurations/{id}` | 200 | 400, 404 |
| Create | `POST /api/game-configurations` with `GameConfigurationRequest` | 201 with `Location`, revision 0 | 400 |
| Update | `PUT /api/game-configurations/{id}` with `{ "expectedRevision": n, "configuration": GameConfigurationRequest }` | 200, revision n + 1 | 400, 404, 409 |
| Delete | `DELETE /api/game-configurations/{id}` | 204, no body | 400, 404 |

- **Ownership:** a game that is missing and one that belongs to somebody else both answer 404, so nobody learns that it exists. Answers never include the owner's ID.
- **Deleting** removes the game and its rounds. Its networks are kept, because they never change.
- **Times** have microseconds, like PostgreSQL's `timestamptz`. So the answer to a create or an update has the same `createdAt` and `updatedAt` as later reads.

## Choosing a round's network

Each round has a `problem`, and its `type` says where the network comes from:

| `problem` | What it does |
| --- | --- |
| `{ "type": "PREVIEW", "requestedSeed": "<signed 64-bit integer as a string>", "generatorVersion": "dag-v1" }` | The server makes the previewed network again from its seed, and saves it. It never takes a network from the browser. |
| `{ "type": "EXISTING", "problemId": n }` | Keeps a network that this game already uses. Only in an update, and only at the same difficulty. |

To change the network of one round, update the game with that round as `PREVIEW` and the others as `EXISTING`. A missing or unknown `type` answers with a field error such as `rounds[0].problem.type`.

## The rules

A rule that the host can break answers 400, with the field and a sentence for the host in `errors[0]`. It is the same sentence as in the game editor's form, so the page puts it under that input. In an update the path starts with `configuration.`.

| Rule | Field | Message |
| --- | --- | --- |
| Blank title (FR-008) | `title` | Enter a title. |
| Title over 100 characters (FR-008) | `title` | Keep the title to 100 characters or fewer. |
| Description over 500 characters (FR-008) | `description` | Keep the description to 500 characters or fewer. |
| Not 1 to 3 rounds (FR-009) | `rounds` | A game has 1 to 3 rounds. |
| Time limit outside 1 to 120 (FR-010) | `rounds[i].timeLimitMinutes` | Enter a whole number of minutes from 1 to 120. |
| Penalties in Guided Mode (FR-013) | `penaltiesEnabled` | Penalties are only available in Challenge Mode. |
| Another generator version, or an `EXISTING` problem that isn't allowed | `rounds[i].problem` | This round needs a new problem. Regenerate it. |

Mistakes that only a program makes have a `message` for developers and no `errors`: rounds not numbered from 1, wrong IDs, or a negative revision.

## Two tabs at once

Each game has a revision that goes up by 1 with every update. An update says which one it has seen, in `expectedRevision`. When another tab was faster, the answer is 409 and nothing changes: load the game again, and then retry. Deleting needs no revision.

## How saving works

Everything is in the `gameconfiguration` module, with one use case for each operation.

1. `CreateGameConfigurationUseCase` or `UpdateGameConfigurationUseCase` gets a `GameConfigurationCommand`. It has only what the host may choose, and never an owner, an ID, a time or a finished network.
2. `GameConfigurationCommandValidator` checks every rule before any network is made. The rules themselves are in `GameSettings` and `RoundSchedule`.
3. `ConfigurationSnapshotFactory` makes the previewed networks again with `GraphGenerator`, and keeps the existing ones by their ID.
4. `JpaGameConfigurationPersistenceAdapter` saves the game, its rounds and its new networks in **one transaction**. If something fails, nothing has changed. The database gives the IDs, so a failed save can leave a gap in them.

An update first claims the revision with a single conditional statement. So of two updates at the same moment only one goes through, and the other one writes nothing.

`GameConfigurationRepository` describes what every implementation must keep to. Use cases never ask for it, but only for the small interface that they need, such as `LoadGameConfigurationGateway`.

| Tests | What they check |
| --- | --- |
| `CreateGameConfigurationUseCaseTest` and the other use case tests | The rules and the order of the steps, without a database |
| `GameConfigurationControllerTest` | HTTP, with mocked use cases |
| `JpaGameConfigurationPersistenceAdapterTest` | Saving in PostgreSQL |
| `GameConfigurationApiIntegrationTest` | The whole application: create, read, update, an outdated retry, another owner, deleting, and the rules under their fields |
