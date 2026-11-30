#!/usr/bin/env python3
"""Independent witness for actual read-only settings route, not settings migration."""
from pathlib import Path
import re,struct,sys
STUDIO=r"CP_HOME_APPEARANCE_STUDIO mode=(legacy|compose) activity=(\d+) settings=(\d+) body=(\d+) selected=([012]) presets=3 headerBack=true customPreview=absent values=([a-f0-9]{64}) stableFrames=2"
PREF=r"CP_HOME_APPEARANCE_PREFS phase=(\S+) digest=([a-f0-9]{64}) mode=([012]) keys=(\d+) changes=0"
OFFLINE=r"CP_HOME_APPEARANCE_OFFLINE phase=(\S+) component=(home|settings|studio) activity=(\d+) airplane=1 wifi=disabled active=false internet=0 unknown=0"
if sys.argv[1:]==["selftest"]:
    good="CP_HOME_APPEARANCE_STUDIO mode=legacy activity=123 settings=456 body=789 selected=1 presets=3 headerBack=true customPreview=absent values="+"a"*64+" stableFrames=2"
    assert re.fullmatch(STUDIO,good).groups()==("legacy","123","456","789","1","a"*64)
    for a,b in [("presets=3","presets=2"),("selected=1","selected=3"),("headerBack=true","headerBack=false"),("customPreview=absent","customPreview=present")]:
        assert not re.fullmatch(STUDIO,good.replace(a,b))
    pref="CP_HOME_APPEARANCE_PREFS phase=baseline digest="+"a"*64+" mode=1 keys=0 changes=0"
    assert re.fullmatch(PREF,pref)
    assert not re.fullmatch(PREF,pref.replace("changes=0","changes=1"))
    offline="CP_HOME_APPEARANCE_OFFLINE phase=capture-legacy-appearance component=studio activity=123 airplane=1 wifi=disabled active=false internet=0 unknown=0"
    assert re.fullmatch(OFFLINE,offline).groups()==("capture-legacy-appearance","studio","123")
    for a,b in [("active=false","active=true"),("internet=0","internet=1"),("wifi=disabled","wifi=enabled"),("unknown=0","unknown=1")]:
        assert not re.fullmatch(OFFLINE,offline.replace(a,b))
    print("CP_HOME_APPEARANCE_PARSER_SELFTEST_PASS")
    sys.exit(0)
root=Path("evidence")
log=(root/"logs/logcat.txt").read_text(errors="replace")
inst=(root/"instrumentation.txt").read_text(errors="replace")
def req(ok,msg):
    print(msg,bool(ok))
    if not ok: raise AssertionError(msg)
marker="CP_HOME_APPEARANCE_ROUTE_PASS legacy=verified compose=verified presets=3 prefs=unchanged taps=8 backs=4 requests=2 rollback=verified"
req(log.count(marker)==1 and inst.count(marker)==1 and "INSTRUMENTATION_CODE: -1" in inst,"exact settings runtime success")
for fail in ("CP_HOME_APPEARANCE_ROUTE_FAIL","CP_HOME_APPEARANCE_CLEANUP_FAIL","CP_HOME_HOST_ROLLBACK","CP_NATIVE_GATE_LAUNCHER_ANR_RECOVERED","INSTRUMENTATION_FAILED","Process crashed"):
    req(fail not in log+inst,"absent "+fail)
frames=re.findall(r"CP_HOME_APPEARANCE_FRAME mode=(\w+) phase=([\w-]+) activity=(\d+) host=(\d+) controller=(\d+) leaf=(\d+) dest=(\d+) depth=(\d+) values=([a-f0-9]{64}) stableFrames=2",log)
req([(f[0],f[1],f[6],f[7]) for f in frames]==[(m,p,"6101","1") for m in ("legacy","compose") for p in ("list","list-return")],"actual original list graph retained in each visit")
for m in ("legacy","compose"):
    a,b=[f for f in frames if f[0]==m]
    req(a[2:]==b[2:],"same exact Settings graph/leaf and measured list values "+m)
req(frames[0][2]!=frames[2][2] and frames[0][4]!=frames[2][4] and len({f[8] for f in frames})==1,"distinct SettingsActivity/controller and equal list values")
studios=re.findall(STUDIO,log)
req(len(studios)==2 and [x[0] for x in studios]==["legacy","compose"] and studios[0][1]!=studios[1][1] and studios[0][3]!=studios[1][3],"two distinct actual ThemeStudio instances and bodies")
req([s[2] for s in studios]==[frames[0][2],frames[2][2]] and len({s[1] for s in studios}|{frames[0][2],frames[2][2]})==4 and studios[0][4:]==studios[1][4:],"separate Settings/Studio instances and equal actual preset values")
req(re.findall(r"CP_HOME_APPEARANCE_STUDIO_CAPTURE mode=(legacy|compose) activity=(\d+) body=(\d+) values=([a-f0-9]{64})",log)==[(s[0],s[1],s[3],s[5]) for s in studios],"exact actual studio capture identity and values")
req(log.count("CP_HOME_APPEARANCE_VALUES_EQUAL list="+frames[0][8]+" studio="+studios[0][5]+" selected="+studios[0][4]+" separateActivities=true")==1,"actual read-only preset/list witness")
profile=re.findall(r"CP_HOME_NESTED_FRAME mode=(\w+) phase=(settings-entry|settings-return) home=(\d+) root=(\d+) controller=(\d+) leaf=(\d+) destination=4101 depth=1 stableFrames=2",log)
req([(f[0],f[1]) for f in profile]==[(m,p) for m in ("legacy","compose") for p in ("settings-entry","settings-return")] and len({f[2:5] for f in profile})==1,"same Home and actual original profile graph")
req(re.findall(r"CP_HOME_APPEARANCE_EXIT mode=(\w+) home=(\d+) sameRoot=true sameController=true destroyed=(\d+) studioDestroyed=(\d+)",log)==[("legacy",profile[0][2],"1","1"),("compose",profile[0][2],"2","2")],"actual two settings exits")
req(re.findall(r"CP_HOME_DOCK_ROUTE_TAP key=(\w+) x=\d+ y=\d+ once=true",log)==["account","home"],"two legacy dock physical taps")
req(re.findall(r"CP_HOME_HOST_PHYSICAL_TAP key=(\w+) once=true",log)==["account","home"],"two Compose dock physical taps")
req(re.findall(r"CP_HOME_APPEARANCE_ROW_TAP mode=(\w+) target=(\w+) bounds=Rect\(\d+, \d+ - \d+, \d+\) once=true",log)==[(m,t) for m in ("legacy","compose") for t in ("settings","appearance")],"four original row taps")
req(re.findall(r"CP_HOME_APPEARANCE_BACK mode=(\w+) phase=(\w+) once=true",log)==[(m,t) for m in ("legacy","compose") for t in ("appearance","list")],"four actual system Back inputs")
for k in ("REQUEST","ACK"):
    req(re.findall(r"CP_HOME_HOST_"+k+r" key=(\w+) requests=(\d+)",log)==[("account","1"),("home","2")],"exact two original "+k)
req(re.findall(r"CP_HOME_DOCK_ROUTE_FRAME stage=(\S+) selected=(\w+)",log)==[("settings-legacy-home","home"),("settings-legacy-account","account"),("settings-legacy-return","account"),("settings-legacy-home-return","home"),("settings-restored","home")],"original selected frames")
req(re.findall(r"CP_HOME_HOST_FRAME stage=(\S+) selected=(\w+) requests=(\d+)",log)==[("settings-mounted","home","0"),("settings-compose-account","account","1"),("settings-compose-return","account","1"),("settings-compose-home-return","home","2")],"mounted selected frames")
req(log.count("CP_HOME_HOST_MOUNTED legacy=hidden owner=original motion=true")==1,"one explicit motion-enabled mount")
close="CP_HOME_HOST_CLOSE_STATE parentNull=true attached=false childIndex=-1 transitionRestored=true compositionDisposed=true ownerDestroyed=true scopeCancelled=true"
req(log.count(close)==1 and re.findall(r"CP_HOME_HOST_UNMOUNTED legacy=restored requests=(\d+)",log)==["2"],"atomic double-close")
later="CP_LEGACY_SURFACE_UPDATE_LATER clicked=true optout_untouched=true"
sheet="CP_LEGACY_SURFACE_UPDATE_SHEET exact_labels=4"
settled_matches=list(re.finditer(r"CP_HOME_APPEARANCE_STARTUP_SETTLED home=(\d+) deferred=(true|false) pending=false running=false optout=false stableFrames=3",log))
req(len(settled_matches)==1,"exact read-only original startup settled marker")
settled=settled_matches[0]
home=profile[0][2]
req(settled.group(1)==home,"same actual Home startup and profile")
samples=list(re.finditer(r"CP_HOME_APPEARANCE_STARTUP_SAMPLE home=(\d+) pending=(true|false) running=(true|false) started=(\d+) optout=(true|false) focused=(true|false) visibleDownloads=(true|false) sheet=(true|false) ready=(true|false)",log))
req(len(samples)>=3 and all(s.group(1)==home and s.group(5)=="false" and s.start()<settled.start() for s in samples),"actual raw startup observations same Home, optout false, before settled")
for s in samples:
    _,pending,running,started,optout,focused,visible,sheet_visible,ready=s.groups()
    req((ready=="true")==(pending=="false" and running=="false" and int(started)>0 and focused=="true" and visible=="true" and sheet_visible=="false"),"independent startup sample reclassification")
req(all(s.group(9)=="true" for s in samples[-3:]),"three consecutive actual settled Home samples")
deferred=settled.group(2)=="true"
count=int(deferred)
req(log.count(later)==log.count(sheet)==log.count("CP_HOME_AVATAR_UPDATE_DEFERRED")==count,"zero or one exact original guarded startup Later only")
prompts=list(re.finditer(r"CP_HOME_APPEARANCE_STARTUP_PROMPT home=(\d+) pending=false running=true optout=false",log))
if deferred:
    req(bool(prompts) and all(p.group(1)==home and p.start()<log.index(sheet) for p in prompts),"actual original active prompt observed before guarded action")
    req(log.index(sheet)<log.index(later)<log.index("CP_HOME_AVATAR_UPDATE_DEFERRED phase=life-initial-legacy")<settled.start(),"single guarded Later before settled")
else:
    req(not prompts and all(s.group(8)=="false" for s in samples),"no observed sheet or action on no-prompt branch")
final="CP_HOME_APPEARANCE_STARTUP_FINAL home="+home+" pending=false running=false optout=false"
req(log.count(final)==1 and log.index(close)<log.index(final)<log.index(marker),"original startup still settled and optout false after rollback")
def offsets(pattern):
    return [m.start() for m in re.finditer(pattern,log)]
dock=offsets(r"CP_HOME_DOCK_ROUTE_TAP key=")
compose=offsets(r"CP_HOME_HOST_PHYSICAL_TAP key=")
rows=offsets(r"CP_HOME_APPEARANCE_ROW_TAP mode=")
backs=offsets(r"CP_HOME_APPEARANCE_BACK mode=")
fs=offsets(r"CP_HOME_APPEARANCE_FRAME mode=")
exits=offsets(r"CP_HOME_APPEARANCE_EXIT mode=")
ss=offsets(STUDIO)
cs=offsets(r"CP_HOME_APPEARANCE_STUDIO_CAPTURE mode=")
req(settled.start()<dock[0]<rows[0]<fs[0]<rows[1]<ss[0]<cs[0]<backs[0]<fs[1]<backs[1]<exits[0]<dock[1]<log.index("CP_HOME_HOST_MOUNTED")<compose[0]<rows[2]<fs[2]<rows[3]<ss[1]<cs[1]<backs[2]<fs[3]<backs[3]<exits[1]<compose[1]<log.index(close)<log.index(marker)<log.index("CP_HOME_APPEARANCE_CLEANUP_COMPLETE"),"exact ordered physical input and actual separate Activity/rollback evidence")
req(log.count("CP_HOME_APPEARANCE_CLEANUP_COMPLETE beforeFinish=true")==1,"cleanup before finish")
labels=["legacy-profile","legacy-list","legacy-appearance","legacy-list-return","legacy-account-return","legacy-home-return","mounted","compose-profile","compose-list","compose-appearance","compose-list-return","compose-account-return","compose-home-return","rollback"]
req(re.findall(r"CP_HOME_APPEARANCE_CAPTURE_CLEAR label=(\S+)",log)==labels,"fourteen clear actual captures")
for label in labels:
    p=root/"screens"/("cp-home-appearance-"+label+".png")
    req(p.is_file(),"capture "+label)
    h=p.read_bytes()[:24]
    req(len(h)==24 and h[:8]==b"\x89PNG\r\n\x1a\n" and h[12:16]==b"IHDR" and all(n>0 for n in struct.unpack(">II",h[16:24])),"valid PNG "+label)
req(not (root/"logs/crash.txt").read_text(errors="replace").strip(),"empty crash buffer")
req("<no ANR has occurred since boot>" in (root/"logs/last-anr.txt").read_text(errors="replace") and not re.search(r"ANR in\s+com\.cinemana\.pro",log),"no app or system ANR")
expected=[]
for m in ("legacy","compose"):
    if m=="compose": expected.append(("capture-mounted","home"))
    expected.extend([("input-"+m+"-dock-account","home"),("capture-"+m+"-profile","home"),("input-"+m+"-settings","home"),("capture-"+m+"-list","settings"),("input-"+m+"-appearance","settings"),("capture-"+m+"-appearance","studio"),("input-"+m+"-back-appearance","studio"),("capture-"+m+"-list-return","settings"),("input-"+m+"-back-list","settings"),("capture-"+m+"-account-return","home"),("input-"+m+"-dock-home","home"),("capture-"+m+"-home-return","home")])
expected.append(("capture-rollback","home"))
observed=re.findall(OFFLINE,log)
req(len(observed)==26 and [(p,c) for p,c,_ in observed]==expected,"26 exact ordered actual app offline observations")
for phase,component,activity in observed:
    idx=0 if "legacy" in phase else 1
    req(activity==(home if component=="home" else studios[idx][1] if component=="studio" else frames[2*idx][2]),"actual offline observation activity "+phase)
prefs=re.findall(PREF,log)
req(log.count("CP_HOME_APPEARANCE_PREFS phase=")==len(prefs)==28,"exact 28 preference samples")
req([p[0] for p in prefs]==["baseline"]+[p for p,c in expected]+["final"],"preference samples bracket every input/capture")
req(len({p[1:] for p in prefs})==1 and prefs[0][2]==studios[0][4],"audited theme snapshot and selected mode unchanged")
req(log.index("CP_HOME_APPEARANCE_PREFS phase=baseline")<dock[0] and log.index(close)<log.index("CP_HOME_APPEARANCE_PREFS phase=final")<log.index(marker),"preference baseline/final order")
for phase,c,activity in observed:
    req(log.index("CP_HOME_APPEARANCE_PREFS phase="+phase+" ")<log.index("CP_HOME_APPEARANCE_OFFLINE phase="+phase+" "),"prefs before offline observation "+phase)
print("CP_HOME_APPEARANCE_ROUTE_WITNESS_PASS")
