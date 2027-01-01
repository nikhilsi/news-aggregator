# Architecture: ClearNews on Cloudflare

How the server works today, and what the published apps rely on. Commands, checks and rollback: [deploy-runbook.md](deploy-runbook.md). Alerts: [notifications.md](notifications.md). Analytics: [analytics.md](analytics.md).

Code comments cite this file as "the spec", by section number. Codes such as "O8" and "inventory 2.7" are in the [inventory](archive/reviews/2026-11-01-inventory.md), and "R5" in the [spec review](archive/reviews/2026-11-01-spec-review.md), both from the November 2026 move.

## 1. What can't change

The apps in the stores can't be updated quickly, and old versions stay in use. These stay as they are:

- The hostname `https://getclearnews.com`.
- The paths `/api/v1/articles`, `/api/v1/articles/reader`, `/api/v1/categories`, `/api/v1/notifications`, `/health`, `/privacy` and `/support`.
- The web route `/article?url=`, used by Android's share links.
- Every JSON field name and type the apps decode (section 3), and `published_at` as `YYYY-MM-DDTHH:MM:SSZ`.
- The ids of the tabs and topics. Both apps know `all`, `latest` and `us_politics` by name, start with `ai`, `physical_ai`, `space`, `local`, `india` and `finance` as the reader's topics, and keep what the reader picked. `all` comes first.
- The sign-up fields `platform`, `token`, `tz`, `morning` and `breaking`.
- What a tapped alert carries: `url`, `title` and `source` on iPhone, `kind` and `url` on Android.

New JSON fields are fine: both apps ignore what they don't know.

## 2. The parts

```
apps and browsers ──HTTPS──> getclearnews.com, www.getclearnews.com   (Worker "clearnews")
                                │
                                └─ worker/src/index.ts  (every request)
                                     ├─ host www.*            301 to https://getclearnews.com
                                     ├─ /health, /api/*       Hono API ──reads──> KV
                                     │                          ├─ reader ──fetch──> article page
                                     │                          └─ sign-ups ──> Refresher
                                     ├─ /img                  reader photos, resized
                                     └─ everything else       the static site (web/out)

Cron, every minute ──> Refresher (Durable Object, Western North America)
                         ├─ refresh()          feeds, photos, AI labels, Today ──writes──> KV
                         └─ four alert senders ──> Apple, then Firebase
```

- **One Worker** serves the site, the API and the cron. One deploy, one config (`worker/wrangler.jsonc`), one set of headers.
- **The Worker sees every request first** (`run_worker_first`), so the `www` redirect and the headers live in code.
- **A page can't go down because of header code (R13).** If that step throws, the plain file goes out. `/privacy` and `/support`, opened from both apps, stay up.
- **The flag `global_fetch_strictly_public`** keeps the Worker's own calls on the public internet. It backs up the reader's address checks (section 6).
- **Workers Caching stays off.** Its key leaves out the hostname, so a cached `www` redirect could loop (R13).

**Bindings**

| Name | What it is |
|-|-|
| `CACHE` | Workers KV `clearnews-cache` |
| `REFRESHER` | The Durable Object. Its SQLite storage holds the phones signed up for alerts |
| `AI` | Workers AI |
| `ASSETS` | The site's files, `web/out` |
| `API_LIMITER` | 100 requests per 10 seconds per address, on `/api/*` and `/health` |
| `READER_LIMITER` | 20 a minute per address, on the reader |
| `NOTIFY_LIMITER` | 10 a minute per address, on sign-ups |

Secrets: `PHOTO_KEY`, `APNS_KEY` and `FCM_SERVICE_ACCOUNT` (the runbook has each one's source and rotation). Variables: Apple's key ID, team and topic, and the breaking news bar.

**What KV holds**

| Key | What | Written by |
|-|-|-|
| `state` | Per source: last check, status, validators, its articles, photo lookups | The cron |
| `feed` | Every tab's list, ready to serve, and the stories for breaking news | The cron |
| `ai` | Labels and embeddings by article address, and the Today brief | The cron |
| `reader:v6:<hash>` | One cleaned article | The reader, and the cron for Today's stories |

Each value carries a version (`types.ts`, and `VERSION` in `reader/cache.ts`). One with another version counts as missing:

- **`state` missing:** the next cron run fetches everything.
- **`feed` missing:** the lists are empty until the next change.
- **`ai` missing:** every label is made again. Until Today is rebuilt it shows the full list, and no morning edition goes out.

KV can answer with a value up to about 60 seconds old. That is safe for the cron only because a run fetches every source that is due, with no limit per run.

**Logs** are on, and leave out everything after the `?` in an address, so searches and opened articles aren't in them.

## 3. API contract

Base: `https://getclearnews.com/api/v1`. GET (and HEAD) unless noted.

| Path | What |
|-|-|
| `/articles` | A list of stories |
| `/articles/reader?url=` | One article, cleaned |
| `/categories` | The tabs, in order, with source counts. Tabs without an enabled source are hidden |
| `/sources` | Every configured source |
| `/status` | When the feed and Today were built, and per source the last success, status and article count. No client uses it |
| `POST /notifications` | Sign up for alerts ([notifications.md](notifications.md)) |
| `/health`, at the root | `{"status":"ok"}` |

**`/articles` parameters**

| Name | Default | Meaning |
|-|-|-|
| `category` | `all` | A tab's id. `all` is Today, `latest` is the full list |
| `search` | none | Words in the headline or summary. With no tab it covers Latest |
| `page`, `per_page` | 1, 20 | `per_page` up to 50 |
| `refresh` | `false` | `true` answers with `no-store`. It fetches nothing: the cron keeps the feed fresh |
| `source` | none | One source's id. No client sends it |

**The answer**

```json
{
  "articles": [
    {
      "title": "The publisher's headline",
      "summary": "The publisher's summary, or null",
      "url": "https://example.com/story",
      "image_url": "https://example.com/photo.jpg",
      "source_id": "npr-news",
      "source_name": "NPR News",
      "source_type": "rss",
      "category": "general",
      "sentiment": null,
      "published_at": "2026-12-31T20:15:00Z",
      "topics": ["us_politics"],
      "coverage": [{ "source_name": "Fox News", "title": "Their headline", "url": "https://example.com/theirs" }]
    }
  ],
  "pagination": { "page": 1, "per_page": 20, "total": 10, "total_pages": 1 },
  "complete": true,
  "brief_at": "2026-12-31T20:02:00.123Z"
}
```

- Empty fields are `null`, never left out. `sentiment` is always `null` and `source_type` always `rss`. They stay for the apps.
- `topics`: the main topic first. `coverage`: the other outlets with the same story.
- `brief_at` comes only on Today without a search: when the brief was built, or `null` while Today shows the full list.
- `complete` is `false` only when no feed is stored yet. Clients wait 3 seconds and ask once more.
- `total_pages` is at least 1. A page past the end is empty.

**`/categories`** answers a bare list, `[{ "id": "all", "name": "Today", "source_count": 51 }, ...]`. The iPhone app needs all three fields.

**The reader's answer:** `status` (`ok` or `failed`), `url`, `title`, `author`, `content_html`, `word_count`, `image_url`, `source_name`, `published_at`, `extracted_at`, `reason`. When it failed, `reason` is `forbidden`, `timeout`, `video`, `extraction_empty` or `error`.

**Errors:** `{"detail": ...}`. 400 for an address the reader refuses, 404 and 405 for unknown paths and methods, 422 with FastAPI's list of fields for bad parameters, 429 over a limit.

**Caching:** `public, max-age=300` on articles, categories and sources. `no-store` on `refresh=true`, on `complete: false` and on every error. There are no CORS headers, so a page on another origin, localhost included, can't call the API.

**Every article passes one gate before it is stored (R2, `pipeline/gate.ts`).** Required fields are non-empty, photos are absolute addresses or `null`, and no broken character reaches the iPhone. `published_at` matches its format or is `null` (`feeds/dates.ts`). An article that fails is dropped and logged.

## 4. Feeds: the Cron Trigger

Every minute the cron calls one Durable Object, `Refresher`, pinned to Western North America, so publishers always see requests from one US region. Each run (`worker/src/cron.ts`):

1. **Reads `state`.**
2. **Picks the sources that are due:** last checked 15 minutes ago, or 5 minutes ago if that check failed.
3. **Fetches them,** six at a time, each with a 10-second limit and a 5 MB cap. It asks only for changes (ETag, Last-Modified), and for the whole feed at least once a day. A body that is valid UTF-8 is read as UTF-8, whatever its header says.
4. **Trims each source** to its newest 30 items from the last 7 days. In `sources.ts` a source can set a lower cap (`maxItems`) and headlines to skip (`skipTitle`).
5. **Looks up missing photos** in the article's page (`og:image`, the first 256 KB, six at a time, 400 a run). Answers are kept.
6. **Runs the AI step** below. A failure there never fails the run.
7. **Rebuilds `feed`** if anything changed, then writes `state`. In that order: if writing `feed` fails, `state` isn't written, and the next run sees the change again.
8. **Reads Today's stories ahead** into the reader's cache after a new brief.

A source that fails keeps its last good articles for 24 hours. A run stops at 40 seconds and leaves the rest for the next one. Each run logs one `cron run` line.

**Building the lists** (`pipeline/build.ts`, `merge.ts`)

- Headlines with more than 20% of their letters in a non-Latin script are hidden in every tab.
- Deals, betting, quizzes, listicles and celebrity items are dropped everywhere.
- Repeats go: the same address anywhere, or headlines in the same category that share 60% of their main words. The copy with a photo stays.
- Each tab shows one card per story. The card lists the other outlets.
- AI, Physical AI and Space also take matching stories from other sources.
- **Order in Latest:** first the newest story of each source, at most 3 per category, so one busy outlet can't fill the top. Then everything else. Both parts are newest first.
- **Order in the other tabs:** first up to 5 stories per source, then the rest.

**The AI step** (`src/ai/`, models on Workers AI)

- **Labels:** Gemma 4 26B gives each new article a kind, up to three topics and an importance from 1 to 5.
- **Embeddings:** bge-m3, for articles from the last 48 hours. Articles this close in meaning (cosine 0.75) are one story.
- **Today, once an hour:** stories are scored, the top 40 go to one editor call that orders 14, and the first 10 that fit become Today. At most 2 per outlet, 2 on US politics and 2 on India, and no near repeats (0.70).
- Only stories labeled news or analysis can be in Today.
- **If Workers AI fails,** new articles count as news. Today keeps its brief for 6 hours, then shows the full list.
- **Cost:** about 1,200 Neurons a day. 10,000 are free.
- The measurements behind these numbers: [the Today design](archive/2026-11-414-today-design.md). Before changing a prompt, run `replay-brief.mjs` (runbook).

**Alerts** run next to the refresh, and none holds up another: the iPhone's morning edition and breaking news, then Android's two. [notifications.md](notifications.md).

**Sources** are in `worker/src/sources.ts`, with a note on each one that is off. Adding or removing one is a one-line change plus a deploy.

## 5. Requests

- **`/articles`** reads `feed` from KV (cached 60 seconds), picks the tab's list, searches and cuts the page. No feed is ever fetched during a request.
- **`/categories` and `/sources`** come from `sources.ts`.
- Lookups by something the reader typed use a `Map` or `Object.hasOwn`, so `?category=constructor` is an empty page and not an error (R11).

## 6. Reader

`GET /articles/reader` turns an article's page into clean text (`worker/src/reader/`).

1. **Checks the address** (`ssrf.ts`), and again on every redirect: `http` or `https`, no username or password, no private or reserved network, not our own site. Names are looked up over HTTPS. At most 5 redirects.
2. **Fetches the page:** 15 seconds in all, HTML only, the first 3 MB.
3. **Video pages** (`/video/` or `/videos/` in the address) answer `video` without a fetch.
4. **Takes the text out twice,** with Defuddle and with Mozilla Readability. Defuddle's is used unless Readability's has 25% more article text. Under 50 words counts as no text.
5. **Keeps only allowed tags** (sanitize-html).
6. **Cleans what is left:** sign-up lines, "N Comments", support pitches, repeated blocks, a second copy of the lead photo, empty captions, and site extras after the end of the story.
7. **Photos** go through `https://getclearnews.com/img`, signed with `PHOTO_KEY`, at most 1,200 wide, cached a week. If resizing fails, the original is used.
8. **The result is kept** for 6 hours, or 30 minutes after a block or a timeout. Raise `VERSION` in `reader/cache.ts` when the extraction or the photo addresses change.

`measure-reader.mjs` measures the reader on production before and after a change (runbook). The first measurements: [the reader investigation](archive/reviews/2026-11-01-reader-investigation.md).

**`defuddle` stays at 0.19.6 on purpose.** Another version changes what the reader takes out. To try one, measure the same articles through the local Worker with `SAMPLE_FROM` (runbook).

## 7. The site

- **Next.js static export** (`output: 'export'`), built with `NEXT_PUBLIC_API_URL=/api/v1`, so it calls its own address. No Next server runs.
- **`/privacy` and `/support`** are plain HTML in `web/public/`.
- **Headers** are set in `worker/src/index.ts` on every response. The content security policy allows this site, photos from anywhere over HTTPS, and Google Analytics.
- **Caching:** `/_next/static/*` for a year, pages not at all.

**Cloudflare zone settings.** Bot Fight Mode off, Security Level essentially off, Browser Integrity Check off, Email Obfuscation off. They would challenge the apps or change the pages. Always Use HTTPS is on, and TLS 1.2 is the oldest allowed.

## 8. Security

- The deploy token is in `~/.secrets/cloudflare/clearnews.env`, for the OmSpark account and this zone only. The Mac's default wrangler login belongs to another company and is never used here.
- `deploy.mjs` scans the site and the Worker for `.env` files and key names, and the site for localhost addresses, before it uploads.
- The zone carries the mail for getclearnews.com (Microsoft 365, with DKIM and DMARC). Deploys don't touch DNS.
- The reader treats every page as hostile: section 6, then DOMPurify in the browser. Android shows it with scripts off. Both apps' reader pages have their own content security policy.

## 9. Tests

`npm test` in `worker/` runs in the Workers runtime with Workers AI mocked. `verify.mjs` checks production after a deploy. The decoder sweep reads every tab with the iPhone app's own model files, and is for any change to the API or the reader. All are in the runbook.

GitHub runs checks for the Android app only. The Worker and the site are tested on the Mac, by the deploy.
