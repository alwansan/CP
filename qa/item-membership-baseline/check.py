#!/usr/bin/env python3
import re
from pathlib import Path
text=Path("evidence/logs/logcat.txt").read_text()
states=re.findall(r"CP_REAL_OWNER_MUTATION_STATE stage=legacy-item-([a-z-]+) groups=\[([^\]]*)\] bindings=\[([^\]]*)\] otherData=([0-9a-f]{64}) file=([0-9a-f]{64}) length=4096 mtime=(\d+)",text)
a="850001, 850001, 850002, 0"; z="850001, 0, 850002, 0"; b="850001, 850002, 850002, 0"
expected=[("seed",a),("menu-cancel",a),("unassign",z),("picker-open",z),("picker-cancel",z),("destination",b),("return",b)]
assert [(s[0],s[2]) for s in states]==expected,states
assert all(s[1]=="850001, 850002, 850003" for s in states)
assert len({s[3] for s in states})==1
assert {s[4] for s in states}=={"12f51875c1545afac5b3bd4b3fd5131a9ed9f50ff248b84b01986d0934716f68"}
assert len({s[5] for s in states})==1 and int(states[0][5])>0
assert text.count("CP_LEGACY_ITEM_COMPLETED_GUARD ordinal=2 exactTask=true state=COMPLETED predicate=c callback=C route=3 binding=exact")==5
assert re.findall(r"CP_LEGACY_ITEM_ACTION label=(.*?) depth=\d+",text)==["حذف من المجموعة","اضف لمجموعة","اضف لمجموعة","CP membership destination"]
assert "CP_LEGACY_ITEM_BASELINE_PASS menuCancel=verified unassign=verified pickerCancel=verified assign=verified exactId=verified file=stable retained=true" in text
for label in ("item-root-before","item-assigned-menu","item-menu-canceled","item-remove-menu","item-unassigned","item-add-menu","item-picker-cancel","item-picker-canceled","item-add-menu-again","item-picker-destination","item-destination","item-destination-menu","item-return"):
    p=Path("evidence/screens/cp-parity-"+label+".png")
    assert p.stat().st_size>1024 and p.read_bytes()[:8]==b"\x89PNG\r\n\x1a\n",label
assert not Path("evidence/logs/crash.txt").read_text().strip(),"crash log"
anr=Path("evidence/logs/last-anr.txt").read_text()
assert "ACTIVITY MANAGER LAST ANR" in anr and not re.search(r"ANR in com\.cinemana\.pro|Application Not Responding: com\.cinemana\.pro",anr,re.I)
videos=list(Path("evidence/video").glob("cp-legacy-item-video-*.mp4"))
assert videos and all(p.stat().st_size>4096 and b"ftyp" in p.open("rb").read(32) for p in videos)
print("CP_LEGACY_ITEM_BASELINE_WITNESS_PASS stages=7 exactBindings=true otherData=stable file=stable retained=true")
