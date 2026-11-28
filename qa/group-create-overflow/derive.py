#!/usr/bin/env python3
"""Actual signed candidate overflow path. Test APK only; no production hooks."""
from pathlib import Path
import sys
sys.path.insert(0,"qa/downloads-parity")
from derive_probe import derive
marker="    @Override public void onStart(){"
surface_marker="    // UI-only baseline of legacy management affordances."
source=Path("pinned/patches/native-compose-active-startup/GateInstrumentation.java").read_text()
parity=Path("qa/downloads-parity/ParityMethods.inc").read_text()
surface=Path("qa/downloads-surface/SurfaceEntry.inc").read_text()
entry=Path("qa/group-create-overflow/OverflowEntry.inc").read_text()
if any(s.count(marker)!=1 for s in (source,parity,entry)) or surface.count(surface_marker)!=1:
    raise ValueError("pinned helper shape")
for helper in ("private void setCreateName(", "private void createUiCapture(", "private void clickEnabledText("):
    if helper not in source: raise ValueError("missing actual source helper "+helper)
out=Path(sys.argv[1]);out.parent.mkdir(parents=True,exist_ok=True)
out.write_text(derive(source,parity.split(marker,1)[0]+surface.split(surface_marker,1)[0]+entry))
