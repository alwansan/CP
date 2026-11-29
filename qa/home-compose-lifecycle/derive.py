#!/usr/bin/env python3
"""Separate signed test APK; derive from the proven candidate's observer source.
Never rebuild or change the candidate or activate a production hook.
"""
from pathlib import Path
import hashlib
import subprocess
import sys
PIN = "c6b01ef27f4f737b5cafe7e27f2297a607856825"
PATCH = "patches/native-compose-owner-ui/observer-readiness.patch"
ORIG = Path("pinned/patches/native-compose-active-startup/GateInstrumentation.java")
assert subprocess.check_output(["git","-C","pinned","rev-parse","HEAD"],text=True).strip() == PIN
subprocess.run(["git","-C","pinned","apply","--check",PATCH],check=True)
subprocess.run(["git","-C","pinned","apply",PATCH],check=True)
raw = ORIG.read_bytes()
assert hashlib.sha256(raw).hexdigest() == "6b320094979b35bea29ddbb0e384d2fe90ef745a83b9e4ad57fbf8e0a522e29d", "different proven observer source"
source = raw.decode("utf-8")
marker = "    @Override public void onStart(){"
assert source.count(marker) == 1
for witness in ("private MountedHome mountActualHome(", "private Rect[] awaitMountedHome(", "private void tapMountedHome(", "private HomeDockState awaitHomeDock("):
    assert source.count(witness) == 1, witness
surface = Path("qa/downloads-surface/SurfaceEntry.inc").read_text(encoding="utf-8")
end = "    // UI-only baseline of legacy management affordances."
assert surface.count(end) == 1
entry = Path("qa/home-compose-lifecycle/LifecycleEntry.inc").read_text(encoding="utf-8")
assert entry.count(marker) == 1
out = Path(sys.argv[1])
out.parent.mkdir(parents=True,exist_ok=True)
out.write_text(source.split(marker,1)[0] + '\n    private static final String HOME=HOME_DOCK_ACTIVITY;\n' + surface.split(end,1)[0] + entry.rstrip() + "\n}\n",encoding="utf-8")
