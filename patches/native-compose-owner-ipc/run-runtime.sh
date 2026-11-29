#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-real-owner-ipc"
adb install -r "$OUT/signed.apk"
adb install "$OUT/test-signed.apk"
python3 patches/native-compose-active-startup/smoke-active-legacy.py
adb shell am startservice -n com.cinemana.pro/cp.realowner.RealOwnerService > "$OUT/report/external-service.txt" 2>&1 || true
grep -Ei 'Permission Denial|not exported|SecurityException' "$OUT/report/external-service.txt"
adb shell content call --uri content://com.cinemana.pro.cp-real-owner-ipc-probe --method probe > "$OUT/report/external-provider.txt" 2>&1 || true
grep -Ei 'Permission Denial|not exported|SecurityException' "$OUT/report/external-provider.txt"
timeout 150 adb shell am instrument -w -r cp.ipcprobe/.IpcProbe | tee "$OUT/report/instrumentation.txt"
grep -F 'CP_REAL_OWNER_IPC_PASS owner=' "$OUT/report/instrumentation.txt"
grep -F 'CP_REAL_OWNER_GROUP_IPC_PASS empty=verified refresh=verified nextBlocked=verified rawCursorRejected=verified staleGeneration=verified replayRejected=verified' "$OUT/report/instrumentation.txt"
grep -F 'CP_REAL_OWNER_ITEM_IPC_NEGATIVE_PASS optIn=verified legacy=verified empty=verified rawRejected=verified fabricatedRejected=verified' "$OUT/report/instrumentation.txt"
grep -E 'INSTRUMENTATION_CODE: -1' "$OUT/report/instrumentation.txt"
if grep -Eq 'CP_REAL_OWNER_IPC_FAIL|INSTRUMENTATION_FAILED|Process crashed' "$OUT/report/instrumentation.txt"; then exit 1; fi
adb logcat -d -b crash > "$OUT/report/crash.txt"

# Re-run the original signed UI instrumentation against the IPC-enabled APK.
if [[ "${CP_REAL_OWNER_UI_GATE:-0}" == 1 ]]; then
    # Committed fixtures are allowed only on the disposable, offline API35 emulator.
    test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
    test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
    adb shell cmd connectivity airplane-mode enable
    adb shell svc wifi disable
    adb shell svc data disable
    test "$(adb shell settings get global airplane_mode_on | tr -d '\r')" = 1
    EXTRA=()
    if [[ "${CP_X86_REMUX_GATE:-0}" == 1 ]]; then
        bash patches/native-compose-owner-ipc/setup-remux.sh
        EXTRA=(-e remux_ui true)
    fi
    # Save an independent live log before instrumentation; terminal output can
    # remain empty if the host timeout kills am instrument. Preserve failure.
    adb logcat -v threadtime -T 1 -s CPNativeGate:I CPOwnerAuto:I CPNativeUi:I AndroidRuntime:E ActivityManager:I ActivityTaskManager:I > "$OUT/report/live-owner-ui.txt" 2>&1 &
    UI_LOG_PID=$!
    capture_ui_exit() {
        local rc=$?
        trap - EXIT
        kill "$UI_LOG_PID" 2>/dev/null || true
        wait "$UI_LOG_PID" 2>/dev/null || true
        timeout 20 adb logcat -d -b crash > "$OUT/report/owner-ui-crash.txt" 2>&1 || true
        timeout 20 adb shell dumpsys -t 8 activity lastanr > "$OUT/report/owner-ui-lastanr.txt" 2>&1 || true
        timeout 20 adb shell dumpsys -t 8 window displays > "$OUT/report/owner-ui-window.txt" 2>&1 || true
        mkdir -p "$OUT/report/private-dock-screens"
        for image in rtl-home rtl-search rtl-downloads ltr-account failure; do
            if timeout 10 adb shell test -f "/data/local/tmp/cp-private-dock-$image.png"; then
                timeout 20 adb pull "/data/local/tmp/cp-private-dock-$image.png" "$OUT/report/private-dock-screens/" >/dev/null || true
            fi
        done
        if [[ "$rc" == 0 ]]; then
            for image in rtl-home rtl-search rtl-downloads ltr-account; do
                if [[ ! -s "$OUT/report/private-dock-screens/cp-private-dock-$image.png" ]]; then rc=1; fi
            done
        fi
        mkdir -p "$OUT/report/actual-home-dock-screens"
        for image in home categories search account downloads-return rollback failure; do
            if timeout 10 adb shell test -f "/data/local/tmp/cp-actual-home-dock-$image.png"; then
                timeout 20 adb pull "/data/local/tmp/cp-actual-home-dock-$image.png" "$OUT/report/actual-home-dock-screens/" >/dev/null || true
            fi
        done
        if [[ "$rc" == 0 ]]; then
            for image in home categories search account downloads-return rollback; do
                if [[ ! -s "$OUT/report/actual-home-dock-screens/cp-actual-home-dock-$image.png" ]]; then rc=1; fi
            done
        fi
        mkdir -p "$OUT/report/group-create-screens"
        for f in $(adb shell 'ls /data/local/tmp/cp-owner-create-*.png' 2>/dev/null | tr -d '\r'); do
            timeout 20 adb pull "$f" "$OUT/report/group-create-screens/$(basename "$f")" >/dev/null || true
        done
        mkdir -p "$OUT/report/group-member-screens"
        for f in $(adb shell 'ls /data/local/tmp/cp-owner-member-*.png' 2>/dev/null | tr -d '\r'); do
            timeout 20 adb pull "$f" "$OUT/report/group-member-screens/$(basename "$f")" >/dev/null || true
        done
        mkdir -p "$OUT/report/item-membership-screens"
        for f in $(adb shell 'ls /data/local/tmp/cp-owner-item-ui-*.png' 2>/dev/null | tr -d '\r'); do
            timeout 20 adb pull "$f" "$OUT/report/item-membership-screens/$(basename "$f")" >/dev/null || true
        done
        if [[ "$rc" == 0 ]]; then
            for label in items picker cancel-dialog back-dialog stale-dialog stale move-dialog destination-members unassign-dialog destination-after-unassign assign-dialog assigned-members return-dialog source-members; do
                if [[ ! -s "$OUT/report/item-membership-screens/cp-owner-item-ui-$label.png" ]]; then rc=1; fi
            done
        fi
        mkdir -p "$OUT/report/group-mutation-screens"
        for f in $(adb shell 'ls /data/local/tmp/cp-owner-mutation-*.png' 2>/dev/null | tr -d '\r'); do
            timeout 20 adb pull "$f" "$OUT/report/group-mutation-screens/$(basename "$f")" >/dev/null || true
        done
        if [[ "$rc" == 0 ]]; then
            for label in groups rename-cancel rename-confirm renamed delete-cancel stale-confirm stale unsupported delete-populated survivor delete-empty return-items; do
                if [[ ! -s "$OUT/report/group-mutation-screens/cp-owner-mutation-$label.png" ]]; then rc=1; fi
            done
            for label in empty invalid cancel-dialog submit-dialog first duplicate return-items; do
                if [[ ! -s "$OUT/report/group-create-screens/cp-owner-create-$label.png" ]]; then rc=1; fi
            done
            for label in items-before groups members-1 members-refresh back-1 back-idle members-2 back-2 empty-event empty-toast empty-stay items-after; do
                if [[ ! -s "$OUT/report/group-member-screens/cp-owner-member-$label.png" ]]; then rc=1; fi
            done
        fi
        if [[ "$rc" != 0 ]]; then
            grep -E 'CP_NATIVE_GATE_STAGE|CP_REMUX_|CP_NATIVE_GATE_FAILURE_STAGE|FATAL EXCEPTION|ANR in com.cinemana.pro' "$OUT/report/live-owner-ui.txt" | tail -100 || true
        fi
        exit "$rc"
    }
    trap capture_ui_exit EXIT
    timeout --kill-after=10s 540 adb shell am instrument -w -r -e renderer true -e owner_ui true -e populated_ui true -e pressure_ui true "${EXTRA[@]}" cp.nativegate.test/.GateInstrumentation | tee "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_TITLE_SYNC_MAPPING_PASS cases=8 exact_binding=verified blank=preserved nonblank=unchanged' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_GROUP_READ_PASS rows=26 pages=24,2 repeated_keys=verified rollback=verified' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_GROUP_MEMBERS_CORE_PASS pages=24,2 duplicate=verified empty=verified rawRejected=verified stale=verified back=verified rollback=verified' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_MEMBER_LONG_NAME_PASS bytes=4096,4097 exactSuffix=verified boundedDisplay=verified oversizeDenied=verified rollback=verified' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_GROUP_CREATE_CORE_PASS invalid=verified borrowedTxRejected=verified duplicateIds=verified cleanup=verified' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_GROUP_MUTATION_CORE_PASS worker=verified confirmation=verified cancel=verified stale=verified bound=verified delete=verified image=verified file=verified cleanup=verified' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_MUTATION_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_ITEM_MEMBERSHIP_CORE_PASS worker=verified capabilities=verified cancel=verified stale=verified retired=verified move=verified unassign=verified assign=verified memberRoute=verified file=verified cleanup=verified' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_ITEM_MEMBERSHIP_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed' "$OUT/report/live-owner-ui.txt"
    python3 - "$OUT/report/live-owner-ui.txt" <<'PY'
import re,sys
from pathlib import Path
s=Path(sys.argv[1]).read_text()
rows=re.findall(r"CP_REAL_OWNER_ITEM_MEMBERSHIP_STATE stage=([a-z-]+) groups=(\[[^\]]+\]) bindings=(\[[^\]]+\]) otherData=([0-9a-f]{64}) file=([0-9a-f]{64}) length=4096 mtime=([0-9]+)",s)
groups="[850001, 850002, 850003]"
a="[850001, 850001, 850002, 0]"; b="[850001, 850002, 850002, 0]"
z="[850001, 0, 850002, 0]"; e="[850001, 850003, 850002, 0]"
expected=[(stage,groups,a) for stage in ("seed","prepared","cancel","stale","retired")]
expected += [("move",groups,b),("unassign",groups,z),("assign",groups,e),("return",groups,a)]
assert [r[:3] for r in rows]==expected and len({r[3:] for r in rows})==1 and int(rows[0][-1])>0,"exact item membership stage witness"
assert rows[0][4]=="12f51875c1545afac5b3bd4b3fd5131a9ed9f50ff248b84b01986d0934716f68","exact synthetic witness"
print("CP_REAL_OWNER_ITEM_MEMBERSHIP_WITNESS_PASS stages=9 exactBindings=verified otherData=stable file=stable")
PY
    grep -F 'CP_REAL_OWNER_ITEM_MEMBERSHIP_IPC_PASS exactPayload=verified capabilities=verified back=verified cancel=verified stale=verified retired=verified foreign=verified replay=verified move=verified unassign=verified assign=verified memberRoute=verified file=verified cleanup=verified' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_ITEM_IPC_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed' "$OUT/report/live-owner-ui.txt"
    python3 - "$OUT/report/live-owner-ui.txt" <<'PY_ITEM_IPC'
import re,sys
s=open(sys.argv[1],encoding="utf-8").read()
rows=re.findall(r"CP_REAL_OWNER_ITEM_IPC_STATE stage=([a-z-]+) groups=(\[[^\]]+\]) bindings=(\[[^\]]+\]) otherData=([0-9a-f]{64}) file=([0-9a-f]{64}) length=4096 mtime=([0-9]+)",s)
stages=["seed","picker-back","prepared","cancel","stale","retired","move","unassign","assign","return"]
A="[850001, 850001, 850002, 0]"
B="[850001, 850002, 850002, 0]"
Z="[850001, 0, 850002, 0]"
E="[850001, 850003, 850002, 0]"
assert [r[0] for r in rows]==stages,rows
assert all(r[1]=="[850001, 850002, 850003]" for r in rows),rows
assert [r[2] for r in rows]==[A,A,A,A,A,A,B,Z,E,A],rows
assert len({(r[3],r[4],r[5]) for r in rows})==1 and rows[0][4]=="12f51875c1545afac5b3bd4b3fd5131a9ed9f50ff248b84b01986d0934716f68" and int(rows[0][5])>0,rows
print("CP_REAL_OWNER_ITEM_IPC_WITNESS_PASS stages=10 exactBindings=verified otherData=stable file=stable")
PY_ITEM_IPC
    grep -F 'CP_REAL_OWNER_GROUP_MUTATION_IPC_PASS exactPayload=verified replay=verified cancel=verified stale=verified retired=verified delete=verified file=verified cleanup=verified' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_MUTATION_IPC_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed' "$OUT/report/live-owner-ui.txt"
    python3 - "$OUT/report/live-owner-ui.txt" <<'PY'
import re,sys
from pathlib import Path
s=Path(sys.argv[1]).read_text()
rows=re.findall(r"CP_REAL_OWNER_MUTATION_IPC_STATE stage=([a-z-]+) groups=(\[[^\]]+\]) bindings=(\[[^\]]+\]) otherData=([0-9a-f]{64}) file=([0-9a-f]{64}) length=4096 mtime=([0-9]+)",s)
a="[850001, 850002, 850003, 850004]";v="[850001, 850001, 850002, 0]"
expected=[(stage,a,v) for stage in ("seed","negative-prepared","cancel","unsupported","rename","page-retired","stale-image")]
expected += [("stale-members",a,"[850001, 850001, 850002, 850001]"),("generation-retired",a,v),
    ("delete","[850002, 850003, 850004]","[0, 0, 850002, 0]"),("empty-delete","[850002, 850004]","[0, 0, 850002, 0]")]
assert [r[:3] for r in rows]==expected and len({r[3:] for r in rows})==1 and int(rows[0][-1])>0,"exact IPC stage witness"
print("CP_REAL_OWNER_MUTATION_IPC_WITNESS_PASS stages=11 exactBindings=verified file=stable")
PY
    grep -F 'CP_REAL_OWNER_GROUP_EXACT_CLOSE_PASS' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_GROUP_MEMBERS_IPC_PASS pages=24,2 duplicate=verified empty=verified exactPayload=verified replay=verified stale=verified back=verified same_data=verified cleanup=verified' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_GROUP_MEMBERS_UI_PASS duplicate=verified exactMembers=verified emptyToast=verified back=verified noPollAfterBack=11500ms same_data=verified cleanup=verified' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_MEMBER_UI_NO_POLL_PASS' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_MEMBER_UI_EMPTY_TOAST_PASS' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_GROUP_CREATE_IPC_PASS exactPayload=verified replay=verified stale=verified firstRequired=verified commit=verified cleanup=verified' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_GROUP_CREATE_UI_PASS invalid=verified cancel=verified duplicateIds=verified same_data=verified exactClose=verified cleanup=verified' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_GROUP_CREATE_UI_EXACT_CLOSE_PASS' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_ITEM_MEMBERSHIP_UI_PASS picker=verified cancel=verified back=verified stale=verified move=verified unassign=verified assign=verified destinationCard=verified exactMembers=verified noReplay=verified exactClose=verified file=verified cleanup=verified' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_ITEM_UI_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_ITEM_UI_EXACT_CLOSE_PASS' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_ITEM_UI_GROUP_CARD_PASS label=destination-members exactMembers=[CP disposable UI 2, CP disposable UI 3]' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_ITEM_UI_GROUP_CARD_PASS label=destination-after-unassign exactMembers=[CP disposable UI 3]' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_ITEM_UI_GROUP_CARD_PASS label=assigned-members exactMembers=[CP disposable UI 2]' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_ITEM_UI_GROUP_CARD_PASS label=source-members exactMembers=[CP disposable UI 1, CP disposable UI 2]' "$OUT/report/live-owner-ui.txt"
    python3 - "$OUT/report/live-owner-ui.txt" <<'PY_ITEM_UI'
import re,sys
s=open(sys.argv[1],encoding="utf-8").read()
rows=re.findall(r"CP_REAL_OWNER_ITEM_UI_STATE stage=([a-z-]+) groups=(\[[^\]]+\]) bindings=(\[[^\]]+\]) otherData=([0-9a-f]{64}) file=([0-9a-f]{64}) length=4096 mtime=([0-9]+)",s)
stages=["seed","picker-back","prepared","cancel","back-cancel","stale","move","destination","unassign","assign","assigned-card","return","return-card"]
A="[850001, 850001, 850002, 0]"
B="[850001, 850002, 850002, 0]"
Z="[850001, 0, 850002, 0]"
E="[850001, 850003, 850002, 0]"
assert [r[0] for r in rows]==stages,rows
assert all(r[1]=="[850001, 850002, 850003]" for r in rows),rows
assert [r[2] for r in rows]==[A,A,A,A,A,A,B,B,Z,E,E,A,A],rows
assert len({(r[3],r[4],r[5]) for r in rows})==1 and rows[0][4]=="12f51875c1545afac5b3bd4b3fd5131a9ed9f50ff248b84b01986d0934716f68" and int(rows[0][5])>0,rows
print("CP_REAL_OWNER_ITEM_UI_WITNESS_PASS stages=13 exactBindings=verified otherData=stable file=stable")
PY_ITEM_UI
    grep -F 'CP_REAL_OWNER_GROUP_MUTATION_UI_PASS cancel=verified back=verified rename=verified stale=verified unsupported=verified delete=verified empty=verified exactClose=verified file=verified cleanup=verified' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_MUTATION_UI_EXACT_CLOSE_PASS' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_MUTATION_UI_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed' "$OUT/report/live-owner-ui.txt"
    python3 - "$OUT/report/live-owner-ui.txt" <<'PY'
import re,sys
from pathlib import Path
s=Path(sys.argv[1]).read_text()
rows=re.findall(r"CP_REAL_OWNER_MUTATION_UI_STATE stage=([a-z-]+) groups=(\[[^\]]+\]) bindings=(\[[^\]]+\]) otherData=([0-9a-f]{64}) file=([0-9a-f]{64}) length=4096 mtime=([0-9]+)",s)
a="[850001, 850002, 850003, 850004]";v="[850001, 850001, 850002, 0]"
expected=[(stage,a,v) for stage in ("seed","prepared","cancel","rename","back-cancel","stale","unsupported")]
expected += [("delete","[850002, 850003, 850004]","[0, 0, 850002, 0]"),("empty-delete","[850002, 850004]","[0, 0, 850002, 0]"),("return","[850002, 850004]","[0, 0, 850002, 0]")]
assert [r[:3] for r in rows]==expected and len({r[3:] for r in rows})==1 and int(rows[0][-1])>0,"exact UI stage witness"
print("CP_REAL_OWNER_MUTATION_UI_WITNESS_PASS stages=10 exactBindings=verified file=stable")
PY
    grep -F 'CP_REAL_OWNER_GROUP_UI_PASS rows=26 pages=24,2 empty=verified return=verified cleanup=verified noPollAfterClose=11500ms' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_DOWNLOADS_TEXT_CONTRAST_PASS title=status=empty=readable' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_NAMED_TABS_PASS labels=5 unselectedActions=4 selectedActionSuppressed=true' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_LEAF_PASS labels=5 descendants=cleared realSelectable=true' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_DIRECTION_FRESH_PASS transitions=1 stableFrames=2 cache=cleared' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_FOCUS_READY_PASS previewWindow=verified taps=6 contrast=verified' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_NAMED_TABS_PASS labels=5 unselectedActions=4 selectedActionSuppressed=true' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_LEAF_PASS labels=5 descendants=cleared realSelectable=true' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_DIRECTION_FRESH_PASS transitions=1 stableFrames=2 cache=cleared' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_FOCUS_READY_PASS previewWindow=verified taps=6 contrast=verified' "$OUT/report/live-owner-ui.txt"
    test "$(grep -c 'CP_DOCK_PREVIEW_REQUEST key=' "$OUT/report/live-owner-ui.txt")" -eq 6
    test "$(grep -c 'CP_PRIVATE_COMPOSE_DOCK_TAP key=' "$OUT/report/live-owner-ui.txt")" -eq 6
    grep -F 'CP_DOCK_PREVIEW_WINDOW_FOCUS focused=true' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_DOCK_PREVIEW_REQUEST key=categories requests=1' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_DOCK_PREVIEW_REQUEST key=search requests=2' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_DOCK_PREVIEW_REQUEST key=account requests=3' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_DOCK_PREVIEW_REQUEST key=home requests=4' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_DOCK_PREVIEW_REQUEST key=downloads requests=5' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_DOCK_PREVIEW_REQUEST key=account requests=6' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_PASS routes=5 rtl=ltr requests=6 motionOff=observed close=verified previewOnly=true' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_PRIVATE_COMPOSE_DOCK_PASS routes=5 rtl=ltr requests=6 motionOff=observed close=verified previewOnly=true' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_HOME_DOCK_ACCOUNT_ROUTE_PASS search=observed account=observed home=observed avatarOwner=account' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_HOME_DOCK_ACCOUNT_ROUTE_PASS search=observed account=observed home=observed avatarOwner=account' "$OUT/report/live-owner-ui.txt"
    for stage in home search account home-return downloads-closed; do
        grep -F "CP_HOME_DOCK_ROUTE_FRAME stage=$stage " "$OUT/report/live-owner-ui.txt"
    done
    grep -F 'CP_HOME_DOCK_RTL_ORDER_PASS stages=before,after' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_HOME_DOCK_RTL_ORDER_PASS stage=before ' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_HOME_DOCK_RTL_ORDER_PASS stage=after ' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_HOME_COMPOSE_DOWNLOADS_PASS open=bottom_navigation close=home' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_ACTUAL_HOME_COMPOSE_DOCK_PASS routes=5 taps=6 back=observed reselect=dispatched legacy=restored avatar=guest-source' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_ACTUAL_HOME_COMPOSE_DOCK_PASS routes=5 taps=6 back=observed reselect=dispatched legacy=restored avatar=guest-source' "$OUT/report/live-owner-ui.txt"
    test "$(grep -c 'CP_HOME_HOST_PHYSICAL_TAP key=' "$OUT/report/live-owner-ui.txt")" -eq 6
    test "$(grep -c 'CP_HOME_HOST_REQUEST key=' "$OUT/report/live-owner-ui.txt")" -eq 6
    test "$(grep -c 'CP_HOME_HOST_ACK key=' "$OUT/report/live-owner-ui.txt")" -eq 6
    grep -F 'CP_HOME_HOST_MOUNTED legacy=hidden owner=original' "$OUT/report/live-owner-ui.txt"
    grep -F 'CP_HOME_HOST_UNMOUNTED legacy=restored requests=6' "$OUT/report/live-owner-ui.txt"
    for stage in home categories search reselect-search account back-search home-return downloads-return; do
        grep -F "CP_HOME_HOST_FRAME stage=$stage " "$OUT/report/live-owner-ui.txt"
    done
    if grep -F 'CP_HOME_HOST_ROLLBACK' "$OUT/report/live-owner-ui.txt"; then exit 1; fi
    grep -F 'CP_DOWNLOADS_COMPOSE_PREVIEW_ENTRY_PASS open=toolbar close=legacy' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_COMPOSE_UI_PASS owner=' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_COMPOSE_POPULATED_PASS rows=4 progress=250,750 collision=1 missing=1 cleanup=verified serial=5' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_IPC_KEYS_SHIFT_PASS rows=4,5 index=0,1 stable=verified cleanup=verified' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_COMPOSE_KEYSET_SHIFT_PASS rows=4,5,0 index=0,1 progress=250 cleanup=verified' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_PRESSURE_IDLE ' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_PRESSURE_LOAD ' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_OWNER_PRESSURE_PASS rows=452 page=24 actions=16 cleanup=verified serial=23' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_DOWNLOAD_PRESENTATION_PASS titles=verified progress=25,75 completion=transport_only conflict=verified cleanup=verified' "$OUT/report/compose-owner-ui.txt"
    grep -F 'CP_REAL_DOWNLOAD_AUTO_REFRESH_PASS progress=25,75 empty=observed manualClicks=0 close=verified noPollAfterClose=11500ms' "$OUT/report/compose-owner-ui.txt"
    if [[ "${CP_X86_REMUX_GATE:-0}" == 1 ]]; then
        grep -F 'CP_X86_REMUX_UI_PASS workers=3 growth=verified exits=0,0,0 actions=16' "$OUT/report/compose-owner-ui.txt"
        grep -F 'CP_X86_REMUX_CLEANUP_PASS' "$OUT/report/compose-owner-ui.txt"
        grep -F 'CP_X86_REMUX_COMBINED_PASS rows=452 page=24 workers=3 batches=verified actions=8' "$OUT/report/compose-owner-ui.txt"
        grep -F 'CP_X86_REMUX_PRESENTATION_PASS rows=452 page=24 workers=3 growth=verified exits=0,0,0 auto=25,75 navigation=2 empty=observed' "$OUT/report/compose-owner-ui.txt"
        grep -F 'CP_X86_REMUX_PRESENTATION_METRICS ' "$OUT/report/compose-owner-ui.txt"
        adb logcat -d -s CPNativeGate:I '*:S' > "$OUT/report/remux/frame-log.txt"
        bash patches/native-compose-owner-ipc/collect-remux.sh
    fi
    grep -E 'INSTRUMENTATION_CODE: -1' "$OUT/report/compose-owner-ui.txt"
    if grep -Eq 'CP_NATIVEUI_FACTORY_IN_PACKAGE_FAIL|INSTRUMENTATION_FAILED|Process crashed' "$OUT/report/compose-owner-ui.txt"; then exit 1; fi
fi
