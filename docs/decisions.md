# Decisions

Newest at the bottom. Add an entry when a choice would surprise the next reader.

## 1. Mute the originals and replay them (31 December 2026)

Android has no setting to send notification sounds elsewhere than the music. We set the notification volume to 0 and replay each sound with `setPreferredDevice` on the built-in speaker.

A throwaway app proved this on a Pixel 11 Pro with a Marshall Middleton II ([PR 1](https://github.com/TimoKe/notificationrouter/pull/1)):

- Sounds came only from the phone, and Spotify did not dip.
- Outlook and WhatsApp messages were replayed on the phone speaker, and WhatsApp's group summary was skipped correctly.
- The ringtone volume did not change, and no Do Not Disturb access was needed.
- Routing started by itself when the speaker connected, with the app closed.

Consequence: the replay cannot use the notification volume, because that is 0. The test used `USAGE_MEDIA`, which follows the media volume of the phone speaker.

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
- Timo generated the signing key and holds the only copy outside GitHub's secrets. It can later serve as the upload key, while Google Play manages the key that signs the published app.
