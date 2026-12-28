# Deploying MaxFlow Racer

How to put the site online at `https://maxflow.cellulab.me`, step by step. To do the same with your own domain, replace `cellulab.me` everywhere.

> **Status (2026-12-28): nothing is deployed yet.** Steps 1 to 7 are done or can be done now: the images exist and were tried on a developer's computer. Steps 8 to 10 have not been tried. Add the exact commands here when each step has really been done once.

## How it fits together

The site is public, so it is **on all the time**. Everything runs on one small server, and only the database is apart:

```text
Browser -> maxflow.cellulab.me -> one server (virtual machine) that is always on
                                    nginx container: React pages, HTTPS, passes /api on
                                    Spring Boot container: reached only through nginx
                                      -> Azure PostgreSQL
                                      -> Brevo (emails)
                                      -> Google (login)
```

- The pages and the API share one address, so the backend needs no CORS setting.
- Exactly **one** copy of the backend runs, because it keeps the live games in its memory.
- Any Linux server with Docker can run this, so moving to another company changes a DNS record and the place of the database, but no code.

Azure Container Apps was the first idea. Always on, it costs about $75 a month, so this guide uses a small server instead (NFR-034, [architecture](architecture/system-architecture.md)).

## What it costs

Always on, in Malaysia West, in US dollars a month:

| Part | With the free offers for students | Without them |
| --- | --- | --- |
| Server `B2ats_v2` (2 CPUs, 1 GB) | $0 | $7.81 |
| Its fixed internet address | $3.65 | $3.65 |
| Its disk (Standard SSD, 32 GB) | $2.40 | $2.40 |
| Database `B1ms` with 32 GB | $0 | $21.05 |
| **Total** | **about $6** | **about $35** |

- **The first year** costs about $73, which the $100 of student credit covers.
- **The free offers** are 750 hours a month for each of the two, enough to be always on, for 12 months. Azure's price list doesn't show them. Check on the cost page after two days that both really cost $0.
- **After 12 months** it costs about $35 a month. Before that, move to a server with 2 GB for about $12 a month, such as DigitalOcean's in Singapore, which has room for the database too.
- **Domain:** free for the first year with the GitHub Student Developer Pack, then the normal price. **Brevo and Google login:** free.

These are [Azure's list prices](https://azure.microsoft.com/en-us/pricing/calculator/) of 2026-12-28.

## How many players it can take

Plan for **about 100 players at the same moment**. Measured on a laptop on 2026-12-28, with the backend held to 600 MB and 2 CPU threads, and the database apart. The simulated players made a move every 2 to 4 seconds, much faster than people:

| Test | Rounds finished | Half of the moves | 95% of the moves | Most memory |
| --- | --- | --- | --- | --- |
| 100 players | 200 of 200 | 0.03 s | under 0.13 s | 536 MB |
| 200 players | 400 of 400 | 0.06 s | under 0.36 s | 550 MB |
| 100 players on 0.4 CPU | 200 of 200 | 0.5 s | under 4.8 s | 521 MB |

- Nobody lost their live connection. Azure's CPU is probably slower than the laptop's, and this has not been measured on Azure.
- The last row is what happens when the server has used up its saved CPU power: `B2ats_v2` may use 0.4 CPU all the time, and saves up what it doesn't use for busy moments.

## 1. Domain

1. Open [the GitHub Student Developer Pack](https://education.github.com/pack), and follow the Namecheap offer from there. Authorize Namecheap when GitHub asks; without that it refuses a Gmail address.
2. Order the `.me` domain with your primary GitHub email. The total must be $0.
3. Click the link in the confirmation email.
4. Wait until the domain is live. This takes from some minutes to a day:

```bash
dig +short A cellulab.me @1.1.1.1
```

The domain itself shows a portfolio on GitHub Pages, so this prints four numbers that start with `185.199`. The game gets its own name, `maxflow`, in step 9.

## 2. Contact email

`contact@cellulab.me` arrives in a normal inbox. In Namecheap, under **Domain List -> Manage**:

1. **Advanced DNS -> Mail Settings:** choose **Email Forwarding**. Keep the SPF record that Namecheap adds.
2. **Domain -> Redirect Email:** forward `contact` to your own address.
3. Test it from a different email address than the one it forwards to.

## 3. Email service (Brevo)

The backend does not start without an email service. It speaks SMTP, so another service means other settings and no new code: see [Emails](backend/emails.md).

1. Create an account at [Brevo](https://www.brevo.com). A new account may need approval before it can send.
2. Add the domain `cellulab.me`, and copy the records that Brevo shows (Brevo code, DKIM, DMARC) into Namecheap's **Advanced DNS**. Brevo needs no SPF record.
3. Skip the **branded subdomain**. It is optional, and gives Brevo's own links and images our name, but our emails are plain text.
4. Create an **SMTP key**. An API key doesn't work.
5. **Check that Brevo leaves our links alone.** Email services like to replace links with their own to count clicks, and ours hold a secret. Put the Brevo settings in your own `.env.dev` ([how](backend/emails.md#send-them-to-a-real-inbox)), ask for a new password, and look at the link in the email. It must start with the address of our site, in development `http://localhost:5173/new-password#`. When it starts with another address, don't use Brevo for these emails.

The free plan is listed with 300 emails a day, so `MAIL_MOST_PER_HOUR` is 30 below.

## 4. Google login (optional)

Without its two settings the button doesn't show, and everything else works.

1. In the [Google Cloud console](https://console.cloud.google.com/auth/clients), create a client of the type **Web application**, named `max-flow-racer-prod`. Use another client for development.
2. Set the app name to `MaxFlow Racer`, and the authorized domain to `cellulab.me`.
3. Add this redirect URI. It must match exactly:

   ```text
   https://maxflow.cellulab.me/api/login/google/callback
   ```

4. Copy the client ID and the secret at once, because Google shows the secret only one time.

Before everyone can use it, Google asks for a home page with links to a privacy policy and terms (`/privacy` and `/terms`), and for proof in Search Console that `cellulab.me` is yours. Publish the app after step 9. More: [Logging in with Google](backend/google-login.md).

## 5. Azure account and region

1. Log in to [Azure for Students](https://azure.microsoft.com/en-us/free/students/), and look up how much credit is left and until when.
2. Create a budget that sends an email when the site costs more than expected (NFR-038). In the portal, open **Subscriptions -> Azure for Students -> Cost Management -> Budgets -> Add**:
   - The scope must be the subscription **Azure for Students**, not a resource group inside it, or the budget misses the server and the database.
   - Name `max-flow-racer-monthly`, reset every month, amount `10`.
   - Three alerts to your own email address: **Actual** 80%, **Actual** 100%, and **Forecasted** 100%.

   The budget only warns, up to a day late, and stops nothing. It also doesn't watch the student credit: look at what is left once a month on the portal's **Education** page.
3. Install the [Azure CLI](https://learn.microsoft.com/en-us/cli/azure/install-azure-cli), log in, and check that it shows **Azure for Students** and the budget:

   ```bash
   az login
   az account show --query "{subscription:name, state:state}" --output table
   az consumption budget list --query "[].{name:name, amount:amount}" --output table
   ```

4. A student account may use only a few regions, and they differ for each person. Find yours under **Policy -> Assignments -> Allowed resource deployment regions -> Parameters**. The portal also shows regions that are not allowed.
5. Choose one region for both the server and the database, and check it. These commands create nothing:

   ```bash
   region=malaysiawest

   # The server's size: is it blocked for this account?
   az vm list-skus --location $region --size Standard_B2ats_v2 --all \
     --query "[].{size:name, blocked:to_string(restrictions[].[type, reasonCode, restrictionInfo.zones])}" --output table

   # How many CPUs the account may use: the server needs 2.
   az vm list-usage --location $region \
     --query "[?contains(localName, 'Basv2') || contains(localName, 'Total Regional')].{name:localName, used:currentValue, limit:limit}" --output table

   # The database's size: prints Standard_B1ms when the region has it.
   az postgres flexible-server list-skus --location $region --output json | grep -io 'standard_b1ms' | sort -u
   ```

| `blocked` | Meaning |
| --- | --- |
| `[]` | The account can use the size |
| `Zone` | Only in the zones it names. Create the server without a zone. |
| `Location` | The account can't use the size in this region |

The result for this project's account on 2026-12-28:

| | Malaysia West (chosen) | East Asia (backup) |
| --- | --- | --- |
| Server `B2ats_v2` | yes, except in zone 3 | yes |
| CPUs of this kind, limit | 10, and 6 in total | 10, and 6 in total |
| Database `B1ms` with 32 GB and PostgreSQL 18 | yes | yes |

Only creating them proves that Azure has room at that moment. `B2ts_v2` has almost the same name as `B2ats_v2`, but is not free.

## 6. Secrets and settings

Keep secrets in a password manager, and on the server in one file that only its owner can read. Never put them in Git or a chat. Make the login secret and the database password like this, each with its own run:

```bash
openssl rand -hex 32
```

The file is `.env.production` in the repository's main folder. Git ignores it. Start from the example:

```bash
cp -n .env.production.example .env.production
chmod 600 .env.production
```

| Setting of the backend | Value | Secret |
| --- | --- | --- |
| `SITE_URL` | `https://maxflow.cellulab.me` | no |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://<server>.postgres.database.azure.com:5432/<database>?sslmode=require` | no |
| `SPRING_DATASOURCE_USERNAME` | the database's user | no |
| `SPRING_DATASOURCE_PASSWORD` | the database's password | **yes** |
| `LOGIN_COOKIE_SECRET` | the login secret. Changing it logs everyone out. | **yes** |
| `MAIL_HOST`, `MAIL_PORT` | `smtp-relay.brevo.com`, `587` | no |
| `MAIL_USERNAME` | the SMTP login that Brevo shows | no |
| `MAIL_PASSWORD` | the SMTP key | **yes** |
| `MAIL_FROM` | `no-reply@cellulab.me` | no |
| `MAIL_MOST_PER_HOUR` | `30` | no |
| `GOOGLE_CLIENT_ID` | from step 4, or leave it out | no |
| `GOOGLE_CLIENT_SECRET` | from step 4, or leave it out | **yes** |

The pages have one setting of their own, `VITE_CONTACT_EMAIL=contact@cellulab.me`, the address on `/privacy` and `/terms`. It becomes part of the pages, so it counts when their image is built.

The Spring profile is `production`, which `deploy/docker-compose.yml` sets. Never use `dev` on a server.

## 7. The two images

| Image | What is in it | Files |
| --- | --- | --- |
| `max-flow-racer-backend` | Java 21 and the application | `backend/Dockerfile`, `application-production.properties` |
| `max-flow-racer-nginx` | nginx and the built pages | `frontend/Dockerfile`, `deploy/nginx/` |

`deploy/docker-compose.yml` starts both. There are three setups, and only this one goes online:

| Name | What it is for | Started with |
| --- | --- | --- |
| dev | Everyday work, with Vite | `docker-compose.yml`, `scripts/dev-backend.sh` |
| local | The real images on your own computer | `deploy/docker-compose.yml` and `deploy/docker-compose.local.yml` |
| production | The server | `deploy/docker-compose.yml` |

What nginx does:

- **HTTPS:** its own module gets the certificate from Let's Encrypt and renews it, so there is no extra program. `http://` leads to `https://`.
- **Who the visitor is (SEC-4a):** it replaces `X-Forwarded-For` with the address that it saw itself, and removes `Forwarded`. The backend believes these headers, so a visitor must never be able to send them.
- **Security headers (SEC-3):** a Content-Security-Policy that allows only our own scripts, HSTS, and `X-Content-Type-Options`, on every page and answer.
- **A visit log without internet addresses:** the time, the page, the answer, and how long it took. The privacy page doesn't mention storing addresses, so don't add them without changing it. Only a line about an error can have one.

### Try them on your own computer

Everything here is made up: a database of its own, a test inbox instead of Brevo, and Let's Encrypt's test server. It never reads `.env.production`. From the repository root:

```bash
docker compose --env-file deploy/local/local.env -f deploy/docker-compose.yml -f deploy/docker-compose.local.yml up -d --build --wait
deploy/check-site.sh https://maxflow.localhost:8443 http://maxflow.localhost:8081
```

- The site: `https://maxflow.localhost:8443`. The browser warns about the certificate, because only a test server signed it. Continue anyway.
- The emails: `http://localhost:8026`.
- Play a whole game in Chromium and Firefox:

  ```bash
  REAL_SITE=https://maxflow.localhost:8443 npm --prefix frontend run test:e2e -- e2e/real-game.spec.ts
  ```

Stop it, and delete its database and certificate:

```bash
docker compose --env-file deploy/local/local.env -f deploy/docker-compose.yml -f deploy/docker-compose.local.yml down --volumes
```

**The build can't find `repo.maven.apache.org` or `registry.npmjs.org`?** Then Docker can't look up names, often because the first DNS server of your computer doesn't answer. Look at `/etc/resolv.conf`.

### What was tried on 2026-12-28

| Test | Result |
| --- | --- |
| A whole 2-round game in Chromium and Firefox | works, and the browser blocked nothing |
| 135 wrong game PINs, each with another made-up address | stopped after 125, and a second visitor was not |
| The backend crashes in the middle of a round | it starts again by itself, both pages were connected again after 15 seconds, and the player was back in the same round |
| A certificate that lives only 90 seconds | renewed twice by itself, long before its end |
| Memory after two games | backend 431 MB of its 600 MB, nginx 32 MB |

## 8. Create everything on Azure (to do)

Both in one resource group and in the region of step 5.

1. **Database**, before the server, because some accounts get an error here although the region offers the size: PostgreSQL Flexible Server, version 18 as in development, `Burstable B1ms`, 32 GB. Turn storage auto-grow off, so it stays within the free 32 GB. Only the server's address may connect to it.
2. **Server:** a virtual machine with these settings:

| Setting | Value |
| --- | --- |
| Size | `B2ats_v2` |
| Availability | no infrastructure redundancy, so no zone |
| Image | Ubuntu Server 24.04 LTS |
| Spot discount | off: Azure may stop such a server at any time |
| Login | SSH key, no password |
| Open ports | 80 and 443 for everyone, 22 (SSH) only for your own address |
| Disk | Standard SSD, 32 GB. The default is often Premium, which costs more. |
| Internet address | static, so the DNS record stays right |
| **Auto-shutdown** | **off: the site is always on** |
| Backup and extra monitoring | off: they can cost extra |

3. **On the server:** Docker with Compose, 2 GB of swap space so that a busy moment doesn't end the backend, automatic security updates, and the file with the settings of step 6.

4. **The images:** build them on a developer's computer or in GitHub Actions, never on the server, because 1 GB is too little for it. How they get to the server is still open. There they start with:

   ```bash
   docker compose --env-file .env.production -f deploy/docker-compose.yml up -d --no-build
   ```

The backend creates its tables itself when it starts. NFR-041 asks for Terraform; whether the first try uses it or the portal is still open.

## 9. Connect the address (to do)

1. In Namecheap's **Advanced DNS**, add this record. Leave the records of GitHub Pages and of the emails alone.

| Type | Host | Value |
| --- | --- | --- |
| A | `maxflow` | the server's internet address |

2. Wait until `dig +short A maxflow.cellulab.me @1.1.1.1` prints that address.
3. Start nginx only now, because it asks for its certificate at once, and Let's Encrypt then visits `maxflow.cellulab.me`. Then check the site from your own computer:

   ```bash
   deploy/check-site.sh https://maxflow.cellulab.me
   ```

4. Publish the Google app (step 4).

## 10. Keep it on all the time (to do)

Nobody has to start anything before a class. What keeps the site on:

- **Never press Stop** on the server or the database in the portal, and keep auto-shutdown off.
- **An uptime monitor** from outside opens `https://maxflow.cellulab.me/api/login/methods` every few minutes, and sends an email to `contact@cellulab.me` when it doesn't answer. This address needs nginx and the backend, and the start page only nginx.
- **The logs** keep at most 30 MB for each container: `docker compose -f deploy/docker-compose.yml --env-file .env.production logs nginx`. Azure shows only CPU, memory, disk and traffic of the whole server, and no visits.
- **New versions and restarts** only outside school hours. They stop the backend for a short time: running games keep their saved moves, and the pages connect again by themselves, but a round's clock goes on.
- **Security updates** install themselves. Those that need a restart of the server do it at night.
- **Backups:** Azure saves the database every day. Try once to restore one, before real hosts use the site.

Once a month:

- [ ] The cost page shows about $6, and the credit lasts until the end of the 12 months.
- [ ] The disk is not nearly full.
- [ ] Two months before the 12 months are over: plan the move to the $12 server.

## Check before real hosts use it

- [ ] Register with a real email address: the confirmation email arrives, and its link opens the site.
- [ ] "Forgot password" sends a link that works.
- [ ] Log in with Google.
- [ ] Play a whole game with a projector and phones, some of them on mobile data.
- [ ] Two phones on different networks count as two visitors (SEC-4a).
- [ ] Restart the server once: the site comes back without anybody doing something.
- [ ] Azure's cost page shows $0 for the server and the database after two days.
