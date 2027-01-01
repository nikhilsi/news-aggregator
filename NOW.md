# Now

What is live, what is being worked on, what comes next, and what is known to be imperfect. Finished work is in the [CHANGELOG](CHANGELOG.md).

**Last updated:** December 31, 2026

## Live

| Part | Version | Since |
|-|-|-|
| Website and server | 3.11.1 | Dec 31, 2026 |
| iPhone and iPad | 2.2 (build 7) | Dec 30, 2026, 9:23 PM PT |
| Android | 2.2.0 (versionCode 2) | Dec 30, 2026, 8:07 PM PT |

All three have the same features, but the website has no alerts. The six counts ([docs/analytics.md](docs/analytics.md)) are on the website now and come to the apps with 2.3.

## In progress: version 2.3 of both apps (#805)

| App | Where it stands |
|-|-|
| iPhone 2.3 (build 8) | In Apple's review since Dec 31, 5:19 PM PT. Goes live by itself |
| Android 2.3.0 (versionCode 3) | In Google's review since Dec 31, about 5:35 PM PT. Goes live by itself |

When each is live:

1. A CHANGELOG entry, the table above, and the dates in `docs/analytics.md`.
2. The CenterEye cards product-status, app-store-accounts and clearnews-behavior.
3. After both: close #805, and look at the first visits with Nikhil.

## Known issues

- **Some repeats stay two cards.** Stories are grouped by meaning at 0.75, which misses some. Lower numbers merged stories that had nothing to do with each other.
- **Today can show one long story twice,** as two events that are far apart in meaning.
- **Today can drop to 9 stories** late in the hour, when a picked story falls out of its source's newest 30. The next edition fills it.
- **Physical AI is thin.** It also takes robotics stories from every other source.
- **A publisher can start blocking the reader at any time.** The story then says so and links to the original. `worker/scripts/measure-reader.mjs` finds it.
- **Small gaps in the reader:** the first paragraph is missing on some Atlas Obscura places and the odd Substack or Scientific American post.
- **The website can show a new edition up to 5 minutes late,** since lists are cached that long. The refresh button skips the cache.
- **Website topic picker:** unticking a topic with the keyboard moves the focus to the page.

## Later

No task yet. Give one a task before starting it.

- **Mute a source or topic,** or "less like this", kept on the phone.
- **Sharing from the website** with Android's text and a ClearNews link.
- **Alerts in the browser.** Left out on purpose when the apps got theirs.
- **iPhone:** a photo cache of our own, if photos flicker.
