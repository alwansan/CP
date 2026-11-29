#!/usr/bin/env python3
"""Fail-closed, observation-only readiness of the fresh API35 Pixel launcher.
No app launch, UI input, window dismissal, permission or settings change.
A healthy preflight is a prerequisite, never a nested-parity witness.
"""
import json
import re
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path("evidence/preflight")
LAUNCHER = re.compile(r"(?<![\w.])com\.google\.android\.apps\.nexuslauncher/")
NO_ANR = re.compile(r"(?m)^\s*<no ANR has occurred since boot>\s*$")
FOCUS = re.compile(r"(?m)^\s*mCurrentFocus\s*=\s*(.+)$")
APP = re.compile(r"(?m)^\s*mFocusedApp\s*=\s*(.+)$")
RESUMED = re.compile(r"(?m)^\s*(?:topResumedActivity|mResumedActivity|ResumedActivity)\s*[:=]\s*(.+)$")
ANR_WINDOW = re.compile(r"Application Not Responding|isn.t responding|AppNotResponding", re.I)
COMMANDS = {
    "boot": ["getprop", "sys.boot_completed"],
    "window": ["dumpsys", "-t", "8", "window", "displays"],
    "activities": ["dumpsys", "-t", "8", "activity", "activities"],
    "lastanr": ["dumpsys", "-t", "8", "activity", "lastanr"],
}
PASS = "CP_HOME_NESTED_PREFLIGHT_PASS"
MAX_SAMPLES = 12
DEADLINE_SECONDS = 60
NEEDED = 3


def launcher_only(matches):
    return bool(matches) and all(LAUNCHER.search(x) and not ANR_WINDOW.search(x) for x in matches)


def classify(sample):
    if not all(isinstance(sample.get(k), str) for k in COMMANDS):
        return "blocked", "incomplete observation"
    focus = FOCUS.findall(sample["window"])
    apps = APP.findall(sample["window"])
    resumed = RESUMED.findall(sample["activities"])
    if not NO_ANR.search(sample["lastanr"]) or any(ANR_WINDOW.search(x) for x in focus + apps):
        return "blocked", "ANR present or no-ANR witness missing"
    if sample["boot"].strip() != "1":
        return "wait", "boot incomplete"
    if not (launcher_only(focus) and launcher_only(apps) and launcher_only(resumed)):
        return "wait", "actual launcher not focused and resumed"
    return "ready", "boot complete, launcher focused/resumed, no ANR since boot"


def put_json(path, value):
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def observe():
    ROOT.mkdir(parents=True, exist_ok=False)
    deadline = time.monotonic() + DEADLINE_SECONDS
    streak = 0
    try:
        for index in range(1, MAX_SAMPLES + 1):
            sample = {"index": index, "start_ns": time.monotonic_ns()}
            try:
                for name, args in COMMANDS.items():
                    remaining = deadline - time.monotonic()
                    if remaining <= 0:
                        raise TimeoutError("readiness deadline exceeded")
                    sample[name] = subprocess.run(
                        ["adb", "shell", *args], check=True, capture_output=True,
                        text=True, errors="replace", timeout=min(10, remaining)
                    ).stdout
                state, reason = classify(sample)
            except Exception as exc:
                state, reason = "blocked", type(exc).__name__ + ": " + str(exc)
            sample.update(end_ns=time.monotonic_ns(), state=state, reason=reason)
            put_json(ROOT / f"sample-{index:02d}.json", sample)
            print(f"CP_HOME_NESTED_PREFLIGHT_SAMPLE {index} {state} {reason}", flush=True)
            if state == "blocked":
                raise RuntimeError(reason)
            streak = streak + 1 if state == "ready" else 0
            if streak == NEEDED:
                put_json(ROOT / "status.json", {"status": "pass", "samples": index})
                print(PASS, flush=True)
                return
            if index == MAX_SAMPLES or time.monotonic() + 2 >= deadline:
                raise RuntimeError("bounded readiness not established")
            # Bounded observation interval, not a delay to bypass a system dialog.
            time.sleep(2)
        raise RuntimeError("bounded readiness not established")
    except Exception as exc:
        put_json(ROOT / "status.json", {"status": "blocked", "reason": str(exc)})
        try:
            png = subprocess.run(["adb", "exec-out", "screencap", "-p"],
                                 check=True, capture_output=True, timeout=10).stdout
            if png.startswith(b"\x89PNG\r\n\x1a\n"):
                (ROOT / "blocked.png").write_bytes(png)
        except Exception:
            pass
        raise


def verify():
    status = json.loads((ROOT / "status.json").read_text())
    assert status["status"] == "pass", "preflight never passed"
    paths = sorted(ROOT.glob("sample-*.json"))
    samples = [json.loads(p.read_text()) for p in paths]
    assert NEEDED <= len(samples) <= MAX_SAMPLES and status["samples"] == len(samples)
    states = []
    prev_end = 0
    for i, s in enumerate(samples, 1):
        state, reason = classify(s)
        assert s["index"] == i and prev_end < s["start_ns"] < s["end_ns"], "sample order"
        assert state != "blocked" and (state, reason) == (s["state"], s["reason"]), "raw readiness"
        prev_end = s["end_ns"]
        states.append(state)
    assert states[-NEEDED:] == ["ready"] * NEEDED, "three consecutive ready samples"
    started = int((ROOT / "instrumentation-start.txt").read_text())
    assert 0 < started - prev_end <= 5_000_000_000, "readiness immediately before instrumentation"
    print("CP_HOME_NESTED_PREFLIGHT_WITNESS_PASS")


def selftest():
    launcher = "com.google.android.apps.nexuslauncher/.NexusLauncherActivity"
    good = {"boot": "1\n",
            "window": "  mCurrentFocus=Window{a u0 " + launcher + "}\n  mFocusedApp=ActivityRecord{b u0 " + launcher + "}\n",
            "activities": "  topResumedActivity=ActivityRecord{b u0 " + launcher + "}\n",
            "lastanr": "ACTIVITY MANAGER LAST ANR\n  <no ANR has occurred since boot>\n"}
    assert classify(good)[0] == "ready"
    assert classify(dict(good, boot="0"))[0] == "wait"
    assert classify(dict(good, window="mCurrentFocus=null\n"))[0] == "wait"
    assert classify(dict(good, activities="topResumedActivity=ActivityRecord{b u0 com.android.settings/.Settings}"))[0] == "wait"
    assert classify(dict(good, window=good["window"].replace("mCurrentFocus=Window{a u0 ", "mCurrentFocus=Window{a u0 Application Not Responding: ")))[0] == "blocked"
    assert classify(dict(good, lastanr="ANR in com.google.android.apps.nexuslauncher"))[0] == "blocked"
    assert classify(dict(good, lastanr=""))[0] == "blocked"
    assert classify({})[0] == "blocked"
    print("CP_HOME_NESTED_PREFLIGHT_PARSER_SELFTEST_PASS")


if __name__ == "__main__":
    {"observe": observe, "verify": verify, "selftest": selftest}[sys.argv[1]]()
