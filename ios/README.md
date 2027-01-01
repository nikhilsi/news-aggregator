# ClearNews for iPhone and iPad

The iOS app, in SwiftUI. iOS 17 and later. Live version: [CURRENT_STATE.md](../CURRENT_STATE.md). Store text and pictures: `appstore/`.

Its one outside package is Google Analytics for Firebase, in the build without the advertising parts.

## Build

Open `ios/ClearNews/ClearNews/ClearNews.xcodeproj` in Xcode, pick a simulator and run. The app talks to `https://getclearnews.com` (`Utilities/Constants.swift`).

`ClearNews/GoogleService-Info.plist` is not in this public repo. The copy is in `~/.secrets/firebase/`. Without it the app runs and counts nothing, and the upload script stops.

## Test

```bash
ios/tests/run.sh               # loading, topics, visits and counts, on the Mac with a stand-in server
ios/tests/walk.sh              # walks the app on "CN iPhone 18 Pro" with live stories and checks its counts
ios/tests/walk.sh "CN iPad"    # the same on an iPad
```

- Run `run.sh` after any change in `Services/` or `Models/`. It doesn't cover `NotificationService` or `GoogleAnalytics`.
- ClearNews's simulators have names starting `CN`. The other apps have their own.
- Neither test sends anything to Google.

## Release

Submitting needs Nikhil's go.

1. In the project, raise `MARKETING_VERSION` (the version) and `CURRENT_PROJECT_VERSION` (the build number). Every upload needs a new build number.
2. Run both tests, and the decoder sweep against production ([runbook](../docs/deploy-runbook.md)).
3. Update `appstore/metadata/`. Nikhil approves the text. The two stores share one wording.
4. `ios/scripts/testflight-upload.sh` builds the app and uploads it, logging in with the App Store Connect key. Output goes to `ios/build/`.
5. Create the version, attach the build and submit: [docs/app-store-submission-playbook.md](../docs/app-store-submission-playbook.md). Testers and beta review are there too.

## Where things are

```
ios/ClearNews/ClearNews/
├── ClearNews/
│   ├── ClearNewsApp.swift      # Start: analytics, photo cache, the Home model, settings
│   ├── ContentView.swift       # The two tabs, Home and Settings
│   ├── Models/                 # Article, Category, ReaderContent, and ReaderTarget (what the reader opens)
│   ├── Services/
│   │   ├── HomeModel.swift     # Which tab or search shows, and when lists load again. Owns the ones below
│   │   ├── ArticleService.swift    # One list: first page, next pages, refresh. Home has two: Today, and the rest
│   │   ├── CategoryService.swift   # The tabs
│   │   ├── TopicSections.swift     # "Your topics" under Today
│   │   ├── Visits.swift            # When the last visit ended, for the "New" marks
│   │   ├── Counts.swift            # The six counts, and GoogleAnalytics.swift, which sends them
│   │   ├── NotificationService.swift   # Alerts: permission, sign-up, taps
│   │   ├── APIClient.swift         # The calls to the server
│   │   └── StoryAPI.swift          # The two calls Home makes, so the tests can answer them
│   ├── Settings/               # Theme and text size, kept on the phone
│   ├── Views/                  # Home, Reader, Settings, Shared
│   └── PrivacyInfo.xcprivacy   # What the app collects. It has to match App Privacy in App Store Connect
├── ClearNewsUITests/           # The walk
├── Info.plist, ClearNews.entitlements
└── ClearNews.xcodeproj
```

## How it works

- **Loading, topic sections and "New" marks** follow the same rules as Android: [docs/android-spec.md](../docs/android-spec.md), sections 6 and 9. A new load cancels the one before it. A failed refresh keeps the list and says why.
- **Today** keeps its stories, sections and place in memory while another tab or a search shows.
- **Alerts:** [docs/notifications.md](../docs/notifications.md). They work in TestFlight and App Store builds only.
- **The counts:** [docs/analytics.md](../docs/analytics.md).
- **The reader** is a native header over a web view with the cleaned article. Links open in Safari.
- **iPad:** the card lists have two columns. Today is one column.
- **Photos** are cached by the system's `URLCache` (100 MB in memory, 200 MB on disk).
- **Text** follows the system's text size, and the reader has its own setting.
