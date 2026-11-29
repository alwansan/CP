#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-item-delete-shared"
APK=candidate/Cinemana-Pro-Native-Compose-Candidate.apk
mkdir -p evidence/logs evidence/screens
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" = x86_64
if adb shell pm path com.cinemana.pro | grep -q '^package:'; then echo 'Refusing existing app'; exit 1; fi
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
test "$(adb shell settings get global airplane_mode_on | tr -d '\r')" = 1
expected="$(python3 -c 'import json; print(json.load(open("qa/item-membership-postcommit/candidate-lock.json"))["apk_sha256"])')"
printf '%s  %s\n' "$expected" "$APK" | sha256sum --check
adb install "$APK"
adb install "$OUT/probe.apk"
adb shell getprop ro.product.cpu.abi > evidence/logs/abi.txt
adb shell settings get global airplane_mode_on > evidence/logs/airplane.txt
adb logcat -c
collect() {
    rc=$?
    trap - EXIT
    set +e
    timeout 20 adb logcat -d -v threadtime -s CPNativeGate:I CPOwnerAuto:I CPNativeUi:I CinemanaStartupTrace:I ActivityManager:I ActivityTaskManager:I AndroidRuntime:E '*:S' > evidence/logs/logcat.txt || rc=1
    # Existing app audit logger contains caller stacks. Export ONLY the exact
    # disposable target's delete-request events, not unrelated app logs.
    timeout 20 adb logcat -d -v threadtime -s CA1_BATCH:I '*:S' | awk '/"stage":"metadata_delete_requested"/ && /id=cp-owner-ui-fixture-002 reason=/' > evidence/logs/target-delete-audit.txt || rc=1
    timeout 20 adb logcat -d -b crash > evidence/logs/crash.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 activity lastanr > evidence/logs/last-anr.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 window displays > evidence/logs/window.txt || rc=1
    for label in shared-before shared-after; do
        adb pull "/data/local/tmp/cp-parity-$label.png" evidence/screens/ >/dev/null 2>&1 || rc=1
    done
    if [[ "$rc" = 0 ]]; then python3 qa/item-delete-shared/check.py | tee evidence/witness.txt || rc=1; fi
    if [[ "$rc" != 0 ]]; then adb pull /data/local/tmp/cp-parity-shared-failure.png evidence/screens/ >/dev/null 2>&1 || true; fi
    {
        echo '# Exact APK Delete94 shared-file rejection diagnostic (test-only)'
        echo "Runtime exit: $rc"
        echo 'Fresh offline API35 x86_64; exact unchanged candidate and separate instrumentation.'
        if [[ "$rc" = 0 ]]; then
            echo 'Actual Delete94 result rejects shared path; all rows and file retained, but persisted invalidation and CANCELLED phase observed. Diagnostic PASS means a partial effect reproduced, NOT safe rejection.'
        else
            echo 'Diagnostic did not establish expected shared-path rejection and partial effect. Inspect actual callback and evidence; no retry or cleanup.'
        fi
        echo 'Separate actual journaled API test, not legacy one-click parity or media conversion. No production wiring; fresh disposable emulator destroyed by runner.'
    } > evidence/REPORT.md
    exit "$rc"
}
trap collect EXIT
timeout --kill-after=10s 420 adb shell am instrument -w -r cp.nativegate.test/.GateInstrumentation | tee evidence/instrumentation.txt
grep -F 'CP_SHARED_DELETE_DIAGNOSTIC_PASS rejected=true sharedRetained=true partialEffect=true noReplay=true' evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_CODE: -1' evidence/instrumentation.txt
if grep -Eq 'CP_SHARED_DELETE_DIAGNOSTIC_FAIL|INSTRUMENTATION_FAILED|Process crashed' evidence/instrumentation.txt; then exit 1; fi
