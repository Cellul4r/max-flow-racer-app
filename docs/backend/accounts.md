# Accounts and logging in

Hosts have an account, and players never do. This page is about registering, logging in, passwords, and confirming an email address (HOST-AUTH HA-1, HA-2 and HA-6). Google has [a page of its own](google-login.md).

On this page: [Registering](#registering) · [Logging in](#logging-in) · [Changing the password](#changing-the-password) · [Forgot password](#forgot-password) · [Confirming the email](#confirming-the-email) · [Host 1 in development](#host-1-in-development) · [Where it is in the code](#where-it-is-in-the-code) · [Try it](#try-it)

## Registering

`POST /api/accounts` registers a host. It does not log the person in. They get an email with a link to [confirm the address](#confirming-the-email).

```json
{ "email": "ann@school.com", "password": "blue-river7" }
```

| Answer | When |
| --- | --- |
| 201 with `{ "email": "ann@school.com" }` | Registered. The email is saved in lower case, and only an Argon2id hash of the password is saved. |
| 400 | The email, the password, or both are wrong. `errors` has one entry for each. A password has 8 to 128 characters with a number and a special character. |
| 409 | The email already has an account, in any letter case. |
| 503 | Too many passwords are being hashed at once. Trying again in a moment works. |

Each hash needs 19 MiB of memory, so at most 4 run at the same time, and the others wait up to 2 seconds.

## Logging in

Someone with an account logs in, and their browser keeps a login cookie. Their games belong to that login: [Who may call what](security.md#who-may-call-what) lists what needs one.

| Request | Answer |
| --- | --- |
| `POST /api/login` with the email and password | 200 with the email, when the login ends, and the cookie. 401 when they don't belong together, without saying which one is wrong. 503 as above. |
| `GET /api/accounts/me` | 200 with the same answer for whoever is logged in, or 401 |
| `GET /api/login/google` | Goes to Google and comes back logged in: see [Logging in with Google](google-login.md) |
| `GET /api/login/methods` | 200 with `{ "google": true }` when this server offers Google |
| `POST /api/login/extend` | 200 with the new end, or 401. Doing it again changes nothing. |
| `POST /api/logout` | 204. This browser's login ends, and logins on other devices go on. |

The cookie `__Host-mfr_login` holds the login's ID and a signature. Spring Session keeps the ID readable in the database (`spring_session`), but only a server that knows `LOGIN_COOKIE_SECRET` can make the signature. So an ID copied from the database can't be used.

### How long a login lasts

- **30 minutes without a request.** Every request of the browser starts them again, also one to a URL that needs no login. So does an open host page while its game goes on: see [The host's live connection](live-games.md#the-hosts-live-connection).
- **8 hours after the login**, however active the person is. They can extend this once, to 10 hours. Afterwards they log in again.

The answer has what a page needs to warn in time. `canExtend` is `false` once the login was extended. `hasPassword` is `false` for someone who came with Google and has never chosen a password:

```json
{ "email": "ann@school.com", "emailConfirmed": false, "hasPassword": true, "loginEndsAt": "2026-12-26T18:00:00Z", "canExtend": true, "serverTime": "2026-12-26T10:00:00Z" }
```

### The login secret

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

## Changing the password

`POST /api/accounts/me/password` changes the password of whoever is logged in:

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

Afterwards the owner gets an [email](emails.md) that says so, in case it wasn't them.

The new hash is saved and the logins are deleted in one transaction, so the old logins never go on after a change. That is why `AccountJpaRepository.endLogins` deletes Spring Session's rows itself: Spring Session's own delete always runs in a separate transaction.

One small gap is left. Someone who logs in with the old password at the very moment of the change can stay logged in, until that login ends or the password is changed again.

## Forgot password

Someone who forgot their password asks for a link, and chooses a new password with it. Nobody is logged in for this. Someone who came with Google and has no password gets their first one the same way.

| Request | Answer |
| --- | --- |
| `POST /api/forgot-password` with the email | Always 204, and equally fast, whether or not the email has an account. 400 when it can't be an email. |
| `POST /api/new-password` with the link's secret and a new password | 204: saved, every login of the account has ended, and the email is confirmed. They log in afterwards. 400 when the password breaks a rule; the link goes on working. 410 when the link doesn't work any more. |

The rules of a link:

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

## Host 1 in development

Older development databases have games that belong to host 1, from before accounts existed. To reach them, set `DEV_HOST_EMAIL` and `DEV_HOST_PASSWORD` in your `.env.dev` and restart the backend. Account 1 then has that email, already confirmed, and that password, and you log in at `/login` as usual.

Both settings are optional. With neither, nothing is created. With only one, the backend doesn't start.

## Where it is in the code

Everything is in the `account` module.

| What | Where |
| --- | --- |
| The rules for an email and a password | `Email` and `Password` in `domain` |
| How long a login lasts | `LoginLifetime`. `LoginTimeLimitFilter` checks it in front of every controller. |
| Starting and ending a browser's login | `LoginSession` |
| The cookie's name, flags and signature | `LoginCookieConfiguration` and `SignedCookieSerializer` |
| Hashing passwords, only a few at once | `Argon2PasswordHasher` and `LimitedPasswordHasher` |
| The rules of a link in an email | `LinkToken`, `LinkPurpose`, `NewEmailLink`, and `JpaEmailLinkAdapter` |
| Host 1 in development | `SeedDevHostUseCase` |

Never put a typed password in an error, a log, or a `toString()`.

## Try it

Use a backend from `scripts/dev-backend.sh`. The commands of the first three parts belong together: run them in one terminal, from top to bottom.

### Register, log in, log out

`cookies.txt` plays the browser that keeps the cookie:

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

### See a login end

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

### Change the password on two devices

`laptop.txt` and `phone.txt` play two devices:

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

### Confirm an email and choose a new password

The pages `/confirm-email`, `/forgot-password` and `/new-password` do the same as these commands. The emails arrive in [Mailpit](emails.md#read-them-in-development). `secret` reads the link from the newest one:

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
