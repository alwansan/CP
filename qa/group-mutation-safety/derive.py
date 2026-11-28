#!/usr/bin/env python3
"""Only derive separate instrumentation; no candidate or production edits."""
from pathlib import Path
import sys
sys.path.insert(0,"qa/downloads-parity")
from derive_probe import derive
marker="    @Override public void onStart(){"
sm="    // UI-only baseline of legacy management affordances."
source=Path("pinned/patches/native-compose-active-startup/GateInstrumentation.java").read_text()
parity=Path("qa/downloads-parity/ParityMethods.inc").read_text()
surface=Path("qa/downloads-surface/SurfaceEntry.inc").read_text()
entry=Path("qa/group-mutation-safety/SafetyEntry.inc").read_text()
def once(s,a,b):
    if s.count(a)!=1: raise ValueError("pinned anchor "+a)
    return s.replace(a,b)
if parity.count(marker)!=1 or surface.count(sm)!=1: raise ValueError("pinned helper shape")
source=once(source,"private boolean renderer;","private boolean renderer;\n    private String safetyMode;")
source=once(source,"super.onCreate(args);renderer=",'super.onCreate(args);safetyMode=args.getString("mutation_safety_mode");renderer=')
out=Path(sys.argv[1]);out.parent.mkdir(parents=True,exist_ok=True)
out.write_text(derive(source,parity.split(marker,1)[0]+surface.split(sm,1)[0]+entry))
