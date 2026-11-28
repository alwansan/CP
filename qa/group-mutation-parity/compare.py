#!/usr/bin/env python3
"""Exact cross-emulator mutation parity; never count partial evidence as pass."""
import json,re,sys,subprocess
from pathlib import Path
from verify import lock
root=Path(sys.argv[1]); c=lock()
a="[810001, 810002, 810003]"; b="[810002, 810003]"; d="[810002]"
v="[810001, 810001, 810002, 0]"; u="[0, 0, 810002, 0]"
expected=[("seed",a,v,"false"),("rename-cancel",a,v,"false"),("rename-commit",a,v,"true"),("rename-route",a,v,"true"),("delete-cancel",a,v,"true"),("delete-populated",b,u,"false"),("survivor-route",b,u,"false"),("delete-empty",d,u,"false"),("return",d,u,"false")]
labels="items-before groups-before target-members rename-menu rename-cancel-dialog rename-canceled rename-confirm-dialog renamed renamed-members delete-cancel-dialog delete-canceled delete-confirm-dialog deleted-populated survivor-members delete-empty-dialog deleted-empty items-after".split()
result={}
for mode in ("legacy","compose"):
    p=root/mode
    ident=json.loads((p/"identity.json").read_text()); assert all(ident[k]==v for k,v in c.items()),"wrong signed identity"
    assert (p/"mode.txt").read_text().strip()==mode and (p/"qa-commit.txt").read_text().strip()==sys.argv[2]
    assert (p/"logs/abi.txt").read_text().strip()=="x86_64" and (p/"logs/airplane.txt").read_text().strip()=="1"
    sig=(p/"candidate-signature.txt").read_text(); probe=(p/"probe-signature.txt").read_text()
    cert="Signer #1 certificate SHA-256 digest: e0e4879ed041af1273691e3c6965f966ab0daa51cb8d7647accc881cfc7d8eee"
    for ver in (1,2,3): assert re.search(r"Verified using v"+str(ver)+r" scheme .*: true",sig)
    assert cert in sig and cert in probe
    badging=(p/"candidate-badging.txt").read_text()
    assert "package: name='com.cinemana.pro'" in badging and all("'"+abi+"'" in badging for abi in ("arm64-v8a","armeabi-v7a","x86","x86_64"))
    logs=(p/"logs/logcat.txt").read_text(); instr=(p/"instrumentation.txt").read_text()
    assert not (p/"logs/crash.txt").read_text().strip()
    anr=(p/"logs/last-anr.txt").read_text()
    assert "ACTIVITY MANAGER LAST ANR" in anr and not re.search(r"ANR in com\.cinemana\.pro|Application Not Responding: com\.cinemana\.pro",anr,re.I)
    assert "CP_GROUP_MUTATION_PARITY_MODE_FAIL" not in logs+instr
    assert "CP_GROUP_MUTATION_PARITY_MODE_PASS mode="+mode in instr and "INSTRUMENTATION_CODE: -1" in instr
    rows=re.findall(r"CP_MUTATION_PARITY_STAGE mode="+mode+r" stage=([a-z-]+) groups=(\[[^\]]+\]) bindings=(\[[^\]]+\]) renamed=(true|false) otherData=([0-9a-f]{64}) file=([0-9a-f]{64}) length=4096 path=([0-9a-f]{64}) mtime=([0-9]+)",logs)
    assert [r[:4] for r in rows]==expected,"stage/order/identity mismatch "+mode
    assert len({r[4:] for r in rows})==1 and int(rows[0][-1])>0,"other data/file/path/mtime drift"
    assert rows[0][5]=="12f51875c1545afac5b3bd4b3fd5131a9ed9f50ff248b84b01986d0934716f68"
    assert "CP_MUTATION_PARITY_CLEANUP_PASS mode="+mode+" groups=0 items=0 transfers=0 file=removed" in logs
    routes=re.findall(r"CP_MEMBER_PARITY_ROUTE_PASS mode="+mode+r" label=(mutation-[a-z-]+) nativeId=([0-9]+) members=(\[[^\]]+\])",logs)
    assert routes==[("mutation-target-members","810001","[1, 2]"),("mutation-renamed-members","810001","[1, 2]"),("mutation-survivor-members","810002","[3]")],"actual route identities"
    if mode=="compose":
        closes=re.findall(r"CP_MUTATION_PARITY_CLOSE_PASS session=([a-f0-9]+) observedMs=([0-9]+)",logs)
        assert len(closes)==1 and int(closes[0][1])>=11500
        session=closes[0][0]
        begin=re.findall(r"CP_OWNER_GROUP_MUTATION_BEGIN session="+session+r" serial=([0-9]+) step=([A-Z]+)",logs)
        outcomes=re.findall(r"CP_OWNER_GROUP_MUTATION_RESULT session="+session+r" serial=([0-9]+) step=([A-Z]+) status=([A-Z_]+)",logs)
        assert [s for _,s in begin]==["PREPARE","CANCEL","PREPARE","CONFIRM","PREPARE","CANCEL","PREPARE","CONFIRM","PREPARE","CONFIRM"]
        assert [(n,s) for n,s,_ in outcomes]==begin and len({n for n,_ in begin})==10
        assert [o for _,_,o in outcomes]==["PREPARED","CANCELED","PREPARED","COMMITTED","PREPARED","CANCELED","PREPARED","COMMITTED","PREPARED","COMMITTED"]
        close=re.search(r"CP_OWNER_GROUP_CLOSED session="+session+r"(?=\s|$)",logs)
        assert close and "session="+session+" serial=" not in logs[close.end():]
    for label in labels:
        f=p/"screens"/("cp-parity-mutation-"+label+".png"); assert f.stat().st_size>1024 and f.read_bytes()[:8]==b"\x89PNG\r\n\x1a\n"
    videos=sorted((p/"video").glob("*.mp4"));assert videos
    video_seconds=0
    for video in videos:
        j=json.loads(subprocess.check_output(["ffprobe","-v","error","-show_entries","stream=codec_type,codec_name:format=duration","-of","json",str(video)],text=True,timeout=30))
        assert any(s["codec_type"]=="video" and s["codec_name"]=="h264" for s in j["streams"])
        video_seconds+=float(j["format"]["duration"])
    assert video_seconds>5,"actual video evidence"
    result[mode]={"stages":[list(r[:-1]) for r in rows],"identity":ident,"video_seconds":video_seconds}
assert result["legacy"]["stages"]==result["compose"]["stages"] and result["legacy"]["identity"]==result["compose"]["identity"],"exact cross-emulator mismatch"
out={"scope":"isolated synthetic group mutation parity; visual review required","source_commit":c["source_commit"],"apk_sha256":c["apk_sha256"],"stages":result["legacy"]["stages"],"video_seconds":{m:result[m]["video_seconds"] for m in result}}
Path("mutation-parity-result.json").write_text(json.dumps(out,indent=2)+"\n")
print("CP_GROUP_MUTATION_PARITY_PASS independentEmulators=2 stages=9 identicalData=true identicalFile=true selectedId=true exactClose=true cleanup=true")
