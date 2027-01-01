# ClearNews for iPhone and iPad

The iOS app, in SwiftUI. iOS 17 and later. Live version: [NOW.md](../NOW.md). Store text and pictures: `appstore/`.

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
3. Update `appstore/metadata/`. Nikhil approves the text, and it gets a pass for AI tells. The two stores share one wording.
4. `ios/scripts/testflight-upload.sh` builds the app and uploads it, logging in with the App Store Connect key. Output goes to `ios/build/`.
5. Create the version, attach the build and submit: "App Store Connect" below.

## Where things are

```
ios/ClearNews/ClearNews/
├── ClearNews/
│   ├── ClearNewsApp.swift      # Start: analytics, photo cache, the Home model, settings
│   ├── ContentView.swift       # The two tabs, Home and Settings
│   ├── Models/                 # Article, Category, ReaderContent, and ReaderTarget (what the reader opens)
│   ├── Services/
│   │   ├── HomeModel.swift     # Which tab or search shows, and when lists load again. Owns the lists, tabs, topics, visits and counts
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

- **Loading, topic sections and "New" marks** follow the same rules as Android: [docs/android-spec.md](../docs/android-spec.md), sections 6 and 9. The iPhone differs in three places: the next page loads when the end of the list shows, a second answer without stories is an error, and lists go through the system's cache, so one can be 5 minutes old.
- **Today** keeps its stories, sections and place in memory while another tab or a search shows.
- **Alerts:** [docs/notifications.md](../docs/notifications.md). They work in TestFlight and App Store builds only.
- **The counts:** [docs/analytics.md](../docs/analytics.md).
- **The reader** is a native header over a web view with the cleaned article. Links open in Safari.
- **iPad:** the card lists have two columns. Today is one column.
- **Photos** are cached by the system's `URLCache` (100 MB in memory, 200 MB on disk).
- **Text** follows the system's text size, and the reader has its own setting.

## App Store Connect

Uploads, submissions and TestFlight builds for the Family Testers each need Nikhil's go. If the app collects something new, change `PrivacyInfo.xcprivacy`, `web/public/privacy.html` and App Privacy first.

App Store Connect key `5R9VGXLC4T`, file `~/.secrets/apple/AuthKey_5R9VGXLC4T.p8`. The issuer ID is in `ios/scripts/testflight-upload.sh`. The app's ID is `6759177704`. A login token lasts at most 20 minutes:

```python
import jwt, time
now = int(time.time())
token = jwt.encode({'iss': ISSUER, 'iat': now, 'exp': now + 1200, 'aud': 'appstoreconnect-v1'},
                   open(KEY_FILE).read(), algorithm='ES256', headers={'kid': KEY_ID})
```

Every call goes to `https://api.appstoreconnect.apple.com` with `Authorization: Bearer <token>`.

### Create the version and submit

1. Wait until the build is processed: `GET /v1/builds?filter[app]=6759177704&sort=-uploadedDate&limit=1` shows `processingState` `VALID`.
2. `POST /v1/appStoreVersions` with the version number, platform `IOS` and `releaseType` `AFTER_APPROVAL`, which means it goes live by itself.
3. Attach the build: `PATCH /v1/appStoreVersions/{id}/relationships/build`.
4. Set the text: `GET /v1/appStoreVersions/{id}/appStoreVersionLocalizations`, then `PATCH /v1/appStoreVersionLocalizations/{id}` with `description`, `keywords` and `whatsNew`. `whatsNew` works only once a build is attached.
5. Set the review notes: `PATCH /v1/appStoreReviewDetails/{id}`, or `POST` when the version has none.
6. Read everything back and compare it with `appstore/metadata/`.
7. Submit, in three calls: `POST /v1/reviewSubmissions` (platform `IOS`), `POST /v1/reviewSubmissionItems` with the version, then `PATCH /v1/reviewSubmissions/{id}` with `submitted: true`. If the second fails, an empty submission stays in `READY_FOR_REVIEW`. Use it again.
8. The version should now say `WAITING_FOR_REVIEW`.

TestFlight can be skipped, and then no tester gets an email. **Don't skip it when the alerts changed.** Neither test covers them, and builds from Xcode get none, so a TestFlight build on a phone is the only check.

**Screenshots** are copied from the last version. To replace them, delete the copies, upload the new ones and set their order. An upload has three steps: reserve, send the parts, confirm with the file's MD5. Wait until each one's `assetDeliveryState` is `COMPLETE`. Sizes have to match exactly: 1320 x 2868 for the 6.9-inch iPhone, 2064 x 2752 for the 13-inch iPad.

### TestFlight

1. Set the "What to Test" text: `POST /v1/betaBuildLocalizations`. Show it to Nikhil first.
2. Add the build to the group: `POST /v1/betaGroups/{id}/relationships/builds`.
3. Ask for beta review: `POST /v1/betaAppReviewSubmissions`. The Family Testers are an outside group, so each new version needs it. It usually takes a few hours.

Builds expire after 90 days. Crash reports come through the API too (`betaFeedbackCrashSubmissions`).

### App Privacy

It has no API. In App Store Connect: App Privacy, Data Types, Edit. Each type then asks what it is used for, whether it is linked to the person and whether it is used for tracking. "Publish" on the last question puts it on the product page at once. The answers have to match `PrivacyInfo.xcprivacy`.

### When something goes wrong

- **`403 FORBIDDEN.REQUIRED_AGREEMENTS_MISSING_OR_EXPIRED`:** Apple changed its license agreement. Nikhil accepts it at developer.apple.com/account. The API works again about 15 minutes later.
- **`409 STATE_ERROR.ENTITY_STATE_INVALID` when submitting:** the reason is in `meta.associatedErrors`. In November 2026 it was a new age rating question (`socialMedia`). Answer it on the app info that is in `PREPARE_FOR_SUBMISSION`: `GET /v1/apps/6759177704/appInfos`, then `PATCH /v1/ageRatingDeclarations/{appInfoId}`. Some fields are `true` or `false`, others are words such as `"NONE"`.
- **"Failed to Use Accounts" or "Copy failed" on upload:** use the script. It logs in with the key and puts Apple's own `rsync` first.
- **No emails from App Store Connect:** they are set per person, under Users and Access, your user, Notifications.
- **Export compliance:** the project already says the app uses only standard encryption, so no build asks.
- **The EU** needs a trader status under Business before an update can ship there. ClearNews is set to "not a trader".
