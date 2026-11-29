#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-item-membership-postcommit"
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
    timeout 20 adb logcat -d -b crash > evidence/logs/crash.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 activity lastanr > evidence/logs/last-anr.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 window displays > evidence/logs/window.txt || rc=1
    for label in items dialog pending warning stable destination source; do
        adb pull "/data/local/tmp/cp-owner-item-ui-postcommit-$label.png" evidence/screens/ >/dev/null 2>&1 || rc=1
    done
    if [[ "$rc" = 0 ]]; then python3 qa/item-membership-postcommit/check.py | tee evidence/witness.txt || rc=1; fi
    if [[ "$rc" != 0 ]]; then adb pull /data/local/tmp/cp-owner-item-ui-postcommit-failure.png evidence/screens/ >/dev/null 2>&1 || true; fi
    {
        echo '# Exact APK actual Compose postcommit acknowledgement deadline (test-only)'
        echo "Runtime exit: $rc"
        echo 'Fresh offline API35 x86_64; unchanged locked candidate and separate instrumentation.'
        if [[ "$rc" = 0 ]]; then
            echo 'Actual admitted confirmation committed on real owner worker before deadline, normal result delivery lane held until client timed out; no accepted late acknowledgement, no retry or fallback, stable committed membership and file, explicit fresh read-only reconciliation.'
        else
            echo 'Gate failed: inspect instrumentation, stage markers, exact witnesses and available screenshots. Do not infer a passed timeout/retirement/cleanup test.'
        fi
        echo 'Scope: postcommit reply unavailable to the actual client through its deadline, requiring a successful gate; not packet-level transport loss or independent late-packet injection. No ARM64 runtime, phone or final release. Candidate is not modified or re-signed.'
    } > evidence/REPORT.md
    exit "$rc"
}
trap collect EXIT
timeout --kill-after=10s 420 adb shell am instrument -w -r cp.nativegate.test/.GateInstrumentation | tee evidence/instrumentation.txt
grep -F 'CP_REAL_OWNER_ITEM_POSTCOMMIT_MODE_PASS actualClient=verified admitted=verified committed=verified timeout=verified retired=verified noReplay=verified reconciled=verified cleanup=verified' evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_CODE: -1' evidence/instrumentation.txt
if grep -Eq 'CP_REAL_OWNER_ITEM_POSTCOMMIT_MODE_FAIL|INSTRUMENTATION_FAILED|Process crashed' evidence/instrumentation.txt; then exit 1; fi
