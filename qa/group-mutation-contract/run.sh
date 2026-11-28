#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-group-mutation-contract"
APK=candidate/Cinemana-Pro-Native-Compose-Candidate.apk
mkdir -p evidence/logs
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" = x86_64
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
adb logcat -c
collect() {
  rc=$?
  trap - EXIT
  set +e
  timeout 20 adb logcat -d -v threadtime -s CPNativeGate:I ActivityTaskManager:I AndroidRuntime:E '*:S' > evidence/logs/logcat.txt
  timeout 20 adb logcat -d -b crash > evidence/logs/crash.txt
  timeout 20 adb shell dumpsys -t 8 activity lastanr > evidence/logs/last-anr.txt
  if [[ "$rc" = 0 ]]; then
    if [[ -s evidence/logs/crash.txt ]] || grep -Eiq 'ANR in com\.cinemana\.pro|Application Not Responding: com\.cinemana\.pro' evidence/logs/last-anr.txt; then rc=1; fi
  fi
  printf '# Original owner Room callable transaction primitive (QA only)\n\nRuntime exit: %s\nFresh offline API35 x86_64 emulator, exact locked candidate; synthetic groups only. No production worker admission, IPC, UI mutation or ARM64 proof.\n' "$rc" > evidence/REPORT.md
  exit "$rc"
}
trap collect EXIT
timeout --kill-after=10s 240 adb shell am instrument -w -r -e membership_parity_mode contract cp.nativegate.test/.GateInstrumentation | tee evidence/instrumentation.txt
grep -F 'CP_ROOM_MUTATION_CONTRACT_PASS rename=verified nonemptyImage=verified borrowed=verified bound=verified stale=verified rollback3=verified atomicDelete=verified empty=verified otherData=verified file=verified cleanup=verified' evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_CODE: -1' evidence/instrumentation.txt
timeout 20 adb logcat -d -v threadtime -s CPNativeGate:I '*:S' > evidence/contract-witness.txt
python3 - <<'PY'
from pathlib import Path
import re
s=Path("evidence/contract-witness.txt").read_text()
rows=re.findall(r"CP_ROOM_MUTATION_STAGE stage=([a-z-]+) groups=(\[[^\]]+\]) bindings=(\[[^\]]+\]) otherData=([0-9a-f]{64}) file=([0-9a-f]{64}) length=4096 path=([0-9a-f]{64}) mtime=([0-9]+)",s)
original=("[810001, 810002, 810003]","[810001, 810001, 810002, 0]")
expected=[(stage,*original) for stage in ("seed","rejected","bound-rollback","rename-rollback","rename-commit","stale-rejected","unassign-rollback","delete-rollback")]
expected += [("delete-commit","[810002, 810003]","[0, 0, 810002, 0]"),("empty-commit","[810002]","[0, 0, 810002, 0]")]
assert [r[:3] for r in rows]==expected,"exact ordered stages and bindings"
assert len({r[3:] for r in rows})==1 and int(rows[0][-1])>0,"other data/file/path/mtime drift"
assert "CP_ROOM_MUTATION_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed" in s
print("CP_ROOM_MUTATION_WITNESS_PASS stages=10 rollback=3 exactBindings=verified file=stable")
PY
! grep -Eq 'CP_ROOM_MUTATION_CONTRACT_FAIL|INSTRUMENTATION_FAILED|Process crashed' evidence/instrumentation.txt
