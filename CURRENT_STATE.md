# Current State

**Last Updated**: December 31, 2026

## Status: Live on Cloudflare at getclearnews.com | iOS v2.2 on the App Store | Android v2.2.0 on Google Play | 51 sources across 15 categories

### Move to Cloudflare (Nov 1, 2026, task #400)

The site and API moved off the DigitalOcean droplet onto one Cloudflare Worker, `clearnews`, on the OmSpark account. The switchover ran at 17:02 UTC; the droplet and its DigitalOcean project were deleted the same day. The apps needed no change: the hostname, paths and JSON are the same, checked by a decoder sweep built from the iOS app's own model files (3,065 articles, 0 failures) and a contract diff against the droplet (0 unexpected differences). Architecture: [docs/cloudflare-architecture.md](docs/cloudflare-architecture.md). Commands: [docs/deploy-runbook.md](docs/deploy-runbook.md).

Decisions made with the move (Nikhil): Google Analytics removed (it never worked: the CSP blocked it); a Cron Trigger refreshes feeds (the old no-cron rule is gone); FMP dropped (its subscription had lapsed) and Finance refilled with RSS; TypeScript rewrite in one Worker; DKIM and DMARC for the getclearnews.com mail domain.

## What's Built

### Worker (`worker/`, TypeScript on Cloudflare Workers)
- **One Worker** serves the static site, the API on `/api/v1/*` and `/health`, and the feed refresh. `run_worker_first`, so security headers and the www redirect live in code.
- **Feed refresh**: a Cron Trigger every minute calls a Durable Object (`Refresher`) pinned to Western North America (runs report SEA), so publishers always see requests from one US region. Each run refetches sources whose last check is 15 minutes old (conditional GETs, 10 s timeout, 5 MB cap), looks up missing og:images through a pool of six with carry-over by URL, passes every article through an output gate (dates exactly `YYYY-MM-DDTHH:MM:SSZ`, well-formed strings, required fields), and writes the merged lists to Workers KV. A failed source keeps its last good articles for up to 24 hours and is retried after 5 minutes.
- **Today and the AI step** (#414, 3.3.0): each cron run labels new articles with Gemma 4 26B on Workers AI (kind, topics, importance), embeds recent ones with bge-m3, and once an hour picks the Today brief (about 10 stories: a score makes a shortlist of 40, one editor call orders them). Deals, betting, quizzes, listicles and celebrity items are dropped everywhere; each tab shows one card per story; AI, Physical AI and Space also take matching stories from other sources. If Workers AI fails, Today keeps its brief for up to 6 hours, then shows the full list. About 1,200 Neurons a day, inside the free 10,000. Details: `docs/cloudflare-architecture.md` section 4.
- **API**: the same paths, parameters, JSON field names, key order, 422 bodies and Cache-Control the apps rely on. The first tab (`all`) is named Today; `latest` holds the full list; a search with no tab covers Latest. Articles carry two extra fields for the web, `topics` and `coverage`, after the apps' fields; the apps ignore unknown keys. Requests only read KV (a couple of milliseconds). `GET /api/v1/status` shows when the feed was built and, per source, the last success, status and data center.
- **Pipeline**: a line-by-line port of the Python normalization, non-Latin filter, dedup and two-tier sort. On 43 recorded feeds it matched the Python output exactly except three fixes (a UTF-8 feed labeled ISO-8859-1, NDTV photo captions taken as summaries, summaries lost near a bare "&").
- **Reader** (#423, 3.5.0): Defuddle with Mozilla Readability as the fallback, on linkedom; sanitize-html with the old nh3 allowlist; a cleanup pass for page furniture, repeated photos and captions, bylines and empty blocks; results kept in KV for 6 hours and Today's stories read ahead after each brief; video pages answer reason `video`; photos served resized from `getclearnews.com/img` with signed addresses (3.5.1). Cleanup from the Nov 5 measurement (#453, 3.6.2 and 3.6.3): the lead photo shown once (NPR, The Verge), video fallback text and short junk lines removed, repeated lines removed while the story text stays, lazy-loaded photos filled in (DW). SSRF checks on every redirect hop (DNS over HTTPS, private and special ranges blocked), 3 MB cap, rate limited.
- **Morning edition** (#435, 3.7.0): iPhones sign up with `POST /api/v1/notifications` (new, additive). Each minute, next to the feed refresh, the server pushes Today's count and top story to the phones whose own local time has reached their chosen time, straight to Apple's push service (secret `APNS_KEY`). The device list is a table in the `Refresher`'s SQLite storage. Design: [docs/435-notifications-design.md](docs/435-notifications-design.md).
- **Breaking news** (#487, 3.8.0): when a story reaches 5 outlets within 6 hours and one of its articles is labeled news with importance 4 or 5, phones with breaking news on get one alert (once per story, one a day, never 10 PM to 7 AM on the phone's clock). The bar is the vars `BREAKING_MIN_OUTLETS` and `BREAKING_MIN_IMPORTANCE`; every story over it is logged (`breaking story`).
- **Rate limits**: 100 requests per 10 s per IP on the API, 20 per minute on the reader, 10 per minute on sign-ups (Rate Limiting binding).
- **Android alerts** (#426, 3.9.0): the same morning edition and breaking news for Android phones, through Firebase (secret `FCM_SERVICE_ACCOUNT`), with their own tables and log lines. Rules: [docs/android-spec.md](docs/android-spec.md) section 11.2.
- **Tests**: 217 in the Workers runtime (Workers AI is mocked) (`npm test`), plus `verify.mjs` (live checks), `replay-brief.mjs` (Today rebuilt from production data with the real models, before a prompt change), `measure-reader.mjs` (the reader measured on production, before and after a change, #436), `contract-diff.mjs`, the Swift decoder sweep and `cutover.mjs` (switchover and rollback, rehearsed).

### Web Frontend (`web/`, Next.js 16.5.3 static export)
- Static files only (`output: 'export'`), served by the Worker. No Next server runs.
- **Today page** (#414 step 3, 3.4.0): the hourly brief as numbered rows with a finish line, "Covered by N outlets" lists, Fox and NPR marks on US politics stories, "New" marks since your last visit, and topic sections you pick (kept in the browser). Without a brief the first tab shows the full list with a note.
- Every other tab: card grid with infinite scroll (cards carry the same marks and outlet lists), category tabs (one scrolling row on phones), debounced search, reader modal with DOMPurify (links open in a new tab, long links wrap, a message per failure reason), dark mode, `/article?url=` for shared links, `/about`.
- Google Analytics counts six things since Dec 31, 2026 (#805): [docs/analytics.md](docs/analytics.md). The API base is `/api/v1` on the same origin.
- `/privacy` and `/support` are static pages in `web/public/` (opened from both apps).

### iOS App (SwiftUI): v2.2 on the App Store
- 2.2 (build 7) has been live since Dec 30, 2026, 9:23 PM PT, released by Apple on approval. It adds topic sections, new-story marks and three loading fixes. See CHANGELOG.
- 2.1 (build 6, #425) went live on Nov 10, 2026, 9:21 AM PT. Build 3 (Nov 5) brought the Today screen with "Covered by N outlets" and the Fox and NPR marks, the reader display fixes and the About text; builds 4 to 6 (Nov 9) added the morning edition (a Settings switch and time, a one-time offer at the end of Today, a tap that opens the story; #435) and breaking news (#487). Checked with the decoder sweep and a simulator run against production, then on TestFlight by Nikhil and Urmila (Family Testers; uploads with `ios/scripts/testflight-upload.sh`). Store text and screenshots: `appstore/`. Full feature list in [ios/README.md](ios/README.md).
- Phones still on 2.0 (user agent `ClearNews/2`) keep working against the same API.

### Android App (Kotlin + Jetpack Compose): v2.2.0 on Google Play
- Live on [Google Play](https://play.google.com/store/apps/details?id=com.omspark.clearnews) since Dec 30, 2026, 8:07 PM PT, in every country. It is the first public release.
- Built up from the March 2026 code (1.0.0), step by step: [docs/android-spec.md](docs/android-spec.md). An old signed APK sits on GitHub Releases. It was never publicized and isn't a channel.
- It has the same features as iPhone 2.2. Alerts come through Firebase and work with the live server (Dec 30, 2026). Google Analytics counts use, its automatic counts only, nothing in Europe.
- 106 UI tests pass, 56 on Android 17 and 50 on Android 8 (Dec 30). They run with a stand-in for Firebase. The real alerts were checked by hand on both.
- It is a new app, `com.omspark.clearnews`, in the OmSpark LLC organization account (#426, #503). Google Play is the only channel. Comparison: [docs/reviews/2026-12-28-android-vs-iphone-2.1.md](docs/reviews/2026-12-28-android-vs-iphone-2.1.md).
- The `clearnews` key (RSA 2048, valid to 2053) is the Google Play upload key. It is backed up in `~/.secrets/android/` since Nov 10.

### API Endpoints
| Method | Endpoint | Description |
|-|-|-|
| GET | `/health` | `{"status":"ok"}` |
| GET | `/api/v1/articles` | Articles (category, source, search, page, per_page up to 50, refresh) |
| GET | `/api/v1/articles/reader` | Clean article content for the reader view (SSRF-protected) |
| GET | `/api/v1/sources` | Configured sources |
| GET | `/api/v1/categories` | Categories with enabled source counts (empty ones hidden) |
| GET | `/api/v1/status` | Feed build time and per-source status (no client uses it) |

### Sources (51 enabled, `worker/src/sources.ts`; each shows its newest 30 items from the last 7 days)
Tabs in the order the apps show them, after Today and Latest:

| Category | Sources | Count |
|-|-|-|
| AI | The Decoder, Ars Technica AI, Latent Space, Simon Willison, Google DeepMind | 5 |
| Physical AI | The Robot Report, IEEE Spectrum Robotics, TechCrunch Robotics | 3 |
| Space | NASASpaceflight, Ars Technica Space, Universe Today, NASA | 4 |
| Technology | The Verge, Wired (deals and buying guides skipped), Ars Technica Tech | 3 |
| Science | Ars Technica Science, New Scientist, Scientific American, Quanta Magazine | 4 |
| General | Fox News (politics feed), NPR News (kept balanced right and left), DW World (world news), 10 each | 3 |
| Local (Seattle) | GeekWire, KIRO 7, Cascade PBS | 3 |
| India | The Indian Express (15 at most, live blogs skipped), India Today, Scroll.in, The Hindu | 4 |
| Finance | CNBC (Business feed), ABC News (AP business wire), The Guardian Business (US edition) | 3 |
| Feel Good | Good News Network, The Optimist Daily, Sunny Skyz, Reasons to be Cheerful, DailyGood | 5 |
| Entertainment | IndieWire, Polygon, Variety, Eurogamer | 4 |
| Health | NPR Health, The Conversation (health) | 2 |
| Sports | CBS Sports (betting items skipped) | 1 |
| Offbeat | Atlas Obscura, JSTOR Daily, Popular Science (10 at most, shopping posts skipped) | 3 |
| Travel | Condé Nast Traveler, The Guardian Travel, Matador Network, Go World Travel | 4 |

Good News Network was blocked on the droplet and works from Cloudflare. Hindi headlines are hidden in every tab. The apps build their tabs from `/api/v1/categories`, so new tabs need no release.

**Off since Dec 30, 2026 (#417):** Positive News, Kotaku and Frommer's (403 on the feed), the A.V. Club and Times of India (their stories never open in the reader).

**Off:** BBC (World, India, Business, Uplifting, Health), NDTV, UPI Odd News and Smithsonian since Nov 5, 2026: their stories never open in the reader (#453; replacements tested in `docs/reviews/2026-11-05-source-replacements.md`). AP News (a feedx copy that stopped in September), MyNorthwest and The Seattle Times (403 to Cloudflare), KING 5 (redirects Cloudflare to its YouTube channel), Crosscut (its feed became PBS national video; Cascade PBS replaces it), Engadget (mostly how-to pieces), Seattle Eater (evergreen guides), Mental Floss (lists and quizzes; Smithsonian replaces it), five Google News feeds (URL resolution too slow), WorldNewsAPI (never built).

## Known Issues
- **Some repeats stay two cards:** stories group at cosine 0.75, which misses some (the Alaska Senate ruling from CNBC and NPR measured 0.69). Lower thresholds merged unrelated stories.
- **Today can still show one saga twice** (the Binance hack, then withdrawals resuming, measured under 0.60); the editor prompt is what keeps them apart. To watch in the first days of briefs.
- **Physical AI was thin** (about 19 stories a week, 15 from The Robot Report); since 3.3.0 it also takes robotics stories from every source. To check after a few days.
- **Reader gaps** (#423): sources whose stories never open in the reader were taken off on Nov 5, 2026: BBC (all five feeds, which began refusing Cloudflare after Nov 1), NDTV, UPI Odd News and Smithsonian (#453; measured in `docs/reviews/2026-11-01-reader-investigation.md` section 8). A publisher can still start blocking at any time; the app then shows "doesn't allow reader view" and a link, and `worker/scripts/measure-reader.mjs` finds it. A lead paragraph is missing on some Atlas Obscura place pages and the odd Substack or Scientific American post, and Atlas Obscura place pages lose their "Know Before You Go" notes (left as is, Nov 6). First opens take about 0.8 s at the median since two extractors run; second opens and Today's stories come from the cache.
- **Today can drop to 9 stories** late in the hour when a picked story falls out of its source's newest 30; the next hourly edition refills it.
- **Web topic picker:** unticking a topic moves it to the other list, so keyboard focus drops to the page.
- **A new edition reaches the web up to 5 minutes late**: article lists are cached in the browser for 5 minutes (`max-age=300`, unchanged from before); the refresh button bypasses it.

## What's Next

See NOW.md.
