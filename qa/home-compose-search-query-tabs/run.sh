#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-home-compose-search-query"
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
# Keep the entire fresh boot log and crash buffer; never clear evidence.
collect(){
    rc=$?
    trap - EXIT
    set +e
    timeout 20 adb logcat -d -v threadtime -s CPNativeGate:I CPOwnerAuto:I CPNativeUi:I CinemanaStartupTrace:I CinemanaLocal:I ActivityManager:I ActivityTaskManager:I AndroidRuntime:E ImeTracker:V InputMethodManager:V InputMethodManagerService:V ImeFocusController:V InsetsController:V ImeInsetsSourceProvider:V InputMethodService:V '*:S' > evidence/logs/logcat.txt || rc=1
    timeout 20 adb logcat -d -b crash > evidence/logs/crash.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 activity lastanr > evidence/logs/last-anr.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 window displays > evidence/logs/window.txt || rc=1
    if [[ -f evidence/preflight/instrumentation-start.txt ]]; then
        python3 qa/home-compose-nested-reselect/preflight.py verify > evidence/preflight/witness.txt || rc=1
    else
        rc=1
    fi
    if [[ -f evidence/preflight/instrumentation-start.txt ]]; then
    adb pull /data/local/tmp/cp-home-query-ime-entry evidence/ime-entry > evidence/ime-entry-pull.txt 2>&1 || rc=1
    labels=(); for phase in before focus typed typed-back tab-1 tab-2 tab-0 clear clear-back; do labels+=("$mode-$phase"); done
    if [[ "$mode" = compose ]]; then labels+=(rollback); fi
    for label in "${labels[@]}"; do
        adb pull "/data/local/tmp/cp-home-query-$label.png" evidence/screens/ >/dev/null 2>&1 || rc=1
    done
    if [[ "$rc" != 0 ]]; then adb pull /data/local/tmp/cp-home-query-failure.png evidence/screens/ >/dev/null 2>&1 || true; fi
    python3 qa/home-compose-search-query-tabs/check.py "$mode" evidence | tee evidence/witness.txt || rc=1
    else
        echo 'CP_HOME_NESTED_PREFLIGHT_BLOCKED: comparison not started' > evidence/witness.txt
    fi
    {
        echo '# Exact signed APK — physical original search tab roundtrip'
        echo "Runtime exit: $rc"
        if [[ -f evidence/preflight/instrumentation-start.txt ]]; then
            echo 'Comparison invoked after observation-only launcher readiness; see preflight raw samples and witness.'
        else
            echo 'Comparison not invoked; readiness blocked before instrumentation. See actual IMMS bootstrap/transport, offline/ and preflight/ evidence as present.'
        fi
        echo 'Fresh offline API35 x86_64, guest only; no seed/permission/authentication, app state injection, production changes, direct navigation call or replay.'
        echo "Mode: $mode; original query editor, one bounded synthetic physical input, actual IME Back, tap all three visible original tabs 0→1→2→0, wait for actual selection/pager/model and terminal state, original clear, second physical IME Back, exact measured model/query/tab restoration, no filter opened or submission; actual shell and app network-state witnesses; natural ERROR:absent both wrappers within 90s typed/20s typed-back; no forced results, not loaded result parity; raw IMMS zero-pending and hidden before focus, one actual tap only."
        echo 'Bounded shell raw scan with separate transport/error records; full fresh boot crash buffer retained, no clearing or exclusion.'
        echo 'Not remote content, all nine routes, animation performance, ARM64 or phone parity.'
    } > evidence/REPORT.md
    exit "$rc"
}
trap collect EXIT
adb shell mkdir /data/local/tmp/cp-home-query-ime-entry
DUMP_SCRIPT=qa/home-compose-search-query-ime-entry/dump-imms.sh
REMOTE_DUMP=/data/local/tmp/cp-home-query-ime-dump.sh
adb push "$DUMP_SCRIPT" "$REMOTE_DUMP"
local_digest="$(sha256sum "$DUMP_SCRIPT" | cut -d ' ' -f 1)"
remote_digest="$(adb shell sha256sum "$REMOTE_DUMP" | tr -d '\r' | cut -d ' ' -f 1)"
test "$local_digest" = "$remote_digest"
printf '%s\n' "$remote_digest" > evidence/ime-dump-script-sha256.txt
# Exercise the real transport before the unchanged offline/final readiness gates.
bootstrap_rc=0
timeout 15 adb shell sh "$REMOTE_DUMP" bootstrap > evidence/ime-dump-bootstrap-result.txt 2> evidence/ime-dump-bootstrap-stderr.txt || bootstrap_rc=$?
printf '%s\n' "$bootstrap_rc" > evidence/ime-dump-bootstrap-exit.txt
pull_rc=0
for suffix in '' .transport .filter-error; do
    adb pull "/data/local/tmp/cp-home-query-ime-bootstrap.txt$suffix" "evidence/ime-dump-bootstrap.txt$suffix" >> evidence/ime-dump-bootstrap-pull.txt 2>&1 || pull_rc=1
done
test "$bootstrap_rc" = 0
test "$pull_rc" = 0
python3 qa/home-compose-search-query-tabs/check.py bootstrap evidence
python3 qa/home-compose-search-query-settled/offline.py observe
python3 qa/home-compose-nested-reselect/preflight.py observe
python3 -c 'import time; print(time.monotonic_ns())' > evidence/preflight/instrumentation-start.txt
timeout --kill-after=10s 300 adb shell am instrument -w -r -e search_mode "$mode" cp.nativegate.test/.GateInstrumentation | tee evidence/instrumentation.txt
grep -F "CP_HOME_QUERY_PASS mode=$mode sameGraph=true exactMeasuredStateRestored=true taps=7 backs=2 textInputs=1" evidence/instrumentation.txt
grep -Fx 'INSTRUMENTATION_CODE: -1' evidence/instrumentation.txt
if grep -Eq 'CP_HOME_QUERY_(FAIL|CLEANUP_FAIL)|INSTRUMENTATION_FAILED|Process crashed' evidence/instrumentation.txt; then exit 1; fi
