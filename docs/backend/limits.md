# Limits

What one visitor may do, and how often, so that nobody can guess game PINs, use up our emails, fill the database, or stop the server (WEB-SECURITY SEC-4).

On this page: [How often is too often](#how-often-is-too-often) · [How large is too large](#how-large-is-too-large) · [How much on a live connection](#how-much-on-a-live-connection) · [Try the limits](#try-the-limits)

## How often is too often

Think of a bucket of tokens: each try takes one, and the bucket fills up again slowly. When it is empty, the answer is 429 with a sentence and the header `Retry-After`, which says how many seconds to wait. Nobody is ever locked out: waiting always helps.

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

### Who is counted

`CountedFor` in the code decides this:

- **An address** is an internet address. A whole school shares one, so the numbers fit 5 classes of 25 players that join at the same moment. An IPv6 network counts as one address, because it has billions of them.
- **A player** is known by the seat cookie. So one player who is too fast never slows down the others in the classroom.
- **A host** is known by the login, on every device and from every address.

Without a seat or a login nothing is counted, because the answer is 401 anyway. Anyone can make up seat cookies, so players, hosts and addresses are kept apart in the memory: a million made-up players can't push out the counter of someone who guesses game PINs.

**The emails** have a limit for the whole site, because the email service has one too. Over it, the email is not sent, the log says so, and "Forgot password?" still answers the same for everyone. An email that says "your password was changed" is always sent.

### Settings

| Setting | What it is |
| --- | --- |
| `PLAYERS_PER_ADDRESS` | How many players may sit behind one address: 125 when it isn't set. The first four rows and the number of open live connections follow from it. Use 500 for a test with 500 players. |
| `MAIL_MOST_PER_HOUR` | How many emails the service lets us send in an hour: 100 when it isn't set, and at least 10. The last two rows follow from it. Azure allows 100 for a domain of your own, and [only 10 for its free one](https://learn.microsoft.com/en-us/azure/communication-services/concepts/service-limits). |
| `max-flow-racer.limits.enabled` | `false` switches this whole table off. Only the automatic tests do that, because they all come from one address. The two sections after this one are always on. |

### Adding a URL

A URL that costs much, or that somebody could use to guess or to spam, gets a row in `config/limits/Limits`, which also says who is counted. The API description gets its 429 from there by itself.

### Behind a proxy

With a proxy such as nginx in front, every request comes from the proxy's address, so the whole world would be one visitor. Two things prevent that:

- The proxy replaces `X-Forwarded-For` with only the address that it saw itself, because everything else in that header can be made up.
- The backend reads that header only when `server.forward-headers-strategy` tells it to. Never set this on a server that visitors reach directly.

On our real server, nginx does it ([the two images](../deploy/first-setup.md#7-the-two-images)).

## How large is too large

A request may have at most **64 KB**. A larger one gets 413, and one that doesn't say its size gets 411. Browsers always say it for what our pages send.

The server reads a request into its memory before it looks at who sent it. So without this limit a stranger could send a few huge ones, fill the memory, and end every game on this server. `TooLargeRequestsFilter` looks only at the size that the request says itself, and it stands in front of everything else, so nobody reads the content.

Our largest request, a move on a Hard network, has about 4 KB. The limit is only for what a browser **sends**: an answer of the server can be as large as it likes.

**Something needs more than 64 KB?** For example, uploading a picture. Then give only that URL a larger number in `TooLargeRequestsFilter`, and keep 64 KB for all others. The proxy in front of the backend has a limit too (nginx: `client_max_body_size`, 1 MB when it isn't set).

## How much on a live connection

A live connection stays open for hours, so it has limits of its own (`LiveConnectionLimits` and `LiveMessageLimit`):

| What | How much | Otherwise |
| --- | --- | --- |
| Open at the same time, for each address | 500, which is 4 for each player | The new one is closed with code 1013. The open ones stay. |
| Time to say who you are, with CONNECT | 10 seconds | Closed with code 1008 |
| Messages on one connection | 30 at once, then 1 a second | An ERROR message, and then it is closed |
| Size of one message | 8 KB | Closed |

A player needs one connection. When the Wi-Fi breaks down, the old one still counts for up to 30 seconds, until the server notices that nobody answers. Our pages send 3 or 4 messages at the start and then one every 10 seconds. A page that is refused tries again by itself.

## Try the limits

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
