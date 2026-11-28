#!/usr/bin/env python3
"""Original member navigation baseline; derived test APK only."""
from pathlib import Path
import sys
sys.path.insert(0,"qa/downloads-parity")
from derive_probe import derive
marker="    @Override public void onStart(){"
surface_marker="    // UI-only baseline of legacy management affordances."
source=Path("pinned/patches/native-compose-active-startup/GateInstrumentation.java").read_text()
parity=Path("qa/downloads-parity/ParityMethods.inc").read_text()
surface=Path("qa/downloads-surface/SurfaceEntry.inc").read_text()
entry=Path("qa/group-membership-baseline/MembershipEntry.inc").read_text()
if any(s.count(marker)!=1 for s in (source,parity,entry)) or surface.count(surface_marker)!=1:
    raise ValueError("pinned helper shape")
anchor='item.getField("downloadTaskId").setInt(e,task(n));item.getField("collectionID").setInt(e,0);'
replacement='item.getField("downloadTaskId").setInt(e,task(n));item.getField("collectionID").setInt(e,expectedCollection(n));'
start=source.index("        void seed()throws Exception{")
end=source.index("        void addEarlier()",start)
seed=source[start:end]
if seed.count(anchor)!=1: raise ValueError("original seed anchor changed")
source=source[:start]+seed.replace(anchor,replacement)+source[end:]
out=Path(sys.argv[1]);out.parent.mkdir(parents=True,exist_ok=True)
out.write_text(derive(source,parity.split(marker,1)[0]+surface.split(surface_marker,1)[0]+entry))
