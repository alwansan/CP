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
# Seed the exact witness in both original owners before the UI is opened.
# The original he0.u mapper derives the app path from pw0.x; a one-sided
# SQL UPDATE is inconsistent and will be overwritten by ordinary reconciliation.
def replace_once(text, old, new):
    if text.count(old)!=1: raise ValueError("pinned fixture binding anchor: "+old)
    return text.replace(old,new)
source=replace_once(source,"        boolean armed;","        boolean armed;\n        String createParityWitnessPath;")
anchor='            for(String f:new String[]{"u","v","w","x","B"})row.getField(f).set(e,"");'
source=replace_once(source,anchor,anchor+'\n            if(n==2&&id(2).equals(external)&&createParityWitnessPath!=null)row.getField("x").set(e,createParityWitnessPath);')
start=source.index("        void seed()throws Exception{")
end=source.index("        void addEarlier()throws Exception{",start)
seed=source[start:end]
anchor='item.getField("path").set(e,"");item.getField("qualityName").set(e,"fixture");'
seed=replace_once(seed,anchor,'item.getField("path").set(e,n==2&&createParityWitnessPath!=null?createParityWitnessPath:"");item.getField("qualityName").set(e,"fixture");')
source=source[:start]+seed+source[end:]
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
