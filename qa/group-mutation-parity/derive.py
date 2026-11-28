#!/usr/bin/env python3
"""Test APK only; immutable signed candidate. Legacy selectors adapted from the closed QA baseline."""
from pathlib import Path
import sys
sys.path.insert(0,"qa/downloads-parity")
from derive_probe import derive
marker="    @Override public void onStart(){"
surface_marker="    // UI-only baseline of legacy management affordances."
source=Path("pinned/patches/native-compose-active-startup/GateInstrumentation.java").read_text()
parity=Path("qa/downloads-parity/ParityMethods.inc").read_text()
surface=Path("qa/downloads-surface/SurfaceEntry.inc").read_text()
entry=Path("qa/group-mutation-parity/MutationParityEntry.inc").read_text()
def once(s,a,b):
    if s.count(a)!=1: raise ValueError("pinned shape changed: "+a)
    return s.replace(a,b)
for s in (source,parity,entry):
    if s.count(marker)!=1: raise ValueError("entry shape")
if surface.count(surface_marker)!=1: raise ValueError("surface shape")
source=once(source,"mutationPath==null?0:n<=2?MUTATION_A:n==3?MUTATION_B:0","mutationPath==null?0:expectedCollection(n)")
source=once(source,"private boolean renderer;","private boolean renderer;\n    private String membershipParityMode;")
source=once(source,"super.onCreate(args);renderer=",'super.onCreate(args);membershipParityMode=args.getString("membership_parity_mode");renderer=')
out=Path(sys.argv[1]);out.parent.mkdir(parents=True,exist_ok=True)
out.write_text(derive(source,parity.split(marker,1)[0]+surface.split(surface_marker,1)[0]+entry))
