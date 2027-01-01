# Android compared with iPhone 2.1, and four questions

**Date:** Dec 28, 2026  
**Tasks:** #426 (the app), #503 (Google Play)  
**Status:** all four questions decided on Dec 28, 2026. The plan is in `docs/android-spec.md`.

**How it was checked**
- Every Kotlin file in `android/ClearNews` and every Swift file in the iPhone app was read.
- An unchanged copy of the Android app was built and run on ClearNews's own emulator (`cn-api37-pixel8a`, Android 17, port 5578) against production.
- One iPhone finding was run on the Mac with the app's own service files.
- Each bug says "run" when it was seen happening and "read" when it comes from the code alone.

## 1. Features

| Feature | iPhone 2.1 | Android 1.0.0 |
|-|-|-|
| Today | Header with date, story count and "updated", numbered rows, finish line with the next edition | The same stories as plain cards. No header, numbers or next edition |
| "Covered by N outlets" | On Today's rows. Each headline opens in the reader | Missing |
| Fox and NPR marks | On US politics stories in Today | Missing |
| Refresh when you come back after an hour | Yes | Missing |
| Morning edition and breaking news | Switches, time picker, one-time offer after Today, a tap opens the story | Missing. The server accepts only iPhone sign-ups |
| Reader: captions, tables, lists | Styled | Shown as body text |
| Reader: photo | Placeholder while loading, then a second copy if the first fails | A blank box if it fails |
| Reader: zoom | Yes | Blocked |
| Reader: when a story can't open | A message per reason | One message for every reason |
| Reader: source, author and time line | Wraps | Squeezes with a long author |
| Pull to refresh | The list stays on screen | The list is replaced by placeholders |
| Large screens | Two columns on iPad, Today in a readable column | One stretched column |
| About text | Current | Still says "financial news APIs" |
| Tabs, search, endless scroll, themes, reader text size | Yes | Yes, the same |
| Share | The publisher's address | Better: headline, outlet, time and a ClearNews reader link |

Two looks to fix on Android: selected items use Android's default lavender instead of ClearNews blue, and every screen has a blank band at the top because the status bar space is counted twice.

## 2. Bugs

| Bug | Android | iPhone |
|-|-|-|
| Going back from the reader closes the app | Run | No |
| Rotating on Settings highlights Home | Run | No |
| Open the app offline, reconnect, tap Retry: stories load, the tabs stay missing until a restart | Run | The same code, read |
| Change tabs while more stories are loading: the new tab stops at 20 stories until a restart | The same code, read (two emulator runs missed the timing) | Run: the app's own `ArticleService` got 20 stories and stayed stuck, against 40 without the tab change |
| Open a story, go back and open another quickly: the first one's text can show under the second | Read | No |
| The same story landing on two pages of a list crashes the app (the list requires unique addresses) | Read. The live feed had no repeats in 476 stories, but pages shift when the feed updates between two requests | No crash |
| Tapping a link that no app can open crashes | Read | No |

The iPhone code has not been changed.

## 3. Fix the old app, or rebuild?

**Decided Dec 28, 2026** (Nikhil left the choice to Claude): keep the app and rebuild three parts, the reader, the navigation and the story loading. Fix the rest in place. A kept part that turns out bad gets rebuilt too.

There are no Android users (Nikhil, Dec 28). Nothing has to carry over from the old app: no update path, no saved settings, no old package name.

- The app is sound. It built without a change, runs on Android 17 and reads production correctly. The data layer, cards, tabs, search and settings are small and stay.
- The reader is where most gaps are, and it is one 408-line file. It sits on top of the app instead of being a screen in it. That is why going back closes the app.
- The story loading sits in one file with search and the reader. The missing tabs, the stuck list and the mixed-up reader text all come from there.
- Today and notifications are new code either way.
- The tools move to the current versions first, on their own, before any feature. There are no Android tests today, so tests start in that step.

Latest stable on Dec 28, 2026 (Google's Maven, Maven Central, gradle.org):

| Piece | Now | Latest |
|-|-|-|
| Android Gradle Plugin | 8.9.1 | 9.5.3 |
| Gradle | 8.11.1 | 9.9.4 |
| Kotlin | 2.1.10 | 2.5.0 |
| Compose BOM | 2024.12.01 | 2026.12.00 |
| Navigation | 2.8.5 | 2.10.2 |
| Lifecycle | 2.8.7 | 2.11.1 |
| Activity | 1.9.3 | 1.13.1 |
| Core | 1.15.0 | 1.20.0 |
| Kotlin serialization | 1.7.3 | 1.13.0 |
| OkHttp (already in the app) | 4.12.0 | 5.5.1 |
| Coil (already in the app) | 3.0.4 | 3.7.0 |

## 4. Google Play's rules for news apps

**Decided (Nikhil, Dec 28, 2026): launch on Google Play with the reader view, declared as a news aggregator.** Rejection is possible. No rule read here bans the app.

**In scope.** Google's list includes "News and magazine aggregator apps (including those that use AI)" and any app with "News" in its title [2].

| What Google asks | ClearNews today |
|-|-|
| A declaration in Play Console, with "aggregator" ticked [3] | To do in #503. Apps without it "will be removed from Google Play" [4] |
| Contact information at a web address, reachable in the app from the same address [2] | getclearnews.com/support has the email. About links to it |
| The source of each article, "the original publisher or author" [1] | On every story |
| A clear date on each article [2] (worded as "should") | 476 of 476 live stories have one |
| Current-events content "not more than 30 days old" [2] | Nothing older than 7 days |
| No ads or affiliate links as the main purpose [1] | None at all |

- **AI:** the news pages have no rule against AI picking or ordering stories. ClearNews writes no text of its own.
- **Data safety form:** declare the push token as a device ID. Google names the "Firebase installation ID" as an example [6]. Searches and opened articles reach the server too, and the Worker's logs are on. Settle those answers at the form.

**Where the risk is: copyright.** The reader shows publishers' text, and ClearNews has no licenses.
- "Developers may be required to provide evidence of their rights to use copyrighted content." [5]
- A publisher can file a complaint, and Google removes content on a valid notice. Crediting the publisher doesn't prevent that [8].
- None of the pages read mentions RSS or reader views, for or against.

**What lowers it**
- Similar apps are live. Capy Reader lists "Full content mode" (updated Dec 18, 2026). Inoreader lists "Load and keep the full content of articles without leaving the app" (updated Dec 5, 2026). Both read Dec 28.
- ClearNews already respects a publisher's block, links to the original on every story and can drop a source on the server without an app update.
- Store screenshots avoid publishers' logos and photos of public figures. Google names both as problems [5] [7].

**If Google says no:** "Rejections don't impact the standing of your Google Play Developer account." [9] The fallback is an Android version that opens stories in the browser. Several removals can lead to a suspension, so a removal gets fixed before anything is sent again.

One old case: the Flym feed reader's author wrote that Google blocked its updates because it couldn't give verifiable contacts for its feeds. That was years ago, and ClearNews has a contact page.

**Sources** (read Dec 28, 2026)
1. News and Magazines policy: https://support.google.com/googleplay/android-developer/answer/9935326
2. Requirements for news and magazine apps: https://support.google.com/googleplay/android-developer/answer/10523915
3. How to declare: https://support.google.com/googleplay/android-developer/answer/16189314
4. Announcement, Apr 15, 2026: https://support.google.com/googleplay/android-developer/answer/16926792
5. Intellectual property: https://support.google.com/googleplay/android-developer/answer/9888072
6. Data safety: https://support.google.com/googleplay/android-developer/answer/10787469
7. Metadata: https://support.google.com/googleplay/android-developer/answer/9898842
8. Google's copyright page: https://support.google.com/legal/answer/3463239
9. Enforcement: https://support.google.com/googleplay/android-developer/answer/9899234

## 5. What goes in this release

**Decided (Nikhil, Dec 28, 2026): everything in iPhone 2.1, plus topic sections and "new since your last visit".** The recommendation had been to leave those two for the next release on both phones.

- Both follow the web's rules (`web/src/lib/topics.ts`, `web/src/lib/visits.ts`, `TopicSections.tsx`). Neither needs a server change.
- Android is designed first. The iPhone copies it later (#501, #502).
- Android keeps its better share text. Tablets get two columns, since Google Play asks for tablet screenshots.

## 6. The version number

**Decided (Nikhil, Dec 28, 2026): 2.2.0.** The two extra features are the ones planned for iPhone 2.2, so 2.2 would mean the same thing on both phones. The earlier lean, 2.1.0, fit when Android matched iPhone 2.1. It is a new app on Google Play, so its internal build number starts fresh.
