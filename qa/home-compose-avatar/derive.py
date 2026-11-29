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

# Session 166: the original optional update sheet can obstruct the very
# readiness/focus conditions that previously gated its observer. Observe it
# before the main-thread readiness predicate, and again in the fresh dock
# tree, without changing any of the original strict frame conditions.
poll_anchor = '''        do{
            java.util.concurrent.atomic.AtomicBoolean ready=new java.util.concurrent.atomic.AtomicBoolean();
            onMainChecked(()->{
                if(observer.resumed.get()!=h.activity||!h.activity.hasWindowFocus())return;'''
poll_ready = '''        do{
            if(count==0&&"life-mounted".equals(label)&&avatarPreInputUpdate(h,observer,label)){
                last="original optional update visible before dock readiness";
                SystemClock.sleep(200);
                continue;
            }
            java.util.concurrent.atomic.AtomicBoolean ready=new java.util.concurrent.atomic.AtomicBoolean();
            onMainChecked(()->{
                if(observer.resumed.get()!=h.activity||!h.activity.hasWindowFocus())return;'''
source = replace_once(source, poll_anchor, poll_ready)
# Keep the same guard inside the ready branch for a sheet appearing between observations.
mounted_anchor = '''                try{
                    if(root!=null&&PKG.equals(str(root.getPackageName())))collectActualHomeTabs(root,h.area,0,new int[]{2048},hits);'''
mounted_ready = '''                try{
                    if(count==0&&"life-mounted".equals(label)&&
                        lifeOptionalUpdateVisible(root)){
                        boolean deferred=avatarDeferMountedUpdate(h,observer,root,label);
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
# Exact bounded tree uniqueness, not provider text-search availability.
# Keep the original four-label check, visibility/package/positive bounds,
# original focused activity+window and single Later action.
start_unique = surface.index("    private AccessibilityNodeInfo uniqueSurfaceNode(")
end_unique = surface.index("    private boolean dismissOptionalUpdate(",start_unique)
surface = surface[:start_unique] + '''    private AccessibilityNodeInfo uniqueSurfaceNode(AccessibilityNodeInfo root,String label){
        return avatarUnique(root,PKG,label);
    }
''' + surface[end_unique:]
surface = replace_once(surface,"!later.isClickable()||!later.isEnabled())return false;",
    "!later.isClickable()||!later.isEnabled()||!later.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK))return false;")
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
