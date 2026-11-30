#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-synthetic-player-display-android"
PKG="com.alwansan.cp.syntheticplayerdisplay"
mkdir -p "$OUT/live"
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" = x86_64
fixture_packages="$(adb shell pm list packages "$PKG" | tr -d '\r')"
production_packages="$(adb shell pm list packages com.cinemana.pro | tr -d '\r')"
test -z "$fixture_packages"
test -z "$production_packages"
printf 'api=35\nabi=x86_64\nqemu=1\nproduction_absent=true\n' > "$OUT/device.txt"
installed=0
collect() {
  rc=$?
  trap - EXIT
  set +e
  if [[ "$installed" == 1 ]]; then
    adb exec-out run-as "$PKG" tar -C files -cf - . > "$OUT/live.tar" || rc=1
    tar -xf "$OUT/live.tar" -C "$OUT/live" || rc=1
    adb uninstall "$PKG" > "$OUT/uninstall.txt" || rc=1
    grep -Fxq Success "$OUT/uninstall.txt" || rc=1
  fi
  adb logcat -d -b crash > "$OUT/crash.txt" || rc=1
  adb shell dumpsys -t 8 activity lastanr > "$OUT/last-anr.txt" || rc=1
  test ! -s "$OUT/crash.txt" || rc=1
  grep -Fq '<no ANR has occurred since boot>' "$OUT/last-anr.txt" || rc=1
  if fixture_packages="$(adb shell pm list packages "$PKG" | tr -d '\r')"; then test -z "$fixture_packages" || rc=1; else rc=1; fi
  if production_packages="$(adb shell pm list packages com.cinemana.pro | tr -d '\r')"; then test -z "$production_packages" || rc=1; else rc=1; fi
  if [[ "$rc" == 0 ]]; then
    test "$(find "$OUT/live" -maxdepth 1 -name '*.png' | wc -l)" -eq 10 || rc=1
    test "$(find "$OUT/live" -maxdepth 1 -name '*.a11y.txt' | wc -l)" -eq 10 || rc=1
    grep -Eq '^CP_PLAYER_ANDROID_DISPLAY_PASS cases=9 assertions=[1-9][0-9]+ source=synthetic runtime=AndroidViews actions=none$' "$OUT/live/test-receipt.txt" || rc=1
    (cd "$OUT/live"; sha256sum *.png *.a11y.txt test-receipt.txt > SHA256SUMS.txt) || rc=1
  fi
  printf 'runtime_exit=%s\n' "$rc" > "$OUT/result.txt"
  exit "$rc"
}
trap collect EXIT
adb install -t "$OUT/fixture.apk"
installed=1
timeout --kill-after=10s 240 adb shell am instrument -w -r "$PKG/.DisplayInstrumentation" | tee "$OUT/instrumentation.txt"
grep -Eq '^CP_PLAYER_ANDROID_DISPLAY_PASS cases=9 assertions=[1-9][0-9]+ source=synthetic runtime=AndroidViews actions=none\r?$' "$OUT/instrumentation.txt"
grep -Eq '^INSTRUMENTATION_CODE: -1\r?$' "$OUT/instrumentation.txt"
