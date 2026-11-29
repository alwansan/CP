#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-synthetic-catalog"
PKG="com.alwansan.cp.syntheticcatalog"
mkdir -p "$OUT"
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" = x86_64
if adb shell pm path "$PKG" | grep -q '^package:'; then exit 1; fi
if adb shell pm path com.cinemana.pro | grep -q '^package:'; then exit 1; fi
collect(){
    rc=$?
    trap - EXIT
    set +e
    adb logcat -d -b crash > "$OUT/crash.txt" || rc=1
    adb shell dumpsys -t 8 activity lastanr > "$OUT/last-anr.txt" || rc=1
    test ! -s "$OUT/crash.txt" || rc=1
    grep -Fq '<no ANR has occurred since boot>' "$OUT/last-anr.txt" || rc=1
    printf 'runtime_exit=%s\n' "$rc" > "$OUT/result.txt"
    exit "$rc"
}
trap collect EXIT
adb install "$OUT/main.apk"
adb install "$OUT/test.apk"
adb shell am instrument -w -r "$PKG.test/androidx.test.runner.AndroidJUnitRunner" | tee "$OUT/instrumentation.txt"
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
