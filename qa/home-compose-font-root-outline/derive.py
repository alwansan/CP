#!/usr/bin/env python3
"""Exact previous coverage gate; only observed DecorView outline proof is added."""
from pathlib import Path
import subprocess,sys
base=Path("qa/home-compose-font-coverage")
here=Path("qa/home-compose-font-root-outline")
for name,sha in {"CoverageMethods.inc":"61bf425f4c9d3a62f7f61f79d6293313624eda22","derive.py":"dbd84a2ce19b9469109025f484a115de11415745","proof.py":"cf29d6bd4277ddb123e7957ea687598437e07800","check.py":"a9b83a9904f6730ddbb9bc33fdae217189885c93","run.sh":"9d172a1ae47ad682a1ab29cd7a6ed32010b99485","cold-boot.sh":"f853ac3fe071039fac6bbd4b4b82fdc314c297c0","build-probe.sh":"8040c88650abdcd2876d15b85cd2ad139208e021"}.items():
    assert subprocess.check_output(["git","hash-object",str(base/name)],text=True).strip()==sha,name
out=Path(sys.argv[1])
subprocess.run([sys.executable,str(base/"derive.py"),str(out)],check=True)
s=out.read_text(encoding="utf-8")
def rep(a,b):
    global s
    assert s.count(a)==1,a
    s=s.replace(a,b,1)
rep("    private Rect fontCoverageBounds(android.widget.TextView v,String phase,String key){",(here/"OutlineMethods.inc").read_text(encoding="utf-8")+"\n    private Rect fontCoverageBounds(android.widget.TextView v,String phase,String key){")
rep("require(fontCoverageSafe(p)&&pvis&&pg.contains(g)&&","require(fontCoverageParentSafe(p,root,g,rs,rw,phase,key,depth)&&pvis&&pg.contains(g)&&")
out.write_text(s,encoding="utf-8")
