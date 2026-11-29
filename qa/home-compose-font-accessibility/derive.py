#!/usr/bin/env python3
"""Exact settings route derivative; add actual font/accessibility observations only."""
from pathlib import Path
import subprocess,sys
base=Path("qa/home-compose-settings-route")
here=Path("qa/home-compose-font-accessibility")
for name,sha in {"derive.py":"0488b35d3ba60c9b04210be083e663353058ecb8","SettingsEntry.inc":"c6e72a11435348aeb256cecacabdb3349c655739","check.py":"d09a5db7fb67a1b871536362ea04e7ddc035175a"}.items():
    assert subprocess.check_output(["git","hash-object",str(base/name)],text=True).strip()==sha,name
out=Path(sys.argv[1])
subprocess.run([sys.executable,str(base/"derive.py"),str(out)],check=True)
original=(base/"SettingsEntry.inc").read_text(encoding="utf-8")
text=out.read_text(encoding="utf-8")
suffix=original+"\n}\n"
assert text.endswith(suffix),"exact source suffix"
s=original
def rep(a,b):
    global s
    assert s.count(a)==1,a
    s=s.replace(a,b,1)
rep("    private void settingsCapture(String label,String component)throws Exception{", (here/"FontMethods.inc").read_text(encoding="utf-8")+"\n    private void settingsCapture(String label,String component)throws Exception{")
rep('        shell("screencap -p /data/local/tmp/cp-home-settings-"+label+".png");','        if(!"failure".equals(label))fontCaptureAudit(label,component);\n        shell("screencap -p /data/local/tmp/cp-home-settings-"+label+".png");')
rep('        Log.i(TAG,"CP_HOME_SETTINGS_ROW_TAP mode="+mode','        fontObserve("input-"+mode+"-"+target,component);\n        Log.i(TAG,"CP_HOME_SETTINGS_ROW_TAP mode="+mode')
rep('        Log.i(TAG,"CP_HOME_SETTINGS_BACK mode="+mode','        fontObserve("input-"+mode+"-back-"+phase,SETTINGS_ACTIVITY);\n        Log.i(TAG,"CP_HOME_SETTINGS_BACK mode="+mode')
rep('        HomeDockObserver observer=new HomeDockObserver();SettingsObserver settings=new SettingsObserver();','        HomeDockObserver observer=new HomeDockObserver();SettingsObserver settings=new SettingsObserver();\n        fontHomeObserver=observer;fontSettingsObserver=settings;')
for line,stage,key in [
    ('HomeDockState old=awaitHomeDock(observer,0,"settings-legacy-home");','settings-legacy-home',0),
    ('old=awaitHomeDock(observer,4,"settings-legacy-account");','settings-legacy-account',4),
    ('old=awaitHomeDock(observer,4,"settings-legacy-return");','settings-legacy-return',4),
    ('awaitHomeDock(observer,0,"settings-legacy-home-return");','settings-legacy-home-return',0),
    ('awaitHomeDock(observer,0,"settings-restored");','settings-restored',0)]:
    new=line if line.startswith(("HomeDockState","old=")) else "old="+line
    rep("            "+line,'            '+new+'\n            fontDock(null,"'+stage+'",'+str(key)+',old.bounds);')
for line,stage,key in [
    ('Rect[] bounds=awaitMountedHome(h,observer,0,0,"settings-mounted");','settings-mounted',0),
    ('bounds=awaitMountedHome(h,observer,4,1,"settings-compose-account");','settings-compose-account',4),
    ('bounds=awaitMountedHome(h,observer,4,1,"settings-compose-return");','settings-compose-return',4),
    ('awaitMountedHome(h,observer,0,2,"settings-compose-home-return");','settings-compose-home-return',0)]:
    new=line if line.startswith(("Rect[]","bounds=")) else "bounds="+line
    rep("            "+line,'            '+new+'\n            fontDock(h,"'+stage+'",'+str(key)+',bounds);')
for call,phase in [('tapHomeDock(old,4);','legacy-dock-account'),('tapHomeDock(old,0);','legacy-dock-home'),('tapMountedHome(bounds,4);','compose-dock-account'),('tapMountedHome(bounds,0);','compose-dock-home')]:
    rep('            avatarRequireUnobstructedFirstTap();'+call,'            avatarRequireUnobstructedFirstTap();fontObserve("input-'+phase+'",HOME_DOCK_ACTIVITY);'+call)
rep('            Log.i(TAG,SETTINGS_PASS);result.putString("stream",SETTINGS_PASS+"\\n");code=Activity.RESULT_OK;', '            Log.i(TAG,SETTINGS_PASS);Log.i(TAG,FONT_PASS);result.putString("stream",SETTINGS_PASS+"\\n"+FONT_PASS+"\\n");code=Activity.RESULT_OK;')
out.write_text(text[:-len(suffix)]+s+"\n}\n",encoding="utf-8")
