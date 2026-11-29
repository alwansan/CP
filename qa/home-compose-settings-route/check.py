#!/usr/bin/env python3
"""Independent witness for actual read-only settings route, not settings migration."""
from pathlib import Path
import re,struct
root=Path("evidence")
log=(root/"logs/logcat.txt").read_text(errors="replace")
inst=(root/"instrumentation.txt").read_text(errors="replace")
def req(ok,msg):
    print(msg,bool(ok))
    if not ok: raise AssertionError(msg)
marker="CP_HOME_SETTINGS_ROUTE_PASS legacy=verified compose=verified values=equal taps=8 backs=4 requests=2 rollback=verified"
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
settled="CP_HOME_NESTED_STARTUP_UPDATE_SETTLED deferred=true originalHomeFocused=true"
req(log.count(later)==log.count(sheet)==log.count(settled)==log.count("CP_HOME_AVATAR_UPDATE_DEFERRED")==1,"exact guarded startup Later only")
def offsets(pattern):
    return [m.start() for m in re.finditer(pattern,log)]
dock=offsets(r"CP_HOME_DOCK_ROUTE_TAP key=")
compose=offsets(r"CP_HOME_HOST_PHYSICAL_TAP key=")
rows=offsets(r"CP_HOME_SETTINGS_ROW_TAP mode=")
backs=offsets(r"CP_HOME_SETTINGS_BACK mode=")
fs=offsets(r"CP_HOME_SETTINGS_FRAME mode=")
exits=offsets(r"CP_HOME_SETTINGS_EXIT mode=")
req(log.index(sheet)<log.index(later)<log.index(settled)<dock[0]<rows[0]<fs[0]<rows[1]<fs[1]<backs[0]<fs[2]<backs[1]<exits[0]<dock[1]<log.index("CP_HOME_HOST_MOUNTED")<compose[0]<rows[2]<fs[3]<rows[3]<fs[4]<backs[2]<fs[5]<backs[3]<exits[1]<compose[1]<log.index(close)<log.index(marker)<log.index("CP_HOME_SETTINGS_CLEANUP_COMPLETE"),"exact ordered physical input and graph/rollback evidence")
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
