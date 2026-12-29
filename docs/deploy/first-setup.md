# First setup

Everything you do once to put the site online at `https://maxflow.cellulab.me`. For your own site, replace `cellulab.me` everywhere. When it runs, [the everyday page](../deploy.md) is enough.

On this page: [Before you start](#before-you-start) · [1. Domain](#1-domain) · [2. Contact email](#2-contact-email) · [3. Email service](#3-email-service-brevo) · [4. Google login](#4-google-login-optional) · [5. Azure](#5-azure-account-and-region) · [6. Settings](#6-secrets-and-settings) · [7. Images](#7-the-two-images) · [8. Database and server](#8-database-and-server) · [9. Address](#9-connect-the-address) · [10. New versions](#10-let-new-versions-come-by-themselves) · [11. Monitors](#11-get-an-email-when-it-is-down) · [12. Last checks](#12-check-before-real-hosts-use-it)

> [!NOTE]
> All steps were really done as written here on 2026-12-29, except Google login (step 4), the new versions (step 10) and some of the last checks (step 12).

## Before you start

You need:

- [Docker](https://docs.docker.com/get-started/get-docker/), to build the images and try them
- The [Azure CLI](https://learn.microsoft.com/en-us/cli/azure/install-azure-cli) (`az`)
- `psql`, to set up the database: `sudo apt install postgresql-client`
- A password manager, such as [Bitwarden](https://bitwarden.com), for the passwords and keys

Run all commands from the repository's root folder, in your own terminal.

## 1. Domain

1. Open [the GitHub Student Developer Pack](https://education.github.com/pack), and follow the Namecheap offer from there. Authorize Namecheap when GitHub asks; without that it refuses a Gmail address.
2. Order the `.me` domain with your primary GitHub email. The total must be $0.
3. Click the link in the confirmation email.
4. Wait until the domain is live. This takes from some minutes to a day:

   ```bash
   dig +short A cellulab.me @1.1.1.1
   ```

The domain itself shows a portfolio on GitHub Pages, so this prints four numbers that start with `185.199`. The game gets its own name, `maxflow`, in [step 9](#9-connect-the-address).

## 2. Contact email

`contact@cellulab.me` arrives in a normal inbox. In Namecheap, under **Domain List -> Manage**:

1. **Advanced DNS -> Mail Settings:** choose **Email Forwarding**. Keep the SPF record that Namecheap adds.
2. **Domain -> Redirect Email:** forward `contact` to your own address.
3. Test it from a different email address than the one it forwards to.

## 3. Email service (Brevo)

The backend does not start without an email service. It speaks SMTP, so another service means other settings and no new code: see [Emails](../backend/emails.md).

1. Create an account at [Brevo](https://www.brevo.com). A new account may need approval before it can send.
2. Add the domain `cellulab.me`, and copy the records that Brevo shows (Brevo code, DKIM, DMARC) into Namecheap's **Advanced DNS**. Brevo needs no SPF record.
3. Skip the **branded subdomain**. It gives Brevo's own links and images our name, but our emails are plain text.
4. Create an **SMTP key**, and save it in your password manager. An API key doesn't work.
5. Check that Brevo leaves our links alone. Put its settings in your own `.env.dev` ([how](../backend/emails.md#send-them-to-a-real-inbox)), ask for a new password, and look at the link in the email. In development it must start with `http://localhost:5173/new-password#`.

> [!CAUTION]
> Email services like to replace links with their own to count clicks, and ours hold a secret. When the link starts with another address, don't use Brevo for these emails.

Remove the settings from `.env.dev` after the test, or your development site goes on sending real emails. The free plan is listed with 300 a day, which is why `MAIL_MOST_PER_HOUR` is 30 in step 6.

## 4. Google login (optional)

Without its two settings the button doesn't show, and everything else works.

1. In the [Google Cloud console](https://console.cloud.google.com/auth/clients), create a client of the type **Web application**, named `max-flow-racer-prod`. Use another client for development.
2. Set the app name to `MaxFlow Racer`, and the authorized domain to `cellulab.me`.
3. Add this redirect URI. It must match exactly:

   ```text
   https://maxflow.cellulab.me/api/login/google/callback
   ```

4. Copy the client ID and the secret at once, because Google shows the secret only one time.

Before everyone can use it, Google asks for a home page with links to a privacy policy and terms (`/privacy` and `/terms`), and for proof in Search Console that `cellulab.me` is yours. Publish the app after step 9. More: [Logging in with Google](../backend/google-login.md).

## 5. Azure account and region

**1. Look up your credit.** Log in to [Azure for Students](https://azure.microsoft.com/en-us/free/students/), and see how much is left and until when.

**2. Create a budget** that sends an email when the site costs more than expected (NFR-038). In the portal, open **Subscriptions -> Azure for Students -> Cost Management -> Budgets -> Add**:

- The scope must be the subscription **Azure for Students**. A resource group inside it misses the server and the database.
- Name `max-flow-racer-monthly`, reset every month, amount `10`.
- Three alerts to your own email address: **Actual** 80%, **Actual** 100%, and **Forecasted** 100%.

> [!NOTE]
> The budget only warns, up to a day late, and stops nothing. It also doesn't watch the student credit: look at that once a month on the portal's **Education** page.

**3. Log in with the Azure CLI.** It must show **Azure for Students** and the budget:

```bash
az login
az account show --query "{subscription:name, state:state}" --output table
az consumption budget list --query "[].{name:name, amount:amount}" --output table
```

**4. Find your regions.** A student account may use only a few, and they differ for each person. Yours are under **Policy -> Assignments -> Allowed resource deployment regions -> Parameters**. The portal also shows regions that are not allowed.

**5. Choose one region** for both the server and the database, and check it. These commands create nothing:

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

Only creating them proves that Azure has room at that moment. `B2ts_v2` has almost the same name, but is not free.

## 6. Secrets and settings

**1. Make the secrets**, each with its own run, and save them in your password manager:

```bash
# The login secret
openssl rand -hex 32

# A database password. Azure wants capital letters, small letters and numbers in it.
openssl rand -base64 48 | tr -dc 'A-Za-z0-9' | head -c 30; echo
```

You need one login secret and two database passwords: one for the admin, and one for the app.

**2. Make the file with the settings.** `.env.production` is in the repository's root folder, Git ignores it, and only you may read it:

```bash
cp -n .env.production.example .env.production
chmod 600 .env.production
```

**3. Fill it in:**

| Setting | Value | Secret |
| --- | --- | --- |
| `SITE_URL` | `https://maxflow.cellulab.me` | no |
| `VITE_CONTACT_EMAIL` | `contact@cellulab.me`, shown on `/privacy` and `/terms`. It becomes part of the pages, so it counts when their image is built. | no |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://max-flow-racer-db.postgres.database.azure.com:5432/max_flow_racer?sslmode=require` | no |
| `SPRING_DATASOURCE_USERNAME` | `max_flow_racer` | no |
| `SPRING_DATASOURCE_PASSWORD` | the **app's** database password, never the admin's | **yes** |
| `LOGIN_COOKIE_SECRET` | the login secret. Changing it logs everyone out. | **yes** |
| `MAIL_HOST`, `MAIL_PORT` | `smtp-relay.brevo.com`, `587` | no |
| `MAIL_USERNAME` | the SMTP login that Brevo shows | no |
| `MAIL_PASSWORD` | the SMTP key | **yes** |
| `MAIL_FROM` | `no-reply@cellulab.me` | no |
| `MAIL_MOST_PER_HOUR` | `30` | no |
| `GOOGLE_CLIENT_ID` | from step 4, or leave it out | no |
| `GOOGLE_CLIENT_SECRET` | from step 4, or leave it out | **yes** |

**4. Check it.** This shows which settings are filled in, and never their values:

```bash
for name in SITE_URL VITE_CONTACT_EMAIL SPRING_DATASOURCE_URL SPRING_DATASOURCE_USERNAME SPRING_DATASOURCE_PASSWORD \
  LOGIN_COOKIE_SECRET MAIL_HOST MAIL_PORT MAIL_USERNAME MAIL_PASSWORD MAIL_FROM MAIL_MOST_PER_HOUR; do
  grep -q "^$name=." .env.production && echo "ok       $name" || echo "MISSING  $name"
done
```

> [!CAUTION]
> Never put a secret in Git or a chat, and never use the Spring profile `dev` on a server. The right one is `production`, which `deploy/docker-compose.yml` sets by itself.

## 7. The two images

| Image | What is in it | Files |
| --- | --- | --- |
| `max-flow-racer-backend` | Java 21 and the application | `backend/Dockerfile`, `application-production.properties` |
| `max-flow-racer-nginx` | nginx and the built pages | `frontend/Dockerfile`, `deploy/nginx/` |

There are three setups:

| Name | What it is for | Started with |
| --- | --- | --- |
| dev | Everyday work, with Vite | `docker-compose.yml`, `scripts/dev-backend.sh` |
| local | The real images on your own computer | `deploy/docker-compose.yml` and `deploy/docker-compose.local.yml` |
| production | The server | `deploy/docker-compose.yml` |

nginx gets the certificate from Let's Encrypt by itself and renews it. It also tells the backend each visitor's real address (SEC-4a), adds the security headers (SEC-3), and writes a log of the visits without internet addresses. The privacy page doesn't mention storing them, so don't add them to the log without changing it.

### Try them on your own computer

Everything here is made up: a database of its own, a test inbox instead of Brevo, and Let's Encrypt's test server. It never reads `.env.production`.

```bash
docker compose --env-file deploy/local/local.env -f deploy/docker-compose.yml -f deploy/docker-compose.local.yml up -d --build --wait
deploy/check-site.sh https://maxflow.localhost:8443 http://maxflow.localhost:8081
```

| Address | What it is |
| --- | --- |
| `https://maxflow.localhost:8443` | The site. The browser warns about the certificate, because only a test server signed it. Continue anyway. |
| `http://localhost:8026` | The test inbox with all emails |

Play a whole game in Chromium and Firefox:

```bash
REAL_SITE=https://maxflow.localhost:8443 npm --prefix frontend run test:e2e -- e2e/real-game.spec.ts
```

Stop it, and delete its database and certificate:

```bash
docker compose --env-file deploy/local/local.env -f deploy/docker-compose.yml -f deploy/docker-compose.local.yml down --volumes
```

> [!TIP]
> The build can't find `repo.maven.apache.org` or `registry.npmjs.org`? Then Docker can't look up names, often because the first DNS server of your computer doesn't answer. Look at `/etc/resolv.conf`.

## 8. Database and server

Both are in one resource group, in the region of step 5. The database comes first, because some accounts get an error here although the region offers the size.

### Create the database

Run these in the same terminal window, because it remembers the address and the password. They ask for the **admin** password of step 6:

```bash
az group create --name max-flow-racer --location malaysiawest --output table

MY_IP=$(curl -4 -s https://api.ipify.org); echo "$MY_IP"
read -rsp 'Database admin password: ' DB_ADMIN_PASSWORD; echo

az postgres flexible-server create \
  --resource-group max-flow-racer --name max-flow-racer-db --location malaysiawest \
  --version 18 --tier Burstable --sku-name Standard_B1ms \
  --storage-size 32 --storage-auto-grow Disabled \
  --admin-user mfr_admin --admin-password "$DB_ADMIN_PASSWORD" \
  --public-access "$MY_IP" --output none
```

It takes several minutes. Then the state is `Ready`:

```bash
az postgres flexible-server show --resource-group max-flow-racer --name max-flow-racer-db \
  --query "{state:state, version:version, size:sku.name, gb:storage.storageSizeGb}" --output table
```

> [!NOTE]
> Azure always says that this size is a "Paid Tier" and "optimized for dev/test workloads". Neither is an error.

Don't leave out the size and the storage: Azure would choose a bigger one, which is not free.

### Give the app its own user

The admin is only for people. The website has a user of its own, `max_flow_racer`, which owns one database. Log in as the admin:

```bash
psql "host=max-flow-racer-db.postgres.database.azure.com user=mfr_admin dbname=postgres sslmode=require"
```

Then type these one at a time. `\password` asks twice for the **app's** password, and shows it nowhere:

```sql
CREATE ROLE max_flow_racer LOGIN;
\password max_flow_racer
GRANT max_flow_racer TO mfr_admin;
CREATE DATABASE max_flow_racer OWNER max_flow_racer;
\c max_flow_racer
GRANT USAGE, CREATE ON SCHEMA public TO max_flow_racer;
\q
```

The `GRANT` at the end is needed only on Azure, where even the owner of a database [may not create tables in it](https://learn.microsoft.com/en-us/azure/postgresql/security/security-access-control). Without it the backend starts again and again, and its log says `permission denied for schema public`.

Check it with the app's password. It shows `max_flow_racer` and `t`, for "true":

```bash
psql "host=max-flow-racer-db.postgres.database.azure.com user=max_flow_racer dbname=max_flow_racer sslmode=require" \
  -c "select current_user, has_schema_privilege('public', 'CREATE') as may_create_tables"
```

The backend creates its tables itself when it starts.

### Create the server

You log in to it with a key instead of a password. Choose a passphrase for the key, and save it in your password manager:

```bash
ssh-keygen -t ed25519 -f ~/.ssh/max-flow-racer -C max-flow-racer
```

Create the server. A hint about "Trusted Launch" is normal:

```bash
az vm create \
  --resource-group max-flow-racer --name max-flow-racer-server --location malaysiawest \
  --image Ubuntu2404 --size Standard_B2ats_v2 \
  --storage-sku StandardSSD_LRS --os-disk-size-gb 32 \
  --admin-username mfr --ssh-key-values ~/.ssh/max-flow-racer.pub \
  --public-ip-sku Standard --nsg-rule NONE --output table
```

`--nsg-rule NONE` keeps every port closed at first. Open the website for everyone, and SSH only for your own address (`MY_IP` from above):

```bash
az network nsg rule create --resource-group max-flow-racer --nsg-name max-flow-racer-serverNSG \
  --name website --priority 100 --access Allow --direction Inbound --protocol Tcp \
  --source-address-prefixes Internet --destination-port-ranges 80 443 --output none

az network nsg rule create --resource-group max-flow-racer --nsg-name max-flow-racer-serverNSG \
  --name ssh-from-me --priority 110 --access Allow --direction Inbound --protocol Tcp \
  --source-address-prefixes "$MY_IP" --destination-port-ranges 22 --output none
```

Let the server use the database:

```bash
SERVER_IP=$(az vm show --show-details --resource-group max-flow-racer --name max-flow-racer-server --query publicIps --output tsv); echo "$SERVER_IP"

az postgres flexible-server firewall-rule create --resource-group max-flow-racer --server-name max-flow-racer-db \
  --name website-server --start-ip-address "$SERVER_IP" --end-ip-address "$SERVER_IP" --output none
```

Give it a short name on your computer, and log in:

```bash
cat >> ~/.ssh/config << END

Host maxflow
  HostName $SERVER_IP
  User mfr
  IdentityFile ~/.ssh/max-flow-racer
END

ssh maxflow 'hostname; free -m; df -h /'
```

### Prepare the server

[`deploy/setup-server.sh`](../../deploy/setup-server.sh) installs Docker, adds 2 GB of swap space so that a busy moment doesn't end the backend, and says what happens at night: security updates at 3, and new versions of the site at 4:30. That is the time in Bangkok; change `timezone` in the script for another place.

```bash
scp deploy/setup-server.sh maxflow:
ssh maxflow 'sudo bash setup-server.sh'
```

When it asks for a restart, run `ssh maxflow 'sudo reboot'`, and wait a minute. Then this shows the swap space, and an empty list of containers:

```bash
ssh maxflow 'free -m; docker ps'
```

### Start the backend on it

**1. Build the images on your own computer,** never on the server, because 1 GB is too little for it. [Try them](#try-them-on-your-own-computer) before they go online:

```bash
docker compose --env-file .env.production -f deploy/docker-compose.yml build
```

**2. Copy everything to the server.** The images are about 206 MB:

```bash
docker save max-flow-racer-backend max-flow-racer-nginx | gzip | ssh maxflow docker load

ssh maxflow 'mkdir -p site/deploy && chmod 700 site'
scp deploy/docker-compose.yml maxflow:site/deploy/
scp .env.production maxflow:site/
```

**3. Start only the backend.** Log in with `ssh maxflow`, and type there:

```bash
cd ~/site
chmod 600 .env.production
docker compose --env-file .env.production -f deploy/docker-compose.yml up -d --no-build --wait backend
docker ps
```

It works when `docker ps` says `(healthy)`. If it says `starting` again and again, this shows the reason:

```bash
docker logs --tail 40 maxflow-backend-1
```

### When the admin password is lost

Make a new one as in step 6, and give it to the database. The website doesn't notice, because it has its own user:

```bash
read -rsp 'New database admin password: ' DB_ADMIN_PASSWORD; echo
az postgres flexible-server update --resource-group max-flow-racer --name max-flow-racer-db \
  --admin-password "$DB_ADMIN_PASSWORD" --output none
```

## 9. Connect the address

**1. Add this record** in Namecheap's **Advanced DNS**. Leave the records of GitHub Pages and of the emails alone:

| Type | Host | Value |
| --- | --- | --- |
| A | `maxflow` | the server's internet address |

**2. Wait until this prints that address:**

```bash
dig +short A maxflow.cellulab.me @dns1.registrar-servers.com
```

**3. Start nginx on the server,** only now, because it asks for its certificate at once, and Let's Encrypt then visits `maxflow.cellulab.me`:

```bash
cd ~/site
docker compose --env-file .env.production -f deploy/docker-compose.yml up -d --no-build
docker logs --tail 20 maxflow-nginx-1
```

**4. Check the site from your own computer.** The last line must be `Everything is ok.`

```bash
deploy/check-site.sh https://maxflow.cellulab.me
```

**5. Publish the Google app,** if you made one in step 4.

> [!WARNING]
> Never use `down --volumes` on the server. It deletes the certificate, and Let's Encrypt gives only a few a week for the same name.

## 10. Let new versions come by themselves

After every merge into `main`, [`release.yml`](../../.github/workflows/release.yml) builds the images and stores them on GitHub, and the server fetches them at night. It needs no password for that, and GitHub can't log in to the server.

**1. Merge a pull request into `main`,** and wait until **Actions -> Release** on GitHub is green. For your own site, first change the names and the contact address in `release.yml` and `deploy/update-site.sh`.

**2. Make the images public,** once, because GitHub starts them as private. On your GitHub profile, open **Packages**, and do this for both `max-flow-racer-backend` and `max-flow-racer-nginx`: **Package settings -> Change visibility -> Public**. They hold only what is in the public code anyway, and no secrets.

**3. Copy the script to the server,** and run the first update by hand:

```bash
scp deploy/update-site.sh maxflow:site/deploy/
ssh maxflow site/deploy/update-site.sh
```

The last line must say `Online: version ...`, with the commit of `main`. Then delete the images that you copied by hand, which nobody needs any more:

```bash
ssh maxflow docker image prune --force
```

**4. Look at the timer.** It must show 4:30. If the server was set up before the timer existed, run `setup-server.sh` once more ([how](#prepare-the-server)); that changes nothing else.

```bash
ssh maxflow systemctl list-timers update-site.timer
```

**5. Only you should be able to merge into `main`,** because every merge goes online. In GitHub's **Settings -> Rules**, let the rule for `main` ask for the checks `Backend tests and coverage` and `Frontend tests and coverage`.

## 11. Get an email when it is down

[UptimeRobot](https://uptimerobot.com) opens the site from outside every 5 minutes, for free. Make two monitors that send an email to your own address:

| Name | Type | Address | Alert when |
| --- | --- | --- | --- |
| MaxFlow start page | HTTP | `https://maxflow.cellulab.me/` | it doesn't answer |
| MaxFlow backend | **Keyword** | `https://maxflow.cellulab.me/api/login/methods` | the keyword `google` does **not** exist |

> [!IMPORTANT]
> The backend's monitor must be of the type **Keyword**. The type HTTP sends a `HEAD` request, which the backend answers with 401, so it would always say "down".

To test it, change the keyword to `banana`, wait for the email, and change it back.

What to do when an email arrives is on [the everyday page](../deploy.md#when-the-site-is-down).

## 12. Check before real hosts use it

- [ ] Register with a real email address: the confirmation email arrives, and its link opens the site.
- [ ] "Forgot password" sends a link that works.
- [ ] Log in with Google, if it is on.
- [ ] Play a whole game with a projector and phones, some of them on mobile data.
- [ ] Two phones on different networks count as two visitors (SEC-4a).
- [ ] Restart the server once: the site comes back without anybody doing something.
- [ ] Restore one of the database's backups, to know that it works.
- [ ] Azure's cost page shows $0 for the server and the database after two days.
