# Alerts: the morning edition and breaking news

How alerts work on iPhone and Android. Both are off until the reader turns them on. The website has none.

The thinking behind the design, the test of Apple's service and the sources: [the original design](archive/2026-11-435-notifications-design.md) (Nov 9, 2026). Android's own side, in the app and on the server: [android-spec.md](android-spec.md), section 11.

Code comments cite the sections below by number.

## 1. What the reader gets

| | Morning edition | Breaking news |
|-|-|-|
| What | Today's count and top story | One alert when many outlets cover a big story at once |
| When | At the time the reader picks (7:00 AM first), on the phone's own clock | 7 AM to 10 PM on the phone's clock, at most once in 20 hours |
| Title | Today: 10 stories | Breaking: covered by 6 outlets |
| Text | The outlet and its headline | The outlet and its headline |
| A tap | Opens the story, with Today behind it | The same |

Every word of news is the publisher's. The switches are in Settings. One line at the end of Today offers the morning edition, once.

## 2. Signing up

`POST /api/v1/notifications` (`worker/src/api.ts`). The app sends its whole state every time, and the server replaces that phone's row.

```json
{ "platform": "ios", "token": "...", "tz": "America/Los_Angeles", "morning": "07:00", "breaking": true }
```

- `platform` is `ios` or `android`. `token` is Apple's push token (hex, 64 to 200 characters) or Firebase's installation ID (16 to 64 letters, digits, `-` and `_`).
- `tz` is a named time zone. Offsets such as `+05:30` are refused.
- `morning` is `HH:MM`, or `null` for off. `breaking` can be left out, which means off.
- With both off, the row is deleted, whatever the time zone says.
- Answers: `204` when saved. `422` for bad input, `413` over 2 KB, `415` when it isn't JSON, `429` over 10 a minute, `503` when the list is full.
- JSON only, so a web page can't sign up its visitors.

**The list** is in the Refresher's SQLite storage: `devices` for iPhones, at most 1,000, and `android_devices`, at most 10,000. A full list replaces the oldest phone that never had a delivery. There are no accounts. A made-up token is deleted on its first send.

The tables are in the existing Durable Object on purpose. A new class would block `wrangler rollback`.

**A new time starts the day fresh,** so moving 22:00 to 07:00 doesn't skip the next morning. Not while the new time's hour is open: moving 7:00 to 7:05 at 7:10 doesn't send it twice.

## 3. The iPhone app

`NotificationService.swift`. It sends its state when a switch or the time changes, when the time zone or the permission changes, and otherwise at most once a day when the app opens. It asks iOS for the token each time and keeps no copy. This also repairs a row the server lost, or an "off" that never arrived.

Alerts work in TestFlight and App Store builds only. Builds from Xcode get none.

## 4. The morning edition

`worker/src/notify/morning.ts`, each minute.

1. **Who is due:** the phone's clock is at the chosen time or up to 60 minutes after, and it had no edition in the last 20 hours.
2. **Without a brief** under 6 hours old, nothing goes out. The phones stay due inside their hour.
3. **Each phone is claimed before its send.** A crash loses a morning. It never sends one twice.
4. **Sending** to Apple stops after 10 seconds. The rest go out in the next minute. Apple drops an alert it couldn't deliver within two hours.
5. An alert over 3,500 bytes loses its address, and a tap opens Today.

**Apple's answers**

| Answer | What the server does |
|-|-|
| `200` | Notes the delivery |
| Any `410` | Deletes the phone |
| `400 BadDeviceToken`, `400 DeviceTokenNotForTopic` | Deletes the phone, with a guard: when most of a minute's sends fail alike and two or more of those phones had a delivery before, they are kept |
| `403 ExpiredProviderToken` | Signs a new login and tries once more |
| Other `403`, `400 BadTopic`, `400 TopicDisallowed`, `400 MissingTopic` | A setup problem. Stops this minute and logs an error. The phone is kept |
| `429`, any `5xx` | Tries again 15 minutes later, inside the hour |
| No answer in 5 seconds | Counts as sent, and stops this minute |
| Anything else | Logs it and keeps the phone |

Apple's login is signed with `APNS_KEY`, kept in SQLite and renewed after 50 minutes.

## 5. Breaking news

`worker/src/notify/breaking.ts`, each minute.

- **A story** is every article the server grouped together, from all outlets. The feed keeps those with 3 or more (`feed.stories`, never served).
- **The bar:** 5 outlets, the first article under 6 hours old, and at least one article labeled news with importance 4 or 5. The numbers are the variables `BREAKING_MIN_OUTLETS` and `BREAKING_MIN_IMPORTANCE` in `wrangler.jsonc`.
- **The headline** is from the article with the highest importance, then the newest.
- **Decided once.** The story's addresses are remembered for 3 days, so it doesn't alert twice. After 2 quiet days a story can count as new.
- **No fitting article yet:** while some of its articles have no labels, the story waits. Once all have them, it is skipped.
- **At night** nothing goes out. The morning edition has those stories. Apple and Google also drop a late breaking alert at 10 PM on the phone's clock.
- **No second tries.** The story was that minute's.

## 6. Logs

One line when something was due or decided: `morning edition`, `breaking story`, `android morning edition`, `android breaking story`. `node scripts/alerts-log.mjs` lists the last 5 days. Breaking stories are decided and logged even when no iPhone has them on, which is how the bar can be tuned.
