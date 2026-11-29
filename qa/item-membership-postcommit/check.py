#!/usr/bin/env python3
from pathlib import Path
import re
import struct
import zlib

p=Path("evidence")
s=(p/"logs/logcat.txt").read_text()
def require(ok,message):
    if not ok: raise ValueError(message)
for marker in ("PROCESS_PASS","ADMITTED_PASS","COMMITTED_PASS","TIMEOUT_PASS","RELEASE_PASS","NO_REPLAY_PASS","CLOSE_PASS","RECONCILE_PASS","CLEANUP_PASS"):
    require(s.count("CP_REAL_OWNER_ITEM_POSTCOMMIT_"+marker)==1,marker)
process=re.search(r"CP_REAL_OWNER_ITEM_POSTCOMMIT_PROCESS_PASS owner=(\d+) ui=(\d+)",s)
require(process and int(process[1])>0 and int(process[2])>0 and process[1]!=process[2],"isolated actual process")
admission=re.search(r"CP_REAL_OWNER_ITEM_POSTCOMMIT_ADMITTED_PASS serial=(\d+) generation=(\d+) ownerPid=(\d+) started=false",s)
require(admission and int(admission[1])>0 and int(admission[2])>0 and admission[3]==process[1],"admission bound to owner")
commit=re.search(r"CP_REAL_OWNER_ITEM_POSTCOMMIT_COMMITTED_PASS serial=(\d+) elapsedMs=(\d+) workerSettled=true deliveryHeld=true",s)
require(commit and commit[1]==admission[1] and 0<int(commit[2])<11000,"real commit before deadline")
t=re.search(r"CP_REAL_OWNER_ITEM_POSTCOMMIT_TIMEOUT_PASS elapsedMs=(\d+) deliveryHeld=verified noReply=verified",s)
require(t and 11000<=int(t[1])<=35000 and int(t[1])>int(commit[2]),"actual default deadline")
require("CP_REAL_OWNER_ITEM_POSTCOMMIT_RELEASE_PASS detached=true noReplacement=true" in s,"retired after delivery release")
t=re.search(r"CP_REAL_OWNER_ITEM_POSTCOMMIT_NO_REPLAY_PASS commands=\{CONFIRM=1, OPEN=1, PREPARE=1\} observedMs=(\d+) noFallback=verified",s)
require(t and int(t[1])>=11500,"terminal observation")
t=re.search(r"CP_REAL_OWNER_ITEM_POSTCOMMIT_CLOSE_PASS observedMs=(\d+)",s)
require(t and int(t[1])>=11500,"close observation")
review=re.search(r"CP_REAL_OWNER_ITEM_POSTCOMMIT_RECONCILE_PASS generation=(\d+) source=1 destination=2,3 commands=\{CONFIRM=1, OPEN=1, PREPARE=1\} cleanupReady=true",s)
require(review and int(review[1])>int(admission[2]),"explicit new read-only reconciliation")
require("CP_REAL_OWNER_ITEM_UI_GROUP_CARD_PASS label=postcommit-destination exactMembers=[CP disposable UI 2, CP disposable UI 3]" in s,"rendered destination members")
require("CP_REAL_OWNER_ITEM_UI_GROUP_CARD_PASS label=postcommit-source exactMembers=[CP disposable UI 1]" in s,"rendered source members")
require("CP_REAL_OWNER_ITEM_POSTCOMMIT_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed" in s,"cleanup")
require(not re.search(r"\bANR in com\.cinemana\.pro(?=[:\s]|$)",s),"target app ANR")
rows=re.findall(r"CP_REAL_OWNER_ITEM_UI_STATE stage=postcommit-([a-z]+) groups=\[850001, 850002, 850003\] bindings=\[([0-9, ]+)\] otherData=([0-9a-f]{64}) file=([0-9a-f]{64}) length=4096 mtime=(\d+)",s)
stages=["seed","visible","prepared","committed","timeout","drained","closed","reconciled"]
require([r[0] for r in rows]==stages,"exact ordered witnesses")
require([r[1] for r in rows]==["850001, 850001, 850002, 0"]*3+["850001, 850002, 850002, 0"]*5,"only actual target binding changed once")
require(len({r[2:] for r in rows})==1,"other data/file stable")
idle=re.search(r"CP_ITEM_POSTCOMMIT_LEGACY_WINDOW_PASS pass=(\d+) delayMs=(-?\d+) unarmed=(true|false) observedMs=(\d+)",s)
require(idle and int(idle[4])>=12000 and (int(idle[2])>=90000 or (idle[3]=="true" and int(idle[4])>=20000)),"natural legacy idle window")
transfer=re.findall(r"CP_ITEM_POSTCOMMIT_TRANSFER_WITNESS stage=(\w+) rows=(\[[^\n]+\])",s)
expected="[1:1:PROGRESS:250:1000, 2:2:COMPLETED:1000:1000, 3:3:PROGRESS:400:1000, 3:5:PROGRESS:900:1000]"
require(transfer==[(stage,expected) for stage in ("seed","visible","prepared")],"exact original transfer state before admission")
events=re.findall(r"CP_OWNER_ITEM_BEGIN session=([a-f0-9]+) serial=(\d+) step=([A-Z]+)",s)
require([e[2] for e in events]==["OPEN","PREPARE","CONFIRM"] and len({e[0] for e in events})==1 and events[-1][1]==admission[1],"exact actual command trace")
require(not re.search(r"CP_OWNER_ITEM_RESULT session="+events[0][0]+r" serial="+admission[1]+r" step=CONFIRM",s),"no accepted decision reply, including after explicit review")
require(not (p/"logs/crash.txt").read_text().strip().replace("--------- beginning of crash","").strip(),"crash buffer")
for label in ("items","dialog","pending","warning","stable","destination","source"):
    data=(p/"screens"/("cp-owner-item-ui-postcommit-"+label+".png")).read_bytes()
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
print("CP_ITEM_POSTCOMMIT_WITNESS_PASS stages=8 committedBinding=verified noAcceptedAck=verified reconciliation=verified otherData=stable file=stable captures=7")
