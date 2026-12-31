# Deploy runbook: ClearNews on Cloudflare

How to build, test, deploy, check and roll back the `clearnews` Worker. Architecture and decisions: [cloudflare-architecture.md](cloudflare-architecture.md). Task #400.

## Access

- Cloudflare account: OmSpark (`58ada9261161c4454f308218ac672f8c`), Workers Paid.
- Token: `~/.secrets/cloudflare/clearnews.env` (`CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`), chmod 600, scoped to the account and the `getclearnews.com` zone, plus Workers AI Read (Nov 1, 2026) for the brief replay. The scripts load it themselves. Never use the Mac's default wrangler login (it is ParkPro's).
- Worker secret `PHOTO_KEY` signs reader photo addresses (#423). To rotate: `openssl rand -base64 32 | tr -d '\n' | npx wrangler secret put PHOTO_KEY` (with the token loaded), then bump `VERSION` in `src/reader/cache.ts` and deploy, so stored articles get addresses signed with the new key.
- Worker secret `APNS_KEY` holds Apple's push key for the morning edition (#435): the contents of `~/.secrets/apple/AuthKey_Q239BJM294.p8` (key `Q239BJM294`, Production, topic `com.nikhilsi.ClearNews` only; Apple's download was one-time, so that file is the only copy). Set with `npx wrangler secret put APNS_KEY < ~/.secrets/apple/AuthKey_Q239BJM294.p8` (token loaded). The key id, team id and bundle id are plain vars in `wrangler.jsonc`. To rotate: make a new Production, topic-specific key in the developer account (Keys), put the new file in the secret, change `APNS_KEY_ID`, deploy, then revoke the old key. Without the secret the sender logs `apns not configured` as an error and sends nothing.
- Worker secret `FCM_SERVICE_ACCOUNT` (#426, set Dec 30, 2026): the whole JSON file of a Google service account that can only send messages (role "Firebase Cloud Messaging API Admin"), `~/.secrets/firebase/clearnews-sender.json` (account `clearnews-sender`, Firebase project `clearnews-963db`, owner nikhil@omspark.com). Set with `npx wrangler secret put FCM_SERVICE_ACCOUNT < ~/.secrets/firebase/clearnews-sender.json` (token loaded). The project id is inside it. To rotate: make a new key for the account in Google Cloud, set the secret again, then delete the old key. Without it the sender logs `fcm not configured` as an error when an Android phone is due, and sends nothing. iPhones are not affected.
- KV namespace `clearnews-cache`: `b1f53c4848ae4fff8cdc3807f8b8666b`.
- Live on https://getclearnews.com and www (custom domains) since Nov 1, 2026, 17:02 UTC. The workers.dev address is off.

## Everyday

All commands run from `worker/`.

| Step | Command | What it does |
|-|-|-|
| Test | `npm test` | The tests in the Workers runtime (Workers AI is mocked). Needs `web/out` (the deploy builds it; or `cd ../web && NEXT_PUBLIC_API_URL=/api/v1 npx next build`). |
| Deploy | `npm run deploy` | Builds the site, runs the tests and the typecheck, scans the site and the Worker bundle for `.env` files, key names and localhost URLs, then deploys. |
| Check | `npm run verify` | Read-only live checks on production; pass another base URL as the argument to check elsewhere. Fails when the feed is over 30 minutes old or a source has not succeeded in 24 hours. |
| Brief replay | `node scripts/replay-brief.mjs [runs] [relabel]` | Before changing a label or editor prompt: rebuilds Today from production's stored data with the real models and the code on disk, writing nothing. `relabel` first relabels every stored article and lists what changed. |
| Reader measurement | `node scripts/measure-reader.mjs run [per-source] [id,id]`, `report <run>`, `compare <older> <newer>` | Before and after a reader change (#436): the newest 5 articles of every enabled source through production's reader, paced under its rate limit, scored for text cut short, page junk, empty blocks, repeats and the photo shown twice, with a table per source. `run` compares with the previous run of the same shape. Read-only on production; runs are kept in `.fixtures/reader-runs/`. To try a change before deploying: `scripts/dev.sh start`, then `READER_BASE=http://localhost:8787 SAMPLE_FROM=<a production run> node scripts/measure-reader.mjs run` reads the same articles through the local Worker (pages come from this Mac, not Cloudflare). |
| Local site | `scripts/dev.sh start` / `stop` | A local Worker on :8787 serving a copy of production's `feed` (read-only on production; written to local KV only). Build the site first. Logs and PID in `.wrangler/dev/`. |
| Breaking news | Workers Logs, `msg` = `breaking story` | One line per story that crossed the bar: `decision` send or skip with `why`, outlets, age in minutes, headline, importance, and the phones it reached. The bar is the vars `BREAKING_MIN_OUTLETS` and `BREAKING_MIN_IMPORTANCE` in `wrangler.jsonc`; to test with a lower bar, `npx wrangler deploy --var BREAKING_MIN_OUTLETS:3 --var BREAKING_MIN_IMPORTANCE:3` (token loaded), then `npm run deploy` to restore it. |
| Morning edition | Workers Logs, `msg` = `morning edition` | One line per minute in which a device was due: sent, removed, retried, skipped (no fresh brief, no key) or stopped (time budget, a setup error from Apple), with each failure's status, reason and the token's first 8 characters. Logged as an error when nothing was sent and something failed. Devices sign up with `POST /api/v1/notifications` (#435). |
| Android alerts | Workers Logs, `msg` = `android morning edition` or `android breaking story` | The same fields as the iPhone's lines. A breaking story is logged only when an Android phone had it due; the `breaking story` line has every decision. `stopped` starting with `setup` means Google refused our key, project or message, or gave no login in time; no phone was deleted for it. `android device list filling up` appears from 8,000 of 10,000 phones. |
| What was sent | `node scripts/alerts-log.mjs` | The last 5 days of morning editions and breaking stories, iPhone and Android, from the server's logs. Read-only. |
| Android test alert | `node scripts/fcm-test.mjs send <installation id> [morning\|breaking] [address]` | Sends one alert to one phone straight from the Mac, with the server's own code and the service account file in `~/.secrets/firebase/`. `answers <installation id>` delivers nothing and prints what Google says to bad messages. Production is not involved. |
| Analytics check | `scripts/dev.sh start`, then `node scripts/count-walk.mjs` | Walks the local site like a reader on a phone and prints every count Google Analytics would get. Sends nothing. Fails when the counts are not the expected ones ([analytics.md](analytics.md)). |
| Feed status | `curl https://getclearnews.com/api/v1/status` | When the feed was built, and per source the last success, last status and article count. |
| Logs | Cloudflare dashboard, Workers & Pages, clearnews, Logs | One `cron run` line a minute when something was due: sources fetched with status, og lookups, articles dropped by the gate, and `state_age_ms`. |

Adding, removing or disabling a source: edit `src/sources.ts`, deploy. A category with no enabled source disappears from the apps' tabs.

## Gate before switchover

1. A day on the test address with the cron on. Compare per-source totals with the droplet: `node scripts/contract-diff.mjs sources`. Any source that works on the droplet and fails here goes to Nikhil.
2. Contract diff: `node scripts/contract-diff.mjs` (exit 0 means no unexpected difference).
3. Decoder sweep, built from the iOS app's own model files:
   ```
   APP=../ios/ClearNews/ClearNews/ClearNews
   swiftc -O $APP/Models/Article.swift $APP/Models/Category.swift $APP/Models/ReaderContent.swift scripts/sweep/main.swift -o .fixtures/sweep
   .fixtures/sweep https://clearnews.nikhil-58a.workers.dev
   ```
4. Parity with the Python backend on recorded feeds: done once before the switchover (identical except three listed fixes). The harness and `backend/` were removed with the droplet on Nov 1, 2026; they are in git history before commit `bb1d237`.
5. The iOS app in the Xcode simulator with `Constants.baseURL` pointed at the test address (local change, never committed).
6. Finance feeds approved by Nikhil and enabled in `src/sources.ts`.
7. `npm run verify` passes.

## Switchover

1. Zone settings, before the attach: Security Level essentially off, Browser Integrity Check off, Always Use HTTPS on, Email Obfuscation off, minimum TLS 1.2 (spec section 7). Bot Fight Mode stays off (the token cannot change it; check in the dashboard).
2. `node scripts/cutover.mjs export` saves every record.
3. `node scripts/cutover.mjs attach www.getclearnews.com getclearnews.com`.
4. `node scripts/cutover.mjs check .fixtures/zone-<stamp>.json` (mail records unchanged), `node scripts/verify.mjs https://getclearnews.com`, the sweep and one simulator run against production. Then Nikhil tests the App Store build on his iPhone.
5. Add both hostnames to `wrangler.jsonc` as routes with `custom_domain: true`, set `workers_dev` to false, deploy. From then on a deploy keeps the hostnames.
6. After 24 hours, Security Events for any action on `/api/*`.

`node scripts/cutover.mjs rehearse` runs attach, a request, detach and a mail check on `cutover-test.getclearnews.com`, then deletes it.

## Rollback

- **Bad code:** `npx wrangler rollback` (or pick an earlier version under Workers & Pages, clearnews, Deployments). KV needs nothing: a version that cannot read the stored `state` does a full run and rebuilds it within a minute.
- **Back to the droplet:** no longer possible; Nikhil deleted the droplet and the DigitalOcean project on Nov 1, 2026. The steps were: remove the routes from `wrangler.jsonc` first (or the next deploy takes the hostnames back), then `node scripts/cutover.mjs detach getclearnews.com www.getclearnews.com`. That detaches the custom domains (removing the records Cloudflare made, including the `AAAA 100::`) and recreates the A records to 64.227.96.170, DNS only, TTL 300. The droplet's certificate is valid to Jan 7, 2027.

## Switchover record (Nov 1, 2026)

- Gate: contract diff 0 unexpected differences in 30 calls; Swift sweep 3,040 articles in 13 categories, 0 failures; parity with Python identical except three listed fixes; verify 69 of 70 on workers.dev (KING 5 not parsing yet).
- Zone settings set before the attach: Security Level essentially off, Browser Integrity Check off, Always Use HTTPS on, Email Obfuscation off, minimum TLS 1.2 (were medium, on, off, on, 1.0). Bot Fight Mode was already off.
- 17:02 UTC: zone exported, then `attach`: www 628 ms, apex 440 ms. Cloudflare created proxied `AAAA 100::` for both. The six mail records were unchanged (`check`).
- Production verify: 71 of 72 (KING 5 again). Sweep on getclearnews.com: 3,040 articles, 0 failures. Routes added to `wrangler.jsonc`, workers.dev turned off, redeployed.
- The droplet keeps running untouched as the rollback until Nikhil deletes it.
