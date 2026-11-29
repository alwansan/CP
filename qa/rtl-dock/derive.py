#!/usr/bin/env python3
"""Read-only real HomeActivity dock probe; reuse exact pinned instrumentation guards."""
from pathlib import Path
import sys
sys.path.insert(0,"qa/downloads-parity")
from derive_probe import derive
source=Path("pinned/patches/native-compose-active-startup/GateInstrumentation.java").read_text()
parity=Path("qa/downloads-parity/ParityMethods.inc").read_text()
surface=Path("qa/downloads-surface/SurfaceEntry.inc").read_text()
entry=Path("qa/rtl-dock/DockEntry.inc").read_text()
def before(s, marker):
    if s.count(marker)!=1: raise ValueError("pinned anchor "+marker)
    return s.split(marker,1)[0]
marker="    @Override public void onStart(){"
parity=before(parity,marker)
surface=before(surface,"    // UI-only baseline of legacy management affordances.")
out=Path(sys.argv[1]);out.parent.mkdir(parents=True,exist_ok=True)
out.write_text(derive(source,parity+surface+entry),encoding="utf-8")
