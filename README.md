# ClearNews

A personal news reader that pulls from 51 RSS sources across 15 categories and serves them through a clean, filterable interface with an in-app reader view. No clickbait, no ad overload, no political noise (unless you want it).

**Live at**: [getclearnews.com](https://getclearnews.com)

## Why

Every major news source is drowning in ads, clickbait, and political rage. ClearNews is a calmer place to read: science, tech, entertainment, feel-good stories, local Seattle news, and the occasional weird gem.

## What It Does

- Aggregates **51 RSS sources** across **15 categories**: AI, Physical AI, Space, Technology, Science, General, Local (Seattle), India, Finance, Feel Good, Entertainment, Health, Sports, Offbeat, Travel
- **Today**: a brief of about 10 stories, picked every hour with Workers AI; **Latest** has everything
- One card per story: the same news from several outlets is grouped; deals, betting, quizzes, listicles and celebrity gossip are filtered out
- Every headline, summary and image is the publisher's; AI only labels, groups and ranks
- **Reader view**: clean extracted article text, dark mode, font scaling
- **Notifications** (iPhone and Android): a morning edition with Today's top story at the time you pick, and breaking news when many outlets cover a big story at once; both off until you turn them on
- Two-tier sorting in Latest: a varied top section (a mix of sources and categories), then newest first
- Keyword search, infinite scroll, dark mode
- Each feed is checked every 15 minutes in the background; pages and the apps read stored results, so they load in milliseconds
- No accounts and no ads. The website and the apps count how they are used (Google Analytics, no headlines and no searches): [docs/analytics.md](docs/analytics.md). With notifications on, the apps send an address for them, a time and a time zone

## Download

| Platform | Link |
|-|-|
| **Web** | [getclearnews.com](https://getclearnews.com) |
| **iPhone and iPad** | [App Store](https://apps.apple.com/app/id6759177704) |
| **Android** | [Google Play](https://play.google.com/store/apps/details?id=com.omspark.clearnews) |

## Tech Stack

| Layer | Technology |
|-|-|
| API and feed refresh | TypeScript / Hono on a Cloudflare Worker, Cron Trigger, Durable Object |
| Storage | Workers KV, and SQLite in the Durable Object for the phones signed up for alerts |
| Web | Next.js 16 (React 19) static export / Tailwind CSS v4 |
| iOS | SwiftUI (one outside package: Google Analytics) |
| Android | Kotlin / Jetpack Compose / Material 3 |
| Hosting | Cloudflare Workers |

## Project Structure

```
news-aggregator/
├── worker/               # Cloudflare Worker: API, feed refresh, reader, alerts (TypeScript)
│   ├── src/sources.ts    # Every news source and category
│   ├── test/             # Tests in the Workers runtime
│   └── scripts/          # Deploy, checks, a local site, replays and measurements
├── web/                  # Next.js site (static export served by the Worker)
├── ios/                  # SwiftUI app
├── android/              # Kotlin and Jetpack Compose app, and its emulator scripts
├── appstore/, playstore/ # Store text and pictures
└── docs/                 # How things work; docs/archive/ has old plans and reviews
```

## Getting Started

Prerequisites: Node.js 22.19 or later. Xcode for the iPhone app, JDK 17 and the Android SDK for the Android app.

```bash
# Site (static export)
cd web && npm install && NEXT_PUBLIC_API_URL=/api/v1 npx next build

# Worker: tests, then a local server (GET /__scheduled runs one feed refresh)
cd ../worker && npm install && npm test && npm run dev
```

With the ClearNews Cloudflare token, `worker/scripts/dev.sh start` serves the site with a copy of the live stories.

The iOS and Android apps point to the production API by default; no local server is needed for them.

Deploying needs the ClearNews Cloudflare token; see [docs/deploy-runbook.md](docs/deploy-runbook.md).

## Documentation

| Doc | What it answers |
|-|-|
| [CURRENT_STATE.md](CURRENT_STATE.md) | What is live, the sources, known issues |
| [NOW.md](NOW.md) | What is being worked on, and what comes next |
| [CHANGELOG.md](CHANGELOG.md) | What changed when |
| [docs/cloudflare-architecture.md](docs/cloudflare-architecture.md) | How the server works, and the API contract the apps rely on |
| [docs/deploy-runbook.md](docs/deploy-runbook.md) | Test, deploy, check, roll back. Secrets |
| [docs/notifications.md](docs/notifications.md) | Alerts |
| [docs/analytics.md](docs/analytics.md) | What is counted, and what each name means |
| [web/README.md](web/README.md) | The website's code |
| [ios/README.md](ios/README.md), [docs/app-store-submission-playbook.md](docs/app-store-submission-playbook.md) | The iPhone app, and releasing it |
| [android/ClearNews/README.md](android/ClearNews/README.md), [docs/android-spec.md](docs/android-spec.md) | The Android app: build, test and release, and how it works |
| [docs/archive/](docs/archive/README.md) | Old plans, designs and reviews |
| [CLAUDE.md](CLAUDE.md) | Instructions for Claude Code |

## License

MIT License. See [LICENSE](LICENSE).
