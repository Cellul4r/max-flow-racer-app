# Costs and limits

What the site costs, how many players it can take, and how that was measured. The setup itself is in [First setup](first-setup.md).

## What it costs

In US dollars a month, always on, in Malaysia West:

| Part | With the free offers for students | Without them |
| --- | --- | --- |
| Server `B2ats_v2` (2 CPUs, 1 GB) | $0 | $7.81 |
| Its fixed internet address | $3.65 | $3.65 |
| Its disk (Standard SSD, 32 GB) | $2.40 | $2.40 |
| Database `B1ms` with 32 GB | $0 | $21.05 |
| **Total** | **about $6** | **about $35** |

- **The first year** is about $73, which the $100 of student credit covers.
- **The free offers** last 12 months. Each of the two gives 750 hours a month, enough to be always on.
- **After that,** move to a server with 2 GB for about $12 a month, such as DigitalOcean's in Singapore, which has room for the database too.
- **The domain** is free for the first year with the GitHub Student Developer Pack. **Brevo and Google login** are free.

These are [Azure's list prices](https://azure.microsoft.com/en-us/pricing/calculator/) of 2026-12-28.

> [!WARNING]
> Azure's price list doesn't show the free offers. Look at the cost page two days after you create the server and the database: both must show $0.

### Why one small server

Azure Container Apps was the first idea, but always on it costs about $75 a month (NFR-034, [architecture](../architecture/system-architecture.md)). Any Linux server with Docker can run the two images, so moving to another company changes a DNS record and the place of the database, but no code. Whether Terraform creates all of it, as NFR-041 asks, is still open.

## What was measured

All of this was measured on a developer's computer on 2026-12-28. The server on Azure has not been measured with many players, and its CPU is probably slower.

**Plan for about 100 players at the same moment.** The backend had 600 MB and 2 CPU threads, and the database ran apart. The simulated players made a move every 2 to 4 seconds, much faster than people, and nobody lost their live connection:

| Test | Rounds finished | Half of the moves | 95% of the moves | Most memory |
| --- | --- | --- | --- | --- |
| 100 players | 200 of 200 | 0.03 s | under 0.13 s | 536 MB |
| 200 players | 400 of 400 | 0.06 s | under 0.36 s | 550 MB |
| 100 players on 0.4 CPU | 200 of 200 | 0.5 s | under 4.8 s | 521 MB |

The last row is what happens when the server has used up its saved CPU power: `B2ats_v2` may use 0.4 CPU all the time, and saves up what it doesn't use for busy moments.

**The two images together**, as in [step 7 of the setup](first-setup.md#try-them-on-your-own-computer):

| Test | Result |
| --- | --- |
| A whole 2-round game in Chromium and Firefox | works, and the browser blocked nothing |
| 135 wrong game PINs, each with another made-up address | stopped after 125, and a second visitor was not |
| The backend crashes in the middle of a round | it starts again by itself, both pages were connected again after 15 seconds, and the player was back in the same round |
| A certificate that lives only 90 seconds | renewed twice by itself, long before its end |
| Memory after two games | backend 431 MB of its 600 MB, nginx 32 MB |
