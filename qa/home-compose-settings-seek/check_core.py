#!/usr/bin/env python3
"""Independent base route witness with new seek pass marker; additional seek witnesses checked separately."""
from pathlib import Path
import re,struct
root=Path("evidence")
log=(root/"logs/logcat.txt").read_text(errors="replace")
inst=(root/"instrumentation.txt").read_text(errors="replace")
def req(ok,msg):
    print(msg,bool(ok))
    if not ok: raise AssertionError(msg)
marker="CP_HOME_SETTINGS_SEEK_PASS legacy=verified compose=verified values=restored taps=18 backs=6 requests=2 rollback=verified"
req(log.count(marker)==1 and inst.count(marker)==1 and "INSTRUMENTATION_CODE: -1" in inst,"exact settings runtime success")
for fail in ("CP_HOME_SETTINGS_ROUTE_FAIL","CP_HOME_SETTINGS_CLEANUP_FAIL","CP_HOME_HOST_ROLLBACK","CP_NATIVE_GATE_LAUNCHER_ANR_RECOVERED","INSTRUMENTATION_FAILED","Process crashed"):
    req(fail not in log+inst,"absent "+fail)
frames=re.findall(r"CP_HOME_SETTINGS_FRAME mode=(\w+) phase=([\w-]+) activity=(\d+) host=(\d+) controller=(\d+) leaf=(\d+) dest=(\d+) depth=(\d+) values=([a-f0-9]{64}) stableFrames=2",log)
req([(f[0],f[1],f[6],f[7]) for f in frames]==[(m,p,d,n) for m in ("legacy","compose") for p,d,n in (("list","6101","1"),("general","6103","2"),("list-return","6101","1"))],"actual original settings graph 6101->6103->6101 each")
for m in ("legacy","compose"):
    a,b,c=[f for f in frames if f[0]==m]
    req(a[2:5]==b[2:5]==c[2:5] and a[5]!=b[5] and b[5]!=c[5] and a[8]==c[8],"same graph and measured list values "+m)
req(frames[0][2]!=frames[3][2] and frames[0][4]!=frames[3][4] and [f[8] for f in frames[:3]]==[f[8] for f in frames[3:]],"distinct SettingsActivity/controller and equal measured values")
req(log.count("CP_HOME_SETTINGS_VALUES_EQUAL list="+frames[0][8]+" general="+frames[1][8]+" separateActivities=true")==1,"actual read-only values witness")
profile=re.findall(r"CP_HOME_NESTED_FRAME mode=(\w+) phase=(settings-entry|settings-return) home=(\d+) root=(\d+) controller=(\d+) leaf=(\d+) destination=4101 depth=1 stableFrames=2",log)
req([(f[0],f[1]) for f in profile]==[(m,p) for m in ("legacy","compose") for p in ("settings-entry","settings-return")] and len({f[2:5] for f in profile})==1,"same Home and actual original profile graph")
req(re.findall(r"CP_HOME_SETTINGS_EXIT mode=(\w+) home=(\d+) sameRoot=true sameController=true destroyed=(\d+)",log)==[("legacy",profile[0][2],"1"),("compose",profile[0][2],"2")],"actual two settings exits")
req(re.findall(r"CP_HOME_DOCK_ROUTE_TAP key=(\w+) x=\d+ y=\d+ once=true",log)==["account","home"],"two legacy dock physical taps")
req(re.findall(r"CP_HOME_HOST_PHYSICAL_TAP key=(\w+) once=true",log)==["account","home"],"two Compose dock physical taps")
req(re.findall(r"CP_HOME_SETTINGS_ROW_TAP mode=(\w+) target=(\w+) bounds=Rect\(\d+, \d+ - \d+, \d+\) once=true",log)==[(m,t) for m in ("legacy","compose") for t in ("settings","general")],"four original row taps")
req(re.findall(r"CP_HOME_SETTINGS_BACK mode=(\w+) phase=(\w+) once=true",log)==[(m,t) for m in ("legacy","compose") for t in ("general","list")],"four actual system Back inputs")
for k in ("REQUEST","ACK"):
    req(re.findall(r"CP_HOME_HOST_"+k+r" key=(\w+) requests=(\d+)",log)==[("account","1"),("home","2")],"exact two original "+k)
req(re.findall(r"CP_HOME_DOCK_ROUTE_FRAME stage=(\S+) selected=(\w+)",log)==[("settings-legacy-home","home"),("settings-legacy-account","account"),("settings-legacy-return","account"),("settings-legacy-home-return","home"),("settings-restored","home")],"original selected frames")
req(re.findall(r"CP_HOME_HOST_FRAME stage=(\S+) selected=(\w+) requests=(\d+)",log)==[("settings-mounted","home","0"),("settings-compose-account","account","1"),("settings-compose-return","account","1"),("settings-compose-home-return","home","2")],"mounted selected frames")
req(log.count("CP_HOME_HOST_MOUNTED legacy=hidden owner=original motion=true")==1,"one explicit motion-enabled mount")
close="CP_HOME_HOST_CLOSE_STATE parentNull=true attached=false childIndex=-1 transitionRestored=true compositionDisposed=true ownerDestroyed=true scopeCancelled=true"
req(log.count(close)==1 and re.findall(r"CP_HOME_HOST_UNMOUNTED legacy=restored requests=(\d+)",log)==["2"],"atomic double-close")
later="CP_LEGACY_SURFACE_UPDATE_LATER clicked=true optout_untouched=true"
sheet="CP_LEGACY_SURFACE_UPDATE_SHEET exact_labels=4"
settled_matches=list(re.finditer(r"CP_HOME_SETTINGS_STARTUP_SETTLED home=(\d+) deferred=(true|false) pending=false running=false optout=false stableFrames=3",log))
req(len(settled_matches)==1,"exact read-only original startup settled marker")
settled=settled_matches[0]
home=profile[0][2]
req(settled.group(1)==home,"same actual Home startup and profile")
samples=list(re.finditer(r"CP_HOME_SETTINGS_STARTUP_SAMPLE home=(\d+) pending=(true|false) running=(true|false) started=(\d+) optout=(true|false) focused=(true|false) visibleDownloads=(true|false) sheet=(true|false) ready=(true|false)",log))
req(len(samples)>=3 and all(s.group(1)==home and s.group(5)=="false" and s.start()<settled.start() for s in samples),"actual raw startup observations same Home, optout false, before settled")
for s in samples:
    _,pending,running,started,optout,focused,visible,sheet_visible,ready=s.groups()
    req((ready=="true")==(pending=="false" and running=="false" and int(started)>0 and focused=="true" and visible=="true" and sheet_visible=="false"),"independent startup sample reclassification")
req(all(s.group(9)=="true" for s in samples[-3:]),"three consecutive actual settled Home samples")
deferred=settled.group(2)=="true"
count=int(deferred)
req(log.count(later)==log.count(sheet)==log.count("CP_HOME_AVATAR_UPDATE_DEFERRED")==count,"zero or one exact original guarded startup Later only")
prompts=list(re.finditer(r"CP_HOME_SETTINGS_STARTUP_PROMPT home=(\d+) pending=false running=true optout=false",log))
if deferred:
    req(bool(prompts) and all(p.group(1)==home and p.start()<log.index(sheet) for p in prompts),"actual original active prompt observed before guarded action")
    req(log.index(sheet)<log.index(later)<log.index("CP_HOME_AVATAR_UPDATE_DEFERRED phase=life-initial-legacy")<settled.start(),"single guarded Later before settled")
else:
    req(not prompts and all(s.group(8)=="false" for s in samples),"no observed sheet or action on no-prompt branch")
final="CP_HOME_SETTINGS_STARTUP_FINAL home="+home+" pending=false running=false optout=false"
req(log.count(final)==1 and log.index(close)<log.index(final)<log.index(marker),"original startup still settled and optout false after rollback")
def offsets(pattern):
    return [m.start() for m in re.finditer(pattern,log)]
dock=offsets(r"CP_HOME_DOCK_ROUTE_TAP key=")
compose=offsets(r"CP_HOME_HOST_PHYSICAL_TAP key=")
rows=offsets(r"CP_HOME_SETTINGS_ROW_TAP mode=")
backs=offsets(r"CP_HOME_SETTINGS_BACK mode=")
fs=offsets(r"CP_HOME_SETTINGS_FRAME mode=")
exits=offsets(r"CP_HOME_SETTINGS_EXIT mode=")
req(settled.start()<dock[0]<rows[0]<fs[0]<rows[1]<fs[1]<backs[0]<fs[2]<backs[1]<exits[0]<dock[1]<log.index("CP_HOME_HOST_MOUNTED")<compose[0]<rows[2]<fs[3]<rows[3]<fs[4]<backs[2]<fs[5]<backs[3]<exits[1]<compose[1]<log.index(close)<log.index(marker)<log.index("CP_HOME_SETTINGS_CLEANUP_COMPLETE"),"exact ordered physical input and graph/rollback evidence")
req(log.count("CP_HOME_SETTINGS_CLEANUP_COMPLETE beforeFinish=true")==1,"cleanup before finish")
labels=["legacy-profile","legacy-list","legacy-general","legacy-list-return","legacy-account-return","legacy-home-return","mounted","compose-profile","compose-list","compose-general","compose-list-return","compose-account-return","compose-home-return","rollback"]
req(re.findall(r"CP_HOME_SETTINGS_CAPTURE_CLEAR label=(\S+)",log)==labels,"fourteen clear actual captures")
for label in labels:
    p=root/"screens"/("cp-home-settings-"+label+".png")
    req(p.is_file(),"capture "+label)
    h=p.read_bytes()[:24]
    req(len(h)==24 and h[:8]==b"\x89PNG\r\n\x1a\n" and h[12:16]==b"IHDR" and all(n>0 for n in struct.unpack(">II",h[16:24])),"valid PNG "+label)
req(not (root/"logs/crash.txt").read_text(errors="replace").strip(),"empty crash buffer")
req("<no ANR has occurred since boot>" in (root/"logs/last-anr.txt").read_text(errors="replace") and not re.search(r"ANR in\s+com\.cinemana\.pro",log),"no app or system ANR")
print("CP_HOME_SETTINGS_ROUTE_WITNESS_PASS")
