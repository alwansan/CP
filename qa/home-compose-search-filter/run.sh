#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-home-compose-search-filter"
APK=candidate/Cinemana-Pro-Native-Compose-Candidate.apk
mode="${1:?explicit mode}"
case "$mode" in legacy|compose) ;; *) exit 2;; esac
mkdir -p evidence/logs evidence/screens
printf '%s\n' "$mode" > evidence/mode.txt
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" = x86_64
if adb shell pm path com.cinemana.pro | grep -q '^package:'; then echo 'Refusing existing app'; exit 1; fi
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
test "$(adb shell settings get global airplane_mode_on | tr -d '\r')" = 1
expected="$(python3 -c 'import json; print(json.load(open("qa/home-compose-avatar-lifecycle/candidate-lock.json"))["apk_sha256"])')"
printf '%s  %s\n' "$expected" "$APK" | sha256sum --check
echo "fresh_app_absent=true" > evidence/fresh-install.txt
adb install "$APK"
adb install "$OUT/probe.apk"
adb shell getprop ro.product.cpu.abi > evidence/logs/abi.txt
adb shell settings get global airplane_mode_on > evidence/logs/airplane.txt
adb logcat -c
collect(){
    rc=$?
    trap - EXIT
    set +e
    timeout 20 adb logcat -d -v threadtime -s CPNativeGate:I CPOwnerAuto:I CPNativeUi:I CinemanaStartupTrace:I CinemanaLocal:I ActivityManager:I ActivityTaskManager:I AndroidRuntime:E '*:S' > evidence/logs/logcat.txt || rc=1
    timeout 20 adb logcat -d -b crash > evidence/logs/crash.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 activity lastanr > evidence/logs/last-anr.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 window displays > evidence/logs/window.txt || rc=1
    if [[ -f evidence/preflight/instrumentation-start.txt ]]; then
        python3 qa/home-compose-nested-reselect/preflight.py verify > evidence/preflight/witness.txt || rc=1
    else
        rc=1
    fi
    if [[ -f evidence/preflight/instrumentation-start.txt ]]; then
    labels=("$mode-before" "$mode-filter" "$mode-after")
    if [[ "$mode" = compose ]]; then labels+=(rollback); fi
    for label in "${labels[@]}"; do
        adb pull "/data/local/tmp/cp-home-search-$label.png" evidence/screens/ >/dev/null 2>&1 || rc=1
    done
    if [[ "$rc" != 0 ]]; then adb pull /data/local/tmp/cp-home-search-failure.png evidence/screens/ >/dev/null 2>&1 || true; fi
    python3 qa/home-compose-search-filter/check.py "$mode" evidence | tee evidence/witness.txt || rc=1
    else
        echo 'CP_HOME_NESTED_PREFLIGHT_BLOCKED: comparison not started' > evidence/witness.txt
    fi
    {
        echo '# Exact signed APK — original advanced search filter parity'
        echo "Runtime exit: $rc"
        if [[ -f evidence/preflight/instrumentation-start.txt ]]; then
            echo 'Comparison invoked after observation-only launcher readiness; see preflight raw samples and witness.'
        else
            echo 'Comparison not invoked; readiness blocked before instrumentation. See preflight status and raw samples.'
        fi
        echo 'Fresh offline API35 x86_64, guest only; no seed/permission/authentication, app state injection, production changes, direct navigation call or replay.'
        echo "Mode: $mode; fresh install, exact original search graph and actual filter dialog/Back, exact n:0->-1 p:0->1 delta, other measured fields unchanged; actual natural settled original category EMPTY and binding xk.d/StatusView ERROR, localized visible error/retry and no IME before Back; no manual filter edits, clear or submit, no remote results."
        echo 'Not remote content, all nine routes, animation performance, ARM64 or phone parity.'
    } > evidence/REPORT.md
    exit "$rc"
}
trap collect EXIT
python3 qa/home-compose-nested-reselect/preflight.py observe
python3 -c 'import time; print(time.monotonic_ns())' > evidence/preflight/instrumentation-start.txt
timeout --kill-after=10s 240 adb shell am instrument -w -r -e search_mode "$mode" cp.nativegate.test/.GateInstrumentation | tee evidence/instrumentation.txt
grep -F "CP_HOME_SEARCH_FILTER_PASS mode=$mode originalDialog=verified sameGraph=true exactDismissDelta=true taps=3 backs=1" evidence/instrumentation.txt
grep -Fx 'INSTRUMENTATION_CODE: -1' evidence/instrumentation.txt
if grep -Eq 'CP_HOME_SEARCH_(FILTER_FAIL|CLEANUP_FAIL)|INSTRUMENTATION_FAILED|Process crashed' evidence/instrumentation.txt; then exit 1; fi
