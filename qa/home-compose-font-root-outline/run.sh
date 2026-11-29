#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-home-compose-font-root-outline"
APK=candidate/Cinemana-Pro-Native-Compose-Candidate.apk
mkdir -p evidence/logs evidence/screens
motion=on # fixed disposable emulator policy; no performance claim
printf '%s\n' "$motion" > evidence/motion.txt
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" = x86_64
if adb shell pm path com.cinemana.pro | grep -q '^package:'; then echo 'Refusing existing app'; exit 1; fi
# Explicit test-only motion policy on this fresh disposable emulator.
# Do not rely on unset defaults; verify all three values below.
scale=1
if [[ "$motion" == off ]]; then scale=0; fi
for key in animator_duration_scale window_animation_scale transition_animation_scale; do
    adb shell settings put global "$key" "$scale"
done
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
# Test-only system accessibility setting, after fresh target-absent guard.
adb shell settings get system font_scale > evidence/font-scale-original.txt
adb shell settings put system font_scale 1.3
adb shell settings get system font_scale | tr -d '\r' > evidence/font-scale-before.txt
python3 -c 'from pathlib import Path; assert abs(float(Path("evidence/font-scale-before.txt").read_text())-1.3)<0.001'
test "$(adb shell settings get global airplane_mode_on | tr -d '\r')" = 1
expected="$(python3 -c 'import json; print(json.load(open("qa/home-compose-avatar-lifecycle/candidate-lock.json"))["apk_sha256"])')"
printf '%s  %s\n' "$expected" "$APK" | sha256sum --check
echo "fresh_app_absent=true" > evidence/fresh-install.txt
# The original observation-only helper is reused with a separate evidence directory.
observe_offline() {
    python3 - "$1" <<'PY'
import sys
from pathlib import Path
sys.path.insert(0,"qa/home-compose-search-query-settled")
import offline
offline.ROOT=Path(sys.argv[1])
offline.observe()
PY
}
observe_offline evidence/offline-before-install
python3 qa/home-compose-search-query-settled/offline.py verify evidence/offline-before-install > evidence/offline-before-install/witness.txt
python3 -c 'import time; print(time.monotonic_ns())' > evidence/install-start.ns
adb install "$APK"
adb install "$OUT/probe.apk"
adb shell getprop ro.product.cpu.abi > evidence/logs/abi.txt
adb shell settings get global airplane_mode_on > evidence/logs/airplane.txt
for key in animator_duration_scale window_animation_scale transition_animation_scale; do
    adb shell settings get global "$key" | tr -d '\r' > "evidence/logs/$key.txt"
done
python3 - "$motion" <<'PY'
import sys
from pathlib import Path
for key in ("animator_duration_scale","window_animation_scale","transition_animation_scale"):
    raw=Path("evidence/logs/"+key+".txt").read_text().strip()
    value=float(raw)
    assert (value>0 if sys.argv[1]=="on" else value==0),(key,raw)
PY
adb logcat -G 16M
collect(){
    rc=$?
    trap - EXIT
    set +e
    timeout 20 adb logcat -d -v threadtime -s CPNativeGate:I CPOwnerAuto:I CPNativeUi:I CinemanaStartupTrace:I CinemanaLocal:I ActivityManager:I ActivityTaskManager:I AndroidRuntime:E '*:S' > evidence/logs/logcat.txt || rc=1
    timeout 20 adb logcat -d -b crash > evidence/logs/crash.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 activity lastanr > evidence/logs/last-anr.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 window displays > evidence/logs/window.txt || rc=1
    for key in animator_duration_scale window_animation_scale transition_animation_scale; do
        timeout 10 adb shell settings get global "$key" | tr -d '\r' > "evidence/logs/$key.final.txt" || rc=1
    done
    timeout 10 adb shell settings get system font_scale | tr -d '\r' > evidence/font-scale-after.txt || rc=1
    if [[ -f evidence/preflight/instrumentation-start.txt ]]; then
        python3 qa/home-compose-nested-reselect/preflight.py verify > evidence/preflight/witness.txt || rc=1
    else
        rc=1
    fi
    if [[ -f evidence/preflight/instrumentation-start.txt ]]; then
    python3 qa/home-compose-search-query-settled/offline.py verify evidence/offline > evidence/offline/witness.txt || rc=1
    python3 qa/home-compose-search-query-settled/boot.py verify evidence > evidence/cold-boot/witness.txt || rc=1
    observe_offline evidence/offline-after-runtime || rc=1
    python3 qa/home-compose-search-query-settled/offline.py verify evidence/offline-after-runtime > evidence/offline-after-runtime/witness.txt || rc=1
    for label in legacy-profile legacy-list legacy-general legacy-list-return legacy-account-return legacy-home-return mounted compose-profile compose-list compose-general compose-list-return compose-account-return compose-home-return rollback; do
        adb pull "/data/local/tmp/cp-home-settings-$label.png" evidence/screens/ >/dev/null 2>&1 || rc=1
    done
    if [[ "$rc" != 0 ]]; then adb pull /data/local/tmp/cp-home-settings-failure.png evidence/screens/ >/dev/null 2>&1 || true; fi
    python3 qa/home-compose-settings-route/check.py | tee evidence/original-route-witness.txt || rc=1
    if grep -Fq 'CP_HOME_FONT_GEOM_FAULT phase=' evidence/logs/logcat.txt; then
        adb pull /data/local/tmp/cp-home-font-geometry-first-failure.png evidence/screens/ >/dev/null 2>&1 || rc=1
    fi
    python3 qa/home-compose-font-geometry/geometry_check.py | tee evidence/geometry-witness.txt || rc=1
    python3 qa/home-compose-font-root-outline/check.py | tee evidence/witness.txt || rc=1
    else
        echo 'CP_HOME_NESTED_PREFLIGHT_BLOCKED: comparison not started' > evidence/witness.txt
    fi
    {
        echo '# Exact signed APK — enlarged text accessibility on actual dock and Settings'
        echo "Runtime exit: $rc"
        if [[ -f evidence/preflight/instrumentation-start.txt ]]; then
            echo 'Comparison invoked after observation-only launcher readiness; see preflight raw samples and witness.'
        else
            echo 'Comparison not invoked; readiness blocked before instrumentation. See preflight status and raw samples.'
        fi
        echo 'Fresh offline API35 x86_64, disposable install; no identity read, seed/permission/authentication, app state injection, production changes, direct navigation call or replay.'
        echo 'Source-locked enlarged-font gate: four original Chip roles use full scroll-relative bounds and complete text extent in padded viewport. An enabled outline is accepted only on exact DecorView root with repeated actual known-provider rectangular/rounded outline and conservative full-child containment. All other prior guards remain; independent raw outline and coverage proof required. No retry after assertion, no forced scroll/focus or app settings writes.'
        echo 'Not complete accessibility/TalkBack, performance, remote content, all nine routes, ARM64 or phone parity.'
    } > evidence/REPORT.md
    exit "$rc"
}
trap collect EXIT
python3 qa/home-compose-search-query-settled/offline.py observe
python3 qa/home-compose-nested-reselect/preflight.py observe
python3 -c 'import time; print(time.monotonic_ns())' > evidence/preflight/instrumentation-start.txt
timeout --kill-after=10s 240 adb shell am instrument -w -r cp.nativegate.test/.GateInstrumentation | tee evidence/instrumentation.txt
python3 -c 'import time; print(time.monotonic_ns())' > evidence/runtime-return.ns
grep -F 'CP_HOME_SETTINGS_ROUTE_PASS legacy=verified compose=verified values=equal taps=8 backs=4 requests=2 rollback=verified' evidence/instrumentation.txt
grep -F 'CP_HOME_FONT_PASS scale=1300 dockFrames=9 targets=45 textViews=22 captures=14 inputs=12 rollback=verified' evidence/instrumentation.txt
grep -Fx 'INSTRUMENTATION_CODE: -1' evidence/instrumentation.txt
if grep -Eq 'CP_HOME_SETTINGS_(ROUTE_FAIL|CLEANUP_FAIL)|INSTRUMENTATION_FAILED|Process crashed' evidence/instrumentation.txt; then exit 1; fi
