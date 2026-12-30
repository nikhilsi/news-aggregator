# NOW: Current Priorities

**Last Updated**: December 30, 2026

Shipped work lives in CHANGELOG.md; this file looks forward only.

## Now

**Open tasks** (CenterEye, area clearnews, Dec 30, 2026): #426, #503, #417, #501, #502, #799. One idea: #424.

**Android** (#426 the app, #503 Google Play) is the current work, since Dec 28. The comparison with iPhone 2.1 and the open questions: `docs/reviews/2026-12-28-android-vs-iphone-2.1.md`.

Decided (Nikhil, Dec 2026):
- Google Play only, as a new app in the OmSpark LLC organization account. No GitHub APK, no F-Droid. This replaces the Nov 10 plan.
- Package `com.omspark.clearnews` (working direction).
- Google holds the app signing key. The existing `clearnews` keystore is the upload key.
- The nikhil@omspark.com Google account owns the Firebase project too.
- Alerts work as on iPhone, through Firebase: the morning edition and breaking news.
- Keep the old app. Rebuild the reader, the navigation and the story loading. Fix the rest in place. There are no Android users, so nothing has to carry over.
- Launch on Google Play with the reader view, declared as a news aggregator. If Google rejects it, Android opens stories in the browser instead.
- This release: everything in iPhone 2.1, plus topic sections and "new since your last visit" as on the web.
- Version 2.2.0, so 2.2 means the same features on both phones.
- A release is a signed bundle built on the Mac and uploaded in Play Console. The tag-triggered release workflow is gone.

Order of work:
1. Done Dec 28: the build, steps 1 to 9 of `docs/android-spec.md`.
2. Done Dec 30: step 10. The Firebase project, Android alerts live on the server (3.9.0), Google Analytics in the app, the privacy page.
3. Done Dec 30: the signed bundle, and most of step 12. The app is in Play Console with its store page and forms, and 2.2.0 is on the internal test track.
4. Done Dec 30: the final independent review, its findings fixed (build 2), and the content rating (Everyone 10+ in the US). Sent for Google's review at 12:18 PM PT, every country, on Nikhil's go. It goes live by itself when Google approves it. He chose to send it without the alert test on a copy installed from Play.
5. **Next:** Google's answer (up to 7 days; look at Publishing overview, and mail goes to nikhil@omspark.com). The iPhone's log lines of Dec 31 are compared with the five mornings before (4:00 AM: due 1, sent 1; 7:00 AM: due 3, sent 3).
6. Once live: the Google Play link on the website and in the README, and the status in the docs.

Asked first each time: new libraries beyond Jetpack, AndroidX and Firebase, new text people will see, and anything that costs money.

**Watch, no task**
- The `breaking story` log lines for a few days. On Nov 9 nothing reached 5 outlets while fresh (Boeing's job cuts and the Massie articles had 3). Lower the bar to 4 (`BREAKING_MIN_OUTLETS` in `worker/wrangler.jsonc`, then deploy) if real stories keep missing.
- The `morning edition` log lines: sends, failures, removals.
- The six sources added on Nov 5 (3.6.1) in `/api/v1/status`, then a full `measure-reader.mjs run`.
- The hourly briefs (each is logged; `worker/scripts/replay-brief.mjs` reruns any of them): repeats in Today, outlet balance, US politics coverage, the weak local story that sometimes fills slot 10, and Today shrinking to 9 when a picked story falls out of its source's newest 30.

**iPhone 2.2** (#799, #501, #502) is in work since Dec 30, on Nikhil's go ("make sure that iphone app is also kept up to date"):
1. The three loading bugs: a tab that stops at 20 stories, tabs missing after an offline start, a failed refresh that clears Today.
2. Topic sections under Today and "new since your last visit", in Android's phone design and words.
3. The About line, and the App Store text rewritten like the Google Play text. The privacy page's lines on topics and visits then cover the iPhone too.
4. Asked first: the App Store text, the TestFlight build with its What to Test text, and the App Store submission.

**After that:** a stale-feed alert (#417, P2). Today nothing tells Nikhil when a source stops updating. Since at least Dec 28 Positive News, Kotaku and Frommer's answer 403 and have no stories.

**Parked:** #424 (the feed's own text when a page can't be read; only when a measurement shows a source cut short).

**Shipped recently** (details in CHANGELOG): Nov 10: iOS 2.1 on the App Store (#425), with Today, "Covered by", the reader fixes, the morning edition and breaking news. Nov 9: the iOS morning edition (#435, 3.7.0), breaking news (#487, 3.8.0), the privacy page and App Store prerequisites (#488). Nov 6: reader cleanup and Today's outlet count (#453, 3.6.2 and 3.6.3). Nov 5: the reader measurement script (#436), iOS 2.1's Must items, sources that never open replaced (3.6.1). Nov 1: the move to Cloudflare (#400), India cleanup (#413), #414 steps 1 to 3, the reader (#423), Fox politics and CNBC Business feeds (#416).

## Ruled decisions that govern next steps

- A source whose stories don't open in the reader goes, and gets a replacement that does (Nikhil, Nov 5): "its a stupid experience to have sources that dont show the story." Every candidate is tested through production's reader first.
- General keeps a balance of right- and left-leaning outlets (Fox News and NPR News today).
- Hindi and other non-Latin headlines stay hidden in every tab.
- Privacy is not a design driver (Nikhil, Nov 1): don't lead with privacy or tracking arguments; when a feature changes what the privacy page or terms say, update them. The Android app has Google Analytics, its automatic counts only (Dec 30). The website and the iPhone app have none.
- Personalization is explicit (topics the reader picks), not learned from clicks (#414).
- No AI-written text on screen: AI groups, labels and ranks; every word shown is the publisher's.
- Today is an hourly edition. Deals, betting, quizzes, listicles and celebrity items are dropped from every tab; how-to, opinion and features stay in tabs but never reach Today.
- Notifications (Nov 9): push from the server, off until the reader turns them on, on the phone's own clock. The morning edition at the reader's time; breaking news at most once a day, never 10 PM to 7 AM, bar 5 outlets and a news article of importance 4 or 5. Android gets the same through Firebase. Testers are Nikhil and Urmila.
- Google Play text is written in plain sentences of its own (Nikhil, Dec 30). The App Store still has the older text. Whether it follows is his call.
- EU: not a trader under the Digital Services Act (Nov 9; set since Nov 6, account-wide, covers GitaVani too).
- App Store text gets a pass for AI tells before any submission (Nov 9). App Store submission and release each need Nikhil's go.
- GitaVani shares the Apple developer account. Its Claude Code session and ClearNews's coordinate App Store Connect and phone use by cross-session message.

## Later (no task yet; give one a task before starting it)

- **On-device controls** (needs an iOS release): mute a source or topic, "less like this", stored on the phone.
- **Web smart sharing**: match Android's formatted share text with a ClearNews reader link.
- **iOS**: image caching if AsyncImage flicker shows; iPad layout.
- **Web notifications**: browser push was left out of #435 (apps only).
