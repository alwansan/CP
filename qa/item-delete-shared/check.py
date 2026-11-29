#!/usr/bin/env python3
from pathlib import Path
import re
import struct
import zlib
p=Path("evidence")
s=(p/"logs/logcat.txt").read_text()
i=(p/"instrumentation.txt").read_text()
def require(ok,msg):
    if not ok:raise ValueError(msg)
require("CP_SHARED_DELETE_DIAGNOSTIC_PASS rejected=true sharedRetained=true partialEffect=true noReplay=true" in i and "INSTRUMENTATION_CODE: -1" in i,"actual diagnostic pass")
require(not re.search(r"\bANR in com\.cinemana\.pro(?=[:\s]|$)",s),"target ANR")
require(not (p/"logs/crash.txt").read_text().strip().replace("--------- beginning of crash","").strip(),"crash buffer")
require(s.count("CP_SHARED_DELETE_DISPATCH target=2 owner=4 once=true realApi=Delete94.run")==1,"one actual invocation")
require(s.count("CP_SHARED_DELETE_CALLBACK count=0 errors=1 exactSharedReason=true deletedEmpty=true main=true calls=1")==1,"actual exact shared refusal")
before=re.findall(r"CP_SHARED_DELETE_BEFORE target=2 sharedOwner=4 exactPath=true candidate=true emptyIntent=true emptyEpoch=true emptyJournal=true stateAbsent=true tokenShared=(true|false) sentinel=([0-9a-f]{64})",s)
after=re.findall(r"CP_SHARED_DELETE_SIDE_EFFECT persistedIntent=true epoch=([0-9a-f-]{36}) phase=CANCELLED journalEmpty=true tokenShared=(true|false)",s)
require(len(before)==len(after)==1 and before[0][0]==after[0][1],"persisted partial side effect with unchanged token relation")
stages=["seed","prepared","callback","quiet"]
rows=re.findall(r"CP_SHARED_DELETE_STATE stage=([a-z]+) rows=\[a1, a2, a3, a4, t1, t2, t3, t5\] digest=([0-9a-f]{64}) file=([0-9a-f]{64}) mtime=(\d+)",s)
require([x[0] for x in rows]==stages and len({x[1:] for x in rows})==1,"exact eight rows and shared file retained")
raw=re.findall(r"CP_ITEM_SHARED_TRANSFER_WITNESS stage=(\w+) rows=(\[[^\n]+\])",s)
require(raw==[(stage,"[1:1:PROGRESS:250:1000, 2:2:COMPLETED:1000:1000, 3:3:PROGRESS:400:1000, 3:5:PROGRESS:900:1000]") for stage in stages],"exact transfer rows")
quiet=re.findall(r"CP_SHARED_DELETE_QUIET observedMs=(\d+) noReplay=true",s)
require(len(quiet)==1 and int(quiet[0])>=12000,"bounded quiet")
require("CP_SHARED_DELETE_DIAGNOSTIC_FAIL" not in s and "CP_LEGACY_ITEM_DELETE_POSITIVE_CLICK" not in s,"no positive legacy UI or diagnostic failure")
require(s.index("CP_SHARED_DELETE_BEFORE")<s.index("CP_SHARED_DELETE_DISPATCH")<s.index("CP_SHARED_DELETE_CALLBACK")<s.index("CP_SHARED_DELETE_SIDE_EFFECT"),"ordered diagnostic")
for label in ("shared-before","shared-after"):
    require("CP_PARITY_CAPTURE "+label+" visible_fixture_titles=[1, 2, 3, 4]" in s,"actual retained titles")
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
print("CP_SHARED_DELETE_WITNESS_PASS diagnosticOnly=true rejected=true retained=true partialEffect=true")
