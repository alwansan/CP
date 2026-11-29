#!/usr/bin/env python3
"""Derive separate original-editor seed and saved-profile lifecycle invocations."""
from pathlib import Path
import subprocess, sys
BASE = Path("qa/home-compose-avatar")
HERE = Path("qa/home-compose-avatar-lifecycle")
out = Path(sys.argv[1])
# Retain the exact proven base derivative, with only its explicit source pin
# changed for this lifecycle-only test. The original foreground gate stays locked.
old_pin = "9ad0fbefafb61f5957dfe0b878613f4d4f76b60e"
new_pin = "c88acc8b3a17bdc03c4131c637b58afb4d7967da"
base_source = (BASE/"derive.py").read_text(encoding="utf-8")
assert base_source.count(old_pin)==1, "single original source pin"
assert (HERE/"derive_base.py").read_text(encoding="utf-8")==base_source.replace(old_pin,new_pin,1), "base derivative differs beyond source pin"
subprocess.run([sys.executable, str(HERE/"derive_base.py"), str(out)], check=True)
s = out.read_text(encoding="utf-8")
def once(old,new):
    global s
    assert s.count(old)==1, "lifecycle derivative anchor "+old[:100]
    s=s.replace(old,new,1)
oldpass = "CP_HOME_LOCAL_AVATAR_PASS originalEditor=observed systemPicker=observed saved=verified sameHome=true ownerPixels=verified composePixels=verified rollbackPixels=verified taps=1"
newpass = "CP_HOME_LOADED_AVATAR_LIFECYCLE_PASS seed=originalPickerSave background=stopped resume=sameInstance recreate=newInstance remount=explicit oldLease=released finalCallback=restored profile=unchanged taps=2"
once(oldpass,newpass)
once('remuxUi="true".equals(args.getString("remux_ui"));start();}',
     'remuxUi="true".equals(args.getString("remux_ui"));loadedLifeArgs=new Bundle(args);start();}')
marker = "    @Override public void onStart(){"
assert s.count(marker)==1, "single proven original-avatar start"
# Keep the exact hashed owner observer and original editor/picker helpers.
s = s.split(marker,1)[0] + (HERE/"LifecycleEntry.inc").read_text(encoding="utf-8") + "\n" + (HERE/"LifecycleStart.inc").read_text(encoding="utf-8") + "\n}\n"
out.write_text(s,encoding="utf-8")
