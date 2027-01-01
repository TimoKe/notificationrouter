# Decisions

Newest at the bottom. Add an entry when a choice would surprise the next reader.

## 1. Mute the originals and replay them (31 December 2026)

Android has no setting to send notification sounds elsewhere than the music. We set the notification volume to 0 and replay each sound with `setPreferredDevice` on the built-in speaker.

A throwaway app proved this on a Pixel 11 Pro with a Marshall Middleton II ([PR 1](https://github.com/TimoKe/notificationrouter/pull/1)):

- Sounds came only from the phone, and Spotify did not dip.
- Outlook and WhatsApp messages were replayed on the phone speaker, and WhatsApp's group summary was skipped correctly.
- The ringtone volume did not change, and no Do Not Disturb access was needed.
- Routing started by itself when the speaker connected, with the app closed.

Consequence: the replay cannot use the notification volume, because that is 0. The test used `USAGE_MEDIA`, which follows the media volume of the phone speaker. Decision 12 replaced it.

## 2. Target API 36 (31 December 2026)

Android 17 ignores background playback and volume changes unless the app has a foreground service. Apps that target API 37 also need that service to have "while in use" capability, which a service started in the background generally does not get. See [Background audio hardening](https://developer.android.com/about/versions/17/changes/bg-audio).

We compile against 37 but target 36 for now. This is temporary: Google Play is expected to require target 37 for new apps and updates from August 2027. The first version does not have to meet the stricter rule. Before a store release, test whether a service started by Companion Device Manager passes it: `adb shell cmd audio set-enable-hardening enable` applies the rule to every app on the phone. The fallback is that the user opens the app once after a reboot.

## 3. Link devices through Companion Device Manager (31 December 2026)

It is a [documented exemption](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start) for starting a foreground service from the background, and it reports when a device connects. Android only offers an already paired device when the request names its address, so the app shows the list of paired devices itself.

## 4. Install with adb (31 December 2026)

Google Play Protect blocks downloaded APKs that declare a notification listener. Installing over USB with `adb` avoids this without switching off protection.

## 5. Keep the Play Store possible (31 December 2026)

The app should end up in the Play Store, so we avoid what would block it:

- No `QUERY_ALL_PACKAGES`. Google only [allows it](https://support.google.com/googleplay/android-developer/answer/10158779) when seeing all apps is part of the core purpose. If a sound inside another app cannot be opened, we play the phone's default notification sound.
- Notification content stays on the phone and is never stored.
- The signing key in GitHub's secrets is for test builds only, because every build of a branch can use it. The store release gets a separate upload key that normal builds cannot reach.

## 6. The user's own volume change wins (31 December 2026)

If notifications are no longer muted when routing stops, the user raised the volume during routing. We then leave it alone.

A crash restarts the service, which continues routing. A reboot or app update does not, so `RestoreReceiver` restores the volume afterwards. After a forced stop the volume is restored at the latest when the user opens the app. On the emulator it came back by itself once the app had notification access, presumably because Android wakes the listener.

## 7. One fixed icon color (31 December 2026)

The app itself follows the phone's theme colors, but the launcher and the Play Store need a fixed icon. It is a phone with a bell in black and yellow. With themed icons switched on, Android recolors it through the monochrome layer. The status bar and the Quick Settings tile use the same picture in one color, because a general speaker icon does not say which app it belongs to.

## 8. How sounds are replayed (31 December 2026)

- A sound is only replayed when routing is what mutes it. If the notification volume was already 0, or the phone is on vibrate or silent, the user wanted silence. If the user raises the volume during routing, Android plays the original again and a replay would double it.
- Without notification access nothing can be replayed, so routing does not start, and stops when the access is removed.
- Sounds never cut each other off. At most two wait, the same sound waits only once, and each stops after 10 seconds. The same sound within a second counts as one alert, because some apps post a message together with its group summary.
- How loud a replay is: see decision 12.
- Without `QUERY_ALL_PACKAGES` (decision 5), Android can refuse to open a sound that is packaged inside another app. The phone's default notification sound plays instead.

## 9. The device that plays the music decides (31 December 2026)

With several connected devices, only the setting of the one that gets the music counts. If Android plays to several at once, one that wants its sounds on the phone is enough.

- `AudioManager.getAudioDevicesForAttributes()` tells where music plays, or would play. `RoutingControl` asks it again when a device appears or disappears, when playback changes, when a call starts or ends, and when a setting changes.
- `RoutingControl` starts with the app's process, so it does not matter what woke the app: a linked device, Android binding the notification listener after a reboot, or an update.
- Routing stops a second later than it starts. Switching between two devices looks like a disconnect first, and the notification volume should not jump up and down.
- During a call nothing changes, because Android then sends media wherever the call goes.
- Devices are compared by Bluetooth address. Earbuds with LE Audio have one address per bud, so they may need more than this.
- In most steps of the emulator test, a receiver that only exists in debug builds pretends that a linked device gets the music. One step uses a virtual speaker for the detection itself (decision 15).

## 10. The app shows its own state (31 December 2026)

- `homeState` turns all facts into one state in plain Kotlin, and the screens only draw it. That makes every situation of the [prototype](https://claude.ai/artifact/5eKJE6MX56MuuLq6w9VVXG) testable without Bluetooth.
- Notifications are optional. Setup goes on after a no, because the app itself also shows when muting is blocked or the volume could not be restored.
- Names of linked devices are stored, because Android does not tell them while Bluetooth is off.
- Android 16 without its first update does not tell apps whether a device is connected. There a device only counts as connected while it gets the music.

## 11. Controls outside the app (31 December 2026)

- The Quick Settings tile is the main switch. When a permission is missing or Android blocks muting, tapping it opens the app, because a tile cannot explain that.
- Routing's own notification has a "Turn off" button for the same switch. The tile or the app turns it on again.
- While sounds go to the phone, that notification has default importance without a sound. Android does not promise an icon in the status bar for anything lower. All other notifications of the app are low.
- App, tile and notifications all read `RoutingControl.state` and `RoutingService.status`, so they cannot disagree.

## 12. The slider alone decides how loud a replay is (1 January 2027)

Android multiplies every sound with one of the phone's own volumes. Replays used the media volume of the phone speaker. While music plays on Bluetooth, the user can neither see nor change that one, and neither can the app, so the slider meant something different every time.

- Replays now use `USAGE_ALARM`. An app can read the alarm volume of the phone speaker at any time, and it normally cannot be 0. We never change it, because a changed alarm volume could make someone oversleep.
- `loudnessFor` takes the alarm volume off again. A player can only lower the volume, so a `LoudnessEnhancer` adds the rest when the alarm volume is below what the slider asks for.
- Other routes fall short. The assistant volume of Android 17 is for assistant apps, and the ringtone volume can be 0.
- Replays still skip Do Not Disturb and silent mode themselves, because alarms ignore both.
- `LoudnessTest` measures on the emulator that the result stays the same at different alarm volumes.

## 13. Mute, but never change the level (1 January 2027)

Android keeps a separate notification volume for each output, such as the phone speaker and a Bluetooth device. But setting one of them to 0 also mutes notifications as a whole, and that stays when they move to another output. The app used to set the volume to 0 and put the old level back. On a Pixel 11 Pro it muted while the Middleton was connected. After the disconnect, the phone speaker still had its level but was muted as well, and nothing unmuted it.

- Routing now uses `ADJUST_MUTE` and `ADJUST_UNMUTE`. Android skips the original sound all the same, every level stays what the user chose, and it does not matter which output plays notifications.
- The app only has to remember that it was the one that muted. It keeps that until Android really unmuted, and tries again whenever the audio changes.
- Notifications that were muted before routing started mean that the user wanted silence. A Bluetooth device with a level of 0 does not, as long as nothing is muted.
- Android unmutes by itself when vibrate, silent or Do Not Disturb ends. `RoutingControl` then mutes again.

## 14. On or off, no pause (1 January 2027)

The app first had a "Pause for now" that ended when the device disconnected. Next to the main switch, users would not understand the difference, so there is only the switch. The price is that routing stays off until the user turns it on again. The tile shows that it is off.

## 15. A virtual Bluetooth speaker in the emulator test (1 January 2027)

The bug behind decision 13 only appears when sound moves between two outputs, and the emulator test only pretended that it did. Google's [Bumble](https://google.github.io/bumble/platforms/android.html) now connects a virtual speaker to the emulator. Google only [describes this](https://developer.android.com/training/wearables/apps/test-bluetooth-audio) for Wear OS, but it also works with the Android 17 phone image.

- `scripts/virtual-speaker.py` is the speaker. It pairs, and reconnects like a real one. A debug receiver starts the pairing, because adb has no command for that. The test links the speaker first, because Android then pairs without asking the user.
- The test fails on the app from before decision 13.
- Bumble comes from a fixed commit of its source, because the latest release cannot set the speaker's address. The app recognizes a linked device by that address.
- No sound arrived at the virtual speaker in the trial, not even without routing, so the test does not check that the speaker stays silent. It only checks that Android sends the replay to the phone's own speaker.
- The phone stays necessary for what the test cannot hear: how a replay sounds, and whether the music dips. Real devices can also behave differently, such as earbuds with LE Audio.
