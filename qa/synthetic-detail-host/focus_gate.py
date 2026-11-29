#!/usr/bin/env python3
"""Bounded external QA observation, never synthesizes input or app focus."""
import re
import subprocess
import sys
import time
from pathlib import Path

COMP = r"[A-Za-z][A-Za-z0-9_.]+/[A-Za-z_.][A-Za-z0-9_.$]*"
FIXTURE = "com.alwansan.cp.syntheticdetailhost/.HostActivity"
STOCK_HOME = frozenset(("com.android.launcher3", "com.google.android.apps.nexuslauncher"))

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

def home_resolution(raw):
    """Return only a known stock HOME component, never a resolver or setup activity."""
    lines = [line.strip() for line in raw.splitlines() if line.strip()]
    if not lines:
        return None, "empty"
    components = [line for line in lines if re.fullmatch(COMP, line)]
    if len(components) != 1 or lines[-1] != components[0]:
        return None, "unresolved-or-ambiguous"
    candidate = components[0]
    package = candidate.split("/")[0]
    if package not in STOCK_HOME:
        return None, "non-stock:" + candidate
    return norm(candidate), "resolved"


def focus_component(raw, key, kind):
    lines = re.findall(r"^\s*" + key + r"=(.*)$", raw, re.M)
    if len(lines) != 1:
        return "missing-or-ambiguous"
    value = lines[0].strip()
    if value == "null":
        return "null"
    if not value.startswith(kind + "{") or not value.endswith("}"):
        return "unexpected-format"
    matches = re.findall(r"(?<![\w./$])" + COMP + r"(?![\w./$])", value)
    if len(matches) != 1:
        return "missing-or-ambiguous-component"
    return norm(matches[0])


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
    home = "com.android.launcher3/.Launcher"
    assert home_resolution("priority=0 preferredOrder=0 match=0x108000\n" + home + "\n") == (norm(home), "resolved")
    assert home_resolution("com.google.android.apps.nexuslauncher/.NexusLauncherActivity")[0] is not None
    invalid = ["", "No activity found", "android/com.android.internal.app.ResolverActivity",
               "com.google.android.setupwizard/.SetupWizardActivity",
               home + "\nother.example/.Other", home + "\ntrailing garbage",
               "com.android.launcher3.evil/.Launcher", home + "\n" + home]
    assert all(home_resolution(x)[0] is None for x in invalid)
    assert focus_component(good, "mCurrentFocus", "Window") == norm(FIXTURE)
    assert focus_component(good + good, "mCurrentFocus", "Window") == "missing-or-ambiguous"
    assert focus_component("mCurrentFocus=null", "mCurrentFocus", "Window") == "null"
    print("CP_QA_HOME_RESOLUTION_SELFTEST_PASS negative_cases=8")

def adb(*args):
    return subprocess.check_output(["adb", "shell", *args], text=True, timeout=15).replace("\r", "")

def wait_focus(target, path):
    if target not in ("HOME", FIXTURE):
        raise ValueError("unsupported target")
    deadline = time.monotonic() + 90
    stable = 0
    samples = 0
    previous = None
    with path.open("w") as out:
        out.write("target=" + target + "\n")
        out.flush()
        while time.monotonic() < deadline:
            # sys.boot_completed alone does not prove that HOME is resolved.
            if target == "HOME":
                resolved = adb("cmd", "package", "resolve-activity", "--brief", "-a",
                               "android.intent.action.MAIN", "-c", "android.intent.category.HOME")
                expected, reason = home_resolution(resolved)
            else:
                expected, reason = norm(target), "fixture"
            raw = adb("dumpsys", "-t", "8", "window")
            window = focus_component(raw, "mCurrentFocus", "Window")
            app = focus_component(raw, "mFocusedApp", "ActivityRecord")
            matched = expected is not None and matching(raw, expected)
            samples += 1
            stable = (stable + 1 if previous == expected else 1) if matched else 0
            previous = expected if matched else None
            # Only component identities/status, never raw window dumps or task data.
            out.write(f"sample={samples} resolution={reason} expected={expected or 'none'} "
                      f"window={window} app={app} window_and_app_match={str(matched).lower()} consecutive={stable}\n")
            out.flush()
            if stable == 3 and time.monotonic() <= deadline:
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
