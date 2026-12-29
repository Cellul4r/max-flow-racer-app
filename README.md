<div align="center">

<img src="frontend/public/brand/icon.png" alt="" width="96" height="96">

# MaxFlow Racer

**How much can flow from S to T? A live classroom race about the maximum flow problem.**

![Java 21](https://img.shields.io/badge/Java-21-2563eb?style=flat-square)
![Spring Boot 4.1](https://img.shields.io/badge/Spring_Boot-4.1-2563eb?style=flat-square)
![React 19](https://img.shields.io/badge/React-19-2563eb?style=flat-square)
![TypeScript](https://img.shields.io/badge/TypeScript-2563eb?style=flat-square)
![PostgreSQL 18](https://img.shields.io/badge/PostgreSQL-18-2563eb?style=flat-square)

[How a game works](#how-a-game-works) • [Get started](#get-started) • [How it is built](#how-it-is-built) • [Documentation](#documentation) • [Contributing](CONTRIBUTING.md)

<img src="docs/images/big-screen.png" alt="The big screen during a round: the time left, and the network that everybody is solving" width="74%">
<img src="docs/images/player-phone.png" alt="A player's phone: the same kind of network, with a path from S to T selected" width="19.2%">

</div>

A teacher opens a game on the big screen, and the class joins with a 6-digit PIN. Everyone gets the same network and solves it by hand on their own phone or laptop, step by step, against the clock.

## How a game works

1. **The host prepares it.** 1 to 3 rounds, each with its own network and time limit, in Easy, Medium or Hard.
2. **The players join.** Up to 30, with the PIN or the QR code, and a nickname. They need no account.
3. **Everyone races.** Choose a path from S to T, find its bottleneck, and write down the new capacities. Repeat until nothing more can flow, and then submit the maximum flow and a minimum cut.
4. **The class watches.** The ranking changes live on the big screen, and the winners end up on the podium.

There is a mode for learning and one for testing:

- **Guided Mode** checks every move, and says what to fix.
- **Challenge Mode** accepts wrong numbers too, and tells nobody until the final answer.

A player who makes a mistake can undo it, and one who loses the connection comes back to exactly the same position. After a round, players can watch their own moves again.

> [!TIP]
> The playground at `/playground` is for practicing alone. It needs no account, and not even the backend: only the website from the steps below.

## Get started

You need [Docker](https://docs.docker.com/get-started/get-docker/), Java 21, Maven 3.8.7 or newer, Node.js 24, and npm 11.

**1. Get the code and install it.** You do this once:

```bash
git clone https://github.com/Cellul4r/max-flow-racer-app.git
cd max-flow-racer-app
cp -n .env.dev.example .env.dev    # your own settings, which Git ignores
npm --prefix frontend ci
```

**2. Start the database and the backend:**

```bash
docker compose --env-file .env.dev up -d --wait
./scripts/dev-backend.sh
```

**3. Start the website** in a second terminal, and open `http://localhost:5173`:

```bash
npm --prefix frontend run dev
```

**4. Play against yourself.** Register at `/register`, make a game, and click **Host live** and then **Start lobby**. Join with the PIN in a private window, at `/join`.

> [!NOTE]
> Any made-up email works, because nothing is really sent. All emails land in a test inbox at `http://localhost:8025`.

To join from a real phone, see [Joining from a phone](frontend/README.md#joining-from-a-phone).

## How it is built

```mermaid
flowchart LR
    Browser["Website<br>React, TypeScript"]
    Backend["Backend<br>Java, Spring Boot"]
    Database[("PostgreSQL")]
    Browser <-->|"HTTP: requests and replies, such as moves"| Backend
    Backend -->|"WebSocket: live updates only"| Browser
    Backend <-->|"saves and reads"| Database
```

Players send their moves over HTTP. The live connection only tells the pages what has changed.

The backend decides everything that counts: whether a move is right, when a round ends, and how many points it brings.

| Folder | What is in it |
| --- | --- |
| [`frontend/`](frontend/README.md) | The website for hosts and players |
| [`backend/`](backend/README.md) | The server: networks, live games, and accounts |
| [`docs/`](docs) | Requirements, architecture, design, and one page for each topic of the backend and the website |
| `scripts/` | Starts the backend for development |

## Documentation

| I want to | Read |
| --- | --- |
| Change something, and send it in | [Contributing](CONTRIBUTING.md) |
| Work on the backend | [Backend](backend/README.md) |
| Work on the website | [Frontend](frontend/README.md) |
| Know what the game must do | [Functional](docs/requirements/functional-requirements.md) and [non-functional requirements](docs/requirements/non-functional-requirements.md) |
| Understand how the parts work together | [System architecture](docs/architecture/system-architecture.md), [database design](docs/architecture/entity-relationship-design.md), and [live events](docs/api/live-events.md) |
| Put the site online | [Deployment](docs/deploy.md) |
| See what is planned | [Feature list](docs/feature_list.json) |
