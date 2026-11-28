#!/usr/bin/env python3
"""Separate test APK only. The exact downloaded signed candidate is immutable."""
from pathlib import Path
import sys
sys.path.insert(0,"qa/downloads-parity")
from derive_probe import derive
marker="    @Override public void onStart(){"
surface_marker="    // UI-only baseline of legacy management affordances."
source=Path("pinned/patches/native-compose-active-startup/GateInstrumentation.java").read_text()
parity=Path("qa/downloads-parity/ParityMethods.inc").read_text()
surface=Path("qa/downloads-surface/SurfaceEntry.inc").read_text()
legacy=Path("qa/group-create-baseline/CreateEntry.inc").read_text()
entry=Path("qa/group-create-parity/CreateParityEntry.inc").read_text()
for s in (source,parity,legacy,entry):
    if s.count(marker)!=1: raise ValueError("pinned onStart shape changed")
if surface.count(surface_marker)!=1: raise ValueError("pinned surface helpers changed")
for helper in ("private void setCreateName(", "private void requireCreateDisabled(", "private List<Long> createCoreRows(", "CP_OWNER_GROUP_CREATE_BEGIN"):
    if helper not in source: raise ValueError("missing exact signed source helper: "+helper)
# Add a test-only mode argument, never change the application's own manifest or service.
anchor="private boolean renderer;"
if source.count(anchor)!=1: raise ValueError("mode field anchor")
source=source.replace(anchor,anchor+"\n    private String createParityMode;")
anchor="super.onCreate(args);renderer="
if source.count(anchor)!=1: raise ValueError("mode argument anchor")
source=source.replace(anchor,'super.onCreate(args);createParityMode=args.getString("create_parity_mode");renderer=')
legacy=legacy.split(marker,1)[0]
if legacy.count('"CP create fixture"')!=1: raise ValueError("legacy fixture name anchor")
legacy=legacy.replace('"CP create fixture"','"CP create UI fixture"')
out=Path(sys.argv[1]);out.parent.mkdir(parents=True,exist_ok=True)
out.write_text(derive(source,parity.split(marker,1)[0]+surface.split(surface_marker,1)[0]+legacy+entry))
