#!/usr/bin/env python3
"""Cross-emulator parity of measured fields, file bytes, semantics and exact identity."""
import json,re,sys
from pathlib import Path
from verify import lock
root=Path(sys.argv[1])
c=lock()
STAGES={"seed":0,"cancel":0,"invalid":0,"first":1,"duplicate":2,"return":2}
results={}
for mode in ("legacy","compose"):
    p=root/mode
    identity=json.loads((p/"identity.json").read_text())
    assert all(identity[k]==v for k,v in c.items()),"wrong signed identity "+mode
    assert (p/"mode.txt").read_text().strip()==mode
    assert re.fullmatch(r"[0-9a-f]{40}",(p/"qa-commit.txt").read_text().strip())
    assert (p/"qa-commit.txt").read_text().strip()==sys.argv[2]
    sig=(p/"candidate-signature.txt").read_text()
    for v in (1,2,3): assert re.search(r"Verified using v"+str(v)+r" scheme .*: true",sig), "signature scheme"
    assert "Signer #1 certificate SHA-256 digest: e0e4879ed041af1273691e3c6965f966ab0daa51cb8d7647accc881cfc7d8eee" in sig
    logs=(p/"logs/logcat.txt").read_text()
    assert not (p/"logs/crash.txt").read_text().strip(),"nonempty crash buffer"
    assert "CP_CREATE_PARITY_MODE_FAIL" not in logs
    rows=re.findall(r"CP_CREATE_PARITY_STAGE mode="+mode+r" stage=([a-z]+) rows=([0-9]+) data=([0-9a-f]{64}) file=([0-9a-f]{64}) length=4096",logs)
    assert len(rows)==len(STAGES) and {stage:int(count) for stage,count,_,_ in rows}==STAGES,"stages "+mode
    assert len({d for _,_,d,_ in rows})==1 and len({f for _,_,_,f in rows})==1,"drift "+mode
    binding=re.findall(r"CP_CREATE_PARITY_BINDING_PASS mode="+mode+r" stage=([a-z]+) path=([0-9a-f]{64}) mtime=([0-9]+) app=verified transport=verified",logs)
    assert len(binding)==len(STAGES) and {stage for stage,_,_ in binding}==set(STAGES),"exact dual binding stages "+mode
    assert len({path for _,path,_ in binding})==1 and len({mtime for _,_,mtime in binding})==1 and int(binding[0][2])>0,"path/mtime drift "+mode
    assert "CP_CREATE_PARITY_BINDING_FAIL" not in logs
    assert "CP_CREATE_PARITY_DISTINCT_IDS mode="+mode+" rows=2 preserved=true" in logs
    assert "CP_CREATE_PARITY_CLEANUP_PASS mode="+mode+" groups=0 items=0 transfers=0 file=removed" in logs
    for count in (1,2): assert "CP_CREATE_PARITY_DRAWN mode="+mode+" count="+str(count) in logs
    if mode=="compose":
        closes=re.findall(r"CP_CREATE_PARITY_CLOSE_PASS session=([a-f0-9]+) observedMs=([0-9]+) writes=2",logs)
        assert len(closes)==1 and int(closes[0][1])>=11500,"exact close"
        session=closes[0][0]
        assert re.findall(r"CP_OWNER_GROUP_CREATE_BEGIN session="+session+r" serial=([0-9]+)",logs)==["2","4"]
        assert re.findall(r"CP_OWNER_GROUP_CREATE_RESULT session="+session+r" serial=([0-9]+) status=([A-Z_]+)",logs)==[("2","COMMITTED"),("4","COMMITTED")]
        assert re.findall(r"CP_OWNER_GROUP_READ_BEGIN session="+session+r" serial=([0-9]+)",logs)==["1","3","5"]
        close=re.search(r"CP_OWNER_GROUP_CLOSED session="+session+r"(?=\s|$)",logs)
        assert close and "session="+session+" serial=" not in logs[close.end():],"read/write after close"
    assert "CP_CREATE_PARITY_MODE_PASS mode="+mode in (p/"instrumentation.txt").read_text()
    assert "INSTRUMENTATION_CODE: -1" in (p/"instrumentation.txt").read_text()
    for label in ("items-before","empty","cancel-dialog","canceled","invalid-dialog","invalid","submit-dialog","first","duplicate","return-items"):
        assert (p/"screens"/("cp-parity-"+label+".png")).stat().st_size>1024
    assert any((p/"video").glob("*.mp4"))
    results[mode]={"stages":{stage:{"rows":int(count),"data":d,"file":f} for stage,count,d,f in rows},"identity":identity,"bound_path_sha256":binding[0][1]}
assert results["legacy"]==results["compose"],"cross-emulator parity mismatch"
out={"scope":"synthetic measured fields and bound non-media witness; visual review still required","source_commit":c["source_commit"],"apk_sha256":c["apk_sha256"],"stages":results["legacy"]["stages"],"bound_path_sha256":results["legacy"]["bound_path_sha256"]}
Path("create-parity-result.json").write_text(json.dumps(out,indent=2)+"\n")
print("CP_GROUP_CREATE_PARITY_PASS independentEmulators=2 stages=6 identicalData=true identicalFile=true distinctIds=true exactClose=true cleanup=true")
