#!/usr/bin/env bash
set -euo pipefail
package=com.cinemana.pro
adb install "$1"
adb logcat -b crash -c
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
    echo "CP_HOME_VIEWPORT_LAUNCH_PASS pid=$pid"
    exit 0
  fi
  sleep 2
done
adb shell dumpsys activity activities | grep 'topResumedActivity' || true
exit 1
