#!/usr/bin/env python3
"""Execute exact prior independent proof with the bounded root outline addition."""
from pathlib import Path
import subprocess
from root_outline import parse as parse_root_outlines, check_parent as check_outline_parent, finish as finish_outlines
p=Path("qa/home-compose-font-coverage/proof.py")
assert subprocess.check_output(["git","hash-object",str(p)],text=True).strip()=="cf29d6bd4277ddb123e7957ea687598437e07800"
s=p.read_text(encoding="utf-8")
def rep(a,b):
    global s
    assert s.count(a)==1,a
    s=s.replace(a,b,1)
rep("def verify(log,texts):","def verify(log,texts):\n    outlines=parse_root_outlines(log)\n    consumed=set()")
rep('parent_ok(view(x["geom"]),x["state"],ints(x["pad"],4),g["glob"],rs,rw) for x in pp','check_outline_parent(parent_ok,view(x["geom"]),x["state"],ints(x["pad"],4),g["glob"],rs,rw,x,outlines,consumed,t["_pos"]) for x in pp')
rep('    print("CP_HOME_FONT_COVERAGE_WITNESS_PASS")','    finish_outlines(outlines,consumed)\n    print("CP_HOME_FONT_COVERAGE_WITNESS_PASS")')
exec(compile(s,str(p),"exec"))
