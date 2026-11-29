#!/usr/bin/env python3
"""Independent exact nested real NavController/fragment/tap/close witness."""
from pathlib import Path
import re,struct
root=Path("evidence")
log=(root/"logs/logcat.txt").read_text(errors="replace")
inst=(root/"instrumentation.txt").read_text(errors="replace")
def req(ok,msg):
    print(msg,bool(ok))
    if not ok: raise AssertionError(msg)
marker="CP_HOME_NESTED_RESELECT_PASS legacy=popToRoot compose=popToRoot graph=verified requests=3 taps=8 rollback=verified"
req(log.count(marker)==1 and inst.count(marker)==1 and "INSTRUMENTATION_CODE: -1" in inst,"exact actual nested success")
for failure in ("CP_HOME_NESTED_RESELECT_FAIL","CP_HOME_NESTED_CLEANUP_FAIL","CP_HOME_HOST_ROLLBACK","CP_NATIVE_GATE_LAUNCHER_ANR_RECOVERED","INSTRUMENTATION_FAILED","Process crashed"):
    req(failure not in log+inst,"absent "+failure)
req(log.count("CP_HOME_NESTED_CLEANUP_COMPLETE beforeFinish=true")==1,"cleanup before finish")
frames=re.findall(r"CP_HOME_NESTED_FRAME mode=(\w+) phase=(\w+) home=(\d+) root=(\d+) controller=(\d+) leaf=(\d+) destination=(\d+) depth=(\d+) stableFrames=2",log)
req([(f[0],f[1],f[6],f[7]) for f in frames]==[(m,p,d,n) for m in ("legacy","compose") for p,d,n in (("root","4101","1"),("nested","4102","2"),("reset","4101","1"))],"exact actual two graphs with nonzero nested depth then pop")
req(len({f[2] for f in frames})==1,"same original Home across all six observations")
for mode in ("legacy","compose"):
    a,b,c=[f for f in frames if f[0]==mode]
    req(a[2:5]==b[2:5]==c[2:5] and a[5]!=b[5] and b[5]!=c[5],"same root/controller and actual distinct child fragment "+mode)
    req(log.count("CP_HOME_NESTED_POP_PASS mode="+mode+" sameHome=true sameRoot=true sameController=true depth=1,2,1 dest=4101,4102,4101")==1,"actual pop witness "+mode)
req(re.findall(r"CP_HOME_DOCK_ROUTE_TAP key=(\w+) x=\d+ y=\d+ once=true",log)==["account","account","home"],"exact three original physical dock taps")
req(re.findall(r"CP_HOME_HOST_PHYSICAL_TAP key=(\w+) once=true",log)==["account","account","home"],"exact three Compose physical dock taps")
req(re.findall(r"CP_HOME_NESTED_ROW_TAP mode=(\w+) destination=4102 bounds=Rect\(\d+, \d+ - \d+, \d+\) once=true",log)==["legacy","compose"],"exact two actual notification row taps")
for key in ("REQUEST","ACK"):
    req(re.findall(r"CP_HOME_HOST_"+key+r" key=(\w+) requests=(\d+)",log)==[("account","1"),("account","2"),("home","3")],"exact three original "+key+" through Compose")
req(re.findall(r"CP_HOME_HOST_FRAME stage=(\S+) selected=(\w+) requests=(\d+)",log)==[("nested-mounted","home","0"),("nested-compose-profile","account","1"),("nested-compose-notifications","account","1"),("nested-compose-reselected","account","2"),("nested-compose-return","home","3")],"actual selected accessibility and original checked menu frames")
req(re.findall(r"CP_HOME_DOCK_ROUTE_FRAME stage=(\S+) selected=(\w+)",log)==[("nested-legacy-home","home"),("nested-legacy-profile","account"),("nested-legacy-notifications","account"),("nested-legacy-reselected","account"),("nested-legacy-return","home"),("nested-restored","home")],"actual original menu frames")
req(log.count("CP_HOME_HOST_MOUNTED legacy=hidden owner=original motion=true")==1,"explicit motion-enabled mount")
close="CP_HOME_HOST_CLOSE_STATE parentNull=true attached=false childIndex=-1 transitionRestored=true compositionDisposed=true ownerDestroyed=true scopeCancelled=true"
req(log.count(close)==1 and re.findall(r"CP_HOME_HOST_UNMOUNTED legacy=restored requests=(\d+)",log)==["3"],"one actual atomic close, double-close idempotent")
def offsets(pattern):
    return [m.start() for m in re.finditer(pattern,log)]
old=offsets(r"CP_HOME_DOCK_ROUTE_TAP key="); new=offsets(r"CP_HOME_HOST_PHYSICAL_TAP key="); row=offsets(r"CP_HOME_NESTED_ROW_TAP mode="); fs=offsets(r"CP_HOME_NESTED_FRAME mode=")
req(old[0]<fs[0]<row[0]<fs[1]<old[1]<fs[2]<old[2]<log.index("CP_HOME_HOST_MOUNTED")<new[0]<fs[3]<row[1]<fs[4]<new[1]<fs[5]<new[2]<log.index(close)<log.index("CP_HOME_HOST_UNMOUNTED")<log.index(marker)<log.index("CP_HOME_NESTED_CLEANUP_COMPLETE"),"exact ordered original and mounted inputs and nested frame observations")
later="CP_LEGACY_SURFACE_UPDATE_LATER clicked=true optout_untouched=true"
sheet="CP_LEGACY_SURFACE_UPDATE_SHEET exact_labels=4"
settled="CP_HOME_NESTED_STARTUP_UPDATE_SETTLED deferred=true originalHomeFocused=true"
req(log.count(later)==log.count(sheet)==log.count("CP_HOME_AVATAR_UPDATE_DEFERRED")==log.count(settled)==1,"exact one original startup optional Later and settled witness")
req(log.index(sheet)<log.index(later)<log.index("CP_HOME_AVATAR_UPDATE_DEFERRED phase=life-initial-legacy")<log.index(settled)<old[0],"original optional update settled strictly before all input")
req(re.findall(r"CP_HOME_NESTED_CAPTURE_CLEAR label=(\S+)",log)==["legacy-root","legacy-notifications","legacy-reset","legacy-home-return","mounted","compose-root","compose-notifications","compose-reset","rollback"],"nine actual captures bracketed by unobstructed original focus")
for label in ("legacy-root","legacy-notifications","legacy-reset","legacy-home-return","mounted","compose-root","compose-notifications","compose-reset","rollback"):
    p=root/"screens"/("cp-home-nested-"+label+".png")
    req(p.is_file(),"actual capture "+label)
    h=p.read_bytes()[:24]
    req(len(h)==24 and h[:8]==b"\x89PNG\r\n\x1a\n" and h[12:16]==b"IHDR" and all(n>0 for n in struct.unpack(">II",h[16:24])),"valid PNG "+label)
crash=(root/"logs/crash.txt").read_text(errors="replace")
anr=(root/"logs/last-anr.txt").read_text(errors="replace")
req(not crash.strip(),"empty crash buffer")
req("<no ANR has occurred since boot>" in anr and not re.search(r"ANR in\s+com\.cinemana\.pro",log),"no app or preexisting system ANR")
print("CP_HOME_NESTED_RESELECT_WITNESS_PASS")
