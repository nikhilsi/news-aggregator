# Current State

What is live, and what is known to be imperfect. What comes next: [NOW.md](NOW.md). What changed when: [CHANGELOG.md](CHANGELOG.md).

**Last updated:** December 31, 2026

## Live

| Part | Version | Since |
|-|-|-|
| Website and server, [getclearnews.com](https://getclearnews.com) | 3.11.1 | Dec 31, 2026 |
| iPhone and iPad, [App Store](https://apps.apple.com/app/id6759177704) | 2.2 (build 7) | Dec 30, 2026, 9:23 PM PT |
| Android, [Google Play](https://play.google.com/store/apps/details?id=com.omspark.clearnews) | 2.2.0 (versionCode 2) | Dec 30, 2026, 8:07 PM PT |

iPhone 2.3 and Android 2.3.0 are in review.

## What it does

| Feature | Website | iPhone | Android |
|-|-|-|-|
| Today: about 10 stories, a new edition every hour | Yes | Yes | Yes |
| "Covered by N outlets", and the Fox and NPR marks | Yes | Yes | Yes |
| Topic sections the reader picks, and "New" marks | Yes | Yes | Yes |
| A tab per category, Latest, and search | Yes | Yes | Yes |
| The reader, in light and dark | Yes | Yes | Yes |
| Morning edition and breaking news alerts | No | Yes | Yes |
| The six counts ([docs/analytics.md](docs/analytics.md)) | Yes | From 2.3 | From 2.3.0. 2.2.0 has Google's automatic counts only |

How each part works: [the server](docs/cloudflare-architecture.md), [alerts](docs/notifications.md), [the website](web/README.md), [iPhone](ios/README.md), [Android](docs/android-spec.md).

## Sources

51 sources in 15 categories, from `worker/src/sources.ts`. Each shows its newest 30 items from the last 7 days. The tabs in the order the apps show them, after Today and Latest:

| Category | Sources | Count |
|-|-|-|
| AI | The Decoder, Ars Technica AI, Latent Space, Simon Willison, Google DeepMind | 5 |
| Physical AI | The Robot Report, IEEE Spectrum Robotics, TechCrunch Robotics | 3 |
| Space | NASASpaceflight, Ars Technica Space, Universe Today, NASA | 4 |
| Technology | The Verge, Wired (deals and buying guides skipped), Ars Technica Tech | 3 |
| Science | Ars Technica Science, New Scientist, Scientific American, Quanta Magazine | 4 |
| General | Fox News (politics feed), NPR News (kept balanced right and left), DW World (world news), 10 each | 3 |
| Local (Seattle) | GeekWire, KIRO 7, Cascade PBS | 3 |
| India | The Indian Express (15 at most, live blogs skipped), India Today, Scroll.in, The Hindu | 4 |
| Finance | CNBC (Business feed), ABC News (AP business wire), The Guardian Business (US edition) | 3 |
| Feel Good | Good News Network, The Optimist Daily, Sunny Skyz, Reasons to be Cheerful, DailyGood | 5 |
| Entertainment | IndieWire, Polygon, Variety, Eurogamer | 4 |
| Health | NPR Health, The Conversation (health) | 2 |
| Sports | CBS Sports (betting items skipped) | 1 |
| Offbeat | Atlas Obscura, JSTOR Daily, Popular Science (10 at most, shopping posts skipped) | 3 |
| Travel | Condé Nast Traveler, The Guardian Travel, Matador Network, Go World Travel | 4 |

Sources that are off, and why, are in the comments of `sources.ts`. Tested spares: [the Dec 30 replacements](docs/archive/reviews/2026-12-30-source-replacements.md). The apps build their tabs from the server, so a new tab needs no release.

## Known issues

- **Some repeats stay two cards.** Stories are grouped by meaning at 0.75, which misses some. Lower numbers merged stories that had nothing to do with each other.
- **Today can show one long story twice,** as two events that are far apart in meaning. The editor step is what keeps them apart.
- **Today can drop to 9 stories** late in the hour, when a picked story falls out of its source's newest 30. The next edition fills it.
- **Physical AI is thin.** It also takes robotics stories from every other source.
- **A publisher can start blocking the reader at any time.** The story then says so and links to the original. `worker/scripts/measure-reader.mjs` finds it.
- **Small gaps in the reader:** the first paragraph is missing on some Atlas Obscura places and the odd Substack or Scientific American post.
- **A first opening takes about 0.8 seconds.** Today's stories are read ahead and open at once.
- **The website can show a new edition up to 5 minutes late,** since lists are cached that long. The refresh button skips the cache.
- **Website topic picker:** unticking a topic with the keyboard moves the focus to the page.
