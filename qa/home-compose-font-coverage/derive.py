#!/usr/bin/env python3
"""Source-locked derivative; only four bounded Chip roles get alternate proof."""
from pathlib import Path
import subprocess,sys
base=Path("qa/home-compose-font-geometry")
here=Path("qa/home-compose-font-coverage")
for name,sha in {"derive.py":"50d07a9f302ba9f7d062eb1bcddb0645142d0b3b","GeometryMethods.inc":"0c860a1975d59e0b06909f44c04e2b93ee44d274","geometry_check.py":"6c1ef9e0d1009da1f65245b6cf924455718ced7f","run.sh":"4eca5bc0e2a9fd2917c1d63818b4a54310df7c43","cold-boot.sh":"42a398681888d5609a207110483df1227193af3c","build-probe.sh":"142561a1762f56623d94a766378ef7cc2426275f"}.items():
    assert subprocess.check_output(["git","hash-object",str(base/name)],text=True).strip()==sha,name
out=Path(sys.argv[1])
subprocess.run([sys.executable,str(base/"derive.py"),str(out)],check=True)
s=out.read_text(encoding="utf-8")
def rep(a,b):
    global s
    assert s.count(a)==1,a
    s=s.replace(a,b,1)
rep("    private void fontText(String phase,String key,android.view.View view){",(here/"CoverageMethods.inc").read_text(encoding="utf-8")+"\n    private void fontText(String phase,String key,android.view.View view)throws Exception{")
rep("        Rect b=fontFullBounds(v);","        boolean chip=fontCoverageRole(phase,key);\n        Rect b=chip?fontCoverageBounds(v,phase,key):fontFullBounds(v);")
rep("        require(width>0&&height>0&&end==length&&ellipsis==0&&layout.getWidth()<=width+1&&textHeight<=height+1&&maxLine<=width+1,","        boolean virtual=chip&&fontCoverageText(v,layout,phase,key);\n        require(width>0&&height>0&&end==length&&ellipsis==0&&(layout.getWidth()<=width+1||virtual)&&textHeight<=height+1&&maxLine<=width+1,")
out.write_text(s,encoding="utf-8")
