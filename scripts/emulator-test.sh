#!/usr/bin/env bash
# Checks on a running emulator that sounds are replayed, and that the notification volume always comes back.
# Sound routing to a Bluetooth device can only be tested on a phone.
# Usage: scripts/emulator-test.sh <apk>
set -euo pipefail

apk=$1
app=io.github.timoke.notificationrouter
listener=$app/$app.alert.AlertListener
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
  adb logcat -d -t 2000 | grep -E 'RoutingService|RoutingControl|DeviceConnection|NotificationVolume|AudioHardening|AlertListener|ANR in' | tail -n 20 || true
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

# tap <text on the screen>
tap() {
  local point
  for _ in $(seq 15); do
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 || true
    point=$(adb shell cat /sdcard/ui.xml | python3 -c '
import re, sys
found = re.search("text=\"" + re.escape(sys.argv[1]) + "\"[^>]*bounds=\"\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]\"", sys.stdin.read())
if found:
    left, top, right, bottom = map(int, found.groups())
    print((left + right) // 2, (top + bottom) // 2)
' "$1" || true)
    if [ -n "$point" ]; then
      # shellcheck disable=SC2086 # Two separate coordinates.
      adb shell input tap $point
      return
    fi
    sleep 1
  done
  stop "'$1' is not on the screen"
}

# The first taps after a cold start of the emulator sometimes get lost. The app's log shows whether it was that.
# switch_routing <button> <status on the screen afterwards>
switch_routing() {
  open_app
  for _ in 1 2 3; do
    tap "$1"
    for _ in 1 2 3; do
      if on_screen "Routing: $2"; then return; fi
      sleep 1
    done
    echo "note: '$1' had no effect, trying again. Last lines from the app:"
    app_log
  done
  fail "'$1' does not work"
}
routing_on() {
  switch_routing "Force on" ON
  expect_volume 0 10 "routing on mutes notifications"
}
# Without a linked device that plays music, automatic means off.
routing_off() { switch_routing Automatic OFF; }

wait_for_boot
adb install -r "$apk"
adb shell pm grant "$app" android.permission.BLUETOOTH_CONNECT
adb shell pm grant "$app" android.permission.POST_NOTIFICATIONS
adb shell cmd notification allow_listener "$listener"
ring_before=$(volume "$ring")

step "Normal use"
routing_on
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
    if adb logcat -d -s AlertListener AlertPlayer DeviceConnection RoutingControl | grep -q "$1"; then echo "ok: $2"; return; fi
    sleep 1
  done
  adb logcat -d -s AlertListener AlertPlayer DeviceConnection RoutingControl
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

step "No replay when notifications were already silent"
set_volume 0
routing_on
home
post silent
expect_log "NOT_MUTED" "a notification volume of 0 is respected"
expect_no_sound "nothing plays when the user wanted silence"

step "Linked device connects while the music plays on the phone"
adb shell cmd companiondevice associate 0 "$app" 00:11:22:33:44:55
# Opening the app makes Android watch the new link.
adb shell am force-stop "$app"
open_app
home
link=$(adb shell cmd companiondevice list 0 | tee /dev/stderr | sed -n 's/^\([0-9][0-9]*\)[^0-9].*/\1/p' | head -n 1)
adb logcat -c
# 2 is DevicePresenceEvent.EVENT_BT_CONNECTED.
adb shell cmd companiondevice simulate-device-event "$link" 2 || true
expect_log "Linked device event 2" "Android reports that a linked device connects"
expect_log "Decision: DO_NOT_ROUTE" "a device that does not play the music is ignored"
expect_volume 4 1 "the notification volume stays the same"
adb shell cmd companiondevice disassociate 0 "$app" 00:11:22:33:44:55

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
sleep 15
echo "volume after the crash: $(volume "$notification")"
routing_off
expect_volume 4 10 "the volume can be restored after a crash"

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
