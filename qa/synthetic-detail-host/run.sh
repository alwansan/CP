#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-synthetic-detail-host"
PKG="com.alwansan.cp.syntheticdetailhost"
mkdir -p "$OUT"
test "${ANDROID_SERIAL:-}" = emulator-5554
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" = x86_64
# Exact absence evidence; any adb query error fails closed.
for p in "$PKG" "$PKG.test" com.cinemana.pro com.alwansan.cp.syntheticcatalog com.alwansan.cp.syntheticseason com.alwansan.cp.syntheticdetailowner; do
    packages="$(adb shell pm list packages "$p" | tr -d '\r')"
    test -z "$packages"
done
printf 'fixture_absent=true\ntest_absent=true\nproduction_absent=true\nold_fixture_absent=true\n' > "$OUT/fresh-packages.txt"
printf 'api=%s\nabi=%s\nqemu=%s\n' "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" > "$OUT/device.txt"
collect(){
    rc=$?
    trap - EXIT
    set +e
    adb logcat -d -b crash > "$OUT/crash.txt" || rc=1
    adb shell dumpsys -t 8 activity lastanr > "$OUT/last-anr.txt" || rc=1
    packages="$(adb shell pm list packages com.cinemana.pro | tr -d '\r')" || rc=1
    old_fixture="$(adb shell pm list packages com.alwansan.cp.syntheticcatalog | tr -d '\r')" || rc=1
    season_fixture="$(adb shell pm list packages com.alwansan.cp.syntheticseason | tr -d '\r')" || rc=1
    lifecycle_fixture="$(adb shell pm list packages com.alwansan.cp.syntheticdetailowner | tr -d '\r')" || rc=1
    if [[ -z "$old_fixture" && -z "$season_fixture" && -z "$lifecycle_fixture" ]]; then printf 'old_fixture_absent=true\n' > "$OUT/final-old-fixture.txt"; else rc=1; fi
    if [[ -z "$packages" ]]; then printf 'production_absent=true\n' > "$OUT/final-packages.txt"; else rc=1; fi
    test ! -s "$OUT/crash.txt" || rc=1
    grep -Fq '<no ANR has occurred since boot>' "$OUT/last-anr.txt" || rc=1
    printf 'runtime_exit=%s\n' "$rc" > "$OUT/result.txt"
    exit "$rc"
}
trap collect EXIT
# Refuse a boot-time ANR, never clear the record. Install only after stable real HOME focus.
test "$(cat "$OUT/boot-focus.txt")" = CP_QA_BOOT_FOCUS_PASS
adb shell dumpsys -t 8 activity lastanr > "$OUT/preinstall-anr.txt"
grep -Fq '<no ANR has occurred since boot>' "$OUT/preinstall-anr.txt"
adb install "$OUT/main.apk"
adb install "$OUT/test.apk"
# Actual window-manager focus on the ordinary exported fixture launcher.
adb shell am start -W -n "$PKG/.HostActivity" | tr -d '\r' > "$OUT/preflight-launch.txt"
grep -Fxq 'Status: ok' "$OUT/preflight-launch.txt"
python3 "$(dirname "$0")/focus_gate.py" wait "$PKG/.HostActivity" "$OUT/fixture-focus.txt"
# Return normally to HOME, retire only our test fixture (no data clear).
adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.HOME > "$OUT/preflight-home.txt"
python3 "$(dirname "$0")/focus_gate.py" wait HOME "$OUT/home-focus.txt"
adb shell am force-stop "$PKG"
python3 "$(dirname "$0")/focus_gate.py" wait HOME "$OUT/instrumentation-entry-focus.txt"
adb shell dumpsys -t 8 activity lastanr > "$OUT/preinstrumentation-anr.txt"
grep -Fq '<no ANR has occurred since boot>' "$OUT/preinstrumentation-anr.txt"
printf 'CP_QA_FOCUS_PREFLIGHT_PASS\n' > "$OUT/focus-preflight.txt"
timeout --kill-after=10s 240 adb shell am instrument -w -r "$PKG.test/androidx.test.runner.AndroidJUnitRunner" | tee "$OUT/instrumentation.txt"
python3 "$(dirname "$0")/check_instrumentation.py" "$OUT/instrumentation.txt" | tee "$OUT/test-witness.txt"
