#!/usr/bin/env bash
# Trial for #17: does a virtual Bluetooth speaker work with the Android 17 phone emulator?
# Usage: scripts/bluetooth-trial.sh <apk> <folder for logs>
set -uo pipefail

apk=$1
logs=$2
app=io.github.timoke.notificationrouter
speaker=F0:F1:F2:F3:F4:F5
here=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$logs"

say() { echo; echo "== $* ($(date +%T))"; }
volume() { adb shell cmd media_session volume --stream 5 --get | sed -n 's/.*volume is \([0-9]*\).*/\1/p'; }
speaker_on() { python3 "$here/virtual-speaker.py" "$speaker" "$logs" "$@" >> "$logs/speaker.log" 2>&1 & speaker_pid=$!; }
audio_state() {
  echo "notification volume: $(volume)"
  adb shell dumpsys audio | grep -A 8 -E '^- STREAM_(NOTIFICATION|MUSIC):' | grep -E 'STREAM|Muted|Current|Devices'
  adb shell dumpsys bluetooth_manager | grep -iE "mActiveDevice|Bonded devices" | head
}
tap_pair() {
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  adb shell cat /sdcard/ui.xml > "$logs/ui.xml"
  python3 - "$logs/ui.xml" <<'P'
import re, sys
xml = open(sys.argv[1], encoding="utf-8").read()
for node in re.findall(r"<node [^>]*>", xml):
    if re.search(r'text="(Pair|Pair & connect|OK|Allow)"', node, re.I):
        x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
P
}
# wait_for <seconds> <description> <command>
wait_for() {
  for i in $(seq "$1"); do
    if eval "$3" > /dev/null 2>&1; then echo "ok after ${i}s: $2"; return 0; fi
    sleep 1
  done
  echo "NO: $2"
  return 1
}
a2dp_available() { adb shell dumpsys audio | grep -A 12 'STREAM_MUSIC:' | grep -q 'Devices:.*bt_a2dp'; }

timeout 400 adb shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done'
wait_for 120 "audio is up" '[ -n "$(volume)" ]'
timeout 90 adb shell am wait-for-broadcast-idle > /dev/null

say "Environment"
"$ANDROID_HOME/emulator/emulator" -version | head -n 1
find / -name 'netsim*.ini' 2> /dev/null | while read -r f; do echo "$f"; cat "$f"; done
pgrep -a netsimd
adb shell getprop | grep -iE "bluetooth\.profile|bluetooth.*a2dp|ro.build.fingerprint"
adb shell cmd bluetooth_manager enable
adb shell pm list features | grep -i bluetooth
adb shell cmd audio set-volume 5 4
audio_state

say "Install"
adb install -r "$apk"
adb shell pm grant "$app" android.permission.BLUETOOTH_CONNECT
adb shell pm grant "$app" android.permission.POST_NOTIFICATIONS
adb shell cmd notification allow_listener "$app/$app.alert.AlertListener"
adb shell cmd companiondevice associate 0 "$app" "$speaker"
adb shell input keyevent WAKEUP
adb shell wm dismiss-keyguard
adb shell am start -W -n "$app/.MainActivity" > /dev/null

say "Pair"
speaker_on
wait_for 20 "the speaker is on" "grep -q 'SPEAKER: on' $logs/speaker.log"
adb shell am broadcast -n "$app/.PairReceiver" --es address "$speaker"
for _ in $(seq 20); do
  point=$(tap_pair)
  if [ -n "$point" ]; then
    echo "tapping the pairing dialog at $point"
    adb exec-out screencap -p > "$logs/pairing.png"
    adb shell input tap $point
  fi
  if grep -q 'SPEAKER: audio channel open' "$logs/speaker.log"; then break; fi
  sleep 1
done
adb exec-out screencap -p > "$logs/after-pairing.png"
wait_for 30 "music goes to the speaker" a2dp_available
wait_for 20 "routing mutes notifications" '[ "$(volume)" = 0 ]'
audio_state

for round in 1 2 3; do
  say "Round $round: speaker off"
  kill "$speaker_pid"; wait "$speaker_pid"
  wait_for 40 "music is back on the phone" '! a2dp_available'
  wait_for 15 "the notification volume is back" '[ "$(volume)" = 4 ]'
  audio_state

  say "Round $round: speaker on"
  phone=$(adb shell settings get secure bluetooth_address | tr -d '\r')
  echo "phone address $phone"
  speaker_on "$phone"
  wait_for 40 "music goes to the speaker" a2dp_available
  wait_for 20 "routing mutes notifications" '[ "$(volume)" = 0 ]'
  audio_state
done

say "Speaker lost without a goodbye"
kill -9 "$speaker_pid"
wait_for 60 "music is back on the phone" '! a2dp_available'
wait_for 15 "the notification volume is back" '[ "$(volume)" = 4 ]'
audio_state

say "Speaker log"
grep SPEAKER "$logs/speaker.log"
grep -A 12 Traceback "$logs/speaker.log" | head -60
say "App log"
adb logcat -d | grep -E 'RoutingService|DeviceConnection|NotificationVolume|AudioHardening|PairReceiver|A2dpStateMachine.*(Connected|Disconnected): |Bond(ed|ing)' | cut -c1-220 | tail -n 120
adb logcat -d > "$logs/logcat.txt"
adb shell dumpsys audio > "$logs/audio.txt"
adb shell dumpsys bluetooth_manager > "$logs/bluetooth.txt"
