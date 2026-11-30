#!/usr/bin/env python3
"""Exact source-pinned original Appearance gate; no app code changes."""
from pathlib import Path
import subprocess,sys,json
def git(*a):return subprocess.check_output(["git",*a],text=True).strip()
here=Path("qa/home-compose-appearance-route")
base=Path("qa/home-compose-subtitle-route")
for path,sha in {"qa/home-compose-subtitle-route/SubtitleEntry.inc":"b7d7549fe2ed4f839876b5990f82d632d93bf426","qa/home-compose-subtitle-route/derive.py":"932e5e9ab3500e1fadff3a9d036480bcbe491296","qa/home-compose-subtitle-route/check.py":"4bc0c8a0ef14553c76c6b3b702727786fba28d6c","qa/home-compose-subtitle-receipt/ReceiptMethods.inc":"8f325038fd894b8c26437aa13bdeffe247b919b7","qa/home-compose-subtitle-receipt/check.py":"97414bd9ccb3271fa552295fa6809ddbfebf99b6","qa/home-compose-subtitle-receipt/build-probe.sh":"da49ed168199eca9e0eb30a2eb399ffa27668777","qa/home-compose-subtitle-receipt/run.sh":"48b7c901c4b36066df2eed9085dadd07e9ac1084","qa/home-compose-subtitle-receipt/cold-boot.sh":"2f8f95a8108a52a51d900e010bf153f706e924a7"}.items():
    assert git("hash-object",path)==sha,path
assert git("-C","pinned","rev-parse","HEAD")=="c88acc8b3a17bdc03c4131c637b58afb4d7967da"
locks=json.loads((here/"source-lock.json").read_text())
for path,sha in locks.items():
    assert git("-C","pinned","rev-parse","HEAD:"+path)==sha,path
out=Path(sys.argv[1])
subprocess.run([sys.executable,str(base/"derive.py"),str(out)],check=True)
original=(base/"SubtitleEntry.inc").read_text(encoding="utf-8")
text=out.read_text(encoding="utf-8")
suffix=original+"\n}\n"
assert text.endswith(suffix),"exact source suffix"
out.write_text(text[:-len(suffix)]+(here/"AppearanceEntry.inc").read_text(encoding="utf-8")+"\n}\n",encoding="utf-8")
print("CP_HOME_APPEARANCE_SOURCE_LOCK_PASS blobs="+str(len(locks)))
