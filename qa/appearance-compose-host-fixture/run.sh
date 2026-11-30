#!/usr/bin/env bash
set -euo pipefail
report="$RUNNER_TEMP/cp-appearance-host-fixture"
project="$GITHUB_WORKSPACE/source/patches/native-compose-appearance-host"
checker="$GITHUB_WORKSPACE/qa-checkout/qa/appearance-compose-host-fixture/verify.py"
pkg=com.alwansan.cinemana.appearanceprobe
mkdir -p "$report"
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" = x86_64
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
readiness="$GITHUB_WORKSPACE/qa-checkout/qa/appearance-compose-host-fixture/readiness.py"
python3 "$readiness" observe "$report" | tee "$report/cold-readiness.txt"
python3 -c 'import time; print(time.monotonic_ns())' > "$report/isolation-start.ns"
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
python3 "$readiness" verify "$report" | tee "$report/cold-readiness-witness.txt"
offline_samples(){
  local phase="$1" n=0
  for attempt in $(seq 1 30); do
    adb shell dumpsys connectivity > "$report/$phase-current.txt"
    { adb shell settings get global airplane_mode_on; adb shell settings get global wifi_on; } | tr -d '\r' > "$report/$phase-settings-current.txt"
    adb shell cmd wifi status > "$report/$phase-wifi-current.txt"
    cp "$report/$phase-current.txt" "$report/$phase-attempt-$attempt-connectivity.txt"
    cp "$report/$phase-settings-current.txt" "$report/$phase-attempt-$attempt-settings.txt"
    cp "$report/$phase-wifi-current.txt" "$report/$phase-attempt-$attempt-wifi.txt"
    if python3 "$checker" "$report/$phase-current.txt" offline "$report/$phase-settings-current.txt" "$report/$phase-wifi-current.txt"; then
      n=$((n+1))
      cp "$report/$phase-current.txt" "$report/$phase-offline-$n.txt"
      cp "$report/$phase-settings-current.txt" "$report/$phase-settings-$n.txt"
      cp "$report/$phase-wifi-current.txt" "$report/$phase-wifi-$n.txt"
      if test "$n" = 3; then return 0; fi
    else
      n=0
    fi
    sleep 1
  done
  return 1
}
offline_samples before
adb install "$project/app/build/outputs/apk/debug/app-debug.apk"
adb install "$project/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
offline_samples pre-runtime
adb logcat -c
set +e
adb shell am instrument -w -r -e class com.alwansan.cinemana.appearancehost.AppearanceHostTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" > "$report/instrumentation.txt"
status=$?
set -e
cat "$report/instrumentation.txt"
adb logcat -d -v threadtime > "$report/logcat.txt"
adb logcat -b crash -d > "$report/crash.txt"
adb shell dumpsys activity lastanr > "$report/lastanr.txt"
for label in fixture-original fixture-compose fixture-restored; do
  if adb exec-out run-as "$pkg" cat "files/$label.png" > "$report/$label.capture.tmp" 2> "$report/$label-pull.stderr.txt" &&
      python3 -c 'import sys; from pathlib import Path; p=Path(sys.argv[1]); assert p.stat().st_size > 8 and p.open("rb").read(8)==b"\x89PNG\r\n\x1a\n"' "$report/$label.capture.tmp"; then
    mv "$report/$label.capture.tmp" "$report/$label.png"
  else
    mv "$report/$label.capture.tmp" "$report/$label-pull-output.bin"
    echo "CP_APPEARANCE_CAPTURE_MISSING_OR_INVALID $label" | tee -a "$report/capture-errors.txt"
  fi
done
{
  adb uninstall "$pkg.test"
  adb uninstall "$pkg"
  adb shell pm list packages "$pkg" | tr -d '\r' > "$report/packages-after-uninstall.txt"
  test ! -s "$report/packages-after-uninstall.txt"
  echo CP_APPEARANCE_FIXTURE_UNINSTALL_PASS packagesAbsent=true
} | tee "$report/uninstall-witness.txt"
offline_samples after
test "$status" = 0
python3 "$checker" "$report" | tee "$report/witness.txt"
