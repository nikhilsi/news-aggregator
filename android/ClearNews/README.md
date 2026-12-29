# ClearNews for Android

The Android app, in Kotlin with Jetpack Compose. Package `com.omspark.clearnews`. It ships on Google Play only.

- The plan for 2.2 and how each part works: [docs/android-spec.md](../../docs/android-spec.md)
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

`keystore/` and `keystore.properties` hold the Google Play upload key. They are not in the repo. A copy is in `~/.secrets/android/`.

## Test

```bash
./gradlew testDebugUnitTest lintDebug

../scripts/emulator.sh start cn-api37-pixel8a
../scripts/ui-tests.sh              # every UI test
../scripts/ui-tests.sh LaunchTest   # one class
../scripts/emulator.sh stop
```

ClearNews's emulators have names starting `cn-` and run on port 5578. The scripts never touch a phone or another app's emulator. GitHub runs the unit tests, lint and an unsigned release build on every push that touches the app (`.github/workflows/android-check.yml`).
