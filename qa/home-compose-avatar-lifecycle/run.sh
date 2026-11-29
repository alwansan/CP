#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-home-compose-avatar-lifecycle"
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
expected="$(python3 -c 'import json; print(json.load(open("qa/home-compose-avatar/candidate-lock.json"))["apk_sha256"])')"
printf '%s  %s\n' "$expected" "$APK" | sha256sum --check
adb install "$APK"
adb install "$OUT/probe.apk"
adb shell getprop ro.product.cpu.abi > evidence/logs/abi.txt
adb shell settings get global airplane_mode_on > evidence/logs/airplane.txt
adb logcat -c
fixture_owned=0
collect() {
    rc=$?
    trap - EXIT
    set +e
    timeout 20 adb logcat -d -v threadtime -s CPNativeGate:I CPOwnerAuto:I CPNativeUi:I CinemanaStartupTrace:I CinemanaLocal:I ActivityManager:I ActivityTaskManager:I AndroidRuntime:E '*:S' > evidence/logs/logcat.txt || rc=1
    timeout 20 adb logcat -d -b crash > evidence/logs/crash.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 activity lastanr > evidence/logs/last-anr.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 window displays > evidence/logs/window.txt || rc=1
    for label in guest editor picker preview saved returned mounted-avatar background resumed before-recreate recreated-legacy remounted rollback; do
        adb pull "/data/local/tmp/cp-home-avatar-$label.png" evidence/screens/ >/dev/null 2>&1 || rc=1
    done
    if [[ "$rc" != 0 ]]; then
        for label in failure failure-restored diagnostic-restored-first diagnostic-restored-final diagnostic-recreated-legacy; do
            adb pull "/data/local/tmp/cp-home-avatar-$label.png" evidence/screens/ >/dev/null 2>&1 || true
        done
    fi
    if [[ "$fixture_owned" = 1 ]]; then
        if adb shell rm -f /sdcard/Download/CP-Dock-Avatar-164.png && adb shell test ! -e /sdcard/Download/CP-Dock-Avatar-164.png; then
            echo CP_HOME_AVATAR_INPUT_CLEANUP_PASS > evidence/input-cleanup.txt
        else rc=1; fi
    fi
    python3 qa/home-compose-avatar-lifecycle/check.py | tee evidence/witness.txt || rc=1
    {
        echo '# Exact signed candidate: actual loaded local avatar lifecycle'
        echo "Runtime exit: $rc"
        echo 'Fresh offline API35 x86_64, single synthetic PNG via actual system picker, no real account, credentials, storage override or permission grant.'
        if [[ "$rc" = 0 ]]; then echo 'One original picker/Save seed; actual loaded owner/Compose background, resume, recreation, explicit remount and original callback rollback passed.'; else echo 'Gate open; inspect retained original editor, system picker or actual owner/Compose pixel evidence.'; fi
        echo 'Local profile only; not remote authentication/logout, all account routes, animation performance or ARM64/phone parity. Synthetic saved profile stays in discarded emulator.'
    } > evidence/REPORT.md
    exit "$rc"
}
trap collect EXIT
fixture="$RUNNER_TEMP/CP-Dock-Avatar-164.png"
python3 qa/home-compose-avatar/fixture.py "$fixture"
test "$(wc -c < "$fixture")" -eq 222
printf '%s  %s\n' b14181107430333a430733962367b2a2747f1534b31ec24dc48e9d9a558edea0 "$fixture" | sha256sum --check
adb shell test -d /sdcard/Download
adb shell test ! -e /sdcard/Download/CP-Dock-Avatar-164.png
fixture_owned=1
adb push "$fixture" /sdcard/Download/CP-Dock-Avatar-164.png
sha256sum "$fixture" > evidence/fixture-sha256.txt
adb shell sha256sum /sdcard/Download/CP-Dock-Avatar-164.png > evidence/fixture-device-sha256.txt
test "$(cut -d ' ' -f1 evidence/fixture-sha256.txt)" = "$(cut -d ' ' -f1 evidence/fixture-device-sha256.txt | tr -d '\r')"
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/CP-Dock-Avatar-164.png > evidence/fixture-scan.txt
timeout --kill-after=10s 420 adb shell am instrument -w -r cp.nativegate.test/.GateInstrumentation | tee evidence/instrumentation.txt
grep -F 'CP_HOME_LOADED_AVATAR_LIFECYCLE_PASS seed=originalPickerSave background=stopped resume=sameInstance recreate=newInstance remount=explicit oldLease=released finalCallback=restored profile=unchanged taps=2' evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_CODE: -1' evidence/instrumentation.txt
if grep -Eq 'CP_HOME_LOCAL_AVATAR_FAIL|CP_HOME_AVATAR_CLEANUP_FAIL|INSTRUMENTATION_FAILED|Process crashed' evidence/instrumentation.txt; then exit 1; fi
