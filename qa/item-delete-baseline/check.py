#!/usr/bin/env python3
from pathlib import Path
import re
import struct
import zlib

p=Path("evidence")
s=(p/"logs/logcat.txt").read_text()
def require(ok,msg):
    if not ok: raise ValueError(msg)
i=(p/"instrumentation.txt").read_text()
require("CP_LEGACY_ITEM_DELETE_BASELINE_PASS exactTarget=verified negative=verified back=verified noPositive=verified stable=verified cleanup=verified" in i and "INSTRUMENTATION_CODE: -1" in i,"actual instrumentation pass")
require(not re.search(r"\bANR in com\.cinemana\.pro(?=[:\s]|$)",s),"target ANR")
require(not (p/"logs/crash.txt").read_text().strip().replace("--------- beginning of crash","").strip(),"crash buffer")
require(s.count("CP_LEGACY_ITEM_COMPLETED_GUARD ordinal=2 exactTask=true state=COMPLETED predicate=c callback=C route=3 binding=exact")==2,"exact two guarded completed menu clicks")
require(re.findall(r"CP_LEGACY_ITEM_DELETE_DIALOG_OPEN label=([a-z-]+) ordinal=2",s)==["delete-negative","delete-back"],"two original dialog opens")
require(re.findall(r"CP_LEGACY_ITEM_DELETE_DECISION_PASS label=([a-z-]+) positive=button1 negative=button2",s)==["delete-negative","delete-back"],"distinct decision controls")
require(re.findall(r"CP_LEGACY_ITEM_DELETE_CANCEL_PASS label=([a-z-]+) via=(negative|back) noPositive=true",s)==[("delete-negative","negative"),("delete-back","back")],"both actual cancellations")
stages=["seed","root","negative","back","closed"]
rows=re.findall(r"CP_REAL_OWNER_ITEM_UI_STATE stage=delete-([a-z]+) groups=\[850001, 850002, 850003\] bindings=\[850001, 850001, 850002, 0\] otherData=([0-9a-f]{64}) file=([0-9a-f]{64}) length=4096 mtime=(\d+)",s)
require([r[0] for r in rows]==stages and len({r[1:] for r in rows})==1,"five ordered full data/file witnesses")
raw=re.findall(r"CP_ITEM_DELETE_TRANSFER_WITNESS stage=(\w+) rows=(\[[^\n]+\])",s)
expected="[1:1:PROGRESS:250:1000, 2:2:COMPLETED:1000:1000, 3:3:PROGRESS:400:1000, 3:5:PROGRESS:900:1000]"
require(raw==[(stage,expected) for stage in stages],"exact original transfer rows")
idle=re.search(r"CP_ITEM_DELETE_LEGACY_WINDOW_PASS pass=(\d+) delayMs=(-?\d+) unarmed=(true|false) observedMs=(\d+)",s)
require(idle and int(idle[4])>=12000 and (int(idle[2])>=90000 or (idle[3]=="true" and int(idle[4])>=20000)),"natural idle window")
require(s.count("CP_LEGACY_ITEM_DELETE_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed")==1,"exact fixture cleanup")
for label in ("delete-root","delete-negative-menu","delete-negative-dialog","delete-negative-canceled","delete-back-menu","delete-back-dialog","delete-back-canceled"):
    data=(p/"screens"/("cp-parity-"+label+".png")).read_bytes()
    require(data[:8]==b"\x89PNG\r\n\x1a\n","PNG signature")
    pos=8;n=0
    while pos+12<=len(data):
        size=struct.unpack_from(">I",data,pos)[0];end=pos+12+size
        require(end<=len(data),"PNG bounds")
        kind=data[pos+4:pos+8];body=data[pos+8:pos+8+size]
        require(zlib.crc32(kind+body)==struct.unpack_from(">I",data,pos+8+size)[0],"PNG CRC")
        if n==0:
            require(kind==b"IHDR" and size==13,"IHDR")
            w,h=struct.unpack_from(">II",body);require(0<w<=5000 and 0<h<=5000,"dimensions")
        pos=end;n+=1
        if kind==b"IEND":break
    require(kind==b"IEND" and pos==len(data),"complete PNG")
print("CP_ITEM_DELETE_BASELINE_WITNESS_PASS stages=5 exactTarget=verified twoCancellations=verified noPositive=verified stable=verified cleanup=verified captures=7")
