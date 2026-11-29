#!/usr/bin/env python3
from pathlib import Path
import re,struct
root=Path("evidence")
log=(root/"logs/logcat.txt").read_text(errors="replace")
inst=(root/"instrumentation.txt").read_text(errors="replace")
def req(ok,msg):
    print(msg,bool(ok))
    if not ok: raise AssertionError(msg)
marker="CP_HOME_SEARCH_FILTER_PASS originalDialog=verified sameGraph=true values=equal taps=6 backs=2 requests=2 rollback=verified"
req(log.count(marker)==inst.count(marker)==1 and "INSTRUMENTATION_CODE: -1" in inst,"actual runtime pass")
for fail in ("CP_HOME_SEARCH_FILTER_FAIL","CP_HOME_SEARCH_CLEANUP_FAIL","CP_NATIVE_GATE_LAUNCHER_ANR_RECOVERED","INSTRUMENTATION_FAILED","Process crashed"):
    req(fail not in log+inst,"absent "+fail)
frames=list(re.finditer(r"CP_HOME_SEARCH_FRAME mode=(\w+) phase=(\w+) home=(\d+) root=(\d+) controller=(\d+) leaf=(\d+) vm=(\d+) dialog=(\d+) dest=(\d+) depth=(\d+) state=([a-f0-9]{64}) controls=([a-f0-9]{64}|-) visibleMask=(\d+) stableFrames=2",log))
req([(f.group(1),f.group(2),f.group(9),f.group(10)) for f in frames]==[(m,p,d,n) for m in ("legacy","compose") for p,d,n in (("before","3101","1"),("filter","3102","2"),("after","3101","1"))],"actual original graph 3101 -> 3102 -> 3101 each")
req(len({f.group(3,4,5,7,11) for f in frames})==1,"same Home/root/controller/model/state in all observed frames")
for i in (0,3):
    a,b,c=frames[i:i+3]
    req(a.group(6)==b.group(6)==c.group(6) and a.group(8)==c.group(8)=="0" and b.group(8)!="0" and int(b.group(13))&1,"same original search leaf and actual distinct dialog "+a.group(1))
req(frames[1].group(8)!=frames[4].group(8) and frames[1].group(12,13)==frames[4].group(12,13),"distinct original dialogs and equal observed control values/visibility")
home=frames[0].group(3)
req(log.count("CP_HOME_SEARCH_EQUAL state="+frames[0].group(11)+" controls="+frames[1].group(12)+" visibleMask="+frames[1].group(13)+" distinctDialogs=true")==1,"equal state witness")
req(re.findall(r"CP_HOME_SEARCH_RETURN mode=(\w+) sameGraph=true sameModel=true originalDialogDismissed=true stateStable=true",log)==["legacy","compose"],"both actual Back returns")
settled=list(re.finditer(r"CP_HOME_SETTINGS_STARTUP_SETTLED home=(\d+) deferred=(true|false) pending=false running=false optout=false stableFrames=3",log))
req(len(settled)==1 and settled[0].group(1)==home,"actual startup settled on same Home")
samples=list(re.finditer(r"CP_HOME_SETTINGS_STARTUP_SAMPLE home=(\d+) pending=(true|false) running=(true|false) started=(\d+) optout=(true|false) focused=(true|false) visibleDownloads=(true|false) sheet=(true|false) ready=(true|false)",log))
req(len(samples)>=3 and all(s.group(1)==home and s.group(5)=="false" and s.start()<settled[0].start() for s in samples),"actual startup raw observations")
for s in samples:
    _,p,r,n,o,f,v,sh,ready=s.groups()
    req((ready=="true")==(p=="false" and r=="false" and int(n)>0 and f=="true" and v=="true" and sh=="false"),"reclassify startup sample")
req(all(s.group(9)=="true" for s in samples[-3:]),"three ready samples")
later="CP_LEGACY_SURFACE_UPDATE_LATER clicked=true optout_untouched=true"
sheet="CP_LEGACY_SURFACE_UPDATE_SHEET exact_labels=4"
count=int(settled[0].group(2)=="true")
req(log.count(later)==log.count(sheet)==log.count("CP_HOME_AVATAR_UPDATE_DEFERRED")==count,"zero or one guarded startup action")
if count:req(log.index(sheet)<log.index(later)<settled[0].start(),"original Later before input")
dock=list(re.finditer(r"CP_HOME_DOCK_ROUTE_TAP key=(\w+) x=\d+ y=\d+ once=true",log))
cp=list(re.finditer(r"CP_HOME_HOST_PHYSICAL_TAP key=(\w+) once=true",log))
rows=list(re.finditer(r"CP_HOME_SEARCH_TAP mode=(\w+) target=originalFilter bounds=Rect\(\d+, \d+ - \d+, \d+\) once=true",log))
backs=list(re.finditer(r"CP_HOME_SEARCH_BACK mode=(\w+) once=true",log))
req([x.group(1) for x in dock]==[ "search","home"] and [x.group(1) for x in cp]==["search","home"],"four actual dock taps")
req([x.group(1) for x in rows]==[ "legacy","compose"] and [x.group(1) for x in backs]==["legacy","compose"],"two actual filter taps and two Back")
for k in ("REQUEST","ACK"):
    req(re.findall(r"CP_HOME_HOST_"+k+r" key=(\w+) requests=(\d+)",log)==[("search","1"),("home","2")],"exact two original "+k)
req(re.findall(r"CP_HOME_DOCK_ROUTE_FRAME stage=(\S+) selected=(\w+)",log)==[("search-legacy-home","home"),("search-legacy-entry","search"),("search-legacy-return","search"),("search-legacy-home-return","home"),("search-restored","home")],"actual original dock frames")
req(re.findall(r"CP_HOME_HOST_FRAME stage=(\S+) selected=(\w+) requests=(\d+)",log)==[("search-mounted","home","0"),("search-compose-entry","search","1"),("search-compose-return","search","1"),("search-compose-home-return","home","2")],"actual mounted semantics frames")
close="CP_HOME_HOST_CLOSE_STATE parentNull=true attached=false childIndex=-1 transitionRestored=true compositionDisposed=true ownerDestroyed=true scopeCancelled=true"
req(log.count(close)==1 and re.findall(r"CP_HOME_HOST_UNMOUNTED legacy=restored requests=(\d+)",log)==["2"],"atomic rollback")
req(settled[0].start()<dock[0].start()<frames[0].start()<rows[0].start()<frames[1].start()<backs[0].start()<frames[2].start()<dock[1].start()<log.index("CP_HOME_HOST_MOUNTED")<cp[0].start()<frames[3].start()<rows[1].start()<frames[4].start()<backs[1].start()<frames[5].start()<cp[1].start()<log.index(close)<log.index("CP_HOME_SEARCH_FINAL home="+home+" pending=false running=false optout=false")<log.index(marker)<log.index("CP_HOME_SEARCH_CLEANUP_COMPLETE beforeFinish=true"),"ordered actual inputs/dialog/rollback/final")
labels=["legacy-before","legacy-filter","legacy-after","compose-before","compose-filter","compose-after","rollback"]
req(re.findall(r"CP_HOME_SEARCH_CAPTURE label=(\S+)",log)==labels,"seven focused actual captures")
for label in labels:
    p=root/"screens"/("cp-home-search-"+label+".png")
    h=p.read_bytes()[:24]
    req(len(h)==24 and h[:8]==b"\x89PNG\r\n\x1a\n" and h[12:16]==b"IHDR" and all(n>0 for n in struct.unpack(">II",h[16:24])),"valid PNG "+label)
req(not (root/"logs/crash.txt").read_text(errors="replace").strip(),"empty crash buffer")
req("<no ANR has occurred since boot>" in (root/"logs/last-anr.txt").read_text(errors="replace") and not re.search(r"ANR in\s+com\.cinemana\.pro",log),"no app or system ANR")
print("CP_HOME_SEARCH_FILTER_WITNESS_PASS")
