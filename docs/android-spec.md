# ClearNews for Android: how it works

The rules the Android app follows, and its side of the server. The code cites these sections by number, and the iPhone app follows sections 6 and 9 too, with a few differences ([ios/README.md](../ios/README.md)). That is why some numbers are missing: the finished parts (the goal, the decisions, the steps) are in git's history ([how to read them](archive/README.md)).

Build, test and release: [the app's README](../android/ClearNews/README.md). The server and its API: [cloudflare-architecture.md](cloudflare-architecture.md). Alerts on both platforms: [notifications.md](notifications.md).

## 3. Level with the iPhone

- The iPhone's Swift code is the reference for behavior, text and order.
- The web's code is the reference for topic sections and new marks (`TopicSections.tsx`, `topics.ts`, `visits.ts`).
- Every word of news on screen is the publisher's.

**Where Android differs on purpose**

| Piece | iPhone | Android | Why |
|-|-|-|-|
| Share | The publisher's address | Headline, outlet, time and a ClearNews reader link | It is better, and Android has it already |
| Reader page | A native header above a web view that reports its height | One web page that scrolls itself, with scripts off | Simpler and safer. Zoom works |
| Back | No back button | Back from another tab or a search goes to Today. Back from Today leaves the app | Android's habit |
| Alerts address | Apple's push token | Firebase's installation ID | Google deprecated tokens in June 2026 |
| Phone without Google Play services | Not applicable | No Notifications section and no offer | Firebase can't reach it |

## 4. Platform

### 4.1 Versions

The libraries and tools are in `gradle/libs.versions.toml`, each at its latest stable version on Dec 28, 2026. Gradle's own is in `gradle/wrapper/gradle-wrapper.properties`, and the SDK levels are in `app/build.gradle.kts`.

### 4.2 Build

1. The app is `com.omspark.clearnews`. The debug build is `com.omspark.clearnews.debug`, so both fit on one phone.
2. Android's Gradle plugin has Kotlin built in. Bytecode target 17. Gradle runs on Homebrew's `openjdk@17`.
3. There are no ProGuard rules of our own. The libraries ship theirs.
4. **Firebase's values without its Gradle plugin.** The build reads `google-services.json` if it is there and writes four string resources: `google_app_id`, `project_id`, `google_api_key`, `gcm_defaultSenderId`. The entry is picked by package name, since the debug app has its own. The file stays out of the public repo. Without it the app builds and runs, hides alerts and counts nothing. `bundleRelease` stops without it, so a store build can't ship that way.
5. Every call to the API sends the user agent `ClearNewsAndroid/<version>`, so the server's logs can tell Android apart.

### 4.3 Checks on GitHub

`android-check.yml`: on every push to main that touches `android/`, it runs the unit tests and lint, builds the UI tests and builds a release with no keystore. It uploads nothing.

### 4.4 Rules that come with target 37

- Content draws edge to edge. Every screen handles the system bars, the keyboard and a display cutout, once each.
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
| `Alerts` | The switches and what to send the server (section 11) |
| `Counts` | The six counts ([analytics.md](analytics.md)) |
| `AppSettings` | Theme, reader text size, topics |

**Screens (Navigation Compose, typed routes):** Home, Settings, About, Edit topics, Reader.
- Home and Settings have the bottom bar. The highlighted item comes from the current screen, never from a separate variable.
- The reader's route carries the address, headline, outlet, photo and date, and where the story was opened from. These, the chosen tab and the submitted search survive Android closing the app in the background.
- A tap on screen opens something only while its screen is active, so a double tap opens one story. A tapped alert is not held to that (section 11.1).
- Rotation, folding and resizing don't rebuild the activity. Other changes, such as the system's font size, do.

**Tests replace five parts** before they open the app (`ClearNewsApplication`): the server calls, the clock, the counts, the alerts and whether TalkBack is on. So the app needs no test hooks of its own.

**Backup.** Android backs up theme, text size and topics. The notification and visit records are left out, since they belong to one phone.

## 6. Story loading

Rules for `FeedLoader`:

1. A new tab, search or refresh cancels the request before it, down to the network call. Starting a new load also turns "loading more" off. The canceled request then changes nothing and is never shown as an error.
2. A new tab or search shows placeholders and starts at the top. Today is the exception: its list, topic sections and place stay in memory while another tab or a search shows. Going back to it shows them at once.
3. A pull to refresh keeps the list on screen and shows the refresh indicator. If it fails, the list stays and rule 9's text shows as a short message at the bottom.
4. The next page loads when the third row from the end shows. If it fails, the end of the list shows Retry, and only Retry asks again. If a page adds nothing new, the loader asks for the next one.
5. A story already in the list is skipped when a later page repeats its address.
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
- Cards show the "New" mark. As on iPhone, "Covered by" and the Fox and NPR marks appear in Today and in topic sections, not on cards.
- Windows 600 dp and wider show cards in two columns.
- Every selected state is ClearNews blue. Every Material color role is set, so Android's own lavender can't show up in a dialog.

**Today** shows on the first tab when the server sends `brief_at` and there is no search. Otherwise the tab shows cards. From `TodayView.swift`:

1. Header: "Today", the date ("Monday, December 28"), the chips "10 stories" ("1 story" for one) and "updated 5m ago", and, when there are any, "3 new since your last visit". Times update every minute.
2. Rows in the server's order: number, headline (3 lines, more at the largest text sizes), outlet and time, the "New" mark, the Fox and NPR marks, "Covered by N outlets", and a 64 dp photo that disappears if it fails.
3. **Fox and NPR marks** when the story's first topic is `us_politics`: a filled dot and "Fox" when Fox News covered it, an empty dot and "Fox: not yet" when it hasn't. The same for NPR News.
4. **"Covered by N outlets"** when other outlets have the story. N counts this one too. Closed, it lists the outlet names on one line. Open, each headline opens in the reader.
5. The finish line: "You're all caught up." in green, then "The next edition is due around 7:02 PM." or "The next edition is due shortly." Times follow the phone's 12 or 24 hour setting.
6. The one-time morning offer (section 11).
7. Topic sections (section 9).

Content is at most 700 dp wide, centered.

## 8. The reader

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
12. **Keeping the place.** Rotation and resizing keep the same page. After a theme change or after Android closes the app, the page loads again and goes to the same share of its length before it shows, so it doesn't jump. Photos without a known size can shift it a little.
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

- **Settings:** Appearance (theme), Notifications (section 11), Reader (text size), About ClearNews. 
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
7. **Pace:** five sends at a time, and no new sends after 40 seconds. The iPhone keeps one at a time and 10 seconds. That reaches roughly 70 to 450 phones for a breaking story.
8. **Answers:**

| Google's answer | What the sender does |
|-|-|
| 200 | Delivered |
| `UNREGISTERED` (404): the app is gone, alerts are off, or the ID never was one | Deletes the phone |
| 400 that names `message.fid`, `SENDER_ID_MISMATCH` (403) | Deletes the phone, with a guard: when two or more phones, and most of the run, fail alike, all of them are kept |
| Any other 400 (a message that is too long, too) or 403 | A setup problem. Stops the run and logs an error. A morning edition is tried again after 15 minutes |
| 401 | One new login per run, then tries once more, then as a setup problem |
| 429, 5xx | A morning edition is tried again 15 minutes later, inside its hour. A breaking story isn't: it was that minute's |
| No answer in 10 seconds | Counts as sent. Starts no new sends this run |

   Checked against Google's live answers on Dec 30, 2026 (`worker/scripts/fcm-test.mjs answers`). A bad ID gets 404 `UNREGISTERED`. A message over 4 KB gets a 400 that names no field.
9. **Room:** 10,000 Android phones, with a warning in the log at 8,000. At 1,000, one address could push real phones off the list in under two hours.
10. **Logs:** their own names, `android morning edition` and `android breaking story`.
11. **Settings:** one secret, `FCM_SERVICE_ACCOUNT`. The project ID is inside it. Without it Android sends nothing and logs that when a phone is due.
12. **`android_v2`,** Google's newer message format, is a preview in December 2026. Not used.

### 11.3 Firebase

The project is `clearnews-963db`, with one entry per package. `google-services.json` and the service account file are in `~/.secrets/firebase/`. The service account can only manage messaging.

### 11.4 Counting use

[analytics.md](analytics.md).

## 12. Look and access

- Every tap area is at least 48 dp. Every icon button has a label. Switches, tabs and "Covered by" say their state to TalkBack.
- Text works at Android's largest font size. Rows stack instead of cutting words.
- Text contrast is at least 4.5:1 in both themes. `ThemeTest` checks the colors as they appear, mixed ones and the reader's page included.
- The reader's headline is a heading. With TalkBack on, the story is the app's own text (section 8, item 14).
- The app is in English, so dates are too, whatever the phone's language. Times follow the phone's 12 or 24 hours.
- An app icon layer for Android's themed icons, from the same artwork.
- The start screen follows the app's theme on Android 12 and up, and the system's before that.

## 13. Words on screen

Everything is the same as in the iPhone app or on the website, word for word, except these:

| Where | Text |
|-|-|
| Settings, all notifications off in Android | Notifications are off for ClearNews in Android Settings. |
| Settings, one kind off in Android | Breaking news is off in Android Settings. (Or "Morning edition is…") |
| The button under either | Open Android Settings |
| A link nothing can open | No app on this phone can open that link. |
| About, above the email address | Contact |
| Edit topics, at the top | Pick the sections shown under Today and their order. |

The first and third are the iPhone's with "Android" for "iOS". The last is the website's without its second sentence, "Saved in this browser only."

## 15. Testing

- **Unit tests** on the Mac: loading, canceling, error texts, topics, visits, sign-up state, times, page building, decoding. The stories are made up, in the server's exact shape, and an optional check reads every tab from production with the app's own code. Network behavior is tested by standing in for the network inside OkHttp, so no extra library is needed.
- **UI tests** on emulators, one per promise, with made-up stories so nothing depends on the day's news.
- **A new test must fail without its rule.**
- **Accessibility checks** on every main screen in both themes. They need Android 14 or later and don't see inside the reader's page, so TalkBack is walked through the reader by hand.
- **A screenshot sweep:** every screen, both themes, normal and largest text. Every picture gets looked at.
- **Emulators:** Android 17 phone, Android 8 phone, tablet (resized to stand in for a foldable). All named `cn-`, port 5578. Never another app's, never Nikhil's phone.
- **16 KB pages:** the native libraries in the release bundle are checked, without an extra emulator.
