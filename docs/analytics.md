# Analytics: what we count and why (#805)

**The aim** (agreed with Nikhil, Dec 31, 2026): the reader is caught up, in as few taps and minutes as possible. Every count answers one question. Did we waste their time?

**Where it runs**

| | Since | How |
|-|-|-|
| Website | Dec 31, 2026 (3.11.0) | Google's script, started by `web/src/lib/analytics.ts` |
| Android | 2.3.0. Version 2.2.0 has Google's automatic counts only | Firebase Analytics: `Counts.kt` counts, `Counting.kt` sends |
| iPhone | 2.3 (build 8). Earlier versions count nothing | Firebase Analytics 13.3.0, the build without the advertising parts: `Counts.swift` counts, `GoogleAnalytics.swift` sends |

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

- **A visit** ends after 30 minutes away, as for the "New" marks. A reload, or closing and opening the app, stays in the same visit.
- **`caught_up`** needs the reader to get to the line. Coming back to a page that was left at the end doesn't count.
- **`opened_from`**: `today`, `coverage` (another outlet's headline under "Covered by"), `topics` (the sections under Today), `tab`, `search`, `link` (a shared story, on the website) or `alert` (a tapped notification, in the apps).
- **`outlet`**: the outlet's name. For a shared story or a tapped alert it is the site, like `npr.org`.
- **`topic`**: the story's main topic from the server, or its tab when it has none. For a story opened under "Your topics" it is that section. A shared story or a tapped alert has none.
- **`position`**: the story's place in its list, from 1.
- **`tab`**: the tab's id. The first tab is `today`.
- **`seconds`**: time on the screen. Time in the background doesn't count.
- **`percent`**: the lowest point of the page the reader got to. A long story read to the end is 100. One that was opened and closed shows the first screen, often 10 to 30. Turning the phone in the middle of a story can move it a little.
- **`read_minutes`**: the length the reader shows ("4 min read").
- **`reason`**: the server's word (`forbidden`, `timeout`, `video`, `extraction_empty`, `error`), or `network` for any other request that failed, our server's own errors included. `timeout` is also when the phone or the browser stopped waiting. `unknown` is an answer without a reason.
- **`taps`**: stories opened, stories closed and tabs changed so far in the visit.

A headline-only visit is a `today_open` and a `caught_up` with no `story_open` between them.

On a phone that is locked in the middle of a story, `story_close` may never come. Google's own `user_engagement` count still has the time. The browser's Back to a shared story shows the page as it was left, and what is read after that isn't counted. When Android closes the app under an open story and brings it back, the story's seconds start again.

## What never goes to Google

- A story's headline or address. The page address is sent without what follows the `?`.
- The words of a search.
- Anything from a device whose time zone is in Europe, where a site or an app has to ask first. UTC and GMT count as Europe: they say nothing about the place, and most robots run on them. The same list is in `analytics.ts`, `Counting.kt` and `GoogleAnalytics.swift`. Change all three.
- Anything for ads. Google signals and ad personalization are off.

The feed doesn't learn from any of this (#414). The privacy page says all of the above. Change it together with the counts.

## In Google Analytics

- A new detail on a count shows up in reports only after it is registered: Admin, Data display, Custom definitions. Six are dimensions (`outlet`, `topic`, `opened_from`, `tab`, `reason`, `position`). Five are metrics (`seconds`, `percent`, `taps`, `stories_opened`, `read_minutes`). Google doesn't fill in the past.
- Enhanced measurement is off for the website. Its scroll and click counts would add noise, and its click count sends the article's address.
- Google keeps single events for 2 months.

## The apps' settings files

The apps get their Google settings from files that aren't in this public repo: `android/ClearNews/app/google-services.json` and `ios/ClearNews/ClearNews/ClearNews/GoogleService-Info.plist`. The copies are in `~/.secrets/firebase/`. Without them the apps build and run, and count nothing. The upload script and `bundleRelease` stop when the file is missing. Test builds never send anything to Google.

## Checking it

**Website**

```
cd web && NEXT_PUBLIC_API_URL=/api/v1 npx next build
cd ../worker && scripts/dev.sh start && node scripts/count-walk.mjs; scripts/dev.sh stop
```

It walks the site like a reader on a phone and prints each count. Nothing reaches Google.

**Android**

- The rules: `./gradlew testDebugUnitTest` (`CountsTest`).
- The screens: `android/scripts/ui-tests.sh CountsWalkTest` on the emulator.

**iPhone**

- The rules: `ios/tests/run.sh`.
- The screens: `ios/tests/walk.sh` on a simulator, with the live stories.

Run them after any change to the counts, Today, the tabs or the reader. To see what a release build really sends: on Android `adb shell setprop log.tag.FA-SVC VERBOSE`, on the iPhone the launch argument `-FIRAnalyticsDebugEnabled`. Both write each count to the log. That visit does reach Google.
