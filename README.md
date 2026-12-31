# NotificationRouter

An Android app that plays notification sounds on the phone's own speaker while a Bluetooth device plays music undisturbed. Each Bluetooth audio device gets its own setting.

Status: the routing works in a test on a Pixel 11 Pro. The app itself is being built, see [the plan](docs/plan.md).

## Build and install

Requires JDK 21, the Android SDK, and a phone with Android 16 or later.

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Every pull request also produces an installable APK, under the "Build" check. Install it with `adb`, because Google Play Protect blocks downloaded APKs that ask for notification access.
