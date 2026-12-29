# Contributing to MaxFlow Racer

Thank you for helping! First get the project running with the steps in the [README](README.md#get-started). Then:

1. **Make a branch from `dev`.** Your pull request goes into `dev` too. `main` gets the finished versions, and what is merged there [goes online the next night](docs/deploy.md#put-a-new-version-online).
2. **Read the README of the part you change.** It says how the code is organized: [backend](backend/README.md), [frontend](frontend/README.md).
3. **Add tests** for what you change, and [run the checks](#run-the-checks).
4. **Open a pull request.** Say what is different now, and how you tested it. Name the requirement when there is one, such as `FR-042`, and add screenshots when a page looks different.

> [!CAUTION]
> Never commit a password or a key. They belong in your own `.env.dev`, which Git ignores.

## Run the checks

From the repository's root folder:

| You changed | Run |
| --- | --- |
| The backend | `(cd backend && ./mvnw verify)`, with Docker running |
| The website | `npm --prefix frontend run lint`<br>`npm --prefix frontend run build`<br>`npm --prefix frontend run test:run` |
| Something that people click through | `npm --prefix frontend run test:e2e` as well. It needs [its browsers](frontend/README.md#test) once. |
| The API | `npm --prefix frontend run api:sync` as well, and commit [what it generates](docs/backend/api.md#update-the-frontends-client) |

> [!IMPORTANT]
> GitHub runs the tests of both parts on your pull request. They must cover at least 80% of the backend, of the website, and of the lines you change. It doesn't run `test:e2e` or check the API for you.

## Write the commit message

Say what the commit does, in a few words, with its kind and its part in front:

```text
feat(backend): let the host skip a countdown
fix(frontend): keep the PIN after a refresh
docs: explain how to log in with Google
```

## Update the documentation

- What a feature of the backend does belongs on its page in [`docs/backend/`](docs/backend), with commands to try it. Details of the website belong in [`docs/frontend/`](docs/frontend). The READMEs stay short.
- A new file in the database's `migration` folder also changes the [database design](docs/architecture/entity-relationship-design.md). Never change a file there that `main` already has: the real database has run it, and GitHub refuses your pull request.

`AGENTS.md` and `CLAUDE.md` are instructions for AI coding tools. You don't need them.
