# NOW: Current Priorities

**Last Updated**: December 30, 2026

Shipped work lives in CHANGELOG.md; this file looks forward only.

## Now

Nothing is being built. Both apps wait for the stores.

| What | Where it stands (Dec 30, 2026) | Tasks |
|-|-|-|
| Android 2.2.0 | In Google's review since 12:18 PM PT. Goes live by itself, in every country. Up to 7 days | #426, #503 |
| iPhone 2.2 | In Apple's review since 1:24 PM PT. Goes live by itself | #799, #501, #502 |
| Website and server | Live, 3.10.1 | none |

**To do, in order**
1. Dec 31, after 7:00 AM PT: compare the iPhone's `morning edition` log lines with the five mornings before (4:00 AM: due 1, sent 1; 7:00 AM: due 3, sent 3).
2. When Android is live: Google's badge on the website in place of "coming soon" (`web/src/components/AppBadge.tsx`), the link in the README, and the new text from `playstore/metadata/` in Play Console (Nikhil approved it). Close #426 and #503.
3. When iPhone 2.2 is live: close #799, #501 and #502.
4. After both: the version and status in CURRENT_STATE.md and in the cards product-status, app-store-accounts and clearnews-behavior.

If Google rejects the reader view, Android opens stories in the browser. Then resubmit (Nikhil, Dec 28).

**Parked:** #424, the feed's own text when a page can't be read.

## Ruled decisions that govern next steps

- No alert for sources that stop working (Nikhil, Dec 30, on #417): "no need for that. over engineering." `verify.mjs` shows it when run by hand.
- A source whose stories don't open in the reader goes, and gets a replacement that does (Nikhil, Nov 5): "its a stupid experience to have sources that dont show the story." Every candidate is tested through production's reader first.
- General keeps a balance of right- and left-leaning outlets (Fox News and NPR News today).
- Hindi and other non-Latin headlines stay hidden in every tab.
- Privacy is not a design driver (Nikhil, Nov 1): don't lead with privacy or tracking arguments; when a feature changes what the privacy page or terms say, update them. The Android app has Google Analytics, its automatic counts only (Dec 30). The website and the iPhone app have none.
- Personalization is explicit (topics the reader picks), not learned from clicks (#414).
- No AI-written text on screen: AI groups, labels and ranks; every word shown is the publisher's.
- Today is an hourly edition. Deals, betting, quizzes, listicles and celebrity items are dropped from every tab; how-to, opinion and features stay in tabs but never reach Today.
- Notifications (Nov 9): push from the server, off until the reader turns them on, on the phone's own clock. The morning edition at the reader's time; breaking news at most once a day, never 10 PM to 7 AM, bar 5 outlets and a news article of importance 4 or 5. Android gets the same through Firebase. Testers are Nikhil and Urmila.
- Both stores share one text in short plain sentences, approved by Nikhil on Dec 30. Store and privacy text need not be over-precise: "most humans dont read or index on these."
- Android is on Google Play only. No GitHub APK, no F-Droid. A release is a signed bundle built on the Mac and uploaded in Play Console.
- The iPhone app, the Android app and the website stay level with each other (Nikhil, Dec 30).
- EU, on the App Store: not a trader (Nov 9). On Google Play the OmSpark account is a trader (Dec 8).
- Store text gets a pass for AI tells before any submission (Nov 9). Submissions to either store need Nikhil's go. New text that people see needs his OK.
- GitaVani shares the Apple developer account. Its Claude Code session and ClearNews's coordinate App Store Connect and phone use by cross-session message.

## Later (no task yet; give one a task before starting it)

- **On-device controls** (needs an iOS release): mute a source or topic, "less like this", stored on the phone.
- **Web smart sharing**: match Android's formatted share text with a ClearNews reader link.
- **iOS**: image caching if AsyncImage flicker shows; iPad layout.
- **Web notifications**: browser push was left out of #435 (apps only).
