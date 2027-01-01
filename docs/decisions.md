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

If the notification volume is no longer 0 when routing stops, the user changed it during routing (for each output, see decision 13). We then leave it alone and forget the saved value. A user who turns it down to 0 cannot be told apart from our own muting, so in that case the old volume comes back.

A crash restarts the service, which continues routing with the saved value. A reboot or app update does not, so `RestoreReceiver` restores the volume afterwards. After a forced stop the volume is restored at the latest when the user opens the app. On the emulator it came back by itself once the app had notification access, presumably because Android wakes the listener.

## 7. One fixed icon color (31 December 2026)

The app itself follows the phone's theme colors, but the launcher and the Play Store need a fixed icon. It is a phone with a bell in black and yellow. With themed icons switched on, Android recolors it through the monochrome layer.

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
- The emulator has no Bluetooth audio. A receiver that only exists in debug builds pretends that a linked device gets the music, so the emulator test covers everything except the detection itself.

## 10. The app shows its own state (31 December 2026)

- `homeState` turns all facts into one state in plain Kotlin, and the screens only draw it. That makes every situation of the [prototype](https://claude.ai/artifact/5eKJE6MX56MuuLq6w9VVXG) testable without Bluetooth.
- Notifications are optional. Setup goes on after a no, because the app itself also shows when muting is blocked or the volume could not be restored.
- "Pause for now" lasts until the device is gone. It is not stored, so it cannot be forgotten and leave routing off for good. The main switch is stored.
- Names of linked devices are stored, because Android does not tell them while Bluetooth is off.
- Android 16 without its first update does not tell apps whether a device is connected. There a device only counts as connected while it gets the music.

## 11. Controls outside the app (31 December 2026)

- The Quick Settings tile is the main switch, and resumes after a pause. When a permission is missing or Android blocks muting, tapping it opens the app, because a tile cannot explain that.
- Routing's own notification has a "Pause" button. That notification disappears with the pause, so a second one offers "Resume" until the pause ends.
- App, tile and notifications all read `RoutingControl.state` and `RoutingService.status`, so they cannot disagree.

## 12. The slider alone decides how loud a replay is (1 January 2027)

Android multiplies every sound with one of the phone's own volumes. Replays used the media volume of the phone speaker. While music plays on Bluetooth, the user can neither see nor change that one, and neither can the app, so the slider meant something different every time.

- Replays now use `USAGE_ALARM`. An app can read the alarm volume of the phone speaker at any time, and it normally cannot be 0. We never change it, because a changed alarm volume could make someone oversleep.
- `loudnessFor` takes the alarm volume off again. A player can only lower the volume, so a `LoudnessEnhancer` adds the rest when the alarm volume is below what the slider asks for.
- Other routes fall short. The assistant volume of Android 17 is for assistant apps, and the ringtone volume can be 0.
- Replays still skip Do Not Disturb and silent mode themselves, because alarms ignore both.
- `LoudnessTest` measures on the emulator that the result stays the same at different alarm volumes.

## 13. A saved volume for each output (1 January 2027)

Android keeps a separate notification volume for each output, and lets an app read and change only the one where notifications play right now. That is the connected device while music plays on it, and the phone speaker otherwise. The app used to save a single value. It could then mute the phone speaker and restore the Bluetooth device, which left the phone without notification sounds.

- `NotificationMuter` saves the volume for each output. Restoring handles the current output, and the others wait until notifications play there again. `RoutingControl` checks that whenever the audio changes.
- During routing, an output that notifications move to is muted as well. Android moves them a few seconds after the music stops without telling apps, so `RoutingControl` looks again after 6 seconds.
- While the audio switches, Android can mute one output and then report the level of another. A Pixel 11 Pro did this when the speaker connected, and the app then lost the original. So `RoutingControl` waits a second after a change, and `mute` keeps what it knows when notifications moved in between.
- The app only writes a 0 right after it read another level, and never restores to 0. On the Pixel it once read the 0 of Bluetooth and then wrote it to the phone speaker 2 ms later.
- Whether the user wanted silence depends on the phone speaker, because sounds are replayed there. A Bluetooth device that was at 0 does not stop the replay.
- When Android seems to ignore muting, the saved volume stays. Throwing it away would lose the original if Android was only late.
