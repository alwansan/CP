#!/usr/bin/env python3
"""Derive a distinct probe from the immutable, successful nested gate."""
from pathlib import Path
import subprocess
import sys

base = Path("qa/home-compose-nested-reselect")
here = Path("qa/home-compose-settings-route")
out = Path(sys.argv[1])
for name, sha in {
    "derive.py": "cfd64cfd4f6ba686cbb74544f4ebbddc414e793d",
    "NestedEntry.inc": "3e8388b3c787426c7243446449eb6a54a8bdf11a",
}.items():
    assert subprocess.check_output(["git", "hash-object", str(base / name)], text=True).strip() == sha, name
subprocess.run([sys.executable, str(base / "derive.py"), str(out)], check=True)
text = out.read_text(encoding="utf-8")
marker = "    @Override public void onStart(){"
assert text.count(marker) == 1
out.write_text(text.split(marker, 1)[0] + (here / "SettingsEntry.inc").read_text(encoding="utf-8") + "\n}\n", encoding="utf-8")
