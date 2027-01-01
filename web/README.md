# ClearNews website

Next.js, exported as static files and served by the Worker in `worker/`, which also answers the API on the same address. No Next server runs.

## Run it

```bash
cd web && npm install
NEXT_PUBLIC_API_URL=/api/v1 npx next build    # the site, in web/out

cd ../worker && scripts/dev.sh start          # the site on http://localhost:8787 with a copy of the live stories
scripts/dev.sh stop
```

`dev.sh` needs the ClearNews Cloudflare token. Any local Worker needs a Cloudflare login, because Workers AI has no local version.

`npm run dev` here can't show stories by itself: the live API refuses calls from another address.

Deploying is the Worker's job: [docs/deploy-runbook.md](../docs/deploy-runbook.md). After a change to what is counted, run `node scripts/count-walk.mjs` in `worker/`. `npm run lint` reports five older errors of one rule, `set-state-in-effect`. Anything else is new.

## Pages

| Address | What |
|-|-|
| `/` | Today on the first tab, with the topic sections below it. Every other tab and a search show cards |
| `/article?url=` | One story, for shared links. Android's share links use it, so it can't change |
| `/about` | About |
| `/privacy`, `/support` | Plain HTML in `public/`. Both apps open them |

## Where things are

```
web/src/
├── app/            # The pages, layout.tsx (theme script, analytics, metadata), robots and sitemap
├── components/
│   ├── Header, CategoryTabs, SearchBar, ThemeToggle
│   ├── TodayView       # The numbered brief and "You're all caught up"
│   ├── TopicSections   # "Your topics" under Today, and the picker
│   ├── ArticleGrid, ArticleCard
│   ├── StoryBits       # "New" mark, Fox and NPR marks, "Covered by N outlets", thumbnail
│   ├── ReaderModal     # The reader over the list
│   ├── AppBadges       # App Store and Google Play
│   └── Analytics       # Starts Google Analytics
├── hooks/          # useArticles (lists and paging), useCategories (tabs), useStoryCounts (the reader's counts)
├── context/        # ThemeContext
└── lib/
    ├── api.ts, types.ts    # The server's calls and shapes
    ├── reader.ts           # Links, reading time, a message for each way the reader fails
    ├── topics.ts, visits.ts    # The picked topics and the "New" marks, kept in the browser
    └── analytics.ts        # The six counts (docs/analytics.md)
```

## How it behaves

- **Today** shows the brief while the server sends `brief_at`. Without one, the first tab shows cards with a note.
- **Kept in the browser only:** `theme`, `clearnews.topics`, `clearnews.lastSeen`, `clearnews.visitBase`, and for one visit `clearnews.visit` (the counts). The site works when a browser blocks its storage.
- **The same HTML on the server and in the browser.** Values kept in the browser are read through `useSyncExternalStore`, so the first drawing matches the exported page.
- **Article text is cleaned twice,** by the server and by DOMPurify before it is shown.
- **Changing a tab or a search** keeps the old stories until the new ones arrive. An answer that comes too late is ignored.
- **The refresh button** asks with `refresh=true`, which skips the browser's 5-minute cache.
- **`complete: false`** means the server has no stories yet. The site asks again after 3 seconds.
- **A call gives up after 15 seconds.** A list that failed has a Retry button. The reader links to the original instead.
- **The reader** is a dialog that keeps the keyboard focus inside. Links open in a new tab.
- **Columns:** one on phones, two from `md`, three from `lg`.
