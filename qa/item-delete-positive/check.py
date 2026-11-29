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
require("CP_LEGACY_ITEM_DELETE_POSITIVE_PASS exactTarget=verified observed=verified noReplay=true stable=verified intent=verified epoch=verified" in i and "INSTRUMENTATION_CODE: -1" in i,"actual instrumentation pass")
require(not re.search(r"\bANR in com\.cinemana\.pro(?=[:\s]|$)",s),"target ANR")
require(not (p/"logs/crash.txt").read_text().strip().replace("--------- beginning of crash","").strip(),"crash buffer")
require(s.count("CP_LEGACY_ITEM_COMPLETED_GUARD ordinal=2 exactTask=true state=COMPLETED predicate=c callback=C route=3 binding=exact")==1,"one exact menu")
require(re.findall(r"CP_LEGACY_ITEM_DELETE_DIALOG_OPEN label=([a-z-]+) ordinal=2",s)==["positive"],"one original dialog")
require(s.count("CP_LEGACY_ITEM_DELETE_POSITIVE_CLICK ordinal=2 button=button1 once=true")==1,"one positive dispatch")
stages=["seed","root","prepared"]
rows=re.findall(r"CP_REAL_OWNER_ITEM_UI_STATE stage=delete-([a-z]+) groups=\[850001, 850002, 850003\] bindings=\[850001, 850001, 850002, 0\] otherData=([0-9a-f]{64}) file=([0-9a-f]{64}) length=4096 mtime=(\d+)",s)
require([r[0] for r in rows]==stages and len({r[1:] for r in rows})==1,"three exact before witnesses")
raw=re.findall(r"CP_ITEM_DELETE_TRANSFER_WITNESS stage=(\w+) rows=(\[[^\n]+\])",s)
require(raw==[(stage,"[1:1:PROGRESS:250:1000, 2:2:COMPLETED:1000:1000, 3:3:PROGRESS:400:1000, 3:5:PROGRESS:900:1000]") for stage in stages],"exact raw before transfer rows")
before=re.findall(r"CP_LEGACY_ITEM_DELETE_POSITIVE_BEFORE rows=\[a1, a2, a3, a4, t1, t2, t3, t5\] nonTarget=([0-9a-f]{64}) sentinel=([0-9a-f]{64}) noPriorReceipt=true",s)
require(len(before)==1,"exact before non-target hashes")
after=re.findall(r"CP_LEGACY_ITEM_DELETE_POSITIVE_STATE stage=([a-z-]+) rows=\[a1, a3, a4, t1, t3, t5\] groups=\[850001, 850002, 850003\] nonTarget=([0-9a-f]{64}) sentinel=([0-9a-f]{64}) epoch=([0-9a-f-]{36}) fileAbsent=true tempAbsent=true persistedIntent=true journalEmpty=true subtitlesEmpty=true",s)
require(len(after)>=5 and [r[0] for r in after[:2]]==["settled","closed"] and after[-1][0]=="quiet" and all(r[0]=="quiet-sample" for r in after[2:-1]),"ordered after witnesses")
require(all(r[1:3]==before[0] for r in after) and len({r[3] for r in after})==1,"non-target rows/file and one stable epoch")
require(s.index("CP_LEGACY_ITEM_DELETE_POSITIVE_BEFORE")<s.index("CP_LEGACY_ITEM_DELETE_POSITIVE_CLICK")<s.index("CP_LEGACY_ITEM_DELETE_POSITIVE_STATE"),"ordered click and actual observed result")
quiet=re.findall(r"CP_LEGACY_ITEM_DELETE_POSITIVE_QUIET observedMs=(\d+) noReplay=true",s)
require(len(quiet)==1 and int(quiet[0])>=12000,"bounded stable natural quiet")
idle=re.search(r"CP_ITEM_DELETE_LEGACY_WINDOW_PASS pass=(\d+) delayMs=(-?\d+) unarmed=(true|false) observedMs=(\d+)",s)
require(idle and int(idle[4])>=12000 and (int(idle[2])>=90000 or (idle[3]=="true" and int(idle[4])>=20000)),"natural idle window")
require("CP_LEGACY_ITEM_DELETE_CLEANUP_PASS" not in s and "CP_LEGACY_ITEM_DELETE_POSITIVE_FAIL" not in s,"no manual teardown or failure")
require("CP_PARITY_CAPTURE positive-result visible_fixture_titles=[1, 3, 4]" in s,"actual three original remaining titles")
for label in ("positive-root","positive-menu","positive-dialog","positive-result"):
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
print("CP_ITEM_DELETE_POSITIVE_WITNESS_PASS once=true observed=true nonTarget=stable persistedIntent=true epoch=stable captures=4")
