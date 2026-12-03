"""Check the signed candidate's existing Home -> Search -> Home route on API 35."""
import argparse
import pathlib
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PACKAGE = "com.cinemana.pro"
DUMP_PATH = "/data/local/tmp/cp-home-navigation.xml"


def adb(*args):
    return subprocess.check_output(["adb", *args], timeout=25)


def wait_for(evidence, stage, *ids, absent=()):
    recovered_launcher = False
    deferred_update = False
    for _ in range(8):
        adb("shell", "uiautomator", "dump", DUMP_PATH)
        data = adb("exec-out", "cat", DUMP_PATH)
        (evidence / f"{stage}.xml").write_bytes(data)
        tree = list(ET.fromstring(data).iter("node"))
        launcher_title = any(
            node.get("package") == "android"
            and node.get("resource-id") == "android:id/alertTitle"
            and node.get("text") == "Pixel Launcher isn't responding"
            for node in tree
        )
        close = [
            node for node in tree
            if node.get("package") == "android"
            and node.get("resource-id") == "android:id/aerr_close"
            and node.get("text") == "Close app"
            and node.get("enabled") == "true"
            and node.get("clickable") == "true"
        ]
        if launcher_title and len(close) == 1 and not recovered_launcher:
            windows = adb("shell", "dumpsys", "window").decode()
            activities = adb("shell", "dumpsys", "activity", "activities").decode()
            (evidence / f"{stage}-launcher-anr.xml").write_bytes(data)
            (evidence / f"{stage}-launcher-focus.txt").write_text(
                "\n".join(line for line in windows.splitlines() if "mCurrentFocus" in line)
            )
            app_resumed = any(
                "topResumedActivity" in line and f"{PACKAGE}/" in line
                for line in activities.splitlines()
            )
            if app_resumed and adb("shell", "getprop", "ro.kernel.qemu").strip() == b"1":
                adb("shell", "am", "force-stop", "com.google.android.apps.nexuslauncher")
                recovered_launcher = True
                print("CP_HOME_EMULATOR_LAUNCHER_ANR_CLOSED")
                time.sleep(1)
                continue
        labels = {
            node.get("text") for node in tree if node.get("package") == PACKAGE
        }
        later = [
            node for node in tree
            if node.get("package") == PACKAGE
            and node.get("text") == "لاحقًا"
            and node.get("clickable") == "true"
            and node.get("enabled") == "true"
        ]
        if (stage == "navigation-before" and not deferred_update
                and {"هناك تحديث", "لا تعرض ثانية", "تحديث"} <= labels
                and len(later) == 1):
            (evidence / "navigation-update-sheet.xml").write_bytes(data)
            tap(later[0])
            deferred_update = True
            print("CP_HOME_UPDATE_SHEET_DEFERRED")
            time.sleep(1)
            continue
        nodes = {}
        for node in tree:
            if node.get("package") == PACKAGE:
                nodes.setdefault(node.get("resource-id"), []).append(node)
        if all(len(nodes.get(f"{PACKAGE}:id/{name}", ())) == 1 for name in ids) and all(
            not nodes.get(f"{PACKAGE}:id/{name}") for name in absent
        ):
            return [nodes[f"{PACKAGE}:id/{name}"][0] for name in ids]
        time.sleep(1)
    raise RuntimeError(f"Navigation surface mismatch at {stage}: required={ids}, absent={absent}")


def tap(node):
    bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
    if not bounds:
        raise RuntimeError("missing navigation bounds")
    left, top, right, bottom = map(int, bounds.groups())
    if right <= left or bottom <= top:
        raise RuntimeError("navigation target is not visible")
    adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("evidence", type=pathlib.Path)
    args = parser.parse_args()
    args.evidence.mkdir(parents=True, exist_ok=True)
    pid = adb("shell", "pidof", PACKAGE).strip()
    search, = wait_for(args.evidence, "navigation-before", "navigation_search", absent=("search_root_coordinator",))
    tap(search)
    home, _, _ = wait_for(args.evidence, "navigation-search", "navigation_home", "search_root_coordinator", "searchView")
    (args.evidence / "navigation-search.png").write_bytes(adb("exec-out", "screencap", "-p"))
    tap(home)
    wait_for(args.evidence, "navigation-return", "navigation_home", "navigation_search", absent=("search_root_coordinator",))
    if pid != adb("shell", "pidof", PACKAGE).strip():
        raise RuntimeError("Application process restarted during navigation")
    print("CP_HOME_SEARCH_RETURN_PASS")


if __name__ == "__main__":
    main()
