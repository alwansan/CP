#!/usr/bin/env python3
"""Separate loaded-avatar lifecycle QA; derive the successful original avatar path unchanged."""
from pathlib import Path
import subprocess, sys
BASE = Path("qa/home-compose-avatar")
HERE = Path("qa/home-compose-avatar-lifecycle")
out = Path(sys.argv[1])
# The base recipe applies the exact pinned, hashed owner observer overlay once.
subprocess.run([sys.executable, str(BASE/"derive.py"), str(out)], check=True)
s = out.read_text(encoding="utf-8")
def once(old,new):
    global s
    assert s.count(old)==1, "lifecycle derivative anchor "+old[:100]
    s=s.replace(old,new,1)
oldpass = "CP_HOME_LOCAL_AVATAR_PASS originalEditor=observed systemPicker=observed saved=verified sameHome=true ownerPixels=verified composePixels=verified rollbackPixels=verified taps=1"
newpass = "CP_HOME_LOADED_AVATAR_LIFECYCLE_PASS seed=originalPickerSave background=stopped resume=sameInstance recreate=newInstance remount=explicit oldLease=released finalCallback=restored profile=unchanged taps=2"
once(oldpass,newpass)
marker = "    @Override public void onStart(){"
once(marker,(HERE/"LifecycleEntry.inc").read_text(encoding="utf-8")+"\n"+marker)
once("tracked.registerActivityLifecycleCallbacks(editorObserver);});",
     "tracked.registerActivityLifecycleCallbacks(editorObserver);tracked.registerActivityLifecycleCallbacks(loadedLifeTrace);});")
begin='            avatarLoadedOwnerWitness(h,false);\n'
end='            Log.i(TAG,AVATAR_PASS);'
assert s.count(begin)==1 and s.count(end)==1
start=s.index(begin); stop=s.index(end,start)
s=s[:start]+'''            loadedLifeExercise(h,observer,ctx,bounds,name);
'''+s[stop:]
once("            final MountedHome h=mounted;\n            if(h!=null)try{",
'''            final MountedHome second=loadedLifeSecond;
            loadedLifeSecond=null;
            if(second!=null)try{onMainChecked(()->second.handle.close());}
            catch(Throwable t){cleanup=t;}
            final MountedHome h=mounted;
            if(h!=null)try{''')
once("            }catch(Throwable t){cleanup=t;}\n            if(registered)try{",
'''            }catch(Throwable t){if(cleanup==null)cleanup=t;else cleanup.addSuppressed(t);}
            if(registered)try{''')
once("tracked.unregisterActivityLifecycleCallbacks(editorObserver);tracked.unregisterActivityLifecycleCallbacks(observer);",
     "tracked.unregisterActivityLifecycleCallbacks(loadedLifeTrace);tracked.unregisterActivityLifecycleCallbacks(editorObserver);tracked.unregisterActivityLifecycleCallbacks(observer);")
out.write_text(s,encoding="utf-8")
