#!/usr/bin/env python3
"""Independent strict witness for the lifecycle-only gate."""
from pathlib import Path
import re, struct
root=Path("evidence")
log=(root/"logs/logcat.txt").read_text(errors="replace")
inst=(root/"instrumentation.txt").read_text(errors="replace")
expected="CP_HOME_LIFECYCLE_PASS background=stopped resume=sameInstance recreate=newInstance remount=explicit originalRestored=true taps=3 motion=enabled avatar=guest-source"
def req(ok, msg):
    print(msg, bool(ok))
    if not ok: raise AssertionError(msg)
req(expected in inst and expected in log and "INSTRUMENTATION_CODE: -1" in inst, "actual lifecycle success in both streams")
for marker in ("CP_HOME_LIFECYCLE_FAIL","CP_HOME_LIFECYCLE_CLEANUP_FAIL","CP_HOME_HOST_ROLLBACK","INSTRUMENTATION_FAILED"):
    req(marker not in log+inst, "absent "+marker)
req(re.findall(r"CP_HOME_HOST_MOUNTED legacy=hidden owner=original motion=(\w+)",log)==["true","true"], "exact two motion-enabled mounts")
req(re.findall(r"CP_HOME_HOST_UNMOUNTED legacy=restored requests=(\d+)",log)==["2","1"], "exact two unmounts including automatic destruction")
for marker,pat,expected_values in (
    ("physical taps",r"CP_HOME_HOST_PHYSICAL_TAP key=(\w+) once=true",["search","home","account"]),
    ("requests",r"CP_HOME_HOST_REQUEST key=(\w+) requests=(\d+)",[("search","1"),("home","2"),("account","1")]),
    ("acknowledgements",r"CP_HOME_HOST_ACK key=(\w+) requests=(\d+)",[("search","1"),("home","2"),("account","1")]),
    ("frames",r"CP_HOME_HOST_FRAME stage=([^ ]+) selected=(\w+) requests=(\d+)",[("life-mounted","home","0"),("life-search","search","1"),("life-resumed","search","1"),("life-before-recreate","home","2"),("life-remounted","home","0"),("life-account","account","1")])
):
    req(re.findall(pat,log)==expected_values,marker)
for marker in ("CP_HOME_LIFECYCLE_BACKGROUND_PASS paused=true stopped=true sameMount=true requests=1","CP_HOME_LIFECYCLE_RESUME_PASS sameInstance=true sameMount=true selection=search requests=1","CP_HOME_LIFECYCLE_RECREATE_PASS destroyed=true saved=true newInstance=true sameTask=true oldRestored=true newLegacyOnly=true"):
    req(log.count(marker)==1,marker)
for label in ("mounted","search","background","resumed","before-recreate","recreated-legacy","remounted","account","closed"):
    p=root/"screens"/("cp-home-life-"+label+".png")
    req(p.is_file(),"capture "+label)
    with p.open("rb") as f: h=f.read(24)
    req(len(h)==24 and h[:8]==b"\x89PNG\r\n\x1a\n" and h[12:16]==b"IHDR" and all(n>0 for n in struct.unpack(">II",h[16:24])),"valid PNG "+label)
crash=(root/"logs/crash.txt").read_text(errors="replace")
anr=(root/"logs/last-anr.txt").read_text(errors="replace")
req(not crash.strip(),"empty crash buffer")
req(not re.search(r"(ANR in|Process:)\s*com\.cinemana\.pro(?:[:\s,]|$)",log+"\n"+crash+"\n"+anr),"no app ANR")
print("CP_HOME_LIFECYCLE_WITNESS_PASS")
