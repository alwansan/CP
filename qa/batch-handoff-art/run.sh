#!/usr/bin/env bash
set -euo pipefail
P=qa/batch-handoff-art
OUT="$RUNNER_TEMP/cp-batch-handoff-art"
APK=candidate/Cinemana-Pro-Native-Compose-Candidate.apk
mkdir -p evidence/logs
printf 'actual_art=true\nfixture_only=true\nbatch_screen=false\ndispatch=false\nproduction_binding=false\nactual_owner=false\nactual_view=false\nactual_path=false\ncomputed_string_only=true\ncallbacks_executed=false\n' > evidence/scope.txt
collect(){
  rc=$?
  trap - EXIT
  set +e
  timeout 20 adb logcat -d -v threadtime -s CPBatchHandoff:I AndroidRuntime:E '*:S' > evidence/logs/logcat.txt || rc=1
  timeout 20 adb logcat -d -b crash > evidence/logs/crash.txt || rc=1
  timeout 20 adb shell dumpsys -t 8 activity lastanr > evidence/logs/last-anr.txt || rc=1
  timeout 20 adb shell dumpsys -t 8 window displays > evidence/logs/window.txt || rc=1
  if [[ "$rc" = 0 ]]; then
    python3 "$P/check.py" | tee evidence/witness.txt || rc=1
  fi
  printf '# Exact signed APK detached batch handoff ART contract\nRuntime exit: %s\nOriginal wrapper, computed path string and detached listener registration only; no actual path/file, task method, callback execution, owner, screen, permission flow or dispatch.\n' "$rc" > evidence/REPORT.md
  exit "$rc"
}
trap collect EXIT
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" = x86_64
# Check package inventory without treating adb transport failures as absent.
adb shell pm list packages > evidence/packages-before.txt
if grep -Eq '^package:(com\.cinemana\.pro|cp\.nativegate\.test)\r?$' evidence/packages-before.txt; then exit 1; fi
echo 'fresh_app_and_probe_absent=true' > evidence/fresh-install.txt
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
python3 qa/home-compose-search-query-settled/offline.py observe
printf '%s  %s\n' ddb61181f6be3735d9c36f7d67aa7a374255679a9fc6defcf73ccc508612ebfe "$APK" | sha256sum --check
adb install "$APK"
adb install "$OUT/probe.apk"
python3 qa/home-compose-nested-reselect/preflight.py observe
python3 -c 'import time; print(time.monotonic_ns())' > evidence/preflight/instrumentation-start.txt
timeout --kill-after=10s 180 adb shell am instrument -w -r cp.nativegate.test/.GateInstrumentation | tee evidence/instrumentation.txt
grep -Fx 'CP_BATCH_HANDOFF_PASS stages=3 dispatch=false screen=false offline=before_after' evidence/instrumentation.txt
grep -Fx 'INSTRUMENTATION_CODE: -1' evidence/instrumentation.txt
if grep -Eq 'CP_BATCH_HANDOFF_FAIL|INSTRUMENTATION_FAILED|Process crashed' evidence/instrumentation.txt; then exit 1; fi
# Retain initial offline witness; independent final shell observation, no toggles.
root="$PWD"
mkdir -p "$OUT/final-shell"
(cd "$OUT/final-shell" && python3 "$root/qa/home-compose-search-query-settled/offline.py" observe)
mv "$OUT/final-shell/evidence/offline" evidence/offline-final
