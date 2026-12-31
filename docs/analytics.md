# Analytics: what we count and why (#805)

**The aim** (agreed with Nikhil, Dec 31, 2026): the reader is caught up, in as few taps and minutes as possible. Every count answers one question. Did we waste their time?

**Where it runs**

| | Since | How |
|-|-|-|
| Website | Dec 31, 2026 (3.11.0) | Google's script, started by `web/src/lib/analytics.ts` |
| Android | 2.2.0 has Google's automatic counts only | The six counts come next |
| iPhone | Nothing yet | The six counts come next |

All of it goes to one Google Analytics property, `clearnews-963db` (login nikhil@omspark.com). The website's stream is `G-E4EFWLZB1L`.

## The six counts

The names are the same on the website and in the apps.

| Count | When | What it carries |
|-|-|-|
| `today_open` | Today is on the screen. Once a visit | nothing |
| `story_open` | A story opens in the reader | `opened_from`, `outlet`, `topic`, `position`, `tab` |
| `story_close` | The reader closes, or the page goes away | the same, plus `seconds`, `percent`, `read_minutes` |
| `story_failed` | The reader has no text to show | the same as `story_open`, plus `reason` |
| `caught_up` | "You're all caught up" comes on the screen. Once a visit | `taps`, `stories_opened`, `seconds` |
| `tab_open` | Another tab is chosen, or "See all" | `tab` |

- **A visit** ends after 30 minutes away, as for the "New" marks. A reload stays in the same visit.
- **`caught_up`** needs the reader to get to the line. Coming back to a page that was left at the end doesn't count.
- **`opened_from`**: `today`, `coverage` (another outlet's headline under "Covered by"), `topics` (the sections under Today), `tab`, `search`, or `link` (a shared story).
- **`outlet`**: the outlet's name. For a shared story it is the site, like `npr.org`.
- **`topic`**: the story's main topic from the server, or its tab when it has none.
- **`position`**: the story's place in its list, from 1.
- **`tab`**: the tab's id. The first tab is `today`.
- **`seconds`**: time on the screen. Time in the background doesn't count.
- **`percent`**: the lowest point of the page the reader got to. A long story read to the end is 100. One that was opened and closed shows the first screen, often 10 to 30.
- **`read_minutes`**: the length the reader shows ("4 min read").
- **`reason`**: the server's word (`forbidden`, `timeout`, `video`, `extraction_empty`, `error`), or `network`.
- **`taps`**: stories opened, stories closed and tabs changed so far in the visit.

A headline-only visit is a `today_open` and a `caught_up` with no `story_open` between them.

On a phone that is locked in the middle of a story, `story_close` may never come. Google's own `user_engagement` count still has the time. The browser's Back to a shared story shows the page as it was left, and what is read after that isn't counted.

## What never goes to Google

- A story's headline or address. The page address is sent without what follows the `?`.
- The words of a search.
- Anything from a device whose time zone is in Europe, where a site or an app has to ask first. The website also counts nothing on UTC, which says nothing about the place and is where most robots run. The lists: `analytics.ts`, and Android's `Counting.kt`, which doesn't have the French overseas regions or UTC yet.
- Anything for ads. Google signals and ad personalization are off.

The feed doesn't learn from any of this (#414). The privacy page says all of the above. Change it together with the counts.

## In Google Analytics

- A new detail on a count shows up in reports only after it is registered: Admin, Data display, Custom definitions. Six are dimensions (`outlet`, `topic`, `opened_from`, `tab`, `reason`, `position`). Five are metrics (`seconds`, `percent`, `taps`, `stories_opened`, `read_minutes`). Google doesn't fill in the past.
- Enhanced measurement is off for the website. Its scroll and click counts would add noise, and its click count sends the article's address.
- Google keeps single events for 2 months.

## Checking it

```
cd web && NEXT_PUBLIC_API_URL=/api/v1 npx next build
cd ../worker && scripts/dev.sh start && node scripts/count-walk.mjs; scripts/dev.sh stop
```

It walks the site like a reader on a phone and prints each count. Nothing reaches Google. Run it after any change to the counts, Today, the tabs or the reader.
