# Plan

## Goal

Music on a Bluetooth device plays undisturbed, while notification sounds come from the phone's own speaker. Each Bluetooth audio device has its own setting.

## Scope

| Version | What it does |
|---|---|
| MVP | Per device: route notification sounds to the phone, or leave them as normal. Active whenever such a device is connected and gets the music. |
| Version 2 | Optional: active only while the phone plays music. Home screen widget, if the Quick Settings tile is not enough. |
| Later | Separate settings for calls and alarms, which the MVP leaves alone. Release in the Play Store. |

All apps are covered, but only notifications that would normally make a sound. Silent notifications stay silent, and Do Not Disturb is respected.

## How it works

1. The user links a Bluetooth device in the app and chooses its setting.
2. When that device connects and gets the music, a foreground service starts. It saves the notification volume and sets it to 0, so Android skips the original sounds.
3. A notification listener sees each new notification and looks up its sound.
4. The app plays that sound on the built-in speaker, without asking for audio focus, so the music does not dip.
5. When the device disconnects, or the music moves to a device with another setting, the app restores the saved volume.

The MVP is split into GitHub issues with the `mvp` label.
