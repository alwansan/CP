#!/usr/bin/env python3
"""Exact enlarged font derivative with diagnostic-only raw geometry logging."""
from pathlib import Path
import subprocess,sys
base=Path("qa/home-compose-font-accessibility")
here=Path("qa/home-compose-font-geometry")
for name,sha in {"FontMethods.inc":"f783cf5c46f155c5c65af255af171c091ebdafd6","derive.py":"631341e9dc6134a4ea30220c88c392cdb5428f06","check.py":"5db348afe284f519b8a03a7d580b881ceabb9dec","run.sh":"3ea5848e9a969b729fbcde0a4f3ad7b555995411","cold-boot.sh":"ff562ab691fc75e3b8036e60f7760ee80fb8fbdc","build-probe.sh":"8626b9a5d44d73ec24d1a781724435d7596698d3"}.items():
    assert subprocess.check_output(["git","hash-object",str(base/name)],text=True).strip()==sha,name
out=Path(sys.argv[1])
subprocess.run([sys.executable,str(base/"derive.py"),str(out)],check=True)
s=out.read_text(encoding="utf-8")
def rep(a,b):
    global s
    assert s.count(a)==1,a
    s=s.replace(a,b,1)
rep("    private void fontCaptureAudit(String label,String component)throws Exception{", (here/"GeometryMethods.inc").read_text(encoding="utf-8")+"\n    private void fontCaptureAudit(String label,String component)throws Exception{")
rep('                if(label.endsWith("-general")){','                if(label.endsWith("-general")){\n                    fontGeomBefore(a,label);')
rep('    private void fontText(String phase,String key,android.view.View view){','    private void fontText(String phase,String key,android.view.View view){\n        if(phase.endsWith("-general")){fontGeomAttempt=key;Log.i(TAG,"CP_HOME_FONT_GEOM_ATTEMPT phase="+phase+" key="+key);}')
rep('        if(!"failure".equals(label))fontCaptureAudit(label,component);','''        if(!"failure".equals(label)){
            try{fontCaptureAudit(label,component);}
            catch(Exception|AssertionError failure){
                if(label.endsWith("-general")){
                    try{fontGeomFailure(label);}
                    catch(Throwable diagnostic){Log.e(TAG,"CP_HOME_FONT_GEOM_DIAGNOSTIC_FAIL",diagnostic);}
                }
                throw failure;
            }
        }''')
out.write_text(s,encoding="utf-8")
