# Emails

The backend writes an email and hands it to an email service, which delivers it (HOST-AUTH HA-6). It speaks SMTP, which every email service knows, so another service means other settings and no new code. There are five emails, and their words are all in `AccountEmails`.

On this page: [When an email is sent](#when-an-email-is-sent) · [Read them in development](#read-them-in-development) · [Send them to a real inbox](#send-them-to-a-real-inbox) · [On a real server](#on-a-real-server) · [When an email doesn't arrive](#when-an-email-doesnt-arrive)

## When an email is sent

| Email | When |
| --- | --- |
| Please confirm your email for MaxFlow Racer | After registering, when someone asks for a new link, and after correcting the address |
| Choose a new MaxFlow Racer password | When someone forgot their password |
| Your MaxFlow Racer password was changed | After every change |
| You can now log in to MaxFlow Racer with Google | When someone with a password logs in [with Google](google-login.md) for the first time |
| Your MaxFlow Racer password was removed | The same, but the account's email was never confirmed |

No page waits for an email. It is sent after everything is saved, by 2 background threads (`QueuedBackgroundWork`):

- At most 100 emails wait, and more are dropped.
- Each one is tried 3 times.
- When the server stops normally, it sends the waiting ones first, for up to 20 seconds. After a crash they are gone, and people ask again.

What the links in them do is explained in [Forgot password](accounts.md#forgot-password) and [Confirming the email](accounts.md#confirming-the-email).

## Read them in development

Mailpit is a test inbox in `docker-compose.yml`. It keeps every email of your development backend and never sends one on, so a test can't reach a stranger. Start it once from the repository root:

```bash
docker compose --env-file .env.dev up -d mailpit
```

Then open `http://localhost:8025`. Without Mailpit everything else still works, and the log says which kind of email was not sent.

## Send them to a real inbox

Add an email service to your own `.env.dev`, which Git ignores, and restart the backend. With Gmail, turn on 2-Step Verification and make an [app password](https://myaccount.google.com/apppasswords); your normal password doesn't work:

```properties
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=you@gmail.com
MAIL_PASSWORD=the app password, without spaces
MAIL_FROM=you@gmail.com
```

Now every email really goes out, so register only with addresses that are yours. Remove the lines to go back to Mailpit.

## On a real server

The backend does not start without these, and says which one is missing:

| Setting | What it is |
| --- | --- |
| `MAIL_HOST`, `MAIL_PORT` | The email service. The port is 587 when it isn't set. For Azure the host is `smtp.azurecomm.net`. |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | The login at that service. The password is a secret: never commit it. |
| `MAIL_FROM` | The sender. The service must allow it, so it is usually an address of your own domain. |
| `SITE_URL` | The address of the site, such as `https://example.com`. The links in the emails start with it, and Google sends people back to it. It never comes from a request, because a request could name any site. |

`MAIL_MOST_PER_HOUR` is optional, but set it to 10 with Azure's free domain: see [How often is too often](limits.md#how-often-is-too-often).

A service that can't encrypt the connection is refused. The health check stays `UP` while the service is down, because the rest of the site goes on working.

## When an email doesn't arrive

The log never has an address or a link, only the kind of email and the reason:

| Log line | What to do |
| --- | --- |
| `Not sent: confirmation email (MailSendException, ...)` | The service can't be reached. Is Mailpit running? Are `MAIL_HOST` and `MAIL_PORT` right? |
| `Not sent: confirmation email (MailAuthenticationException, ...)` | `MAIL_USERNAME` or `MAIL_PASSWORD` is wrong |
| `Too much background work, so this was not done: confirmation email` | 100 emails were waiting already |
| `Not sent: confirmation email (too many in the last hour)` | The whole site sent as many as it may: see [How often is too often](limits.md#how-often-is-too-often). Wait, or raise `MAIL_MOST_PER_HOUR` if the service allows more. |
| None of them | The service took it. Look in the spam folder. |
