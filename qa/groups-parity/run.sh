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
expected="$(python3 -c 'import json; print(json.load(open("qa/groups-parity/candidate-lock.json"))["apk_sha256"])')"
printf '%s  %s\n' "$expected" "$APK" | sha256sum --check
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
        touch "$RUNNER_TEMP/cp-group-record-stop"
        adb shell pkill -INT -x screenrecord >/dev/null 2>&1
        sleep 1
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
    for f in $(adb shell 'ls /data/local/tmp/cp-group-video-*.mp4' 2>/dev/null | tr -d '\r'); do
        adb pull "$f" "evidence/video/$(basename "$f")" >/dev/null
    done
    if [[ "$rc" = 0 ]]; then
        python3 - <<'PY'
from pathlib import Path
for label in ("group-legacy-items25", "group-legacy-v01", "group-legacy-tabs-restored", "group-compose-items25", "group-compose-p1-v01", "group-compose-p2-v01", "group-compose-items75", "group-compose-return", "group-legacy-items75"):
    f = Path("evidence/screens/cp-parity-"+label+".png")
    assert f.stat().st_size > 1024 and f.read_bytes()[:8] == b"\x89PNG\r\n\x1a\n", label
videos=list(Path("evidence/video").glob("cp-group-video-*.mp4"))
assert videos, "missing screen recording"
for f in videos:
    assert f.stat().st_size > 4096 and b"ftyp" in f.open("rb").read(32), f
PY
        if [[ $? != 0 ]]; then rc=1; fi
        if grep -q 'com.cinemana.pro' evidence/logs/crash.txt; then rc=1; fi
    fi
    {
        echo '# Exact signed APK: populated group names and download tab comparison'
        echo
        echo "Runtime exit: $rc"
        echo 'API 35 / x86_64 / offline / disposable synthetic Room fixture.'
        echo 'Not production content, ARM64 remux, phone performance, or legacy action parity.'
        echo 'See instrumentation.txt, identity.json, logs, per-viewport captures, and video segments.'
        echo 'Requires all 26 group identities in both surfaces, Compose pages 24+2, four item titles, 25 to 75 during group switch, unchanged measured fields per value, exact session close after switch and screen close, and cleanup.'
        echo 'Group entries are empty; no member navigation or mutation. Review pixels/video independently of accessibility, including recording coverage.'
        echo 'Failures must be investigated from captured evidence, not counted as parity.'
    } > evidence/REPORT.md
    exit "$rc"
}
trap collect EXIT
rm -f "$RUNNER_TEMP/cp-group-record-stop"
(
  for n in 1 2 3; do
    [[ ! -e "$RUNNER_TEMP/cp-group-record-stop" ]] || break
    adb shell screenrecord --time-limit 170 "/data/local/tmp/cp-group-video-$n.mp4" || break
  done
) > evidence/logs/recorder.txt 2>&1 &
record_pid=$!
timeout --kill-after=10s 360 adb shell am instrument -w -r cp.nativegate.test/.GateInstrumentation | tee evidence/instrumentation.txt
grep -F 'CP_GROUP_PARITY_PASS groups=26 pages=24,2 items=4 progress=25,75 same_data=verified exactCloseSessions=2 cleanup=verified' evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_CODE: -1' evidence/instrumentation.txt
# Independently require actual stable viewport and full traversal/close markers.
adb logcat -d -s CPNativeGate:I CPOwnerAuto:I '*:S' > evidence/group-gates.txt
for gate in 'CP_GROUP_PARITY_LEGACY_TABS_RESTORED' 'CP_GROUP_PARITY_SETTLED' 'CP_GROUP_PARITY_NAMES group-legacy' 'CP_GROUP_PARITY_NAMES group-compose-p1' 'CP_GROUP_PARITY_NAMES group-compose-p2' 'CP_GROUP_PARITY_CLOSE_PASS reason=tab-switch' 'CP_GROUP_PARITY_CLOSE_PASS reason=screen-close' 'CP_GROUP_PARITY_CLEANUP_PASS'; do
    grep -F "$gate" evidence/group-gates.txt
done
grep -F 'CP_GROUP_PARITY_LEGACY_TABS_RESTORED' evidence/group-gates.txt > evidence/legacy-tabs-restored.txt
if grep -Eq 'CP_GROUP_PARITY_FAIL|INSTRUMENTATION_FAILED|Process crashed' evidence/instrumentation.txt; then exit 1; fi
