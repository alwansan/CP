#!/usr/bin/env python3
"""Compare exact independent legacy and Compose membership fixtures; fail closed."""
import json,re,sys
from pathlib import Path
from verify import lock
root=Path(sys.argv[1])
c=lock()
stages={"seed","groups","member-1","back-1","member-2","back-2","empty","groups-ready","return"}
screens=("membership-items-before","membership-groups","membership-members-1","membership-back-1","membership-members-2","membership-back-2","membership-empty-toast","membership-empty-stay","membership-groups-ready","membership-items-after")
results={}
for mode in ("legacy","compose"):
    p=root/mode
    identity=json.loads((p/"identity.json").read_text())
    assert all(identity[k]==v for k,v in c.items()),"wrong signed identity"
    assert identity["bytes"]==58247749 and identity["package"]=="com.cinemana.pro"
    assert (p/"mode.txt").read_text().strip()==mode
    assert re.fullmatch(r"[0-9a-f]{40}",sys.argv[2]) and (p/"qa-commit.txt").read_text().strip()==sys.argv[2]
    assert (p/"logs/abi.txt").read_text().strip()=="x86_64"
    assert (p/"logs/airplane.txt").read_text().strip()=="1"
    for name,schemes in (("candidate-signature.txt",(1,2,3)),("probe-signature.txt",(3,))):
        sig=(p/name).read_text()
        for v in schemes: assert re.search(r"Verified using v"+str(v)+r" scheme .*: true",sig),"signature scheme"
        assert "Signer #1 certificate SHA-256 digest: e0e4879ed041af1273691e3c6965f966ab0daa51cb8d7647accc881cfc7d8eee" in sig
    logs=(p/"logs/logcat.txt").read_text()
    assert not (p/"logs/crash.txt").read_text().strip(),"nonempty crash buffer"
    assert not re.search(r"ANR in com\.cinemana\.pro|Application Not Responding: com\.cinemana\.pro",(p/"logs/last-anr.txt").read_text(),re.I),"app ANR"
    assert "CP_MEMBER_PARITY_MODE_FAIL" not in logs
    rows=re.findall(r"CP_MEMBER_PARITY_STAGE mode="+mode+r" stage=([a-z0-9-]+) groups=3 items=4 transfers=4 data=([0-9a-f]{64}) groupData=([0-9a-f]{64}) file=([0-9a-f]{64}) length=4096",logs)
    assert len(rows)==len(stages) and {a for a,*_ in rows}==stages,"exact nine stages "+mode
    assert len({(d,g,f) for _,d,g,f in rows})==1,"dataset/file drift "+mode
    bindings=re.findall(r"CP_MEMBER_PARITY_BINDING_PASS mode="+mode+r" stage=([a-z0-9-]+) path=([0-9a-f]{64}) mtime=([0-9]+) app=verified transport=verified",logs)
    assert len(bindings)==len(stages) and {a for a,*_ in bindings}==stages,"dual binding stages"
    assert len({(b,m) for _,b,m in bindings})==1 and int(bindings[0][2])>0,"path/mtime drift"
    assert "CP_MEMBER_PARITY_BINDING_FAIL" not in logs
    routes=re.findall(r"CP_MEMBER_PARITY_ROUTE_PASS mode="+mode+r" label=membership-members-([12]) nativeId=([0-9]+) members=\[([0-9, ]+)\]",logs)
    assert len(routes)==2 and {a for a,*_ in routes}=={"1","2"}
    assert {int(g):[int(i) for i in items.split(", ")] for _,g,items in routes}=={810001:[1,2],810002:[3]}
    assert logs.count("CP_MEMBER_PARITY_EMPTY_TOAST_PASS mode="+mode+" text=المجموعة فارغة!")==1
    root_match=re.findall(r"CP_MEMBER_PARITY_ROOT_PASS mode="+mode+r" reselected=(true|false) exactItems=verified",logs)
    assert len(root_match)==1 and (mode!="compose" or root_match==["false"])
    for label,expected in (("membership-items-before","1, 2, 3, 4"),("membership-items-after","1, 2, 3, 4"),("membership-groups",""),("membership-back-1",""),("membership-back-2",""),("membership-empty-stay",""),("membership-groups-ready","")):
        assert re.findall(r"CP_PARITY_CAPTURE "+label+r" visible_fixture_titles=\[([^\]]*)\]",logs)==[expected],"exact captured titles "+label
    assert "CP_MEMBER_PARITY_CLEANUP_PASS mode="+mode+" groups=0 items=0 transfers=0 file=removed" in logs
    if mode=="compose":
        idle=re.findall(r"CP_MEMBER_PARITY_IDLE_PASS session=([a-f0-9]+) observedMs=([0-9]+)",logs)
        close=re.findall(r"CP_MEMBER_PARITY_CLOSE_PASS session=([a-f0-9]+) observedMs=([0-9]+)",logs)
        assert len(idle)==len(close)==1 and idle[0][0]==close[0][0] and min(int(idle[0][1]),int(close[0][1]))>=11500
        session=close[0][0]
        assert re.findall(r"CP_OWNER_MEMBER_BEGIN session="+session+r" serial=([0-9]+) move=([A-Z]+)",logs)==[("2","OPEN"),("5","OPEN"),("8","OPEN")]
        assert re.findall(r"CP_OWNER_MEMBER_OBSERVED session="+session+r" serial=([0-9]+) rows=([0-9]+) page=1",logs)==[("2","2"),("5","1"),("8","0")]
        for marker in ("CP_OWNER_MEMBER_BACK_BEGIN","CP_OWNER_MEMBER_BACK_ACK"):
            assert re.findall(marker+r" session="+session+r" serial=([0-9]+)",logs)==["3","6","9"]
        assert re.findall(r"CP_OWNER_GROUP_READ_BEGIN session="+session+r" serial=([0-9]+)",logs)==["1","4","7","10"]
        assert "CP_OWNER_GROUP_CREATE_BEGIN session="+session+" " not in logs
        closed=re.search(r"CP_OWNER_GROUP_CLOSED session="+session+r"(?=\s|$)",logs)
        assert closed and "session="+session+" serial=" not in logs[closed.end():]
    instrument=(p/"instrumentation.txt").read_text()
    assert "CP_MEMBER_PARITY_MODE_PASS mode="+mode+" duplicate=verified exactMembers=verified emptyToast=verified back=verified same_data=verified file_bytes=verified cleanup=verified" in instrument
    assert "INSTRUMENTATION_CODE: -1" in instrument
    for label in screens:
        f=p/"screens"/("cp-parity-"+label+".png")
        assert f.stat().st_size>1024 and f.read_bytes()[:8]==b"\x89PNG\r\n\x1a\n"
    videos=list((p/"video").glob("*.mp4"))
    assert videos and all(f.stat().st_size>4096 and b"ftyp" in f.open("rb").read(32) for f in videos)
    results[mode]={"stages":{a:{"data":d,"groupData":g,"file":f} for a,d,g,f in rows},"identity":identity,"bound_path_sha256":bindings[0][1],"members":{"810001":[1,2],"810002":[3],"810003":[]},"root":[1,2,3,4]}
assert results["legacy"]==results["compose"],"cross-emulator parity mismatch"
out={"scope":"synthetic original member route data and bound non-media witness; visual review still required; not ARM64 proof","qa_commit":sys.argv[2],"source_commit":c["source_commit"],"apk_sha256":c["apk_sha256"],**results["legacy"]}
Path("membership-parity-result.json").write_text(json.dumps(out,indent=2)+"\n")
print("CP_GROUP_MEMBERSHIP_PARITY_PASS independentEmulators=2 stages=9 identicalData=true identicalGroups=true identicalFile=true exactMembers=true emptyToast=true exactBack=true cleanup=true")
