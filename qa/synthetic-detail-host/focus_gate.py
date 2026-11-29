#!/usr/bin/env python3
"""Bounded external QA observation, never synthesizes input or app focus."""
import re
import subprocess
import sys
import time
from pathlib import Path

COMP = r"[A-Za-z][A-Za-z0-9_.]+/[A-Za-z_.][A-Za-z0-9_.$]*"
FIXTURE = "com.alwansan.cp.syntheticdetailhost/.HostActivity"

def norm(component):
    if not re.fullmatch(COMP, component):
        raise ValueError("bad component")
    package, cls = component.split("/")
    return package + "/" + (package + cls if cls.startswith(".") else cls)

def matching(s, expected):
    expected = norm(expected)
    for key, kind in (("mCurrentFocus", "Window"), ("mFocusedApp", "ActivityRecord")):
        lines = re.findall(r"^\s*" + key + r"=(.*)$", s, re.M)
        if len(lines) != 1:
            return False
        value = lines[0].strip()
        if not value.startswith(kind + "{") or not value.endswith("}"):
            return False
        components = re.findall(r"(?<![\w./$])" + COMP + r"(?![\w./$])", value)
        if len(components) != 1 or norm(components[0]) != expected:
            return False
    return True

def selftest():
    pkg = FIXTURE.split("/")[0]
    good = ("  mCurrentFocus=Window{012 u0 " + FIXTURE + "}\n"
            "  mFocusedApp=ActivityRecord{456 u0 " + pkg + "/" + pkg + ".HostActivity t42}\n")
    assert matching(good, FIXTURE)
    bad = [
        good.replace("mCurrentFocus=Window{012 u0 " + FIXTURE + "}", "mCurrentFocus=null"),
        good.replace("mFocusedApp=ActivityRecord", "mFocusedApp=Window"),
        good.replace(FIXTURE, pkg + "/.HostActivityOther"),
        good + good,
        good.replace("mFocusedApp=", "mOtherApp="),
        good.replace("u0 " + FIXTURE, "u0 other.example/.Other"),
        good.replace("u0 " + FIXTURE, "u0 " + FIXTURE + " other.example/.Other"),
        good.replace("Window{", "Unrelated{"),
    ]
    assert all(not matching(x, FIXTURE) for x in bad)
    print("CP_QA_FOCUS_PARSER_SELFTEST_PASS negative_cases=8")

def adb(*args):
    return subprocess.check_output(["adb", "shell", *args], text=True, timeout=15).replace("\r", "")

def wait_focus(target, path):
    if target == "HOME":
        resolved = adb("cmd", "package", "resolve-activity", "--brief", "-a",
                       "android.intent.action.MAIN", "-c", "android.intent.category.HOME")
        expected = resolved.strip().splitlines()[-1].strip()
        # The fresh image's stock launcher, not a resolver/dialog or setup application.
        if expected.split("/")[0] not in ("com.google.android.apps.nexuslauncher", "com.android.launcher3"):
            raise RuntimeError("unexpected HOME resolution")
    elif target == FIXTURE:
        expected = target
    else:
        raise ValueError("unsupported target")
    norm(expected)
    deadline = time.monotonic() + 90
    stable = 0
    samples = 0
    with path.open("w") as out:
        out.write("target=" + target + "\n")
        while time.monotonic() < deadline:
            raw = adb("dumpsys", "-t", "8", "window")
            matched = matching(raw, expected)
            samples += 1
            stable = stable + 1 if matched else 0
            out.write(f"sample={samples} window_and_app_match={str(matched).lower()} consecutive={stable}\n")
            out.flush()
            if stable == 3:
                out.write("CP_QA_STABLE_FOCUS_PASS\n")
                print("CP_QA_STABLE_FOCUS_PASS target=" + target)
                return
            time.sleep(1)
        out.write("CP_QA_STABLE_FOCUS_FAIL\n")
    raise AssertionError("stable exact window/app focus unavailable for " + target)

if __name__ == "__main__":
    selftest()
    if len(sys.argv) != 1:
        assert len(sys.argv) == 4 and sys.argv[1] == "wait"
        wait_focus(sys.argv[2], Path(sys.argv[3]))
