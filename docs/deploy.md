# Deploying MaxFlow Racer

The site runs at `https://maxflow.cellulab.me`, on one small server that is always on. It costs about $6 a month with the free offers for students. This page has what you need while it runs.

| Page | Read it when you want to |
| --- | --- |
| [First setup](deploy/first-setup.md) | Put the site online from nothing: domain, emails, Azure, server |
| [Costs and limits](deploy/costs-and-limits.md) | Know what it costs, and how many players it can take |

> [!NOTE]
> **Online since 2026-12-29.** Not done yet: Google login, a try to restore a backup, and a restart of the server.

## How it fits together

```mermaid
flowchart LR
    Browser["Browser"]
    subgraph Server["One small server, always on"]
        Nginx["nginx<br>pages and HTTPS"]
        Backend["Backend<br>Spring Boot"]
    end
    Database[("Azure PostgreSQL")]
    Brevo["Brevo<br>emails"]
    Google["Google<br>login"]
    Browser <--> Nginx
    Nginx <-->|"/api"| Backend
    Backend <--> Database
    Backend --> Brevo
    Backend <--> Google
```

- **One address for the pages and the API**, so the backend needs no CORS setting.
- **Exactly one backend**, because it keeps the live games in its memory.
- **Any Linux server with Docker can run this.** Moving to another company changes a DNS record and the place of the database, but no code.

## Put a new version online

**Merge a pull request into `main`.** The rest happens by itself:

1. GitHub runs all tests again, builds the two images and stores them ([`release.yml`](../.github/workflows/release.yml)).
2. At 4:30 at night, the server fetches them and starts them ([`update-site.sh`](../deploy/update-site.sh)). When the new version doesn't work, it starts the old one again.

Don't want to wait for the night? Wait until **Actions -> Release** on GitHub is green, and run this on your computer:

```bash
ssh maxflow site/deploy/update-site.sh
```

The backend stops for about a minute, so don't do it while a class plays. Running games keep their saved moves, and the pages connect again by themselves, but a round's clock goes on.

This shows which version is online, and whether an update failed:

```bash
ssh maxflow site/deploy/update-site.sh --status
```

| You want to | Do this |
| --- | --- |
| Take back a version that starts, but has a mistake | Press **Revert** on its pull request on GitHub, merge that, and update |
| Use a new setting | Copy your file **before** you merge: `scp .env.production maxflow:site/` |
| Change only a setting | Copy your file, then run on the server, in `~/site`: `docker compose --env-file .env.production -f deploy/docker-compose.yml up -d --no-build --wait` |
| Change `update-site.sh` itself | Copy it: `scp deploy/update-site.sh maxflow:site/deploy/` |
| Read what happened last night | `ssh maxflow journalctl -u update-site --since yesterday` |

> [!IMPORTANT]
> Going back doesn't undo a change of the database's tables. New tables and columns don't disturb the old version. To delete or rename a column, first put a version online that doesn't use it any more, and delete it with the next one.

> [!NOTE]
> Tried with a pretend server and a pretend GitHub on 2026-12-29, and not yet on the real server.

## When the site is down

Two monitors send an email ([how they are set up](deploy/first-setup.md#11-get-an-email-when-it-is-down)):

| Start page | Backend | Where to look |
| --- | --- | --- |
| up | **down** | The backend's log |
| **down** | **down** | The server in Azure's portal, then nginx's log |

Look on the server, after `ssh maxflow`:

```bash
docker ps                                  # both must run, and the backend must be (healthy)
docker logs --tail 50 maxflow-backend-1    # what the backend did, and its errors
docker logs --tail 50 maxflow-nginx-1      # every visit, with its answer and how long it took
docker stats                               # memory and CPU right now. Ctrl+C closes it.
```

The monitors don't notice a problem with the certificate, the live connection or the database. `deploy/check-site.sh` checks the first two.

## When your internet address changes

Then `ssh` waits a long time and gives up, because only your own address may log in. The site itself goes on working. Put the new address in both rules:

```bash
MY_IP=$(curl -4 -s https://api.ipify.org); echo "$MY_IP"

az network nsg rule update --resource-group max-flow-racer --nsg-name max-flow-racer-serverNSG \
  --name ssh-from-me --source-address-prefixes "$MY_IP" --output none

# The database's rule for your computer has a name with the date when the database was created.
RULE=$(az postgres flexible-server firewall-rule list --resource-group max-flow-racer --server-name max-flow-racer-db \
  --query "[?starts_with(name, 'FirewallIPAddress')].name | [0]" --output tsv); echo "$RULE"
az postgres flexible-server firewall-rule update --resource-group max-flow-racer --server-name max-flow-racer-db \
  --name "$RULE" --start-ip-address "$MY_IP" --end-ip-address "$MY_IP" --output none
```

This works from everywhere, because `az` uses your Azure login and not your address.

## Keep it on

- **Never press Stop** on the server or the database in Azure's portal, and never turn on auto-shutdown.
- **Never use `down --volumes`** on the server. It deletes the certificate, and Let's Encrypt gives only a few a week for the same name.
- **At night,** the server installs security updates at 3, restarts at 4 when one needs it, and fetches a new version of the site at 4:30.
- **Backups:** Azure saves the database every day.

Once a month:

- [ ] Azure's cost page shows about $6, and the student credit lasts until the end of the 12 months.
- [ ] The server's disk is not nearly full: `ssh maxflow df -h /`.
- [ ] Two months before the 12 months are over: plan the move to [a cheaper server](deploy/costs-and-limits.md#what-it-costs).
