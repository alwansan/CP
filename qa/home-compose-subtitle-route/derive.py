#!/usr/bin/env python3
"""Derive the distinct original subtitle route from immutable Settings QA."""
from pathlib import Path
import subprocess,sys,json
def git(*args):
    return subprocess.check_output(["git",*args],text=True).strip()
here=Path("qa/home-compose-subtitle-route")
base=Path("qa/home-compose-settings-route")
for name,sha in {"SettingsEntry.inc":"c6e72a11435348aeb256cecacabdb3349c655739","derive.py":"0488b35d3ba60c9b04210be083e663353058ecb8","check.py":"d09a5db7fb67a1b871536362ea04e7ddc035175a"}.items():
    assert git("hash-object",str(base/name))==sha,name
assert git("-C","pinned","rev-parse","HEAD")=="c88acc8b3a17bdc03c4131c637b58afb4d7967da"
locks=json.loads((here/"source-lock.json").read_text())
for path,sha in locks.items():
    assert git("-C","pinned","rev-parse","HEAD:"+path)==sha,path
out=Path(sys.argv[1])
subprocess.run([sys.executable,str(base/"derive.py"),str(out)],check=True)
original=(base/"SettingsEntry.inc").read_text(encoding="utf-8")
text=out.read_text(encoding="utf-8")
suffix=original+"\n}\n"
assert text.endswith(suffix),"exact source suffix"
out.write_text(text[:-len(suffix)]+(here/"SubtitleEntry.inc").read_text(encoding="utf-8")+"\n}\n",encoding="utf-8")
print("CP_HOME_SUBTITLE_SOURCE_LOCK_PASS blobs="+str(len(locks)))
