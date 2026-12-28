# Security

Every URL of the backend asks for a login, except the ones that are listed as open. No other website can change something in a host's name, or read our answers (HOST-AUTH HA-3, WEB-SECURITY SEC-1 and SEC-2).

On this page: [Who may call what](#who-may-call-what) · [Another website can't press our buttons](#another-website-cant-press-our-buttons) · [Nor read our answers](#nor-read-our-answers) · [Try it](#try-it)

How often somebody may do something is on the page about [limits](limits.md).

## Who may call what

A URL needs a login unless `SecurityConfiguration` lists it as open. So a URL that somebody adds and forgets is closed, and one that doesn't exist answers 401 too.

| Open without a login | Why |
| --- | --- |
| `POST /api/accounts`, `/api/login`, `/api/logout` | Becoming someone who is logged in |
| `GET /api/login/methods`, `/api/login/google`, `/api/login/google/callback` | The same with Google. The last two are answered in front of the controllers, and only when Google is on. |
| `POST /api/forgot-password`, `/api/new-password`, `/api/confirm-email` | For links in emails: the secret in the link is the proof |
| `POST /api/problem-previews` | The playground is for everyone |
| `/api/join-codes/**`, `/api/seats/**` | Players have a seat cookie and never an account |
| `/api/live` | CONNECT decides who it is: see [live events](../api/live-events.md) |
| `/actuator/health`, and the API documentation where a profile switches it on | For whoever runs the server |

Without a login the answer is 401 with `{ "message": "Please log in first." }`, and no controller runs. Another host's game answers 404, as if it didn't exist.

**Adding an endpoint for hosts:** it is closed already. Its controller gets the host with `@AccountId long hostId`, which only the login can fill in. **Adding an open one:** list it in `SecurityConfiguration`, and in `SecurityIntegrationTest`, which goes through every URL of the backend.

**Every `GET` only reads.** Links on other websites may open one, so it must never change anything.

## Another website can't press our buttons

A browser adds our cookies to a request by itself, also when a page of another website sends it. So a "Win a prize" button elsewhere could end a host's game in their name. This is called CSRF.

`OtherWebsitesFilter` stops it: the browser says in `Sec-Fetch-Site` where a request comes from, and no website can change that.

| A request that changes something | Answer |
| --- | --- |
| `Sec-Fetch-Site` is `same-origin` (our page) or `none` (the person, without a website) | Goes on |
| `Sec-Fetch-Site` is anything else, also `same-site`: a subdomain or another port of our address | 403 |
| No `Sec-Fetch-Site`, but `Origin` (browsers from before 2023) | Goes on if it is the same address as `Host`, otherwise 403 |
| Neither, such as `curl` | Goes on: it is no browser, so it has nobody else's cookies |

It covers every URL, so a new endpoint needs nothing. Our pages need no token. A proxy in front of the backend must pass on the `Host` header, or older browsers get 403.

## Nor read our answers

A browser hides our answers from the pages of other websites, unless we allow it with the header `Access-Control-Allow-Origin` (CORS). We never do, because our pages and the API share one address: Vite passes `/api` on in development, and nginx does it on a real server.

**Never add `@CrossOrigin` or another CORS setting.** When the browser shows a "CORS error", the page called the API at another address: call `/api/...` without one, and leave `VITE_API_BASE_URL` empty. `SecurityIntegrationTest` asks every URL as another website, and fails when one allows it.

## Try it

Use a backend from `scripts/dev-backend.sh`.

### Who you are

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

### Another website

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

This one is only reading, so it answers, but without the header that would let another website see it:

```bash
curl -i -H 'Origin: https://evil.example' http://localhost:8080/api/login/methods   # 200, but no Access-Control-Allow-Origin
```
