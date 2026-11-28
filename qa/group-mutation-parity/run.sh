#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-group-mutation-parity"
APK=candidate/Cinemana-Pro-Native-Compose-Candidate.apk
MODE="${1:?require legacy or compose mode}"
[[ "$MODE" == legacy || "$MODE" == compose ]]
mkdir -p evidence/{screens,video,logs}
printf '%s\n' "$MODE" > evidence/mode.txt
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" = x86_64
# Fresh emulator only: never clear or mutate a previously installed app.
if adb shell pm path com.cinemana.pro | grep -q '^package:'; then echo "Refusing existing installation"; exit 1; fi
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
test "$(adb shell settings get global airplane_mode_on | tr -d '\r')" = 1
expected="$(python3 -c 'import json; print(json.load(open("qa/group-mutation-parity/candidate-lock.json"))["apk_sha256"])')"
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
        touch "$RUNNER_TEMP/cp-mutation-parity-record-stop"
        adb shell pkill -INT -x screenrecord >/dev/null 2>&1
        sleep 1
        adb shell pkill -INT -x screenrecord >/dev/null 2>&1
        wait "$record_pid"
    fi
    timeout 20 adb logcat -d -v threadtime -s CPNativeGate:I CPOwnerAuto:I CPNativeUi:I ActivityTaskManager:I AndroidRuntime:E '*:S' > evidence/logs/logcat.txt
    timeout 20 adb logcat -d -b crash > evidence/logs/crash.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 activity lastanr > evidence/logs/last-anr.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 window displays > evidence/logs/window.txt
    for f in $(adb shell 'ls /data/local/tmp/cp-parity-*.png' 2>/dev/null | tr -d '\r'); do
        adb pull "$f" "evidence/screens/$(basename "$f")" >/dev/null
    done
    for f in $(adb shell 'ls /data/local/tmp/cp-mutation-parity-video-*.mp4' 2>/dev/null | tr -d '\r'); do
        adb pull "$f" "evidence/video/$(basename "$f")" >/dev/null
    done
    if [[ "$rc" = 0 ]]; then
        python3 - <<'PY'
from pathlib import Path
for label in ("mutation-items-before","mutation-groups-before","mutation-target-members","mutation-rename-menu","mutation-rename-cancel-dialog","mutation-rename-canceled","mutation-rename-confirm-dialog","mutation-renamed","mutation-renamed-members","mutation-delete-cancel-dialog","mutation-delete-canceled","mutation-delete-confirm-dialog","mutation-deleted-populated","mutation-survivor-members","mutation-delete-empty-dialog","mutation-deleted-empty","mutation-items-after"):
    f = Path("evidence/screens/cp-parity-"+label+".png")
    assert f.stat().st_size > 1024 and f.read_bytes()[:8] == b"\x89PNG\r\n\x1a\n", label
videos=list(Path("evidence/video").glob("cp-mutation-parity-video-*.mp4"))
assert videos, "missing screen recording"
for f in videos:
    assert f.stat().st_size > 4096 and b"ftyp" in f.open("rb").read(32), f
PY
        if [[ $? != 0 ]]; then rc=1; fi
        if [[ -s evidence/logs/crash.txt ]] || ! grep -q 'ACTIVITY MANAGER LAST ANR' evidence/logs/last-anr.txt || grep -Eiq 'ANR in com\.cinemana\.pro|Application Not Responding: com\.cinemana\.pro' evidence/logs/last-anr.txt; then rc=1; fi
    fi
    {
        echo '# Exact signed APK: separate legacy / Compose group mutation fixture'
        echo
        echo "Runtime exit: $rc"
        echo 'API 35 / x86_64 / offline / disposable synthetic Room fixture.'
        echo 'Not production content, ARM64 remux, phone performance, or legacy action parity.'
        echo 'See instrumentation.txt, identity.json, logs, per-viewport captures, and video segments.'
        echo 'Requires explicit rename/delete cancel and confirm, exact selected duplicate ID, populated/empty deletion, stable all other DB fields and dual-bound non-media file bytes/path/mtime, exact cleanup.'
        echo 'Only a fixed synthetic name on a fresh independent offline emulator. No playback, real media, provider, or production data. File witness is non-media, not a readiness claim.'
        echo 'Failures must be investigated from captured evidence, not counted as parity.'
    } > evidence/REPORT.md
    exit "$rc"
}
trap collect EXIT
rm -f "$RUNNER_TEMP/cp-mutation-parity-record-stop"
(
  for n in 1 2 3; do
    [[ ! -e "$RUNNER_TEMP/cp-mutation-parity-record-stop" ]] || break
    adb shell screenrecord --time-limit 170 "/data/local/tmp/cp-mutation-parity-video-$n.mp4" || break
  done
) > evidence/logs/recorder.txt 2>&1 &
record_pid=$!
timeout --kill-after=10s 360 adb shell am instrument -w -r -e membership_parity_mode "$MODE" cp.nativegate.test/.GateInstrumentation | tee evidence/instrumentation.txt
grep -F "CP_GROUP_MUTATION_PARITY_MODE_PASS mode=$MODE renameCancel=verified renameId=verified deleteCancel=verified unassign=verified emptyDelete=verified survivor=verified otherData=verified fileBytes=verified cleanup=verified" evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_CODE: -1' evidence/instrumentation.txt
if grep -Eq 'CP_GROUP_MUTATION_PARITY_MODE_FAIL|INSTRUMENTATION_FAILED|Process crashed' evidence/instrumentation.txt; then exit 1; fi
