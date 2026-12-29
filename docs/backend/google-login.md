# Logging in with Google

A host can log in with their Google account instead of a password (HOST-AUTH HA-5). It is off until the server has [its settings](#turn-it-on), and everything else works without them.

On this page: [How it works](#how-it-works) · [The rules](#the-rules) · [Turn it on](#turn-it-on) · [Try it](#try-it) · [On a real server](#on-a-real-server) · [When it doesn't work](#when-it-doesnt-work)

## How it works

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
| Someone whose email has a password account with a **confirmed** email | The same account. Both ways work from now on, and an [email](emails.md) says so. |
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

## The rules

- **Google's number of the person decides, not the email** (`google_logins`). An email can change or go to somebody else. An account has at most one Google login.
- **Not every address is proof** (`GoogleIdentity`). Google runs Gmail and the addresses of schools that use Google Workspace. It checked any other address once, maybe years ago: enough for a new account, but not to open an existing one. This is [Google's own rule](https://developers.google.com/identity/gsi/web/guides/verify-google-id-token).
- **We ask only for the email**, and save only the email and the number: no name, no photo, and no key to ask Google for more.
- **The login is a normal one** (`LoginSession`), with the same cookie and the same limits. Spring Security does the trip to Google (`GoogleLoginConfiguration`), but it never decides who is logged in: Google's numbers look like our account IDs.
- **A person waits at most 10 seconds** when Google doesn't answer, and no database connection waits with them.

Someone without a password can choose one through [Forgot password](accounts.md#forgot-password). Then both ways work, also after their school closes the Google account.

## Turn it on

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

## Try it

The button is on `/login` and `/register`. Start the backend with `scripts/dev-backend.sh`, the frontend with `npm --prefix frontend run dev`, and Mailpit as [described here](emails.md#read-them-in-development).

1. Open `http://localhost:5173/api/login/methods`. It says `{"google":true}`, and `/login` shows **Log in with Google**.
2. Click **Log in with Google** (or open `http://localhost:5173/api/login/google`) and pick your account. You land on My games for that account.
3. Open `http://localhost:5173/api/accounts/me`. It shows your email, with `"emailConfirmed":true` and `"hasPassword":false`.
4. Click **Log out** in the host header (or call `/api/logout`) to return to `/login`.
5. To see an email, do it the other way round with another Gmail address: register it with a password first, as in [Register, log in, log out](accounts.md#register-log-in-log-out), and then log in with Google. The email at `http://localhost:8025` says that the password was removed, because the address wasn't confirmed yet.

It works only on `localhost`. Google doesn't accept an address like `192.168.1.5`, so it can't be tried on a phone with `dev:phone`.

## On a real server

Make a client of its own, with `https://<your site>/api/login/google/callback` as the redirect URI. `SITE_URL` must be the same address, because the backend takes it from there and never from a request. Before the site is public, Google asks for a home page with links to a privacy policy and terms, on a domain of your own.

The steps are in the [first setup](../deploy/first-setup.md#4-google-login-optional).

## When it doesn't work

The log says what kind of problem it was. It never has an email, a code, or Google's answer:

| What you see | What to do |
| --- | --- |
| Google says `redirect_uri_mismatch` | The redirect URI at Google isn't exactly the one above. After a change, wait a little. |
| 401 `Please log in first.` at `/api/login/google` | It is off. At its start the backend logged `Logging in with Google is off`. |
| `Logging in with Google failed: invalid_token_response (..., Unauthorized)` | `GOOGLE_CLIENT_SECRET` is wrong |
| `Logging in with Google failed: ... SocketTimeoutException` | Google didn't answer in time |
| `Logging in with Google failed: invalid_id_token (..., JwtValidationException)` | The note isn't for this site or is too old. Is the server's clock right? |
| `/login?google=failed` and no log line | The attempt was too old or used already. Start again at `/api/login/google`. |
