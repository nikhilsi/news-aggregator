# ClearNews for Android

The Android app, in Kotlin with Jetpack Compose. Package `com.omspark.clearnews`. It ships on [Google Play](https://play.google.com/store/apps/details?id=com.omspark.clearnews) only. Live version: [NOW.md](../../NOW.md).

- How each part works: [docs/android-spec.md](../../docs/android-spec.md)
- The API it reads: [docs/cloudflare-architecture.md](../../docs/cloudflare-architecture.md)

## Build

Gradle runs on JDK 17 (`brew install openjdk@17`), with the Android SDK in `~/Library/Android/sdk`.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=~/Library/Android/sdk
./gradlew assembleDebug      # installs next to the store copy, as com.omspark.clearnews.debug
./gradlew assembleRelease    # signed only when keystore.properties is present
./gradlew bundleRelease      # what goes to Google Play
```

Two things are not in this public repo:

| File | What for | Copy |
|-|-|-|
| `keystore/` and `keystore.properties` | The Google Play upload key | `~/.secrets/android/` |
| `app/google-services.json` | Firebase: alerts and the counts. It has an entry for the app and one for its debug copy | `~/.secrets/firebase/` |

Without the Firebase file the app builds and runs, hides alerts and counts nothing. `bundleRelease` stops without it.

## Test

```bash
./gradlew testDebugUnitTest lintDebug
./gradlew testDebugUnitTest --tests '*FeedLoaderTest'           # one class
./gradlew testDebugUnitTest --tests '*LiveTest' -Plive=true     # reads every tab from production

../scripts/emulator.sh start cn-api37-pixel8a
../scripts/ui-tests.sh              # every UI test
../scripts/ui-tests.sh LaunchTest   # one class
../scripts/sweep.sh <folder>        # a picture of every screen, light and dark, normal and largest text
../scripts/emulator.sh stop
```

- **Emulators:** `cn-api37-pixel8a` (Android 17), `cn-api26-pixel2` (Android 8) and `cn-api37-tablet`. ClearNews's names start with `cn-` and use port 5578. The scripts never touch a phone or another app's emulator. Never run `adb kill-server`.
- The UI tests use stand-ins for the server, Firebase and Google Analytics.
- `sweep.sh` needs ImageMagick (`magick`).
- After a change to the topic sections, run `LiveTest` with `-Plive=true --rerun`, then `node ../scripts/compare-topics.mjs`. It compares them with the website's rules on the stories `LiveTest` just read.
- GitHub runs the unit tests, lint and an unsigned release build on every push to main that touches the app (`.github/workflows/android-check.yml`).

## Release

Submitting needs Nikhil's go.

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`. Every upload needs a new code.
2. Run the unit tests, lint, and the UI tests on Android 17 and Android 8. If the alerts changed, also send one to the signed release build on an emulator (`worker/scripts/fcm-test.mjs`, in the [runbook](../../docs/deploy-runbook.md)): the UI tests use a stand-in for Firebase.
3. Update `playstore/metadata/`. Nikhil approves the text. The two stores share one wording.
4. `./gradlew bundleRelease`. The bundle is `app/build/outputs/bundle/release/app-release.aab`.
5. In Play Console (the OmSpark account), Production, Create new release: upload the bundle, paste `release_notes.txt` and save. A warning about debug symbols is normal.
6. If the description changed: Store listings, paste it and save.
7. If the app collects something new: change the Data safety form and `web/public/privacy.html` first.
8. Publishing overview: check that only your changes are listed, and send them for review. Google runs quick checks for up to 15 minutes before the review starts. An approved release goes live by itself.

**Store pictures** are in `playstore/screenshots/`. `android/scripts/store-shots.sh` takes them from stories picked by hand: no other company's logo, no known faces. The file it reads is described in `StoreShots.kt`.

**What the store entry says:** News & Magazines. Contact support@getclearnews.com. Privacy policy https://getclearnews.com/privacy. The data safety form lists device IDs (alerts and analytics), app interactions (analytics) and approximate location (analytics). Nothing is shared.
