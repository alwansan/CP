#!/usr/bin/env python3
"""Build separate instrumentation only from the exact pending source.
Keep original parity and legacy surface sources untouched."""
from pathlib import Path
import sys
sys.path.insert(0,"qa/downloads-parity")
from derive_probe import derive

marker="    @Override public void onStart(){"
surface_marker="    // UI-only baseline of legacy management affordances."
source=Path("pinned/patches/native-compose-active-startup/GateInstrumentation.java").read_text()
parity=Path("qa/downloads-parity/ParityMethods.inc").read_text()
surface=Path("qa/downloads-surface/SurfaceEntry.inc").read_text()
entry=Path("qa/group-create-contract/ContractEntry.inc").read_text()
if parity.count(marker)!=1 or surface.count(surface_marker)!=1 or entry.count(marker)!=1:
    raise ValueError("pinned helper shape changed")
if not all(x in source for x in ["private int groupFixtureCount(","void transaction(","void delete(","private void clickEnabledText("]):
    raise ValueError("original guarded group fixture helpers missing")
out=Path(sys.argv[1])
out.parent.mkdir(parents=True,exist_ok=True)
out.write_text(derive(source,parity.split(marker,1)[0]+surface.split(surface_marker,1)[0]+entry))
