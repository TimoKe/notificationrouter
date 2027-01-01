#!/usr/bin/env bash
# Checks on a running emulator that sounds are replayed, and that the notification volume always comes back.
# It also switches a virtual Bluetooth speaker on and off, which needs Bumble (see .github/workflows/emulator.yml).
# How it sounds, and whether the music stays undisturbed, can only be tested on a phone.
# Usage: scripts/emulator-test.sh <apk>
set -euo pipefail

apk=$1
app=io.github.timoke.notificationrouter
listener=$app/$app.alert.AlertListener
# A linked device that does not exist.
device=00:11:22:33:44:55
ring=2
notification=5

failures=0
fail() { echo "FAILED: $*"; failures=$((failures + 1)); }
stop() { echo "STOPPED: $*"; exit 1; }

volume() { adb shell cmd media_session volume --stream "$1" --get | sed -n 's/.*volume is \([0-9]*\).*/\1/p'; }
# On the Android 17 emulator, "cmd media_session volume --set" had no effect.
set_volume() {
  adb shell cmd audio set-volume "$notification" "$1"
  for _ in $(seq 10); do
    if [ "$(volume "$notification")" = "$1" ]; then return; fi
    sleep 1
  done
  adb shell cmd audio help | grep -i volume || true
  stop "cannot set the notification volume to $1"
}

# Every step starts with routing off and the volume at 4, also when the previous step failed.
step() {
  echo
  echo "== $*"
  routing_off
  set_volume 4
}

app_log() {
  adb logcat -d -t 2000 | grep -E 'RoutingService|DeviceConnection|NotificationVolume|AudioHardening|AlertListener|ANR in' | tail -n 20 || true
}

# expect_volume <level> <seconds to wait> <description>
expect_volume() {
  local level
  for _ in $(seq "$2"); do
    level=$(volume "$notification" || true)
    if [ "$level" = "$1" ]; then echo "ok: $3 (volume $level)"; return; fi
    sleep 1
  done
  fail "$3: the notification volume is '$level' instead of $1"
  app_log
}

wait_for_boot() {
  timeout 120 adb wait-for-device
  timeout 400 adb shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done'
  # The audio and package services can be a little later than the boot flag.
  for _ in $(seq 60); do
    if [ -n "$(volume "$notification" 2> /dev/null || true)" ]; then
      # Right after booting, the emulator is still busy starting all apps.
      timeout 90 adb shell am wait-for-broadcast-idle > /dev/null || true
      return
    fi
    sleep 2
  done
  stop "the emulator did not start"
}

open_app() { adb shell am start -W -n "$app/.MainActivity" > /dev/null; }
home() { adb shell input keyevent HOME; sleep 1; }

on_screen() {
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 || true
  adb shell cat /sdcard/ui.xml | grep -qF "text=\"$1\""
}

# Most steps do not need a real connection, so a receiver in debug builds pretends that a device gets the music.
music_on_device() { adb shell am broadcast -n "$app/.SimulateMusicReceiver" --es address "$device" > /dev/null; }
music_on_phone() { adb shell am broadcast -n "$app/.SimulateMusicReceiver" > /dev/null; }

routing_on() {
  open_app
  music_on_device
  expect_volume 0 10 "routing on mutes notifications"
}
routing_off() {
  open_app
  music_on_phone
  expect_stopped
}
expect_stopped() {
  for _ in $(seq 10); do
    if ! adb shell dumpsys activity services "$app" | grep -q RoutingService; then return; fi
    sleep 1
  done
  fail "routing does not stop"
  app_log
}

wait_for_boot
adb install -r "$apk"
adb shell pm grant "$app" android.permission.BLUETOOTH_CONNECT
adb shell pm grant "$app" android.permission.POST_NOTIFICATIONS
adb shell cmd notification allow_listener "$listener"
adb shell cmd companiondevice associate 0 "$app" "$device"
ring_before=$(volume "$ring")

step "Normal use"
routing_on
if on_screen "Sounds play on your phone"; then echo "ok: the app shows that routing is on"; else fail "the app does not show that routing is on"; fi
# Only importance 3 and higher is sure to get an icon in the status bar.
for _ in $(seq 10); do
  shade=$(adb shell dumpsys notification | grep -E "NotificationRecord\(.*pkg=$app .*id=1 " || true)
  if grep -q "importance=3" <<< "$shade"; then break; fi
  sleep 1
done
if grep -q "importance=3" <<< "$shade"; then echo "ok: routing has an icon in the status bar"; else fail "routing has no icon in the status bar: $shade"; fi
if [ "$(volume "$ring")" = "$ring_before" ]; then
  echo "ok: the ringtone volume is unchanged ($ring_before)"
else
  fail "the ringtone volume changed"
fi
routing_off
expect_volume 4 10 "routing off restores the volume"

step "Volume changed by the user during routing"
routing_on
set_volume 2
routing_off
sleep 3
expect_volume 2 1 "the user's volume is kept"

# post <tag>: a new notification with a sound, from another app
post() { adb logcat -c; adb shell cmd notification post -t Test "$1" Text > /dev/null; }

# expect_log <pattern> <description>
expect_log() {
  for _ in $(seq 10); do
    if adb logcat -d -s AlertListener AlertPlayer DeviceConnection | grep -q "$1"; then echo "ok: $2"; return; fi
    sleep 1
  done
  adb logcat -d -s AlertListener AlertPlayer DeviceConnection
  fail "$2: no '$1' in the log"
}
expect_no_sound() {
  sleep 3
  if adb logcat -d -s AlertPlayer | grep -q "Playing"; then fail "$1"; else echo "ok: $1"; fi
}

step "Replay"
routing_on
home
post replay
# 2 is AudioDeviceInfo.TYPE_BUILTIN_SPEAKER.
expect_log "Playing on device type 2$" "a notification is replayed on the built-in speaker"

step "No replay while routing is off"
home
post off
expect_no_sound "nothing plays while routing is off"

step "No replay during Do Not Disturb"
routing_on
home
adb shell cmd notification set_dnd priority
post dnd
expect_log "DO_NOT_DISTURB" "Do Not Disturb is respected"
expect_no_sound "nothing plays during Do Not Disturb"
adb shell cmd notification set_dnd off
sleep 3
expect_volume 0 5 "notifications are still muted after Do Not Disturb"
routing_off
expect_volume 4 10 "the volume comes back after Do Not Disturb"

step "Vibrate during routing"
routing_on
home
adb shell cmd audio set-ringer-mode VIBRATE
sleep 2
adb shell cmd audio set-ringer-mode NORMAL
sleep 3
expect_volume 0 5 "notifications are still muted after vibrate"
post vibrate
expect_log "Playing on device type 2$" "a notification is replayed after vibrate"

step "No replay when notifications were already silent"
set_volume 0
routing_on
home
post silent
expect_log "NOT_MUTED" "a notification volume of 0 is respected"
expect_no_sound "nothing plays when the user wanted silence"

step "Linked device connects with the app closed"
home
link=$(adb shell cmd companiondevice list 0 | sed -n 's/.*mId=\([0-9]*\),.*/\1/p' | head -n 1)
adb logcat -c
# 2 is DevicePresenceEvent.EVENT_BT_CONNECTED.
adb shell cmd companiondevice simulate-device-event "$link" 2 || true
expect_log "Linked device event 2" "Android reports that a linked device connects"
expect_volume 4 1 "nothing changes while the music plays on the phone"
music_on_device
expect_volume 0 10 "routing starts from the background when the device gets the music"
post closed
expect_log "Playing on device type 2$" "a notification is replayed with the app closed"
# Android 17 can silence a sound without an error, and the app then still logs that it plays.
playing=$(adb shell dumpsys audio | grep "state:started.*USAGE_ALARM" || true)
if grep -q "mutedState:none" <<< "$playing"; then
  echo "ok: Android does not silence the sound"
else
  fail "Android silences the sound with the app closed: '$playing'"
fi
music_on_phone
expect_volume 4 10 "routing stops when the music leaves the device"

speaker=F0:F1:F2:F3:F4:F5
speaker_files=$(mktemp -d)
speaker_log=$speaker_files/log
speaker_pid=
# speaker_on [<address of the phone>]
speaker_on() {
  : > "$speaker_log"
  python3 "$(dirname "$0")/virtual-speaker.py" "$speaker" "$speaker_files" "$@" >> "$speaker_log" 2>&1 &
  speaker_pid=$!
  expect_speaker "SPEAKER: on" 20 "the virtual speaker is on"
}
# speaker_off [<signal>]
speaker_off() {
  kill "-${1:-TERM}" "$speaker_pid" 2> /dev/null || true
  wait "$speaker_pid" 2> /dev/null || true
}
trap 'speaker_off KILL' EXIT
# expect_speaker <pattern> <seconds to wait> <description>
expect_speaker() {
  for _ in $(seq "$2"); do
    if grep -q "$1" "$speaker_log"; then echo "ok: $3"; return; fi
    sleep 1
  done
  tail -n 30 "$speaker_log"
  fail "$3: no '$1' from the speaker"
}
# expect_music_on <bt_a2dp|speaker> <seconds to wait>
expect_music_on() {
  local devices
  for _ in $(seq "$2"); do
    devices=$(adb shell dumpsys audio | grep -A 12 '^- STREAM_MUSIC:' | grep -m 1 'Devices:' || true)
    if grep -q "$1" <<< "$devices"; then echo "ok: Android sends music to $1"; return; fi
    sleep 1
  done
  tail -n 30 "$speaker_log"
  fail "Android does not send music to $1, but to '$devices'"
}
# Android keeps the Bluetooth stream open for a few seconds after a sound.
forget_audio() { sleep 6; : > "$speaker_log"; }

step "Virtual Bluetooth speaker"
open_app
# Android pairs a device that is already linked without asking the user.
adb shell cmd companiondevice associate 0 "$app" "$speaker"
speaker_on
adb shell am broadcast -n "$app/.PairReceiver" --es address "$speaker" > /dev/null
expect_speaker "SPEAKER: paired" 30 "the speaker pairs"
expect_music_on bt_a2dp 30
expect_volume 0 10 "pairing mutes notifications"
# Shows that the speaker notices a sound, so that its silence later on means something.
home
adb shell cmd notification disallow_listener "$listener"
expect_stopped
post unrouted
expect_speaker "receiving audio" 10 "without routing, a sound reaches the speaker"
adb shell cmd notification allow_listener "$listener"
speaker_off
expect_music_on speaker 30
# The levels of the phone and the speaker are separate, so this starts from a known one on the phone.
set_volume 4
phone=$(adb shell settings get secure bluetooth_address | tr -d '\r')
# The second time starts from what the first one left behind.
for round in first second; do
  speaker_on "$phone"
  expect_music_on bt_a2dp 30
  expect_volume 0 10 "the $round connection mutes notifications"
  forget_audio
  post "speaker-$round"
  expect_log "Playing on device type 2$" "a notification is replayed on the phone"
  sleep 3
  if grep -q "receiving audio" "$speaker_log"; then fail "the speaker got a sound"; else echo "ok: the speaker got no sound"; fi
  speaker_off
  expect_music_on speaker 30
  expect_volume 4 10 "the volume on the phone comes back after the $round disconnect"
done
speaker_on "$phone"
expect_music_on bt_a2dp 30
expect_volume 0 10 "the third connection mutes notifications"
speaker_off KILL
expect_music_on speaker 60
expect_volume 4 10 "the volume on the phone comes back after the speaker disappears"

step "Quick Settings tile"
adb shell cmd statusbar add-tile "$app/.shade.RoutingTile"
routing_on
home
adb shell cmd statusbar expand-settings
sleep 2
adb shell cmd statusbar click-tile "$app/.shade.RoutingTile"
expect_volume 4 10 "the tile switches routing off"
adb shell cmd statusbar click-tile "$app/.shade.RoutingTile"
expect_volume 0 10 "the tile switches routing on again"
adb shell cmd statusbar collapse

step "Notification access removed"
routing_on
home
adb shell cmd notification disallow_listener "$listener"
expect_volume 4 10 "routing stops when nothing can replay the sounds"
adb shell cmd notification allow_listener "$listener"

step "Forced stop"
routing_on
home
adb shell am force-stop "$app"
sleep 3
# With notification access, Android can wake the app by itself, and then the volume is already back.
echo "volume after the forced stop: $(volume "$notification")"
open_app
expect_volume 4 10 "opening the app restores the volume"

step "Crash"
routing_on
home
adb shell am crash "$app"
# The pretended device is gone after the crash, so there is no reason to continue.
expect_volume 4 60 "the volume comes back after a crash, without opening the app"

step "App update"
routing_on
home
adb install -r "$apk"
expect_volume 4 60 "the volume comes back after an update, without opening the app"

step "Bluetooth permission revoked"
routing_on
home
adb shell pm revoke "$app" android.permission.BLUETOOTH_CONNECT
sleep 15
echo "volume after revoking: $(volume "$notification")"
open_app
expect_volume 4 10 "opening the app restores the volume"
adb shell pm grant "$app" android.permission.BLUETOOTH_CONNECT

step "Reboot"
routing_on
home
adb reboot
sleep 10
wait_for_boot
expect_volume 4 120 "the volume comes back after a reboot, without opening the app"

echo
if [ "$failures" -gt 0 ]; then
  echo "$failures checks failed."
  exit 1
fi
echo "All checks passed."
