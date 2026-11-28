#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-downloads-parity"
APK=candidate/Cinemana-Pro-Native-Compose-Candidate.apk
mkdir -p evidence/{screens,video,logs}
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" = x86_64
# Fresh emulator only: never clear or mutate a previously installed app.
if adb shell pm path com.cinemana.pro | grep -q '^package:'; then echo "Refusing existing installation"; exit 1; fi
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
test "$(adb shell settings get global airplane_mode_on | tr -d '\r')" = 1
printf '%s  %s\n' 1ab52a4086b39f120f8ce257775172b32e31f8491862c8b6b1bcb09e79d9c829 "$APK" | sha256sum --check
adb install "$APK"
adb install "$OUT/probe.apk"
adb shell getprop ro.product.cpu.abi > evidence/logs/abi.txt
adb shell settings get global airplane_mode_on > evidence/logs/airplane.txt
adb shell wm size > evidence/logs/screen.txt
adb logcat -c
record_pid=""
collect() {
    rc=$?
    trap - EXIT
    set +e
    if [[ -n "$record_pid" ]]; then
        adb shell pkill -INT -x screenrecord >/dev/null 2>&1
        wait "$record_pid"
    fi
    timeout 20 adb logcat -d -v threadtime -s CPNativeGate:I CPOwnerAuto:I CPNativeUi:I ActivityTaskManager:I AndroidRuntime:E '*:S' > evidence/logs/logcat.txt
    timeout 20 adb logcat -d -b crash > evidence/logs/crash.txt
    timeout 20 adb shell dumpsys -t 8 activity lastanr > evidence/logs/last-anr.txt
    timeout 20 adb shell dumpsys -t 8 window displays > evidence/logs/window.txt
    for f in $(adb shell 'ls /data/local/tmp/cp-parity-*.png' 2>/dev/null | tr -d '\r'); do
        adb pull "$f" "evidence/screens/$(basename "$f")" >/dev/null
    done
    adb pull /data/local/tmp/cp-parity.mp4 evidence/video/comparison.mp4 >/dev/null
    if [[ "$rc" = 0 ]]; then
        python3 - <<'PY'
from pathlib import Path
for label in ("surface-items", "surface-sort", "surface-groups", "surface-create-dialog", "surface-return"):
    f = Path("evidence/screens/cp-parity-"+label+".png")
    assert f.stat().st_size > 1024 and f.read_bytes()[:8] == b"\x89PNG\r\n\x1a\n", label
f = Path("evidence/video/comparison.mp4")
assert f.stat().st_size > 4096 and b"ftyp" in f.open("rb").read(32), "missing screen recording"
PY
        if [[ $? != 0 ]]; then rc=1; fi
        if grep -q 'com.cinemana.pro' evidence/logs/crash.txt; then rc=1; fi
    fi
    {
        echo '# Exact signed APK: legacy management surface baseline'
        echo
        echo "Runtime exit: $rc"
        echo 'API 35 / x86_64 / offline / disposable synthetic Room fixture.'
        echo 'No production content, commands, group mutation, playback or actual sorting.'
        echo 'See instrumentation.txt, identity.json, logs, five required captures, and video.'
        echo 'Required: four original rows before and after, sort controls drawn/dismissed, empty groups, create dialog canceled, unchanged measured fixture digest, and cleanup.'
        echo 'Opening and canceling a UI is not proof of native engine action parity; no destructive action was invoked.'
        echo 'Missing controls or failed assertions require investigation; never count as parity.'
    } > evidence/REPORT.md
    exit "$rc"
}
trap collect EXIT
adb shell screenrecord --time-limit 180 /data/local/tmp/cp-parity.mp4 > evidence/logs/recorder.txt 2>&1 &
record_pid=$!
timeout --kill-after=10s 240 adb shell am instrument -w -r cp.nativegate.test/.GateInstrumentation | tee evidence/instrumentation.txt
grep -F 'CP_LEGACY_MANAGEMENT_SURFACE_PASS sort=opened_dismissed groups=empty_dialog_canceled rows=4 measured_fields=stable cleanup=verified' evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_CODE: -1' evidence/instrumentation.txt
if grep -Eq 'CP_LEGACY_MANAGEMENT_SURFACE_FAIL|INSTRUMENTATION_FAILED|Process crashed' evidence/instrumentation.txt; then exit 1; fi
