#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-compose-lab"
adb install -r "$OUT/main.apk"
adb install -r "$OUT/test.apk"
adb logcat -c
adb shell am instrument -w -r com.alwansan.cinemana.composelab.test/androidx.test.runner.AndroidJUnitRunner | tee "$OUT/android-test-raw.txt"
tr -d '\r' < "$OUT/android-test-raw.txt" > "$OUT/android-test.txt"
adb logcat -d -s System.out:I | tee "$OUT/android-metrics.txt"
adb logcat -d -s AndroidRuntime:E CPNativeUi:I ActivityTaskManager:I ActivityManager:I | tee "$OUT/android-runtime.txt"
adb logcat -d -s CPComposeOwner:I | tee "$OUT/owner-fixture.txt"
adb shell dumpsys activity lastanr > "$OUT/last-anr.txt" || true
grep -F 'CP_COMPOSE_OWNER_RECOMPOSITION_PASS metadataUpdates=8' "$OUT/android-metrics.txt"
grep -F 'CP_COMPOSE_OWNER_KEYSET_SHIFT_PASS rows=2,3,2 stable=verified progress=25,75 stale=hidden removed=verified' "$OUT/android-metrics.txt"
grep -F 'CP_COMPOSE_OWNER_LIST_PROJECTION_PASS assertions=10' "$OUT/android-metrics.txt"
grep -F 'CP_COMPOSE_OWNER_IPC_PASS' "$OUT/android-metrics.txt"
grep -F 'CP_COMPOSE_OWNER_TIMEOUT_DEATH_PASS' "$OUT/android-metrics.txt"
grep -F 'CP_COMPOSE_NATIVEUI_STARTUP_PASS' "$OUT/android-metrics.txt"
grep -F 'CP_COMPOSE_NATIVEUI_FACTORY_PASS' "$OUT/android-metrics.txt"
grep -F 'CP_OWNER_FIXTURE_DELAY_BEGIN' "$OUT/owner-fixture.txt"
grep -F 'CP_OWNER_FIXTURE_DELAY_END' "$OUT/owner-fixture.txt"
grep -F 'CP_COMPOSE_LAB_PASS' "$OUT/android-metrics.txt"
grep -F 'CP_COMPOSE_IDLE' "$OUT/android-metrics.txt"
grep -F 'CP_COMPOSE_LOAD' "$OUT/android-metrics.txt"
grep -F 'CP_COMPOSE_FRAME_PHASES_PASS metrics=input,layout,draw,sync,gpu stages=idle,load' "$OUT/android-metrics.txt"
grep -Fx 'INSTRUMENTATION_CODE: -1' "$OUT/android-test.txt"
grep -F 'OK (7 tests)' "$OUT/android-test.txt"
grep -F 'CP_COMPOSE_DOCK_CONTROLLED_PASS routes=5 rtl=ltr acknowledgedOnly=true callbacks=6 motionOff=verified' "$OUT/android-metrics.txt"
grep -F 'CP_COMPOSE_DOCK_LARGE_TEXT_PASS scale=1.4 geometry=verified labels=5' "$OUT/android-metrics.txt"
grep -F 'CP_COMPOSE_OWNER_ACTIONLESS_SKIP_PASS metadataUpdates=8' "$OUT/android-metrics.txt"
grep -F 'CP_COMPOSE_OWNER_ITEM_ACTION_PROJECTION_PASS absent=verified serialSkip=verified disabled=verified rotated=verified stale=hidden' "$OUT/android-metrics.txt"
grep -F 'CP_COMPOSE_OWNER_COHERENT_SNAPSHOT_PASS rows=0,4,0 serial=2,3,13 metadataUpdates=8 listSkipped=verified' "$OUT/android-metrics.txt"
if grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED' "$OUT/android-test.txt"; then exit 1; fi
echo CP_COMPOSE_LAB_RELEASE_GATE_PASS
