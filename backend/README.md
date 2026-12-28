# MaxFlow Racer backend

## Prerequisites and commands

Use Java 21 and either Maven 3.8.7 or newer, or the Maven wrapper. The wrapper (`mvnw`, configured in `.mvn/wrapper/maven-wrapper.properties`) downloads the pinned Maven 3.10.0 on first use; from `backend/`, run `./mvnw verify` for the full build.

Run these commands from the repository root:

```bash
mvn -f backend/pom.xml test
mvn -f backend/pom.xml package
mvn -f backend/pom.xml spring-boot:run
```

The development backend normally listens at `http://localhost:8080`.

For local PostgreSQL development, start the database services with
`docker compose --env-file .env.dev up -d --wait`, which also starts a test inbox for [emails](#emails), then run:

```bash
./scripts/dev-backend.sh
```

The launcher activates the `dev` Spring profile and imports the root `.env.dev`
as a Java properties file. Copy `.env.dev.example` to `.env.dev` if needed and
keep its simple `KEY=value` format. The launcher resolves paths from its own
location, so it works regardless of the current directory. Additional Maven
arguments can be appended, such as `-Dspring-boot.run.arguments=--server.port=8081`.

- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- OpenAPI YAML: `http://localhost:8080/v3/api-docs.yaml`
- Swagger UI: `http://localhost:8080/swagger-ui.html`

These URLs are served only with the `dev` profile (used by `scripts/dev-backend.sh`) and the internal `openapi` export profile. `application.properties` turns `springdoc.api-docs.enabled` and `springdoc.swagger-ui.enabled` off by default, so any other profile, including a future production one, exposes no API docs unless it opts in.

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

## Registering an account

`POST /api/accounts` registers a host (FR-002, HOST-AUTH HA-1). It does not log the person in. They get an email with a link to [confirm the address](#confirming-the-email).

```json
{ "email": "ann@school.com", "password": "blue-river7" }
```

| Answer | When |
| --- | --- |
| 201 with `{ "email": "ann@school.com" }` | Registered. The email is saved in lower case, and only an Argon2id hash of the password is saved. |
| 400 | The email, the password, or both are wrong. `errors` has one entry for each. A password has 8 to 128 characters with a number and a special character. |
| 409 | The email already has an account, in any letter case. |
| 503 | Too many passwords are being hashed at once. Trying again in a moment works. |

Each hash needs 19 MiB of memory, so at most 4 run at the same time and the others wait up to 2 seconds (`LimitedPasswordHasher`, set in `AccountConfiguration`).

## Logging in

Someone with an account logs in, and their browser keeps a login cookie (HOST-AUTH HA-2). Their games belong to that login: [Who may call what](#who-may-call-what) lists what needs one.

| Request | Answer |
| --- | --- |
| `POST /api/login` with the email and password | 200 with the email, when the login ends, and the cookie. 401 when they don't belong together, without saying which one is wrong. 503 as above. |
| `GET /api/accounts/me` | 200 with the same answer for whoever is logged in, or 401 |
| `GET /api/login/google` | Goes to Google and comes back logged in: see [Logging in with Google](#logging-in-with-google) |
| `GET /api/login/methods` | 200 with `{ "google": true }` when this server offers Google |
| `POST /api/login/extend` | 200 with the new end, or 401. Doing it again changes nothing. |
| `POST /api/logout` | 204. This browser's login ends, and logins on other devices go on. |

The cookie `__Host-mfr_login` holds the login's ID and a signature. Spring Session keeps the ID readable in the database (`spring_session`), but only a server that knows `LOGIN_COOKIE_SECRET` can make the signature, so an ID copied from the database can't be used. Its name and flags are in `LoginCookieConfiguration`.

### How long a login lasts

- **30 minutes without a request.** Every request of the browser starts them again, also one to a URL that needs no login. So does an open host page while its game goes on: see [A host's live connection](#a-hosts-live-connection).
- **8 hours after the login**, however active the person is. They can extend this once, to 10 hours. Afterwards they log in again.

The rules are in `LoginLifetime`, and `LoginTimeLimitFilter` checks them in front of every controller. The answer has what a page needs to warn in time; `canExtend` is `false` once the login was extended. `hasPassword` is `false` for someone who came with Google and has never chosen one:

```json
{ "email": "ann@school.com", "emailConfirmed": false, "hasPassword": true, "loginEndsAt": "2026-12-26T18:00:00Z", "canExtend": true, "serverTime": "2026-12-26T10:00:00Z" }
```

### The secret

- **On a real server** set `LOGIN_COOKIE_SECRET` to at least 32 random characters. Without it the backend does not start. Changing it logs everyone out.
- **In development** you need nothing: the backend makes one up at each start, so a restart logs you out.
- Every developer and every server makes their own. Never commit it or send it in a chat.

Make a secret (64 random letters and digits; on Windows use Git Bash):

```bash
openssl rand -hex 32
```

To stay logged in when your development backend restarts, make one and save it in your own `.env.dev`, which Git ignores. Run this once from the repository root, then restart the backend:

```bash
printf '\nLOGIN_COOKIE_SECRET=%s\n' "$(openssl rand -hex 32)" >> .env.dev
```

### Try it

Register, log in, see who you are, and log out. `cookies.txt` plays the browser that keeps the cookie:

```bash
API=http://localhost:8080/api
JSON='Content-Type: application/json'
ME='{"email": "ann@school.com", "password": "blue-river7"}'

curl -i -H "$JSON" -d "$ME" $API/accounts                      # 201, registered (409 the second time)
curl -i -H "$JSON" -d "$ME" -c cookies.txt $API/login          # 200, look at Set-Cookie
curl -i -b cookies.txt $API/accounts/me                        # 200, ann@school.com
curl -i -b cookies.txt -c cookies.txt -X POST $API/logout      # 204, logged out
curl -i -b cookies.txt $API/accounts/me                        # 401, Please log in first.
rm cookies.txt
```

Nobody has to wait 8 hours to see a login end. Log in and extend the login, in the same terminal as above:

```bash
curl -i -H "$JSON" -d "$ME" -c cookies.txt $API/login          # 200, "canExtend":true
curl -i -b cookies.txt -X POST $API/login/extend               # 200, "canExtend":false, ends 2 hours later
```

This command pretends that 8 more hours have passed for every login in your development database. Run it from the repository root:

```bash
docker compose --env-file .env.dev exec postgres sh -c \
  'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "UPDATE spring_session SET creation_time = creation_time - 28800000"'
```

Then ask who is logged in. The extended login still answers 200. After running the command a second time it answers 401, and so does a login that wasn't extended after the first time:

```bash
curl -i -b cookies.txt $API/accounts/me
```

## Logging in with Google

A host can log in with their Google account instead of a password (HOST-AUTH HA-5). It is off until the server has [its settings](#turn-it-on); everything else works without them.

```text
Browser -- GET /api/login/google --> the backend --> Google's page, with a one-time number
Browser -- picks an account there --> back to /api/login/google/callback with a code
Backend -- swaps the code with Google for a signed note about the person, and checks it
        -- finds or makes the account --> starts a normal login --> /host/games
```

| Who comes from Google | What happens |
| --- | --- |
| Someone new | An account is made. Its email is confirmed and it has no password. |
| Someone who came with Google before | The same account, also when their email changed at Google |
| Someone whose email has a password account with a **confirmed** email | The same account. Both ways work from now on, and an [email](#emails) says so. |
| Someone whose email has a password account with an **unconfirmed** email | The same account and games. Its password is deleted, every other login and open link ends, and an email says so. |

**Why the password goes in the last case:** somebody else could have registered the address first, and would wait for its owner to use the site.

When it doesn't work, the browser goes to the login page with the reason:

| Address | When |
| --- | --- |
| `/login?google=cancelled` | They clicked Cancel at Google |
| `/login?google=use-password` | The email has an account that this Google login may not open |
| `/login?google=email-not-confirmed` | Google hasn't checked the person's email |
| `/login?google=failed` | Google is slow or down, or the attempt is older than 10 minutes, used up, or not from this browser |

Whoever was logged in before stays logged in then.

The rules, and where they are:

- **Google's number of the person decides, not the email** (`google_logins`). An email can change or go to somebody else. An account has at most one Google login.
- **Not every address is proof** (`GoogleIdentity`). Google runs Gmail and the addresses of schools that use Google Workspace. It checked any other address once, maybe years ago: enough for a new account, but not to open an existing one. This is [Google's own rule](https://developers.google.com/identity/gsi/web/guides/verify-google-id-token).
- **We ask only for the email**, and save only the email and the number: no name, no photo, and no key to ask Google for more.
- **The login is a normal one** (`LoginSession`), with the same cookie and the same limits. Spring Security does the trip to Google (`GoogleLoginConfiguration`), but it never decides who is logged in: Google's numbers look like our account IDs.
- **A person waits at most 10 seconds** when Google doesn't answer, and no database connection waits with them.

Someone without a password can choose one through [Forgot password](#forgot-password). Then both ways work, also after their school closes the Google account.

### Turn it on

It is free. Every developer makes their own client, and a real server gets one of its own. You do this once:

1. Open the [Google Cloud console](https://console.cloud.google.com/auth/clients), log in with any Google account, and make a new project, such as `max-flow-racer-dev`.
2. The page "Google Auth Platform" asks for details the first time. Click **Get started** and fill in an app name and your email. Choose **External** as the audience, and finish.
3. Open **Clients**, click **Create client**, and choose **Web application**.
4. Under **Authorized redirect URIs** click **Add URI** and paste this, letter for letter:

   ```text
   http://localhost:5173/api/login/google/callback
   ```

5. Click **Create**. Copy the client ID and the client secret now, because Google shows the secret only once.
6. Add both to your own `.env.dev`, which Git ignores:

   ```properties
   GOOGLE_CLIENT_ID=the ID, which ends with .apps.googleusercontent.com
   GOOGLE_CLIENT_SECRET=the secret
   ```

7. Restart the backend.

With only one of the two the backend doesn't start, and says which one is missing. The secret is like a password: never commit it or send it in a chat. Google says that changes to a client can take from 5 minutes to a few hours to work, and it deletes a client that nobody has used for 6 months.

### Try the Google login

The button is on `/login` and `/register` (WEB-12f). Start the backend with `scripts/dev-backend.sh`, the frontend with `npm --prefix frontend run dev`, and Mailpit as [below](#read-them-in-development).

1. Open `http://localhost:5173/api/login/methods`. It says `{"google":true}`, and `/login` shows **Log in with Google**.
2. Click **Log in with Google** (or open `http://localhost:5173/api/login/google`) and pick your account. You land on My games for that account.
3. Open `http://localhost:5173/api/accounts/me`. It shows your email, with `"emailConfirmed":true` and `"hasPassword":false`.
4. Click **Log out** in the host header (or call `/api/logout`) to return to `/login`.

5. To see an email, do it the other way round with another Gmail address: register it with a password first, as in [Try it](#try-it), and then log in with Google. The email at `http://localhost:8025` says that the password was removed, because the address wasn't confirmed yet.

It works only on `localhost`. Google doesn't accept an address like `192.168.1.5`, so it can't be tried on a phone with `dev:phone`.

### On a real server with Google

Make a client of its own, with `https://<your site>/api/login/google/callback` as the redirect URI. `SITE_URL` must be the same address, because the backend takes it from there and never from a request. Before the site is public, Google asks for a home page with links to a privacy policy and terms, on a domain of your own.

### When a Google login doesn't work

The log says what kind of problem it was. It never has an email, a code, or Google's answer:

| What you see | What to do |
| --- | --- |
| Google says `redirect_uri_mismatch` | The redirect URI at Google isn't exactly the one above. After a change, wait a little. |
| 401 `Please log in first.` at `/api/login/google` | It is off. At its start the backend logged `Logging in with Google is off`. |
| `Logging in with Google failed: invalid_token_response (..., Unauthorized)` | `GOOGLE_CLIENT_SECRET` is wrong |
| `Logging in with Google failed: ... SocketTimeoutException` | Google didn't answer in time |
| `Logging in with Google failed: invalid_id_token (..., JwtValidationException)` | The note isn't for this site or is too old. Is the server's clock right? |
| `/login?google=failed` and no log line | The attempt was too old or used already. Start again at `/api/login/google`. |

## Changing the password

`POST /api/accounts/me/password` changes the password of whoever is logged in (HOST-AUTH HA-2e):

```json
{ "currentPassword": "blue-river7", "newPassword": "green-lake8" }
```

| Answer | When |
| --- | --- |
| 200, the same as logging in | Changed. Every login of the account has ended, on every device, and this browser gets a new one with a new cookie. |
| 400 with a sentence under `currentPassword` | The current password is wrong |
| 400 with a sentence under `newPassword` | The new password breaks a rule, or it is the current one |
| 401 | Nobody is logged in |
| 503 | As when logging in |

Afterwards the owner gets an [email](#emails) that says so, in case it wasn't them.

The new hash is saved and the logins are deleted in one transaction, so the old logins never go on after a change. That is why `AccountJpaRepository.endLogins` deletes Spring Session's rows itself: Spring Session's own delete always runs in a separate transaction. One small gap is left: someone who logs in with the old password at the very moment of the change can stay logged in, until that login ends or the password is changed again.

Try it in the terminal where you ran the commands of [Logging in](#try-it). `laptop.txt` and `phone.txt` play two devices:

```bash
curl -i -H "$JSON" -d "$ME" -c laptop.txt $API/login           # 200
curl -i -H "$JSON" -d "$ME" -c phone.txt $API/login            # 200
curl -i -H "$JSON" -d '{"currentPassword": "blue-river7", "newPassword": "green-lake8"}' \
  -b laptop.txt -c laptop.txt $API/accounts/me/password        # 200, look at Set-Cookie
curl -i -b phone.txt $API/accounts/me                          # 401, the phone is logged out
curl -i -b laptop.txt $API/accounts/me                         # 200, the laptop is not
curl -i -H "$JSON" -d "$ME" $API/login                         # 401, the old password
```

Change it back, so you can run everything again:

```bash
curl -i -H "$JSON" -d '{"currentPassword": "green-lake8", "newPassword": "blue-river7"}' \
  -b laptop.txt $API/accounts/me/password                      # 200
rm laptop.txt phone.txt
```

## Emails

The backend writes an email and hands it to an email service, which delivers it (HOST-AUTH HA-6). It speaks SMTP, which every email service knows, so another service means other settings and no new code. There are five emails, all in `AccountEmails`:

| Email | When |
| --- | --- |
| Please confirm your email for MaxFlow Racer | After registering, when someone asks for a new link, and after correcting the address |
| Choose a new MaxFlow Racer password | When someone forgot their password |
| Your MaxFlow Racer password was changed | After every change |
| You can now log in to MaxFlow Racer with Google | When someone with a password logs in [with Google](#logging-in-with-google) for the first time |
| Your MaxFlow Racer password was removed | The same, but the account's email was never confirmed |

No page waits for an email. It is sent after everything is saved, by 2 background threads (`QueuedBackgroundWork`). At most 100 emails wait; more are dropped. Each one is tried 3 times. When the server stops normally, it sends the waiting ones first, for up to 20 seconds. After a crash they are gone, and people ask again.

### Read them in development

Mailpit is a test inbox in `docker-compose.yml`. It keeps every email of your development backend and never sends one on, so a test can't reach a stranger. Start it once from the repository root:

```bash
docker compose --env-file .env.dev up -d mailpit
```

Then open `http://localhost:8025`. Without Mailpit everything else still works, and the log says which kind of email was not sent.

### Send them to a real inbox

Add an email service to your own `.env.dev`, which Git ignores, and restart the backend. With Gmail, turn on 2-Step Verification and make an [app password](https://myaccount.google.com/apppasswords); your normal password doesn't work:

```properties
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=you@gmail.com
MAIL_PASSWORD=the app password, without spaces
MAIL_FROM=you@gmail.com
```

Now every email really goes out, so register only with addresses that are yours. Remove the lines to go back to Mailpit.

### On a real server

The backend does not start without these, and says which one is missing:

| Setting | What it is |
| --- | --- |
| `MAIL_HOST`, `MAIL_PORT` | The email service. The port is 587 when it isn't set. For Azure the host is `smtp.azurecomm.net`. |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | The login at that service. The password is a secret: never commit it. |
| `MAIL_FROM` | The sender. The service must allow it, so it is usually an address of your own domain. |
| `SITE_URL` | The address of the site, such as `https://example.com`. The links in the emails start with it, and Google sends people back to it. It never comes from a request, because a request could name any site. |

`MAIL_MOST_PER_HOUR` is optional, but set it to 10 with Azure's free domain: see [How often is too often](#how-often-is-too-often).

A service that can't encrypt the connection is refused. The health check stays `UP` while the service is down, because the rest of the site goes on working.

### When an email doesn't arrive

The log never has an address or a link, only the kind of email and the reason:

| Log line | What to do |
| --- | --- |
| `Not sent: confirmation email (MailSendException, ...)` | The service can't be reached. Is Mailpit running? Are `MAIL_HOST` and `MAIL_PORT` right? |
| `Not sent: confirmation email (MailAuthenticationException, ...)` | `MAIL_USERNAME` or `MAIL_PASSWORD` is wrong |
| `Too much background work, so this was not done: confirmation email` | 100 emails were waiting already |
| `Not sent: confirmation email (too many in the last hour)` | The whole site sent as many as it may: see [How often is too often](#how-often-is-too-often). Wait, or raise `MAIL_MOST_PER_HOUR` if the service allows more. |
| None of them | The service took it. Look in the spam folder. |

## Forgot password

Someone who forgot their password asks for a link, and chooses a new password with it. Nobody is logged in for this. Someone who came with Google and has no password gets their first one the same way.

| Request | Answer |
| --- | --- |
| `POST /api/forgot-password` with the email | Always 204, and equally fast, whether or not the email has an account. 400 when it can't be an email. |
| `POST /api/new-password` with the link's secret and a new password | 204: saved, every login of the account has ended, and the email is confirmed. They log in afterwards. 400 when the password breaks a rule; the link goes on working. 410 when the link doesn't work any more. |

The rules of a link (`LinkToken`, `NewEmailLink`, `JpaEmailLinkAdapter`):

- It works once and for 1 hour. A newer one replaces it, and changing the password ends it.
- An account gets at most 3 of them in an hour, so nobody can fill an inbox. After that the answer is still 204, but no email comes.
- The database has only a digest of the secret, so nobody can use a link from a copy of the database.
- The secret stands after a `#` in the link. Browsers never send that part to a server, so it is in no log.

## Confirming the email

After registering, a link comes by email. **Nothing is locked until it is clicked**: the host can make and host games at once, and no account is deleted. `emailConfirmed` in the login's answer lets the page show a reminder.

| Request | Answer |
| --- | --- |
| `POST /api/confirm-email` with the link's secret | 204, also the second time. 410 when the link doesn't work any more. Nobody has to be logged in, so the link works on a phone too. |
| `POST /api/accounts/me/confirmation-email` | 204: a new link is on its way. 409 when the email is confirmed already, 429 after 3 links in an hour. |
| `PUT /api/accounts/me/email` with the right `email` and the `currentPassword` | 200: a mistyped address is corrected, and a link goes to the new one. 400, 409 when the email has another account or the old one is confirmed already, 429 as above. |

The link works for 24 hours. A page must confirm only when the person clicks a button and not when it opens, because some school mail systems open every link by themselves.

### Try both

The pages come with WEB-12e, so these commands do what the pages will do. Start the backend with `scripts/dev-backend.sh` and Mailpit as [above](#read-them-in-development). `secret` reads the link from the newest email in Mailpit:

```bash
API=http://localhost:8080/api
JSON='Content-Type: application/json'
KIM='{"email": "kim@school.com", "password": "blue-river7"}'
secret() { sleep 1; curl -s http://localhost:8025/view/latest.txt | tr -d '\r' | sed -n 's/.*#//p'; }

curl -i -H "$JSON" -d "$KIM" $API/accounts                     # 201 (409 when kim is registered already)
CONFIRM=$(secret); echo "$CONFIRM"                             # the part after the # in the email
curl -i -H "$JSON" -d "$KIM" -c kim.txt $API/login             # 200, "emailConfirmed":false
curl -i -H "$JSON" -d "{\"token\": \"$CONFIRM\"}" $API/confirm-email    # 204
curl -i -b kim.txt $API/accounts/me                            # 200, "emailConfirmed":true

curl -i -H "$JSON" -d '{"email": "kim@school.com"}' $API/forgot-password      # 204, and an email comes
NEW=$(secret); echo "$NEW"
curl -i -H "$JSON" -d '{"email": "nobody@school.com"}' $API/forgot-password   # 204 too, but no email
curl -i -H "$JSON" -d "{\"token\": \"$NEW\", \"newPassword\": \"green-lake8\"}" $API/new-password   # 204
curl -i -H "$JSON" -d "{\"token\": \"$NEW\", \"newPassword\": \"red-hill99\"}" $API/new-password    # 410, it worked once
curl -i -b kim.txt $API/accounts/me                            # 401, every login has ended
curl -i -H "$JSON" -d '{"email": "kim@school.com", "password": "green-lake8"}' $API/login    # 200
rm kim.txt
```

Look at `http://localhost:8025`: the third email says that the password was changed.

To run everything again, or to correct a mistyped address, register another email:

```bash
LEO='{"email": "leo@scool.com", "password": "blue-river7"}'
curl -i -H "$JSON" -d "$LEO" $API/accounts                     # 201
curl -i -H "$JSON" -d "$LEO" -c leo.txt $API/login             # 200
curl -i -X PUT -H "$JSON" -d '{"email": "leo@school.com", "currentPassword": "blue-river7"}' \
  -b leo.txt $API/accounts/me/email                            # 200, and a link goes to leo@school.com
curl -i -X POST -b leo.txt $API/accounts/me/confirmation-email # 204, a newer link
curl -i -X POST -b leo.txt $API/accounts/me/confirmation-email # 429, that would be the fourth in an hour
rm leo.txt
```

## Who may call what

Every URL asks for a login unless `SecurityConfiguration` lists it as open (HOST-AUTH HA-3). So a URL that somebody adds and forgets is closed, and one that doesn't exist answers 401 too.

| Open without a login | Why |
| --- | --- |
| `POST /api/accounts`, `/api/login`, `/api/logout` | Becoming someone who is logged in |
| `GET /api/login/methods`, `/api/login/google`, `/api/login/google/callback` | The same with Google. The last two are answered in front of the controllers, and only when Google is on. |
| `POST /api/forgot-password`, `/api/new-password`, `/api/confirm-email` | For links in emails: the secret in the link is the proof |
| `POST /api/problem-previews` | The playground is for everyone |
| `/api/join-codes/**`, `/api/seats/**` | Players have a seat cookie and never an account |
| `/api/live` | CONNECT decides who it is: see [live events](../docs/api/live-events.md) |
| `/actuator/health`, and the API documentation where a profile switches it on | For whoever runs the server |

Without a login the answer is 401 with `{ "message": "Please log in first." }`, and no controller runs. Another host's game answers 404, as if it didn't exist.

**Adding an endpoint for hosts:** it is closed already. Its controller gets the host with `@AccountId long hostId`, which only the login can fill in. **Adding an open one:** list it in `SecurityConfiguration`, and in `SecurityIntegrationTest`, which goes through every URL of the backend.

**Every `GET` only reads.** Links on other websites may open one, so it must never change anything (see below).

### Another website can't press our buttons

A browser adds our cookies to a request by itself, also when a page of another website sends it. So a "Win a prize" button elsewhere could end a host's game in their name (CSRF). `OtherWebsitesFilter` stops that: the browser says in `Sec-Fetch-Site` where a request comes from, and no website can change that (SEC-1).

| A request that changes something | Answer |
| --- | --- |
| `Sec-Fetch-Site` is `same-origin` (our page) or `none` (the person, without a website) | Goes on |
| `Sec-Fetch-Site` is anything else, also `same-site`: a subdomain or another port of our address | 403 |
| No `Sec-Fetch-Site`, but `Origin` (browsers from before 2023) | Goes on if it is the same address as `Host`, otherwise 403 |
| Neither, such as `curl` | Goes on: it is no browser, so it has nobody else's cookies |

It covers every URL, so a new endpoint needs nothing. Our pages need no token. A proxy in front of the backend must pass on the `Host` header, or older browsers get 403.

Try it with a backend from `scripts/dev-backend.sh`:

```bash
API=http://localhost:8080/api
JSON='Content-Type: application/json'
ME='{"email": "ann@school.com", "password": "blue-river7"}'

curl -i -H "$JSON" -d "$ME" $API/accounts                      # 201 (409 when ann is registered already)
curl -i -H "$JSON" -d "$ME" -c cookies.txt $API/login          # 200
curl -i -b cookies.txt -X POST -H 'Sec-Fetch-Site: same-origin' $API/login/extend    # 200, our page
curl -i -b cookies.txt -X POST -H 'Sec-Fetch-Site: cross-site' $API/login/extend     # 403, another website
curl -i -b cookies.txt -X POST -H 'Origin: https://evil.example' $API/login/extend   # 403, an older browser
curl -i -b cookies.txt -H 'Sec-Fetch-Site: cross-site' $API/accounts/me              # 200, only reading
rm cookies.txt
```

### Nor read our answers

A browser hides our answers from the pages of other websites, unless we allow it with the header `Access-Control-Allow-Origin` (CORS). We never do, because our pages and the API share one address: Vite passes `/api` on in development, and nginx will do it in production (SEC-2).

**Never add `@CrossOrigin` or another CORS setting.** When the browser shows a "CORS error", the page called the API at another address: call `/api/...` without one, and leave `VITE_API_BASE_URL` empty. `SecurityIntegrationTest` asks every URL as another website, and fails when one allows it.

```bash
curl -i -H 'Origin: https://evil.example' http://localhost:8080/api/login/methods   # 200, but no Access-Control-Allow-Origin
```

### Host 1 in development

Host 1 games created before login pages existed stay reachable in local development (`dev` profile) by setting `DEV_HOST_EMAIL` and `DEV_HOST_PASSWORD` in `.env.dev`. On startup, `SeedDevHostUseCase` gives account `1` that confirmed email and Argon2id password hash so you can log in normally on `/login`. Both settings are optional; if neither is set, nothing is created, and if only one is set the dev server refuses to start.

The temporary `X-Owner-Id` header shortcut has been removed: every host request and host `/api/live` connection requires a real `__Host-mfr_login` login cookie.

### Try who you are

With a backend from `scripts/dev-backend.sh`:

```bash
API=http://localhost:8080/api
JSON='Content-Type: application/json'
ME='{"email": "ann@school.com", "password": "blue-river7"}'

curl -i $API/game-configurations                               # 401, Please log in first.
curl -i -H "$JSON" -d "$ME" $API/accounts                      # 201 (409 when ann is registered already)
curl -i -H "$JSON" -d "$ME" -c cookies.txt $API/login          # 200
curl -i -b cookies.txt $API/game-configurations                # 200, ann's games
curl -i $API/made-up                                           # 401, also a URL that doesn't exist
rm cookies.txt
```

## How often is too often

Some things can be done only so often, so that nobody can guess game PINs, use up our emails, or fill the database (WEB-SECURITY SEC-4). Think of a bucket of tokens: each try takes one, and the bucket fills up again slowly. When it is empty, the answer is 429 with a sentence and the header `Retry-After`, which says how many seconds to wait. Nobody is ever locked out: waiting always helps.

| What | Counted for | At once | Then |
| --- | --- | --- | --- |
| Wrong game PINs, while checking one or joining. Right ones are free. | address | 125 | 10 a minute |
| New seats in a lobby | address | 250 | 125 a minute |
| New networks, `POST /api/problem-previews` | address | 250 | 125 a minute |
| Opening live connections, `/api/live`. Only those that really opened count. | address | 500 | 500 a minute |
| `POST /api/accounts` and `/api/forgot-password` together. Typing mistakes (400) are free. | address | 30 | 30 an hour |
| `GET /api/login/google`. It answers with the page `/login?google=try-later` instead of 429. | address | 30 | 2 a minute |
| Moves, Undo, Redo, going to a step, Restart, final answers, and avatar changes together. Refused ones count too. | player | 60 | 3 a second |
| Launching games | host | 30 | 30 an hour |
| Saving games, new and changed ones together. Typing mistakes (400) and deleting are free. | host | 60 | 60 an hour |
| Confirmation emails | whole site | 25 | 25 an hour |
| New-password emails | whole site | 15 | 15 an hour |

**Who is counted?** (`CountedFor`)

- **An address** is an internet address. A whole school shares one, so the numbers fit 5 classes of 25 players that join at the same moment. An IPv6 network counts as one address, because it has billions of them.
- **A player** is known by the seat cookie. So one player who is too fast never slows down the others in the classroom.
- **A host** is known by the login, on every device and from every address.

Without a seat or a login nothing is counted, because the answer is 401 anyway. Anyone can make up seat cookies, so players, hosts and addresses are kept apart in the memory: a million made-up players can't push out the counter of someone who guesses game PINs.

**The emails** have a limit for the whole site, because the email service has one too. Over it, the email is not sent, the log says so, and "Forgot password?" still answers the same for everyone. An email that says "your password was changed" is always sent.

| Setting | What it is |
| --- | --- |
| `PLAYERS_PER_ADDRESS` | How many players may sit behind one address: 125 when it isn't set. The first four rows and the number of open live connections follow from it. Use 500 for a test with 500 players. |
| `MAIL_MOST_PER_HOUR` | How many emails the service lets us send in an hour: 100 when it isn't set, and at least 10. The last two rows follow from it. Azure allows 100 for a domain of your own, and [only 10 for its free one](https://learn.microsoft.com/en-us/azure/communication-services/concepts/service-limits). |
| `max-flow-racer.limits.enabled` | `false` switches this whole table off. Only the automatic tests do that, because they all come from one address. The two sections below are always on. |

**Adding a URL** that costs much, or that somebody could use to guess or to spam: give it a row in `config/limits/Limits`, and say there who is counted. The API description gets its 429 from there by itself.

> **Behind a proxy** such as nginx, every request comes from the proxy's address, so the whole world would be one visitor. Before the site goes online, the backend must learn the real address: the proxy replaces `X-Forwarded-For` with only the address that it saw itself, because everything else in that header can be made up (SEC-4a). Without a proxy the backend ignores the header.

### How large is too large

A request may have at most **64 KB**. A larger one gets 413, and one that doesn't say its size gets 411. Browsers always say it for what our pages send.

The server reads a request into its memory before it looks at who sent it. So without this limit a stranger could send a few huge ones, fill the memory, and end every game on this server. `TooLargeRequestsFilter` looks only at the size that the request says itself, and it stands in front of everything else, so nobody reads the content.

Our largest request, a move on a Hard network, has about 4 KB. The limit is only for what a browser **sends**: an answer of the server can be as large as it likes.

**Something needs more than 64 KB?** For example, uploading a picture. Then give only that URL a larger number in `TooLargeRequestsFilter`, and keep 64 KB for all others. The proxy in front of the backend has a limit too (nginx: `client_max_body_size`, 1 MB when it isn't set).

### How much on a live connection

A live connection stays open for hours, so it has limits of its own (`LiveConnectionLimits` and `LiveMessageLimit`):

| What | How much | Otherwise |
| --- | --- | --- |
| Open at the same time, for each address | 500, which is 4 for each player | The new one is closed with code 1013. The open ones stay. |
| Time to say who you are, with CONNECT | 10 seconds | Closed with code 1008 |
| Messages on one connection | 30 at once, then 1 a second | An ERROR message, and then it is closed |
| Size of one message | 8 KB | Closed |

A player needs one connection. When the Wi-Fi breaks down, the old one still counts for up to 30 seconds, until the server notices that nobody answers. Our pages send 3 or 4 messages at the start and then one every 10 seconds. A page that is refused tries again by itself.

### Try the limits

Use a backend from `scripts/dev-backend.sh`. Restarting it empties all counters.

```bash
API=http://localhost:8080/api
JSON='Content-Type: application/json'

# 130 wrong game PINs: 125 or 126 times 404, and then 429
for i in $(seq 130); do curl -s -o /dev/null -w '%{http_code}\n' $API/join-codes/999999; done | sort | uniq -c
curl -i $API/join-codes/999999                                      # 429, with the sentence and Retry-After
curl -i -H 'X-Forwarded-For: 203.0.113.99' $API/join-codes/999999   # 429 too: a made-up address doesn't help

# 32 forgotten passwords: 30 times 204, and then 429
for i in $(seq 32); do curl -s -o /dev/null -w '%{http_code}\n' -H "$JSON" -d '{"email": "nobody@school.com"}' $API/forgot-password; done | sort | uniq -c

# 100 KB: 413. And a request that doesn't say its size: 411
head -c 100000 /dev/zero | curl -i -H "$JSON" --data-binary @- $API/login
curl -i -H "$JSON" -H 'Transfer-Encoding: chunked' -d '{}' $API/login

# One player who plays 100 times at once: a bit more than 60 times 401, because nobody has this seat, and then 429
SEAT=$(printf 'a%.0s' $(seq 43))
for i in $(seq 100); do curl -s -o /dev/null -w '%{http_code}\n' -X POST -b "mfr_seat=$SEAT" -H "$JSON" -d '{"clientActionId": "7d2b9a52-5a3c-4c0e-9d0e-0c6f3b1f2a11", "expectedRevision": 0}' $API/seats/me/rounds/1/attempt/undo; done | sort | uniq -c
```

And a live connection that says nothing. Open the website, `http://localhost:5173`, and paste this into the browser's console (F12):

```js
const start = Date.now()
const live = new WebSocket(`ws://${location.host}/api/live`)
live.onclose = end => console.log(end.code, 'after', Math.round((Date.now() - start) / 1000), 'seconds')  // 1008 after 10 seconds
```

## A host's live connection

A request shows its login each time. The live connection of a host page (`/api/live`) shows it only once, when it opens, and then stays open for hours. So `HostLoginsJob` looks at every open host page every 10 seconds (HOST-AUTH HA-4):

- **The login has ended:** the page gets the message `Please log in first.` and its connection closes. It doesn't matter how the login ended: by logging out, by changing the password, or because its time was over. The game goes on under the rules for an absent host, so a host who logs in again in time continues it.
- **The page watches a game that hasn't finished:** this counts as activity, so a host who explains at the board for more than 30 minutes stays logged in. The login still ends after its 8 or 10 hours.

`max-flow-racer.host-logins.check-interval` sets how often it looks (`10s`). Keep it far below 30 minutes. `max-flow-racer.round-timer.enabled=false` switches it off together with the [round deadline job](#round-deadline-job).

A browser can be a host's and a player's at the same time, and it sends both cookies with every page. That is why each page says on CONNECT whose it is: see [live events](../docs/api/live-events.md#connecting).

### Try hosting with a real login

Start the backend with `scripts/dev-backend.sh` and the frontend with `npm --prefix frontend run dev`. Open `http://localhost:5173/host/games`, and paste this into the browser's console:

```js
const send = (path, body) => fetch('/api' + path, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }).then(answer => answer.status)
const ann = { email: 'ann@school.com', password: 'blue-river7' }
await send('/accounts', ann)   // 201, or 409 when ann is registered already
await send('/login', ann)      // 200
```

1. Reload the page. My games now shows ann's games and not host 1's.
2. Make a game and host it. Join it in another browser: the player appears at once.
3. In the host page's console, log out. The reload removed `send`, so this line is complete:

   ```js
   await fetch('/api/logout', { method: 'POST' }).then(answer => answer.status)   // 204
   ```

Within 10 seconds the host page loses its live connection. Without ann's login the page is host 1 again, who doesn't know ann's game, so it says that the game wasn't found. On a real server nobody would be logged in there. Asking for the password in that moment comes with the login pages (WEB-12b).

## Game configuration API

Hosts' reusable game configurations are served at `/api/game-configurations` (FR-007 to FR-017, FR-024). The owner is whoever is logged in, and without a login every request answers 401 (see [Who may call what](#who-may-call-what)).

| Operation | Request | Success | Errors |
| --- | --- | --- | --- |
| List the owner's configurations | `GET /api/game-configurations` | 200, array in creation order (`[]` when none) | |
| Get one | `GET /api/game-configurations/{id}` | 200 | 400, 404 |
| Create | `POST /api/game-configurations` with `GameConfigurationRequest` | 201 with `Location`, revision 0 | 400 |
| Update | `PUT /api/game-configurations/{id}` with `{ "expectedRevision": n, "configuration": GameConfigurationRequest }` | 200, revision n + 1 | 400, 404, 409 |
| Delete | `DELETE /api/game-configurations/{id}` | 204, no body | 400, 404 |

- **Ownership:** a configuration that is missing or belongs to another owner returns 404 in both cases, so ownership is not revealed. Responses never include the owner ID.
- **Problem selection:** each round's `problem` names its kind in `type`. `{ "type": "PREVIEW", "requestedSeed": "<signed 64-bit integer as a string>", "generatorVersion": "dag-v1" }` regenerates the previewed graph on the server and saves it. `{ "type": "EXISTING", "problemId": n }` keeps a problem that this configuration already uses, and is accepted only on update and only at the same difficulty. Regenerating one round (FR-024) is an update that keeps the other rounds as `EXISTING`. A missing or unknown `type` returns a field error such as `rounds[0].problem.type`.
- **Rule errors name their field:** a rule the host can break answers 400 with `errors[0]` naming the field and a sentence written for the host. It is the same sentence the game editor's form shows, so the frontend puts it under that input. On update the path starts with `configuration.`, like bean validation's paths. Mistakes only a program makes (rounds not numbered from 1, bad IDs, a negative revision) keep a developer `message` and no `errors`.

  | Rule | Field | Message |
  | --- | --- | --- |
  | Blank title (FR-008) | `title` | Enter a title. |
  | Title over 100 characters (FR-008) | `title` | Keep the title to 100 characters or fewer. |
  | Description over 500 characters (FR-008) | `description` | Keep the description to 500 characters or fewer. |
  | Not 1 to 3 rounds (FR-009) | `rounds` | A game has 1 to 3 rounds. |
  | Time limit outside 1 to 120 (FR-010) | `rounds[i].timeLimitMinutes` | Enter a whole number of minutes from 1 to 120. |
  | Penalties in Guided Mode (FR-013) | `penaltiesEnabled` | Penalties are only available in Challenge Mode. |
  | Another generator version, or an `EXISTING` problem that isn't allowed | `rounds[i].problem` | This round needs a new problem. Regenerate it. |

- **Optimistic concurrency:** `expectedRevision` must equal the stored revision. Otherwise the update returns 409 and changes nothing; reload, then retry. Delete takes no revision.
- **Deletion** removes the configuration and its rounds; generated problems are kept because they are immutable.
- **Timestamps** have microsecond precision, matching PostgreSQL `timestamptz`, so a create or update response reports the same `createdAt`/`updatedAt` as later reads.

`GameConfigurationControllerTest` covers HTTP behaviour with mocked use cases. `GameConfigurationApiIntegrationTest` runs the whole application against a disposable Postgres container through MockMvc: create and read back, update and a stale retry, another owner's requests, deletion, rejected creations that save nothing, and rule errors under their fields on create and update.

## Round deadline job

A live round ends in one of three ways (LIVE-SESSION LS-4f): the host's `POST /api/sessions/{sessionId}/rounds/{roundNumber}/end`, the last verified finish, or a scheduled deadline job (`RoundTimerJob`). The host's `POST /api/sessions/{id}/end` ends the whole game, and a running round with it (LS-8d). Each tick of the job does five things, in this order:

- It ends every round past its deadline as `TIME_UP`.
- It saves `ACTIVE` for rounds whose 5-second countdown is over.
- It tells players, once, that their host has been away for 2 minutes (`HOST_AWAY`, LS-7d).
- It closes games whose host has been away for 7 minutes and that have no running round (`GAME_CLOSED`). They finish with end reason `HOST_LEFT`, keep the rounds played, and free their PIN.
- It closes games in which no round has started for 8 hours, counted from the launch or the last round's end, even if their host is there (`GAME_CLOSED`, end reason `OPEN_TOO_LONG`, LS-8c). A running round is never cut short.

Three settings in `application.properties` control it:

| Property | Default | Meaning |
| --- | --- | --- |
| `max-flow-racer.round-timer.enabled` | `true` | Runs the job. The full-context tests (`support/PostgresContainerTest`) set it to `false` and call `CloseDueRoundsUseCase` themselves. |
| `max-flow-racer.round-timer.interval` | `1s` | Delay between the end of one tick and the start of the next. A slow tick is never overtaken. |
| `max-flow-racer.close-abandoned-games.enabled` | `true` | Tells players about away hosts and closes their games. A host is present only while their page listens to the game's host topic, so with this on, a game played only through Swagger closes 7 minutes after its launch, or when its running round ends. Set it to `false` for that; rounds still end on time. `hostAwaySince` and `closesAt` in the game views stay the same either way, but with `false` nothing closes the game at that time. The 8-hour limit applies either way. |

The `openapi` profile, which exports the API contract from the dev database, runs no job and doesn't mark hosts away at startup, so an export never changes your dev games.

The interval only sets how soon a round's results appear after its deadline. Players can never act late: every action is checked against the round's stored deadline, and a save into an ended round is refused.

The job keeps no timers in memory, because deadlines are database columns. The first tick after a restart therefore closes rounds that ran out while the server was down. Every replica may run the job: ending a round locks it, so a round never ends twice.

A deployment must keep at least one replica running, or nothing ends rounds on time. With the default interval, the job runs about 86,000 small indexed queries a day per replica. That is negligible for PostgreSQL, but it would keep awake a database tier that pauses when idle.

## Tests and coverage

Run `mvn -f backend/pom.xml test` from the repository root. Maven Surefire writes test results to `backend/target/surefire-reports/`, and JaCoCo generates coverage reports:

- [HTML coverage report](target/site/jacoco/index.html): open in a browser to inspect coverage by package, class, and source line.
- `backend/target/site/jacoco/jacoco.xml`: machine-readable coverage for tooling.

The report includes line and branch coverage for backend production code. Domain tests use plain JUnit without starting Spring. The application always runs with a database, so the full-context tests (`MaxFlowRacerApplicationTests`, `OpenApiContractTest`, `GameConfigurationApiIntegrationTest`) extend `support/PostgresContainerTest`, which starts a `postgres:18.6` Testcontainer and points the datasource at it, and a Mailpit that receives the emails (`support/TestInbox`). They need a running Docker-compatible daemon. Coverage measures executed code, so a high percentage does not establish that all behavior is correct. No minimum coverage threshold is enforced.

Migration tests use plain JUnit, Flyway, and JDBC with Boot-managed Testcontainers dependencies. They require a running Docker-compatible daemon and access to the `postgres:18.6` image. Each test migrates a unique schema inside a disposable container, without reading development database credentials or touching Compose volumes. Docker unavailability fails these tests rather than silently skipping them. Checks cover fresh and repeat migration, generated IDs, signed seed boundaries, constraints, scoped graph references, and cascade/restrict behavior. Adapter transaction rollback and concurrent-update guarantees remain untested until the adapter is implemented.

## Exporting the frontend contract

```bash
SPRING_CONFIG_IMPORT="file:$PWD/.env.dev[.properties]" mvn -B -f backend/pom.xml -Popenapi -DskipTests verify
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

The OpenAPI Spring profile configures temporary generation ports and development restart behavior, and connects to the dev Postgres using the credentials in `.env.dev`. Contract export therefore needs `.env.dev` and a running database (`docker compose --env-file .env.dev up -d`); startup runs Flyway migrations against it, as `scripts/dev-backend.sh` does. The frontend scripts import `.env.dev` automatically.

## Domain graph generation

The pure-Java domain supports versioned Easy, Medium, and Hard presets. Types are grouped under `problem.domain.graph`, `problem.domain.residual`, and `problem.domain.generation` (with its presets in `generation.settings` and the reference solution in `generation.reference`).

```java
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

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

## Game configuration domain

`gameconfiguration.domain` contains immutable `GameConfiguration` and `RoundConfiguration` records plus `GameMode` (`GUIDED` or `CHALLENGE`). A configuration requires 1-3 complete rounds with matching parent IDs, consecutive ordered round numbers, positive problem IDs, and custom positive whole-minute time limits. Penalties are allowed only in Challenge Mode. The round collection is defensively copied.

Configuration, owner, and problem IDs are positive `long` values; duration is a positive `int`. Title, difficulty, mode, timestamps, and nonnegative revision are validated; optional description text is preserved. These records represent saved snapshots with assigned IDs. The application supplies owner ID, revisions, and timestamps; the persistence adapter assigns new configuration/problem IDs and maps the saved data to these records.

Incomplete setup remains frontend form state until all problems are ready. These domain records do not implement persistence or add an HTTP endpoint.

## Game configuration application workflow

`gameconfiguration.application.GameConfigurationUseCase` provides `create`, `getById`, `getAllByOwnerId`, `updateById`, and `deleteById`. It is plain Java with constructor-injected `GameConfigurationRepository`, `GraphGenerator`, and `Clock`; Spring wiring, controllers, authentication, and a persistence adapter remain future work. A future presentation adapter must obtain the authenticated caller's owner ID rather than trust an owner ID from request content.

`GameConfigurationCommand` contains only editable metadata and an immutable list of nested `RoundInput` records. Each round selects either `PreviewProblem(requestedSeed, generatorVersion)` or `ExistingProblem(problemId)`. Commands never accept graph snapshots, reference answers, ownership, configuration IDs, timestamps, or revisions.

- Creation accepts preview selections only. All settings, ordered rounds, custom positive minute limits, and exact generator versions are validated before generation. The server reconstructs each preview with its difficulty and requested seed and submits the configuration data and generated problems without new IDs in one repository `create` call. The adapter assigns IDs during persistence and returns the saved `GameConfiguration`, which the use case returns directly. Revision starts at 0, and one clock reading supplies both timestamps.
- Reads use owner-filtered repository queries. Missing and unowned configurations raise the same `GameConfigurationNotFoundException`. Lists are immutable defensive copies in repository order and may be empty.
- Updates load the owned configuration and check the expected revision before generating any graphs. Existing selections may retain only problem IDs in the current configuration; changing difficulty requires previews for every round. Only new previews are reconstructed; the adapter assigns their problem IDs during persistence. ID, owner, and creation time are preserved. Each accepted update increments revision once, including unchanged-value updates; revision overflow is rejected. The update timestamp is the later of the clock reading and the previous update timestamp.
- An update submits the target configuration ID, expected revision, and complete replacement data in one `updateIfRevisionMatches` call. The repository returns an `Optional<GameConfiguration>` containing the saved snapshot, including newly assigned problem IDs. An empty result raises `GameConfigurationConflictException` without a fallback write or another read. Invalid commands and input IDs raise `InvalidGameConfigurationException`; unexpected generation and storage failures propagate unchanged.
- Deletion validates both input IDs, then submits one owner-scoped `deleteByIdAndOwnerId` call without a prior read (FR-015). A `false` result raises the same `GameConfigurationNotFoundException` for missing and unowned configurations. Deletion needs no expected revision, clock reading, or generation; storage failures propagate unchanged.

### Atomic repository contract

`gameconfiguration.application.port.GameConfigurationRepository` exposes no ID allocation methods. Its immutable `ConfigurationToSave` record carries metadata, revision, timestamps, and ordered `RoundToSave` records without a new configuration ID. Each round carries a sealed `ProblemToSave` variant: `NewProblem` contains the complete private `GeneratedProblem` without an ID, including graph, provenance, reference analysis, and any cancellation certificate; `RetainedProblem` carries an existing problem ID. This keeps each new problem associated with its round without temporary IDs or nullable IDs in saved domain records.

The future persistence adapter must implement each write in one transaction spanning every participating JPA repository:

- `create` assigns unique positive configuration/problem IDs during persistence, inserts configuration, rounds, and new problems together, and returns the saved domain snapshot. It never overwrites an existing configuration. Failed writes may consume generated IDs and leave gaps.
- `updateIfRevisionMatches` atomically checks configuration ID, owner ID, and expected revision before committing all configuration, round, and new problem changes. It assigns IDs only to new problems, preserves existing problem IDs and application-supplied metadata, and returns the saved domain snapshot on success or an empty result on mismatch.
- `deleteByIdAndOwnerId` deletes the configuration only when both its ID and owner ID match, removing its rounds with it, and returns whether a configuration was deleted. Problems referenced by those rounds are kept with their owner.
- A rejected update or failed write leaves all configuration, round, and new problem rows unchanged. Existing problem snapshots remain immutable.

There are no transaction annotations in the port or use case. The future JPA adapter will use persistence-generated IDs internally and return a mapped domain snapshot; JPA entities stay within the adapter. Plain JUnit tests with Mockito repository mocks and fixed clocks verify application orchestration, returned adapter-assigned IDs, owner filtering, deterministic reconstruction, revision conflicts, failure propagation, and single atomic write requests. These tests do not establish database rollback or concurrent transaction behavior; those guarantees require integration tests when the JPA adapter is implemented. There is no production in-memory storage implementation.

## Persistence design

Implemented table names use plural snake case: `graph_problems`, `graph_nodes`, `graph_edges`, `game_configurations`, and `round_configurations`. Foreign-key columns remain singular, such as `problem_id` and `configuration_id`; constraint and index names use their table's plural prefix.

Flyway now applies [V1](src/main/resources/db/migration/V1__create_graph_and_configuration_tables.sql) on normal database-backed startup. It creates five tables: `graph_problems`, `graph_nodes`, `graph_edges`, `game_configurations`, and `round_configurations`. The database generates positive problem/configuration IDs; graph-scoped node/edge keys and explicit ordering preserve the domain graph. Requested generation seeds use the full signed `BIGINT` range. Stored problem data includes owner, difficulty, generator version, and private reference maximum flow; diagnostic JSONB, reference traces, cancellation certificates, and `validated_at` are omitted. Existing Java interfaces remain unchanged; the future adapter must map their data to this stored subset.

The schema checks allowed difficulties/modes/roles, positive keys, ordering, capacities and minute limits, nonnegative revisions and reference flow, timestamp ordering, and Guided Mode penalties. SQL uses `btrim` guards for title and generator version, preserves entered text, and imposes no text length limits or title uniqueness. Configuration timestamps come from the application; problem creation time defaults to the current timestamp.

Node/edge order and directed connections are unique within a problem; opposite edges are allowed. Composite endpoint foreign keys prevent cross-problem links. A partial unique index permits at most one source and one sink per problem. Graph foreign keys restrict deletion; deleting a configuration cascades only its rounds. Round numbers are 1–3 and may select the same problem more than once. Owner IDs are positive without an identity foreign key until identity persistence exists.

There are no triggers. Complete consecutive rounds, exactly one source and sink, graph suitability, matching difficulty, immutable snapshots, and atomic configuration writes remain application/adapter responsibilities (FR-009, FR-010, FR-013, FR-016, FR-017, FR-024, FR-025). JPA entities, repositories, adapters, controllers, and authentication are outside this migration step; no application flow durably saves configurations yet.

The [entity-relationship design](../docs/architecture/entity-relationship-design.md) and [full DBML diagram](../docs/architecture/max-flow-racer.dbml) remain a broader proposal for identity, sessions, and attempt history. Their proposed names and fields are not the executable schema; V1 is authoritative for the five implemented tables.

## Source conventions

Use Java 21, four-space indentation, and standard Java naming in new backend files. Keep API DTOs separate from persistence concerns as endpoints are introduced. WebSocket event contracts, domain transitions, database schema, authentication, and CORS behavior are designed through their respective user stories.

See the [frontend README](../frontend/README.md) for client generation and testing, and the [requirements](../docs/requirements/non-functional-requirements.md) for correctness and deployment targets.
