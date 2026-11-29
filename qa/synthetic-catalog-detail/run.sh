#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-synthetic-catalog"
PKG="com.alwansan.cp.syntheticcatalog"
mkdir -p "$OUT"
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" = x86_64
# Exact absence evidence; any adb query error fails closed.
for p in "$PKG" "$PKG.test" com.cinemana.pro; do
    packages="$(adb shell pm list packages "$p" | tr -d '\r')"
    test -z "$packages"
done
printf 'fixture_absent=true\ntest_absent=true\nproduction_absent=true\n' > "$OUT/fresh-packages.txt"
printf 'api=%s\nabi=%s\nqemu=%s\n' "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" > "$OUT/device.txt"
collect(){
    rc=$?
    trap - EXIT
    set +e
    adb logcat -d -b crash > "$OUT/crash.txt" || rc=1
    adb shell dumpsys -t 8 activity lastanr > "$OUT/last-anr.txt" || rc=1
    packages="$(adb shell pm list packages com.cinemana.pro | tr -d '\r')" || rc=1
    if [[ -z "$packages" ]]; then printf 'production_absent=true\n' > "$OUT/final-packages.txt"; else rc=1; fi
    test ! -s "$OUT/crash.txt" || rc=1
    grep -Fq '<no ANR has occurred since boot>' "$OUT/last-anr.txt" || rc=1
    printf 'runtime_exit=%s\n' "$rc" > "$OUT/result.txt"
    exit "$rc"
}
trap collect EXIT
adb install "$OUT/main.apk"
adb install "$OUT/test.apk"
timeout --kill-after=10s 240 adb shell am instrument -w -r "$PKG.test/androidx.test.runner.AndroidJUnitRunner" | tee "$OUT/instrumentation.txt"
python3 - "$OUT/instrumentation.txt" <<'PY'
import re,sys
s=open(sys.argv[1]).read()
assert re.search(r'^OK \(3 tests\)\s*$',s,re.M), 'exact three Android tests'
assert re.search(r'^INSTRUMENTATION_CODE: -1\s*$',s,re.M)
assert not re.search(r'FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed|shortMsg=',s)
names=re.findall(r'^INSTRUMENTATION_STATUS: test=(\w+)\s*$',s,re.M)
assert set(names)=={'localFixtureUniqueIds','selectedEpisodeAndSeasonSurviveRecreationAndBack','populatedCatalogueScrollRestoredAcrossDetailAndRecreation'}
print('CP_SYNTHETIC_CATALOG_DETAIL_PASS')
PY
