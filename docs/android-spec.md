# ClearNews for Android 2.2: spec

**Status:** version 2, Dec 28, 2026. Two independent reviews answered in [reviews/2026-12-28-android-spec-review.md](reviews/2026-12-28-android-spec-review.md). Nikhil gave the go-ahead for steps 1 to 9 on Dec 28, 2026, commits and pushes included. All 12 steps are done: 2.2.0 (versionCode 2) went live on Google Play on Dec 30, 2026, 8:07 PM PT.  
**Tasks:** #426 (the app), #503 (Google Play)  
**Read with it:** [the comparison with iPhone 2.1](reviews/2026-12-28-android-vs-iphone-2.1.md) (features, bugs, Google Play's rules), [435-notifications-design.md](435-notifications-design.md) (alerts), [cloudflare-architecture.md](cloudflare-architecture.md) (the API).

## 1. Goal

ClearNews 2.2.0 is live on Google Play. It has everything in iPhone 2.1, plus topic sections and "new since your last visit" marks.

## 2. Decided (Nikhil, December 2026)

1. Google Play only, as a new app in the OmSpark LLC account. Package `com.omspark.clearnews` (working direction).
2. Google holds the app signing key. The existing `clearnews` keystore is the upload key.
3. Keep the old app. Rebuild the reader, the navigation and the story loading. Fix the rest in place. A kept part that turns out bad gets rebuilt too.
4. There are no Android users. Nothing carries over from the old app.
5. Launch with the reader view, declared as a news aggregator.
6. Features: iPhone 2.1, plus #501 and #502 by the web's rules.
7. Version 2.2.0.
8. Alerts as on iPhone, through Firebase. nikhil@omspark.com owns the Firebase project.
9. The published iPhone app depends on the server. Only add to it.

## 3. How parity works

- The iPhone's Swift code is the reference for behavior, text and order. Where its docs and code differ, the code wins.
- The web's code is the reference for topic sections and new marks (`TopicSections.tsx`, `topics.ts`, `visits.ts`).
- iPhone bugs are not copied. The ones in the comparison (section 2) are fixed on Android. The iPhone code changes only on Nikhil's word.
- Every word of news on screen is the publisher's.

**Where Android differs on purpose**

| Piece | iPhone | Android | Why |
|-|-|-|-|
| Share | The publisher's address | Headline, outlet, time and a ClearNews reader link | It is better, and Android has it already |
| Reader page | A native header above a web view that reports its height | One web page that scrolls itself, with scripts off | Simpler and safer. Zoom works |
| A failed refresh | Replaces the list with the error | Keeps the list and shows a short message | Opening the app without a signal shouldn't wipe Today |
| Back | No back button | Back from another tab or a search goes to Today. Back from Today leaves the app | Android's habit |
| Alerts address | Apple's push token | Firebase's installation ID | Google deprecated tokens in June 2026 |
| Phone without Google Play services | Not applicable | No Notifications section and no offer | Firebase can't reach it |

## 4. Platform

### 4.1 Versions

Latest stable, read on Dec 28, 2026. Checked again on the day step 1 starts.

| Piece | Now | 2.2 |
|-|-|-|
| Android Gradle Plugin | 8.9.1 | 9.5.3 |
| Gradle | 8.11.1 | 9.9.4 |
| Kotlin, with the Compose and serialization plugins | 2.1.10 | 2.5.0 |
| compileSdk / targetSdk / minSdk | 35 / 35 / 26 | 37.2 / 37 / 26 |
| Compose BOM | 2024.12.01 | 2026.12.00 |
| Navigation / Lifecycle / Activity / Core | 2.8.5 / 2.8.7 / 1.9.3 / 1.15.0 | 2.10.2 / 2.11.1 / 1.13.1 / 1.20.0 |
| Kotlin serialization | 1.7.3 | 1.13.0 |
| OkHttp / Coil (both already in the app) | 4.12.0 / 3.0.4 | 5.5.1 / 3.7.0 |
| Firebase messaging | none | 26.0.3 (step 8) |

Test-only, none ships in the app: JUnit, `kotlinx-coroutines-test`, the AndroidX test runner, UI Automator, Compose UI test and its accessibility checks. `kotlinx-coroutines-test` is Kotlin's own and is the one name here outside AndroidX and JUnit.

### 4.2 Build

1. Package, namespace and folders become `com.omspark.clearnews`. The debug build is `com.omspark.clearnews.debug`.
2. `versionName` 2.2.0, `versionCode` 1. Every upload raises the code.
3. AGP 9 has Kotlin built in, so the separate Kotlin plugin goes. Bytecode target 17. Gradle runs on Homebrew's `openjdk@17`.
4. The hand-written ProGuard rules go if the release build decodes every response without them. The libraries ship their own.
5. **Firebase's values without its Gradle plugin.** The build reads `google-services.json` if it is there and writes four string resources: `google_app_id`, `project_id`, `google_api_key`, `gcm_defaultSenderId`. The entry is picked by package name, since the debug app has its own. The file stays out of the public repo: step 1 adds it to `.gitignore`. Without it the app builds and runs, and alerts are hidden. Building the store bundle (`bundleRelease`) fails without it, so a store build can't ship without alerts. Other release builds work.
6. Every call to the API sends the user agent `ClearNewsAndroid/2.2.0`, so the server's logs can tell Android apart.
7. Remove `fdroid/` and `fastlane/` (the F-Droid listing, no longer used).

### 4.3 Checks on GitHub

`android-check.yml`, copied from GitaVani: on every push that touches `android/`, it runs the unit tests and lint, builds the UI tests and builds a release with no keystore. It uploads nothing.

### 4.4 Rules that come with target 37

- Content draws edge to edge. Every screen handles the system bars, the keyboard and a display cutout, once each. (Today the top space is counted twice.)
- Back is the system's gesture with its preview. Nothing overrides `onBackPressed`.
- No orientation lock. The app keeps its place through rotation, fold and resize.
- 16 KB memory pages: check every native library in the release build.

## 5. Structure

One activity. Plain Kotlin classes hold the rules, so they can be tested without a phone.

| Part | Job |
|-|-|
| `StoryApi` (interface) and `HttpStoryApi` | The server calls. Tests use a fake one |
| `FeedLoader` | One tab's list: first page, next pages, refresh, retry (section 6) |
| `TopicSections` | The sections under Today (section 9) |
| `Visits` | When the last visit ended (section 9) |
| `HomeViewModel`, `ReaderViewModel` | State for the screens. One reader model per opened story |
| `Notifications`, `SignUp` | The switches and what to send the server (section 11) |
| `AppSettings` | Theme, reader text size, topics |

**Screens (Navigation Compose, typed routes):** Home, Settings, About, Edit topics, Reader.
- Home and Settings have the bottom bar. The highlighted item comes from the current screen, never from a separate variable.
- The reader's route carries the address, headline, outlet, photo and date. These, the chosen tab and the submitted search survive Android closing the app in the background.
- A tap on screen opens something only while its screen is active, so a double tap opens one story. A tapped alert is not held to that (section 11.1).
- Rotation, folding and resizing don't rebuild the activity. Other changes, such as the system's font size, do.

**Tests replace two parts,** the server calls and the clock, before they open the app (`ClearNewsApplication`). So the app needs no test hooks of its own. (Simpler than the launch extras planned at first; changed in step 2.)

**Backup.** Android backs up theme, text size and topics. The notification and visit records are left out, since they belong to one phone.

## 6. Story loading (rebuilt)

Rules for `FeedLoader`:

1. A new tab, search or refresh cancels the request before it, down to the network call. Starting a new load also turns "loading more" off. The canceled request then changes nothing and is never shown as an error. This fixes the list that stops at 20.
2. A new tab or search shows placeholders and starts at the top. Today is the exception: its list, topic sections and place stay in memory while another tab or a search shows. Going back to it shows them at once.
3. A pull to refresh keeps the list on screen and shows the refresh indicator. If it fails, the list stays and rule 9's text shows as a short message at the bottom.
4. The next page loads when the third row from the end shows. If it fails, the end of the list shows Retry, and only Retry asks again. If a page adds nothing new, the loader asks for the next one.
5. A story already in the list is skipped when a later page repeats its address. This removes the crash.
6. `complete: false` on a first load: keep the placeholders, wait 3 seconds, load once more, then show what came. On a refresh it counts as a failed refresh, since the server sends it only with an empty list.
7. The search field and the submitted search are separate. A search is submitted 400 ms after the last key. Paging and tab changes use the submitted one. A clear button empties the field and returns to the tab at once.
8. The tabs come from `/categories`. If they are missing, every list load, Retry and refresh asks for them again.
9. Error texts, as on iPhone: "No internet connection", "Request timed out", the server's own detail, "Server error (N)", "Failed to process server response", "Network error: " with the system's detail.
10. Unknown fields are ignored. `topics`, `coverage` and `brief_at` are read leniently: a bad shape becomes "none" and the story still shows.
11. No cache of server answers. A cached list can be 5 minutes older than one already refreshed, so pages would mix. The photo library keeps its own cache of pictures.

**Coming back to the app** while it is still running reloads the current tab, with `refresh=true`, when a new visit starts (section 9). Today also reloads when its edition is over an hour old, and the same check runs when the reader returns to Today from another tab.
- The old stories stay on screen until the new ones arrive. If the reload fails, nothing changes and nothing is said.
- Every reload of Today, a pull included, reloads the topic sections with it. They aren't fetched while another tab shows.
- On the tabs with cards, a new visit's reload puts the list at the top.
- A fresh start of the app loads once.

## 7. Home and Today

**Home** keeps its top bar, search field, tabs and cards.
- Back goes to Today first (section 3). A tab chosen from elsewhere scrolls into view in the tab row.
- Cards keep their look. They gain the "New" mark (step 6). As on iPhone, "Covered by" and the Fox and NPR marks appear in Today and in topic sections, not on cards.
- Windows 600 dp and wider show cards in two columns.
- The color set gets ClearNews blue for every selected state, replacing Android's lavender. Every Material color role is set, so lavender can't come back in dialogs. "You're all caught up" gets a readable gray.

**Today** shows on the first tab when the server sends `brief_at` and there is no search. Otherwise the tab shows cards. From `TodayView.swift`:

1. Header: "Today", the date ("Monday, December 28"), the chips "10 stories" ("1 story" for one) and "updated 5m ago", and, when there are any, "3 new since your last visit". Times update every minute.
2. Rows in the server's order: number, headline (3 lines, more at the largest text sizes), outlet and time, the "New" mark, the Fox and NPR marks, "Covered by N outlets", and a 64 dp photo that disappears if it fails.
3. **Fox and NPR marks** when the story's first topic is `us_politics`: a filled dot and "Fox" when Fox News covered it, an empty dot and "Fox: not yet" when it hasn't. The same for NPR News.
4. **"Covered by N outlets"** when other outlets have the story. N counts this one too. Closed, it lists the outlet names on one line. Open, each headline opens in the reader.
5. The finish line: "You're all caught up." in green, then "The next edition is due around 7:02 PM." or "The next edition is due shortly." Times follow the phone's 12 or 24 hour setting.
6. The one-time morning offer (section 11).
7. Topic sections (section 9).

Content is at most 700 dp wide, centered.

## 8. The reader (rebuilt)

1. **While it loads:** the photo (or its placeholder), headline and outlet show at once from what the list knows, with placeholder lines below. From a tapped alert only the address is known, so the headline is a placeholder too.
2. **When the text arrives:** one web page holds the photo, headline, source line and text, and scrolls by itself. The loading view stays until the page has drawn.
3. **Photo:** the list's address first, then the server's copy, then no photo and no gap. The app loads it once and hands the same picture to the page, so it doesn't blink or download twice. The text never waits for the photo: one still loading holds its box, and the box closes if it fails. A headline opened from "Covered by" shows no photo, as on iPhone.
4. **What the reader's answer knows wins:** headline, outlet and date from the server, else from the list. The source line wraps as one text: outlet, author, time, "6 min read".
5. **Style** from `ReaderWebView.swift`: captions, tables that scroll sideways, lists, quotes, code, long links that wrap. The chosen theme's colors are written into the page. The iPhone's automatic dark rules are not copied, since a web page here would follow the system and not the app.
6. **Text size:** the page uses the app's reader setting. Android already scales web pages by the system's font size, so the app doesn't add it again.
7. **Zoom** by pinching. **Width** at most 700, centered, in the loading view and the page.
8. **Links** open in the browser. If no app can open one, a short message says so (section 13).
9. **When the request itself fails** (no connection, a timeout, too many requests): section 6's error text and Retry.
10. **When the server answers that it can't show the story,** or sends no text, a message by reason and a button:

| Reason | Message | Button |
|-|-|-|
| `forbidden` | {outlet} doesn't allow reader view. | Read on {outlet} |
| `timeout` | {outlet} took too long to respond. | Read on {outlet} |
| `video` | This is a video, not an article. | Watch on {outlet} |
| `extraction_empty` | We couldn't find the article text on this page. | Read on {outlet} |
| anything else | This article couldn't be loaded in reader view. | Read on {outlet} |

11. **Top bar:** back, share, and "Original" with its icon. About tells people to tap "Original", so the word shows.
12. **Keeping the place.** Rotation and resizing keep the same page. If the lines rewrap and the paragraph moves off screen, the page returns to the same share of its length. After a theme change or after Android closes the app, the page loads again and goes to that share before it shows, so it doesn't jump. Photos without a known size can shift it a little.
13. **Safety.** Scripts are off for the whole page. No file access. Headline, outlet and author are escaped. The page sends no referrer. If the page's process ends, the reader builds a new page. A story that crashes it twice shows the last row of the table.
14. **With TalkBack on,** the story is the app's own text instead of a web page: the same photo, headline, source line, headings, lists and links, a line per table row, and no pictures inside the story. Android's browser hid the whole page from TalkBack in 3 or 4 of 10 openings (version 145, Android 17 emulator, Dec 28, 2026), and Android 8's own browser always does. Reloading, waiting and turning scripts on didn't help. The app's own text was read in 12 of 12.

## 9. Topic sections and new marks

**Topic sections,** below the finish line, from `TopicSections.tsx`:
1. Heading "Your topics" and a button "Edit topics". The whole block hides while the tabs are missing.
2. One section per picked topic, in the reader's order: name, "See all" (opens that tab at the top), up to 4 stories.
3. A story is skipped when Today or an earlier section already shows it, or shows another outlet's article about it. Each section asks for 15 stories so it can fill after skipping.
4. A story row: headline, outlet and time, the "New" mark, the Fox and NPR marks, "Covered by".
5. Sections load together after Today and stay in memory. A newly picked topic shows a placeholder while the others stay. A refresh keeps the old rows until the new ones arrive.
6. Texts: "Could not load Space." for one that failed, "Nothing beyond what Today shows." for an empty one, "No topics picked. Use Edit topics to add sections here." for none.
7. Defaults as on the web: AI, Physical AI, Space, Local, India, Finance.

**Edit topics** is its own screen on the phone. Picked topics come first, each with a checkbox and Move up and Move down buttons. The rest follow, unticked. Today and Latest are not offered. "Reset to the defaults" is at the end. Every change saves at once. Topics that no longer exist drop out.

**New marks,** from `visits.ts`:
1. The app notes when it was last on screen: on opening, each minute while open, and on leaving.
2. A visit starts after 30 minutes away. Stories published after the previous visit ended are new. A quick return keeps the same marks.
3. A first visit marks nothing. A story without a date is never new.
4. Rotation is not a visit. Nothing is sent to the server.

## 10. Settings and About

- **Settings:** Appearance (theme), Notifications (section 11), Reader (text size), About ClearNews. Same labels as today.
- **About:** version and build, the iPhone's current text, Privacy Policy, Support, and a Contact row with support@getclearnews.com. Google asks for the contact information to be reachable in the app.

## 11. Alerts

### 11.1 The app

1. **Switches and time** as in `SettingsView.swift`: Morning edition with a time (7:00 AM first), Breaking news, both off. Android's own time picker.
2. **Offer** at the end of Today, once: "Get this every morning at 7:00 AM." with "Turn on" and a close button.
3. **Permission** is asked when a switch goes on (Android 13 and up). If refused, the switch goes back off. The line that says notifications are off in Android's settings shows only once the reader has tried to turn a switch on, on any Android version. New phones start with them off, so it would greet everyone otherwise.
4. **Two channels,** "Morning edition" and "Breaking news", made when first turned on. A channel turned off in Android's settings counts as off. Its own line says so, with a button to the settings.
5. **Manifest:** Firebase's automatic start off, `firebase_messaging_installation_id_enabled` on (without it every registration fails), our messaging service, and a plain white status bar icon with ClearNews blue. No phone is registered for alerts before a switch goes on. Analytics (11.4) starts at the first opening.
6. **Turning on:** the app calls `register()`, then signs up with the phone's ID. Firebase also reports the ID to `onRegistered()`, after every registration. Only an ID not seen before counts there, or each sign-up would start the next. With a switch on, the app calls `register()` again each time it opens. That covers an earlier failure and a changed ID. If `onRegistered()` arrives with both switches off, the app unregisters and sends nothing.
7. **Turning both off:** the app tells the server "off" with the last ID the server accepted, and calls `unregister()` whatever the server says, then deletes the ID. Either one is enough: Google refuses a deleted ID at once, and the server deletes the phone on its next send. Unregistering alone was not: nine minutes later Google still took messages for the ID and showed them (Dec 30, 2026). With Google Play services from 2020 (the Android 8 emulator) a deleted ID still got messages after a minute. There the server's own delete is what counts. Each is tried again at the next opening until it works. With no connection for both, alerts can continue until the app is next opened, as on iPhone. **An unregistering without an answer** is remembered. Firebase then still thinks the phone is registered while Google may have dropped it, and registering again would be answered from Firebase's memory. So the app finishes the unregistering first the next time a switch goes on, and signs up with the server again.
8. **One call at a time.** Registering, unregistering and the calls to our server never overlap. When one ends, the app compares the result with the switches as they are now and does what is missing. Turning a switch on cancels any pending "off". Without this, a quick off and on can leave a phone silent.
9. **Whole state every time,** as on iPhone: ID, time zone, time, breaking. Sent on every change, and when the app comes to the front if something changed or a day has passed.
10. **The alert:** Android shows it when the app is closed. When the app is open, the app shows the same notification itself, with the same tag and number, so one never shows twice. A newer alert of a kind replaces the older one.
11. **A tap** goes to Home, then Today, then the story, and replaces any open reader. Without an address it opens Today. Each tap is used once, so rotating or returning later doesn't open the story again. An open app is reused, not rebuilt.
12. **Only the address is taken from a tap,** and only http or https. Any app could send us a tap with a made-up headline under NPR's name. The headline and outlet come from the server's answer, or the site's name when it has none.

### 11.2 The server

All additive. The iPhone's requests, answers, tables and logs stay as they are.

1. **Sign-up:** `POST /api/v1/notifications` also accepts `"platform": "android"`. Its `token` is Firebase's installation ID: 16 to 64 letters, digits, `-` and `_` (Google makes them 22 long), kept exactly as sent. Anything looser could earn an odd answer from Google and stop a run for everyone. iPhone tokens keep their own check.
2. **Its own tables:** `android_devices`, `android_breaking_stories` and `android_login`, made by their own setup call. An error there can't stop the iPhone. After a rollback the older server ignores them. Putting Android phones in the iPhone's table would have the older server send them to Apple and delete them.
3. **Its own calls,** `sendAndroidMorning()` and `sendAndroidBreaking()`, in the same cron. They start only after the iPhone's two have finished, so they can't slow them down. The iPhone's breaking news records a story as done before sending. With one shared record, whichever platform ran first would take the story from the other. A story that fails on one platform is lost there and never touches the other.
4. **The rules are shared, the sending is not.** Shared: when a phone is due, quiet hours, which stories break, the wording. The iPhone's two sending loops stay exactly as they are. Android gets its own loop, which also claims each phone before sending.
5. **Sender:** `POST https://fcm.googleapis.com/v1/projects/{id}/messages:send` with `message.fid`, the title and body, and `url` as data. Android settings: high priority (or a sleeping phone gets it late), `ttl` 7200s (for breaking news less in the evening: Google drops it at 10 PM on the phone's clock), the channel, a `tag` per kind. The iPhone's 3,500-byte limit applies: a longer message drops the address.
6. **Login:** a one-hour access token from Google, signed for with the service account's key (RS256), kept until 5 minutes before it ends. It is fetched, with a 10-second limit, before a phone is claimed or a story is marked as sent, so a failed login loses nothing: the next minute tries again.
7. **Pace:** five sends at a time, and no new sends after 40 seconds. The iPhone keeps one at a time and 10 seconds. That reaches roughly 70 to 450 phones for a breaking story. Today there are about 10.
8. **Answers:**

| Google's answer | What the sender does |
|-|-|
| 200 | Delivered |
| `UNREGISTERED` (404): the app is gone, alerts are off, or the ID never was one | Deletes the phone |
| 400 that names `message.fid`, `SENDER_ID_MISMATCH` (403) | Deletes the phone, with a guard: when two or more phones, and most of the run, fail alike, all of them are kept |
| Any other 400 (a message that is too long, too) or 403 | A setup problem. Puts the phone back for 15 minutes, stops the run, logs an error |
| 401 | One new login per run, then tries once more, then as a setup problem |
| 429, 5xx | Tries again 15 minutes later, inside the hour |
| No answer in 10 seconds | Counts as sent. Starts no new sends this run |

   Checked against Google's live answers on Dec 30, 2026 (`worker/scripts/fcm-test.mjs answers`). A bad ID gets 404 `UNREGISTERED`. A message over 4 KB gets a 400 that names no field.
9. **Room:** 10,000 Android phones, with a warning in the log at 8,000. At 1,000, one address could push real phones off the list in under two hours.
10. **Logs:** their own names, `android morning edition` and `android breaking story`.
11. **Settings:** one secret, `FCM_SERVICE_ACCOUNT`. The project ID is inside it. Without it Android sends nothing and logs that when a phone is due.
12. **`android_v2`,** Google's newer message format, is a preview in December 2026. Not used. Checked again in step 9.

### 11.3 What Nikhil sets up, one step at a time (step 10)

Done Dec 30, 2026. The Firebase project (Analytics on, 11.4), two Android apps in it (`com.omspark.clearnews` and `.debug`), `google-services.json`, and a service account that can only manage messaging (role "Firebase Cloud Messaging API Admin"), not Firebase's default full-access one. Both files go in `~/.secrets/firebase/`. If Google refuses to create the key, that is an organization policy, and we stop and look.

### 11.4 Counting use (Nikhil, Dec 30, 2026)

**From 2.3.0 the app also sends six counts of its own (Nikhil, Dec 31, 2026): [analytics.md](analytics.md).** This is what 2.2.0 does:

The Android app has Google Analytics, through the same Firebase project. Only its automatic counts: installs, openings, time in the app, app version, phone type, country, and alerts received or tapped. Not which stories or searches. The advertising ID and everything for ads are off, and the ad permissions are taken out of the app. The test copy counts nothing. Neither does a phone whose time zone is in Europe, where an app has to ask first (`Counting.kt`). Google deletes events after 2 months and a copy's number 14 months after its last use (Analytics, Data retention). Google signals is off. The privacy page, the store text and the data safety form say so.

## 12. Look and access

- Every tap area is at least 48 dp. Every icon button has a label. Switches, tabs and "Covered by" say their state to TalkBack.
- Text works at Android's largest font size. Rows stack instead of cutting words.
- Text contrast is at least 4.5:1 in both themes. Three pairs in today's look miss it: the selected tab (4.0), the search hint (4.4) and the web's "New" mark in dark (3.7). They become #1D4ED8 on #DBEAFE, a darker gray, and white on #2563EB. A script checks the colors as they appear, mixed ones and the reader's page included.
- The reader's headline is a heading. With TalkBack on, the story is the app's own text (section 8, item 14).
- The app is in English, so dates are too, whatever the phone's language. Times follow the phone's 12 or 24 hours.
- An app icon layer for Android's themed icons, from the same artwork.
- The start screen follows the app's theme on Android 12 and up, and the system's before that.

## 13. Words on screen

Everything comes from the iPhone app, the website or today's Android app, word for word, except these:

| Where | Text |
|-|-|
| Settings, all notifications off in Android | Notifications are off for ClearNews in Android Settings. |
| Settings, one kind off in Android | Breaking news is off in Android Settings. (Or "Morning edition is…") |
| The button under either | Open Android Settings |
| A link nothing can open | No app on this phone can open that link. |
| About, above the email address | Contact |
| Edit topics, at the top | Pick the sections shown under Today and their order. |

The first and third are the iPhone's with "Android" for "iOS". The last is the website's without its second sentence, "Saved in this browser only."

Drafted for Nikhil's OK when their step comes: the privacy and support pages (they name only iPhone and Apple today) and the Google Play listing.

## 14. Steps

Each step ends with its tests passing, an independent review with every finding fixed or answered, a commit and push, a note on the task and a checkpoint.

**Needs nothing from Nikhil**

1. **Tools and tests.** Versions, package name, GitHub checks, the test setup, `cn-` emulators and scripts on port 5578, F-Droid folders removed. *Done when* the old app looks and works the same on the new tools and a release build decodes production.
2. **Story loading.** Section 6. *Done when* each rule has a test that fails with the rule taken out, and a check decodes every tab on production.
3. **Navigation and layout.** Section 5's screens, back, edge to edge, colors, two columns. *Done when* back from the reader returns to the same place in the list (unless a new visit reloaded it), going to another tab and back keeps Today, and rotation keeps every screen.
4. **Today.** Section 7, items 1 to 5. *Done when* it matches the iPhone's Today side by side on the same stories.
5. **The reader.** Section 8. *Done when* one story from every source gives the same result and reason as the server, the same paragraph is on screen after rotation, a closed app returns to within one screen of it, a failed photo leaves no gap (Android 8 too), a killed page recovers, a test page with scripts runs none, and TalkBack reads a story from headline to end.
6. **Topics and new marks.** Section 9, added to Today and the cards. *Done when* the sections match the website's for the same stories and picks (`android/scripts/compare-topics.mjs`).
7. **Settings, About and access.** Sections 10 and 12. *Done when* the accessibility checks pass and every screen has been looked at in both themes, at normal and largest text, on a phone, a tablet and Android 8.
8. **Alerts in the app.** Section 11.1, with a fake Firebase. *Done when* every rule has a test, failures midway included, the app runs without Firebase's file, and the new settings and the offer pass step 7's checks.
9. **The server's Android side.** Section 11.2, with Google's answers faked. The exact request the iPhone's sender makes to Apple is recorded before the change and checked after it. *Done when* the iPhone's tests pass unedited, but for the one that uses "android" as its example of a wrong platform. The live checks (`verify.mjs`) and the runbook cover Android too. Pushed, not deployed.

**Needs Nikhil**

10. **Alerts, live.** Each part on his go:
    1. The Firebase project (section 11.3). The app gets an ID on Android 17 and Android 8 emulators, and a script on the Mac (`worker/scripts/fcm-test.mjs`) sends it one test alert directly. Alerts are turned off with the connection cut and on again with it back, and the test alert has to arrive after that too. The same script records Google's live error answers, and the server's table is corrected.
    2. The iPhone's log lines for two mornings are saved. Then the server change goes out alone, without Google's key, and the next two mornings have to match. No other server deploy goes out between step 9 and this one.
    3. The privacy and support pages, and the setting that keeps searches and article addresses out of the server's logs. Google's data safety answers are settled first, since the page has to match them.
    4. Google's key. *Done when* a morning edition from production reaches the signed release build, a tap opens the story, turning off removes the phone (seen in Cloudflare's own view of the Android table, read only), and one more iPhone morning matches.

    Test alerts go to one phone by script. The breaking news bar on production is never lowered for a test, since that would alert every iPhone reader. Breaking news on iPhone rests on its tests until the next big story.
11. **Release check.** The full test run on every emulator, a final independent review, a check of every claim against the build, the store text and screenshots. *Done when* the signed bundle is ready.
12. **Google Play.** With Nikhil: create the app, then its content forms (news declaration, privacy policy, data safety, ads, sign-in, content rating, audience, government, finance, health, trader status), countries, listing and review. The first upload goes to the internal test track, and an alert has to arrive there before production. *Done when* it is live.

## 15. Testing

- **Unit tests** on the Mac: loading, canceling, error texts, topics, visits, sign-up state, times, page building, decoding. The stories are made up, in the server's exact shape, and an optional check reads every tab from production with the app's own code. Network behavior is tested by standing in for the network inside OkHttp, so no extra library is needed.
- **UI tests** on emulators, one per promise, with made-up stories so nothing depends on the day's news.
- **A new test must fail without its rule.**
- **Accessibility checks** on every main screen in both themes. They need Android 14 or later and don't see inside the reader's page, so TalkBack is walked through the reader by hand.
- **A screenshot sweep:** every screen, both themes, normal and largest text. Every picture gets looked at.
- **Emulators:** Android 17 phone, Android 8 phone, tablet (resized to stand in for a foldable). All named `cn-`, port 5578. Never another app's, never Nikhil's phone.
- **16 KB pages:** the native libraries in the release bundle are checked, without an extra emulator.
- **What only a real phone can show** goes on a list for Nikhil, if he wants it.

## 16. Asked first, each time

Server deploys and secrets. New libraries beyond the table in 4.1. New text beyond section 13. Anything in Play Console or Firebase. Anything that costs money. Changes to the iPhone app.

## 17. Not in this release

- A home screen widget, reading offline, and opening ClearNews links straight in the app.
- Any change to the iPhone app or to what the server sends it.
