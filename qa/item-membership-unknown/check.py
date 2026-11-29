#!/usr/bin/env python3
from pathlib import Path
import re
import struct
import zlib

p=Path("evidence")
s=(p/"logs/logcat.txt").read_text()
def require(ok,message):
    if not ok: raise ValueError(message)
for marker in ("PROCESS_PASS","ADMITTED_PASS","TIMEOUT_PASS","NO_REPLAY_PASS","CLOSE_PASS","CLEANUP_PASS"):
    require(s.count("CP_REAL_OWNER_ITEM_UNKNOWN_"+marker)==1,marker)
process=re.search(r"CP_REAL_OWNER_ITEM_UNKNOWN_PROCESS_PASS owner=(\d+) ui=(\d+)",s)
require(process and int(process[1])>0 and int(process[2])>0 and process[1]!=process[2],"isolated actual process")
admission=re.search(r"CP_REAL_OWNER_ITEM_UNKNOWN_ADMITTED_PASS serial=(\d+) generation=(\d+) ownerPid=(\d+) started=false",s)
require(admission and int(admission[1])>0 and int(admission[2])>0 and admission[3]==process[1],"admission bound to original owner")
require(not re.search(r"\bANR in com\.cinemana\.pro(?=[:\s]|$)",s),"target app ANR")
t=re.search(r"CP_REAL_OWNER_ITEM_UNKNOWN_TIMEOUT_PASS elapsedMs=(\d+) detached=verified noReply=verified",s)
require(t and 11000<=int(t[1])<=35000,"actual default deadline")
t=re.search(r"CP_REAL_OWNER_ITEM_UNKNOWN_NO_REPLAY_PASS commands=\{CONFIRM=1, OPEN=1, PREPARE=1\} observedMs=(\d+) noFallback=verified",s)
require(t and int(t[1])>=11500,"terminal observation")
t=re.search(r"CP_REAL_OWNER_ITEM_UNKNOWN_CLOSE_PASS observedMs=(\d+)",s)
require(t and int(t[1])>=11500,"close observation")
require("CP_REAL_OWNER_ITEM_UNKNOWN_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed" in s,"cleanup")
rows=re.findall(r"CP_REAL_OWNER_ITEM_UI_STATE stage=unknown-([a-z]+) groups=\[850001, 850002, 850003\] bindings=\[850001, 850001, 850002, 0\] otherData=([0-9a-f]{64}) file=([0-9a-f]{64}) length=4096 mtime=(\d+)",s)
require([r[0] for r in rows]==["seed","prepared","timeout","drained","closed"],"exact ordered witnesses")
require(len({r[1:] for r in rows})==1,"other data/file stable")
require(not (p/"logs/crash.txt").read_text().strip().replace("--------- beginning of crash","").strip(),"crash buffer")
for label in ("items","dialog","pending","warning","stable"):
    data=(p/"screens"/("cp-owner-item-ui-unknown-"+label+".png")).read_bytes()
    require(data[:8]==b"\x89PNG\r\n\x1a\n","PNG signature")
    pos=8; n=0
    while pos+12<=len(data):
        size=struct.unpack_from(">I",data,pos)[0];end=pos+12+size
        require(end<=len(data),"PNG bounds")
        kind=data[pos+4:pos+8];body=data[pos+8:pos+8+size]
        require(zlib.crc32(kind+body)==struct.unpack_from(">I",data,pos+8+size)[0],"PNG CRC")
        if n==0:
            require(kind==b"IHDR" and size==13,"PNG IHDR")
            w,h=struct.unpack_from(">II",body);require(0<w<=5000 and 0<h<=5000,"dimensions")
        pos=end;n+=1
        if kind==b"IEND":break
    require(kind==b"IEND" and pos==len(data),"complete PNG")
print("CP_ITEM_UNKNOWN_WITNESS_PASS stages=5 exactBindings=verified otherData=stable file=stable captures=5")
