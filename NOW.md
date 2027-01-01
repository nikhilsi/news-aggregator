# NOW: Current Priorities

**Last Updated**: December 31, 2026

Shipped work lives in CHANGELOG.md; this file looks forward only.

## Now

Both apps are live. Analytics is being added (#805): it is on the website, and version 2.3 of both apps is built.

| What | Where it stands (Dec 31, 2026) |
|-|-|
| iPhone 2.2 | Live on the App Store since Dec 30, 9:23 PM PT |
| Android 2.2.0 | Live on [Google Play](https://play.google.com/store/apps/details?id=com.omspark.clearnews) since Dec 30, 8:07 PM PT |
| Website and server | Live, 3.11.0, with the six counts |

**Version 2.3 of both apps (#805)**

Built, tested and reviewed. Nothing has been sent to a store. In this order, on Nikhil's go:

1. Deploy the website, for the privacy page that covers the apps' counts.
2. iPhone 2.3 (build 8): `ios/scripts/testflight-upload.sh`, the new text from `appstore/metadata/`, and the App Privacy answers in App Store Connect (they have to match `PrivacyInfo.xcprivacy`: Device ID, Product Interaction and Coarse Location, for analytics, not linked, no tracking). Then submit.
3. Android 2.3.0 (versionCode 3): the bundle, the new text from `playstore/metadata/`, and a look at the data safety form. Then submit.

## Ruled decisions that govern next steps

- No alert for sources that stop working (Nikhil, Dec 30, on #417): "no need for that. over engineering." `verify.mjs` shows it when run by hand.
- A source whose stories don't open in the reader goes, and gets a replacement that does (Nikhil, Nov 5): "its a stupid experience to have sources that dont show the story." Every candidate is tested through production's reader first.
- General keeps a balance of right- and left-leaning outlets (Fox News and NPR News today).
- Hindi and other non-Latin headlines stay hidden in every tab.
- Privacy is not a design driver (Nikhil, Nov 1): don't lead with privacy or tracking arguments; when a feature changes what the privacy page or terms say, update them. The Android app has Google Analytics, its automatic counts only (Dec 30).
- The aim (agreed with Nikhil, Dec 31): the reader is caught up, in as few taps and minutes as possible. "Not waste their time clicking. Do MORE with LESS."
- Better anonymous analytics are wanted, to see how close we are to that aim (Nikhil, Dec 31, idea #805). The main number: visits that end with "You're all caught up", and the taps it took. The six counts are in `docs/analytics.md`: the website first, then both apps. "Baby steps."
- Personalization is explicit (topics the reader picks), not learned from clicks (#414).
- No AI-written text on screen: AI groups, labels and ranks; every word shown is the publisher's.
- Today is an hourly edition. Deals, betting, quizzes, listicles and celebrity items are dropped from every tab; how-to, opinion and features stay in tabs but never reach Today.
- Notifications (Nov 9): push from the server, off until the reader turns them on, on the phone's own clock. The morning edition at the reader's time; breaking news at most once a day, never 10 PM to 7 AM, bar 5 outlets and a news article of importance 4 or 5. Android gets the same through Firebase. Testers are Nikhil and Urmila.
- Both stores share one text in short plain sentences, approved by Nikhil on Dec 30. Store and privacy text need not be over-precise: "most humans dont read or index on these."
- Android is on Google Play only. No GitHub APK, no F-Droid. A release is a signed bundle built on the Mac and uploaded in Play Console.
- The iPhone app, the Android app and the website stay level with each other (Nikhil, Dec 30).
- EU, on the App Store: not a trader (Nov 9). On Google Play the OmSpark account is a trader (Dec 8).
- "What's new" text is short and about the reader, with no analytics words (Nikhil, Dec 31: "very cut and dry"). For 2.3 he picked: "We made some changes behind the scenes. They help us get you to your news faster."
- Store text gets a pass for AI tells before any submission (Nov 9). Submissions to either store need Nikhil's go. New text that people see needs his OK.
- GitaVani shares the Apple developer account. Its Claude Code session and ClearNews's coordinate App Store Connect and phone use by cross-session message.

## Later (no task yet; give one a task before starting it)

- **On-device controls** (needs an iOS release): mute a source or topic, "less like this", stored on the phone.
- **Web smart sharing**: match Android's formatted share text with a ClearNews reader link.
- **iOS**: image caching if AsyncImage flicker shows; iPad layout.
- **Web notifications**: browser push was left out of #435 (apps only).
