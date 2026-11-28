#!/usr/bin/env python3
"""Independent archived log/state witnesses, no fabricated outcomes."""
import re,sys,json,subprocess
from pathlib import Path
p=Path("evidence");mode=sys.argv[1];log=(p/"logs/logcat.txt").read_text()
assert "CP_MUTATION_SAFETY_MODE_FAIL" not in log
assert f"CP_MUTATION_SAFETY_CLEANUP_PASS mode={mode} groups=0 items=0 transfers=0 file=removed" in log
rows=re.findall(r"CP_REAL_OWNER_MUTATION_STATE stage=safety-([a-z]+) groups=(\[[^\]]+\]) bindings=(\[[^\]]+\]) otherData=([0-9a-f]{64}) file=([0-9a-f]{64}) length=4096 mtime=([0-9]+)",log)
assert [r[0] for r in rows]==(["seed","invalid","bound"] if mode=="limits" else ["seed","prepared","settled","review"])
assert all(r[1:3]==("[850001, 850002, 850003]","[850001, 850001, 850002, 0]") for r in rows)
assert len({r[3:] for r in rows})==1 and int(rows[0][-1])>0 and rows[0][4]=="12f51875c1545afac5b3bd4b3fd5131a9ed9f50ff248b84b01986d0934716f68"
if mode=="limits":
    assert re.search(r"CP_MUTATION_SAFETY_LIMITS_PASS members=65 items=67 invalidNames=2 prepares=1 confirms=0 fullData=[0-9a-f]{64} file="+rows[0][4],log)
    assert re.findall(r"CP_OWNER_GROUP_MUTATION_BEGIN session=[a-f0-9]+ serial=[0-9]+ step=([A-Z]+)",log)==["PREPARE"]
    assert re.findall(r"CP_OWNER_GROUP_MUTATION_RESULT session=[a-f0-9]+ serial=[0-9]+ step=([A-Z]+) status=([A-Z_]+)",log)==[("PREPARE","UNSUPPORTED")]
else:
    m=re.search(r"CP_MUTATION_SAFETY_RUNNING mode="+mode+r" generation=(\d+) serial=3 ownerTicket=started",log);assert m
    old=int(m[1]);assert f"CP_MUTATION_SAFETY_RETIRED mode={mode} generation={old} sameTicket=true precommit=true" in log
    r=re.search(r"CP_MUTATION_SAFETY_REPLACEMENT_REJECTED mode="+mode+r" old="+str(old)+r" new=(\d+) read=rejected",log);assert r and int(r[1])>old
    c=re.search(r"CP_MUTATION_SAFETY_INTERRUPTION_PASS mode="+mode+r" oldSession=([a-f0-9]+) newSession=([a-f0-9]+) noReplay=true retainedTicket=true exactCommit=true observedMs=(\d+)",log);assert c and c[1]!=c[2] and int(c[3])>=11500
    assert re.findall(r"CP_OWNER_GROUP_MUTATION_BEGIN session=([a-f0-9]+) serial=([0-9]+) step=([A-Z]+)",log)==[(c[1],"2","PREPARE"),(c[1],"3","CONFIRM")]
    assert re.findall(r"CP_OWNER_GROUP_MUTATION_RESULT session=([a-f0-9]+) serial=([0-9]+) step=([A-Z]+) status=([A-Z_]+)",log)==[(c[1],"2","PREPARE","PREPARED")]
    assert "CP_OWNER_GROUP_CLOSED session="+c[1] in log
seconds=0
for v in (p/"video").glob("*.mp4"):
    d=json.loads(subprocess.check_output(["ffprobe","-v","error","-show_entries","stream=codec_type,codec_name:format=duration","-of","json",str(v)],text=True,timeout=30))
    assert any(s["codec_type"]=="video" and s["codec_name"]=="h264" for s in d["streams"])
    seconds+=float(d["format"]["duration"])
assert seconds>5
print("CP_MUTATION_SAFETY_WITNESS_PASS mode="+mode+" exactStates=true file=stable video=verified")
