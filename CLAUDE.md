# NotificationRouter

Android app that plays notification sounds on the phone's own speaker while a Bluetooth device plays music undisturbed. First for a Pixel 11 Pro, later for the Play Store. No root or Shizuku.

- What we build and in which order: `docs/plan.md`
- Why things are the way they are: `docs/decisions.md`. Read it before touching audio, volume, services or the target SDK.

## Commands

```bash
./gradlew assembleDebug       # build the APK
./gradlew testDebugUnitTest   # unit tests
./gradlew assembleDebugAndroidTest  # compile the screen tests, which only run on an emulator
./gradlew lintDebug           # Android lint, warnings are errors
./gradlew spotlessApply       # fix Kotlin formatting
./gradlew spotlessCheck       # check formatting, as CI does
```

One test class: `./gradlew testDebugUnitTest --tests '*AlertDecisionTest'`.

The SDK location comes from `ANDROID_HOME`. In a Claude cloud session, run `scripts/setup-cloud.sh` first and use `ANDROID_HOME=/opt/android-sdk`.

The APK ends up in `app/build/outputs/apk/debug/`. Install it with `adb install -r`, because Google Play Protect blocks downloaded APKs that ask for notification access.

## Code

- Kotlin and Jetpack Compose with Material 3, in one `app` module.
- Keep decisions in plain Kotlin without Android types, so they can be unit tested. Android classes such as services and listeners only collect facts, call that logic, and carry out the result. `alert/AlertDecision.kt` is the example.
- Every version lives in `gradle/libs.versions.toml`.
- User-visible text goes in `strings.xml`.
- Comments explain why, not what.
- No dependency for something a few lines of code can do.

## Android traps

- Android 17 ignores volume changes and playback from the background **without an error**. Read a volume back after setting it.
- Muting notifications is what silences the original sound. Never set their volume to 0: the level is per output, but the mute it causes is not (decision 13). That routing muted them must be saved before muting and must survive a crash.
- Never log or store the text of a notification.

## Working on an issue

1. Take one issue, and read its acceptance criteria before writing code.
2. Add or change unit tests together with the logic.
3. Run formatting, lint, tests and the build before opening a pull request.
4. Open one pull request per issue with `Closes #<number>`. List what can only be checked on a phone, with steps.
5. Record a new design choice in `docs/decisions.md`.

The `Emulator` workflow runs the screen tests in `app/src/androidTest`, and checks on Android 17 when sounds are replayed, and that the notification volume always comes back (`scripts/emulator-test.sh`). It also connects a virtual Bluetooth speaker and switches it on and off. How it sounds and whether the music stays undisturbed cannot be verified there. Never claim that works without a test on the phone.
