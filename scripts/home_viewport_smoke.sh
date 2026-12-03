#!/usr/bin/env bash
set -euo pipefail
package=com.cinemana.pro
evidence="${RUNNER_TEMP:?}/home-viewport"
mkdir -p "$evidence"
trap 'adb shell dumpsys activity activities > "$evidence/activities.txt" || true; adb logcat -b crash -d > "$evidence/crash.txt" || true' EXIT
adb install -r "$1"
adb logcat -b crash -c
adb logcat -b main -c
launcher=$(adb shell cmd package resolve-activity --brief "$package" | tr -d '\r' | tail -1)
[[ "$launcher" == "$package/"* ]]
adb shell am start -W -n "$launcher"
for attempt in {1..30}; do
  activity=$(adb shell dumpsys activity activities | grep 'topResumedActivity' || true)
  if [[ "$activity" == *com.shabakaty.cinemana.ui.home_activity.HomeActivity* ]]; then
    pid=$(adb shell pidof "$package")
    sleep 3
    [[ "$pid" == "$(adb shell pidof "$package")" ]]
    adb shell dumpsys activity activities | grep 'topResumedActivity' | grep -F 'com.shabakaty.cinemana.ui.home_activity.HomeActivity'
    [[ -z "$(adb logcat -b crash -d -s AndroidRuntime:E | grep -F "Process: $package," || true)" ]]
    adb exec-out screencap -p > "$evidence/home-before.png"
    adb shell dumpsys gfxinfo "$pid" reset > /dev/null
    size=$(adb shell wm size | tr -d '\r' | tail -1)
    [[ "$size" =~ ([0-9]+)x([0-9]+)$ ]]
    width=${BASH_REMATCH[1]}
    height=${BASH_REMATCH[2]}
    for direction in up down up down; do
      start=$((height * 72 / 100))
      end=$((height * 32 / 100))
      if [[ "$direction" == down ]]; then
        start=$((height * 32 / 100))
        end=$((height * 72 / 100))
      fi
      adb shell input swipe "$((width / 2))" "$start" "$((width / 2))" "$end" 350
    done
    adb shell dumpsys gfxinfo "$pid" framestats > "$evidence/home-gestures-framestats.txt"
    adb exec-out screencap -p > "$evidence/home-after.png"
    [[ "$pid" == "$(adb shell pidof "$package")" ]]
    adb shell dumpsys activity activities | grep 'topResumedActivity' | grep -F 'com.shabakaty.cinemana.ui.home_activity.HomeActivity'
    [[ -z "$(adb logcat -b crash -d -s AndroidRuntime:E | grep -F "Process: $package," || true)" ]]
    adb logcat -b main -d --pid="$pid" -s CPHomeViewport:I | grep -F 'CP_HOME_VIEWPORT_MOUNTED'
    echo "CP_HOME_VIEWPORT_LAUNCH_PASS pid=$pid gestures=4"
    exit 0
  fi
  sleep 2
done
adb shell dumpsys activity activities | grep 'topResumedActivity' || true
exit 1
