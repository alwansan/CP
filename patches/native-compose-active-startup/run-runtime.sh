#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-nativeui-gate"
REPORT="$OUT/report"
mkdir -p "$REPORT"
# Capture the actual failing interval, including renderer exceptions and window changes.
adb logcat -v threadtime -s AndroidRuntime:E ActivityManager:I ActivityTaskManager:I WindowManager:I CPNativeGate:I CPNativeUi:I > "$REPORT/live-gate-logcat.txt" 2>&1 &
LOG_PID=$!
cleanup() {
    rc=$?
    trap - EXIT
    kill "$LOG_PID" 2>/dev/null || true
    wait "$LOG_PID" 2>/dev/null || true
    timeout 30 adb logcat -d -b crash > "$REPORT/gate-crash.txt" 2>&1 || true
    timeout 30 adb shell dumpsys window displays > "$REPORT/gate-window.txt" 2>&1 || true
    timeout 30 adb shell dumpsys activity activities > "$REPORT/gate-activity.txt" 2>&1 || true
    timeout 30 adb shell dumpsys activity lastanr > "$REPORT/gate-lastanr.txt" 2>&1 || true
    # Preserve screenshots before emulator shutdown even if instrumentation
    # stopped before its first successful route assertion.
    if [[ "${CP_RENDERER_GATE:-0}" == 1 ]]; then
        for image in rtl-home rtl-search rtl-downloads ltr-account failure; do
            if timeout 10 adb shell test -f "/data/local/tmp/cp-private-dock-$image.png"; then
                timeout 20 adb pull "/data/local/tmp/cp-private-dock-$image.png" "$REPORT/" >/dev/null || true
            fi
        done
    fi
    if [[ "$rc" != 0 ]]; then
        tail -120 "$REPORT/live-gate-logcat.txt" || true
        cat "$REPORT/gate-crash.txt" || true
    fi
    exit "$rc"
}
trap cleanup EXIT
adb install -r "$OUT/gate-signed.apk"
adb install "$OUT/test-signed.apk"
python3 patches/native-compose-active-startup/smoke-active-legacy.py
# Check that a non-privileged external launch cannot open the private activity.
adb shell am start -n com.cinemana.pro/cp.nativegate.NativeGateActivity > "$OUT/report/external-launch.txt" 2>&1 || true
grep -Ei 'Permission Denial|not exported|SecurityException' "$OUT/report/external-launch.txt"
# The original app's signed instrumentation runs under its own UID.
EXTRA=()
if [[ "${CP_RENDERER_GATE:-0}" == 1 ]]; then
    adb shell am start -n com.cinemana.pro/com.alwansan.cinemana.composelab.NativeUiProbeActivity > "$OUT/report/external-renderer-launch.txt" 2>&1 || true
    grep -Ei 'Permission Denial|not exported|SecurityException' "$OUT/report/external-renderer-launch.txt"
    EXTRA=(-e renderer true)
fi
timeout 240 adb shell am instrument -w -r "${EXTRA[@]}" cp.nativegate.test/.GateInstrumentation | tee "$OUT/report/instrumentation.txt"
grep -F 'CP_NATIVEUI_FACTORY_IN_PACKAGE_PASS main=' "$OUT/report/instrumentation.txt"
grep -E 'INSTRUMENTATION_CODE: -1' "$OUT/report/instrumentation.txt"
if grep -qE 'CP_NATIVEUI_FACTORY_IN_PACKAGE_FAIL|INSTRUMENTATION_FAILED|Process crashed' "$OUT/report/instrumentation.txt"; then exit 1; fi

if [[ "${CP_RENDERER_GATE:-0}" == 1 ]]; then
    grep -F 'CP_SAME_PACKAGE_COMPOSE_RENDER_PASS main=' "$OUT/report/instrumentation.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_NAMED_TABS_PASS labels=5 unselectedActions=4 selectedActionSuppressed=true' "$OUT/report/instrumentation.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_LEAF_PASS labels=5 descendants=cleared realSelectable=true' "$OUT/report/instrumentation.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_DIRECTION_FRESH_PASS transitions=1 stableFrames=2 cache=cleared' "$OUT/report/instrumentation.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_FOCUS_READY_PASS previewWindow=verified taps=6 contrast=verified' "$OUT/report/instrumentation.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_NAMED_TABS_PASS labels=5 unselectedActions=4 selectedActionSuppressed=true' "$OUT/report/live-gate-logcat.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_LEAF_PASS labels=5 descendants=cleared realSelectable=true' "$OUT/report/live-gate-logcat.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_DIRECTION_FRESH_PASS transitions=1 stableFrames=2 cache=cleared' "$OUT/report/live-gate-logcat.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_FOCUS_READY_PASS previewWindow=verified taps=6 contrast=verified' "$OUT/report/live-gate-logcat.txt"
    test "$(grep -c 'CP_DOCK_PREVIEW_REQUEST key=' "$OUT/report/live-gate-logcat.txt")" -eq 6
    test "$(grep -c 'CP_PRIVATE_COMPOSE_DOCK_TAP key=' "$OUT/report/live-gate-logcat.txt")" -eq 6
    grep -F 'CP_DOCK_PREVIEW_WINDOW_FOCUS focused=true' "$OUT/report/live-gate-logcat.txt"
    grep -F 'CP_DOCK_PREVIEW_REQUEST key=categories requests=1' "$OUT/report/live-gate-logcat.txt"
    grep -F 'CP_DOCK_PREVIEW_REQUEST key=search requests=2' "$OUT/report/live-gate-logcat.txt"
    grep -F 'CP_DOCK_PREVIEW_REQUEST key=account requests=3' "$OUT/report/live-gate-logcat.txt"
    grep -F 'CP_DOCK_PREVIEW_REQUEST key=home requests=4' "$OUT/report/live-gate-logcat.txt"
    grep -F 'CP_DOCK_PREVIEW_REQUEST key=downloads requests=5' "$OUT/report/live-gate-logcat.txt"
    grep -F 'CP_DOCK_PREVIEW_REQUEST key=account requests=6' "$OUT/report/live-gate-logcat.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_PASS routes=5 rtl=ltr requests=6 motionOff=observed close=verified previewOnly=true' "$OUT/report/instrumentation.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_PASS routes=5 rtl=ltr requests=6 motionOff=observed close=verified previewOnly=true' "$OUT/report/live-gate-logcat.txt"
    for image in rtl-home rtl-search rtl-downloads ltr-account; do
        adb pull "/data/local/tmp/cp-private-dock-$image.png" "$REPORT/" >/dev/null
        test -s "$REPORT/cp-private-dock-$image.png"
    done
fi
