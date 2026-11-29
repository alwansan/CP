#!/usr/bin/env python3
"""Separate signed test APK; derive from the proven candidate's observer source.
Never rebuild or change the candidate or activate a production hook.
"""
from pathlib import Path
import hashlib
import subprocess
import sys
PIN = "c6b01ef27f4f737b5cafe7e27f2297a607856825"
PATCH = "patches/native-compose-owner-ui/observer-readiness.patch"
ORIG = Path("pinned/patches/native-compose-active-startup/GateInstrumentation.java")
assert subprocess.check_output(["git","-C","pinned","rev-parse","HEAD"],text=True).strip() == PIN
subprocess.run(["git","-C","pinned","apply","--check",PATCH],check=True)
subprocess.run(["git","-C","pinned","apply",PATCH],check=True)
raw = ORIG.read_bytes()
assert hashlib.sha256(raw).hexdigest() == "6b320094979b35bea29ddbb0e384d2fe90ef745a83b9e4ad57fbf8e0a522e29d", "different proven observer source"
source = raw.decode("utf-8")
def replace_once(text, old, new):
    assert text.count(old) == 1, "QA observer anchor changed: " + old[:120]
    return text.replace(old, new, 1)

# Session 163: a late original update sheet covered four dock nodes after
# successful mounting. Only the count-zero pre-input mount observation may
# choose the original optional Later action, under the same 15s deadline.
mounted_anchor = '''                try{
                    if(root!=null&&PKG.equals(str(root.getPackageName())))collectActualHomeTabs(root,h.area,0,new int[]{2048},hits);'''
mounted_ready = '''                try{
                    if(count==0&&"life-mounted".equals(label)&&
                        lifeOptionalUpdateVisible(root)){
                        boolean deferred=deferLifeOptionalUpdate(observer,root,label);
                        last=deferred?"optional update deferred; awaiting actual unobstructed dock":"optional update still visible";
                        SystemClock.sleep(200);
                        continue;
                    }
                    if(root!=null&&PKG.equals(str(root.getPackageName())))collectActualHomeTabs(root,h.area,0,new int[]{2048},hits);'''
source = replace_once(source, mounted_anchor, mounted_ready)
marker = "    @Override public void onStart(){"
assert source.count(marker) == 1
for witness in ("private MountedHome mountActualHome(", "private Rect[] awaitMountedHome(", "private void tapMountedHome(", "private HomeDockState awaitHomeDock("):
    assert source.count(witness) == 1, witness
surface = Path("qa/downloads-surface/SurfaceEntry.inc").read_text(encoding="utf-8")
end = "    // UI-only baseline of legacy management affordances."
assert surface.count(end) == 1
surface = surface.split(end,1)[0]
surface = replace_once(surface, "private void openSurfaceHome(Context ctx)throws Exception{",
    "private void openSurfaceHome(Context ctx,HomeDockObserver observer)throws Exception{")
surface = replace_once(surface, "if(!deferred&&dismissOptionalUpdate(root)){deferred=true;SystemClock.sleep(500);continue;}",
    '''if(lifeOptionalUpdateVisible(root)){
                    if(!deferred&&deferLifeOptionalUpdate(observer,root,"life-initial-legacy"))deferred=true;
                    SystemClock.sleep(250);
                    continue;
                }''')
entry = Path("qa/home-compose-avatar/AvatarEntry.inc").read_text(encoding="utf-8")
assert entry.count(marker) == 1
out = Path(sys.argv[1])
out.parent.mkdir(parents=True,exist_ok=True)
out.write_text(source.split(marker,1)[0] + '\n    private static final String HOME=HOME_DOCK_ACTIVITY;\n' + surface + Path("qa/home-compose-avatar/UpdateGuard.inc").read_text(encoding="utf-8") + entry.rstrip() + "\n}\n",encoding="utf-8")
