#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-group-mutation-baseline"
APK=candidate/Cinemana-Pro-Native-Compose-Candidate.apk
MODE=legacy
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
expected="$(python3 -c 'import json; print(json.load(open("qa/group-mutation-baseline/candidate-lock.json"))["apk_sha256"])')"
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
        touch "$RUNNER_TEMP/cp-mutation-baseline-record-stop"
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
    for f in $(adb shell 'ls /data/local/tmp/cp-mutation-baseline-video-*.mp4' 2>/dev/null | tr -d '\r'); do
        adb pull "$f" "evidence/video/$(basename "$f")" >/dev/null
    done
    if [[ "$rc" = 0 ]]; then
        python3 - <<'PY'
from pathlib import Path
for label in ("mutation-items-before","mutation-groups-before","mutation-target-members","mutation-rename-menu","mutation-rename-cancel-dialog","mutation-rename-canceled","mutation-rename-confirm-dialog","mutation-renamed","mutation-renamed-members","mutation-delete-cancel-dialog","mutation-delete-canceled","mutation-delete-confirm-dialog","mutation-deleted-populated","mutation-survivor-members","mutation-delete-empty-dialog","mutation-deleted-empty","mutation-items-after"):
    f = Path("evidence/screens/cp-parity-"+label+".png")
    assert f.stat().st_size > 1024 and f.read_bytes()[:8] == b"\x89PNG\r\n\x1a\n", label
videos=list(Path("evidence/video").glob("cp-mutation-baseline-video-*.mp4"))
assert videos, "missing screen recording"
for f in videos:
    assert f.stat().st_size > 4096 and b"ftyp" in f.open("rb").read(32), f
PY
        if [[ $? != 0 ]]; then rc=1; fi
        if [[ -s evidence/logs/crash.txt ]]; then rc=1; fi
        if grep -Eiq 'ANR in com\.cinemana\.pro|Application Not Responding: com\.cinemana\.pro' evidence/logs/last-anr.txt; then rc=1; fi
    fi
    {
        echo '# Exact signed APK: original group rename/delete fixture'
        echo
        echo "Runtime exit: $rc"
        echo 'API 35 / x86_64 / offline / disposable synthetic Room fixture.'
        echo 'Not production content, ARM64 remux, phone performance, or legacy action parity.'
        echo 'See instrumentation.txt, identity.json, logs, per-viewport captures, and video segments.'
        echo 'Requires actual cancel/confirm rename and delete, exact selected same-name ID, populated deletion unassigns only its members, empty deletion preserves all other rows, unchanged all other measured app/transport fields and dual-bound non-media file bytes/length/mtime, exact cleanup.'
        echo 'Only a fixed synthetic name on a fresh independent offline emulator. No playback, real media, provider, or production data. File witness is non-media, not a readiness claim.'
        echo 'Failures must be investigated from captured evidence, not counted as parity.'
    } > evidence/REPORT.md
    exit "$rc"
}
trap collect EXIT
rm -f "$RUNNER_TEMP/cp-mutation-baseline-record-stop"
(
  for n in 1 2 3; do
    [[ ! -e "$RUNNER_TEMP/cp-mutation-baseline-record-stop" ]] || break
    adb shell screenrecord --time-limit 170 "/data/local/tmp/cp-mutation-baseline-video-$n.mp4" || break
  done
) > evidence/logs/recorder.txt 2>&1 &
record_pid=$!
timeout --kill-after=10s 360 adb shell am instrument -w -r -e membership_parity_mode "$MODE" cp.nativegate.test/.GateInstrumentation | tee evidence/instrumentation.txt
grep -F "CP_LEGACY_GROUP_MUTATION_PASS renameCancel=verified renameId=verified deleteCancel=verified unassign=verified emptyDelete=verified survivor=verified otherData=verified fileBytes=verified cleanup=verified" evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_CODE: -1' evidence/instrumentation.txt
# Actual witness count, exact stages, and one stable nonmembership/file hash.
timeout 20 adb logcat -d -v threadtime -s CPNativeGate:I '*:S' > evidence/mutation-witness.txt
python3 - <<'PY'
from pathlib import Path
import re
logs=Path("evidence/mutation-witness.txt").read_text()
expected={
    "seed":("[810001, 810002, 810003]","[810001, 810001, 810002, 0]"),
    "rename-cancel":("[810001, 810002, 810003]","[810001, 810001, 810002, 0]"),
    "rename-commit":("[810001, 810002, 810003]","[810001, 810001, 810002, 0]"),
    "rename-route":("[810001, 810002, 810003]","[810001, 810001, 810002, 0]"),
    "delete-cancel":("[810001, 810002, 810003]","[810001, 810001, 810002, 0]"),
    "delete-populated":("[810002, 810003]","[0, 0, 810002, 0]"),
    "survivor-route":("[810002, 810003]","[0, 0, 810002, 0]"),
    "delete-empty":("[810002]","[0, 0, 810002, 0]"),
    "return":("[810002]","[0, 0, 810002, 0]"),
}
rows=re.findall(r"CP_LEGACY_MUTATION_STAGE stage=([a-z-]+) groups=(\[[^\]]+\]) bindings=(\[[^\]]+\]) otherData=([0-9a-f]{64}) file=([0-9a-f]{64}) length=4096 path=([0-9a-f]{64}) mtime=([0-9]+)",logs)
assert len(rows)==len(expected) and {s:(g,b) for s,g,b,*_ in rows}==expected,"exact stage states"
assert len({tuple(r[3:]) for r in rows})==1 and int(rows[0][-1])>0,"nonmembership data/file/path/mtime drift"
assert "CP_LEGACY_GROUP_MUTATION_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed" in logs
print("CP_LEGACY_GROUP_MUTATION_WITNESS_PASS stages=9 otherData=stable file=stable exactBindings=verified")
PY
if grep -Eq 'CP_LEGACY_GROUP_MUTATION_FAIL|INSTRUMENTATION_FAILED|Process crashed' evidence/instrumentation.txt; then exit 1; fi
