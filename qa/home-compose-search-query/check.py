#!/usr/bin/env python3
from pathlib import Path
from collections import Counter
import hashlib,json,re,struct,sys

TEXT="cpqaquery"
PHASES=("before","focus","typed","typed-back","tab1","tab2","tab0","clear","clear-back")
EXPECTED=(("",0,False,False),("",0,True,True),(TEXT,0,True,True),(TEXT,0,False,False),
          (TEXT,1,False,False),(TEXT,2,False,False),(TEXT,0,False,False),("",0,True,True),("",0,False,False))
ACTIONS=(("focus","tap"),("type","text"),("back-typed","back"),("tab1","tap"),("tab2","tap"),("tab0","tap"),("clear","tap"),("back-clear","back"))

def req(ok, label):
    print(label,bool(ok))
    if not ok: raise AssertionError(label)
def digest(s): return hashlib.sha256(s.encode()).hexdigest()
def scalar(v):
    s=str(v)
    return ("java.lang.Integer" if type(v) is int else "java.lang.String")+f":{len(s)}:{s}"
def state(year,text,tab):
    return digest("".join(f"{k}={scalar(v)};" for k,v in zip("mnoptuv",("",0,0,0,"1900",str(year),text)))+
                  f"query={scalar(text)};tabs=3;selected={tab};page={tab};modelTab={tab}")
def val(b): return str(b).lower()
PAT=r" mode=(?P<mode>\w+) phase=(?P<phase>[\w-]+) home=(?P<home>\d+) root=(?P<root>\d+) controller=(?P<controller>\d+) leaf=(?P<leaf>\d+) vm=(?P<vm>\d+) dest=(?P<dest>\d+) depth=(?P<depth>\d+) year=(?P<year>\d+) ui=(?P<ui>[-a-z]+) editor=(?P<editor>[-a-z]+) model=(?P<model>[-a-z]+) state=(?P<state>[a-f0-9]{64}) labels=(?P<labels>[a-f0-9]{64}) ime=(?P<ime>true|false|unknown) focus=(?P<focus>true|false) tabs=(?P<tabs>true|false) pager=(?P<pager>true|false) iconified=(?P<iconified>true|false) selected=(?P<selected>-?\d+) page=(?P<page>-?\d+) modelTab=(?P<modelTab>-?\d+) selectedMask=(?P<mask>\d+) x=(?P<x>(?:NONE|SUCCESS|ERROR|LOADING|EMPTY):(?:absent|present)) y=(?P<y>(?:NONE|SUCCESS|ERROR|LOADING|EMPTY):(?:absent|present))"
def fields(m,*keys):return tuple(m.group(k) for k in keys)
def check(mode,root):
    req(mode in ("legacy","compose"),"known mode")
    cp=mode=="compose"
    req((root/"mode.txt").read_text().strip()==mode and (root/"fresh-install.txt").read_text().strip()=="fresh_app_absent=true","fresh original app")
    ident=json.loads((root/"identity.json").read_text())
    req((ident["source_commit"],ident["artifact_id"],ident["apk_sha256"])==("c88acc8b3a17bdc03c4131c637b58afb4d7967da",15311175135,"ddb61181f6be3735d9c36f7d67aa7a374255679a9fc6defcf73ccc508612ebfe"),"exact signed candidate")
    req((root/"logs/abi.txt").read_text().strip()=="x86_64" and (root/"logs/airplane.txt").read_text().strip()=="1","offline x86_64")
    req("CP_HOME_NESTED_PREFLIGHT_WITNESS_PASS" in (root/"preflight/witness.txt").read_text(),"independent original launcher preflight")
    log=(root/"logs/logcat.txt").read_text(errors="replace");inst=(root/"instrumentation.txt").read_text(errors="replace")
    marker=f"CP_HOME_QUERY_PASS mode={mode} sameGraph=true exactMeasuredStateRestored=true taps=7 backs=2 textInputs=1 requests={2 if cp else 0} rollback={'verified' if cp else 'notMounted'}"
    req(log.count(marker)==inst.count(marker)==1 and "INSTRUMENTATION_CODE: -1" in inst,"actual runtime pass")
    for fail in ("CP_HOME_QUERY_FAIL","CP_HOME_QUERY_CLEANUP_FAIL","CP_NATIVE_GATE_LAUNCHER_ANR_RECOVERED","INSTRUMENTATION_FAILED","Process crashed","CP_HOME_SEARCH_BACK","CP_HOME_SEARCH_TAP"):
        req(fail not in log+inst,"absent "+fail)
    frames=list(re.finditer("CP_HOME_QUERY_FRAME"+PAT,log));captures=list(re.finditer("CP_HOME_QUERY_CAPTURE"+PAT,log));samples=list(re.finditer("CP_HOME_QUERY_SAMPLE"+PAT,log))
    req([f["phase"] for f in frames]==list(PHASES)==[f["phase"] for f in captures],"all nine original query phases and captures")
    identfields=("home","root","controller","leaf","vm","year")
    first=fields(frames[0],*identfields);year=int(first[-1])
    req(1900<=year<=2100 and all(fields(f,*identfields)==first and f["mode"]==mode and f["dest"]=="3101" and f["depth"]=="1" for f in frames+captures+samples),"same actual original graph/model, no filter navigation")
    req(all(s[k]=="-" or TEXT.startswith(s[k]) for s in samples for k in ("ui","editor","model")),"bounded synthetic input only")
    req(len({f["labels"] for f in frames+captures})==1,"same original tab labels")
    actions=list(re.finditer(r"CP_HOME_QUERY_INPUT mode=(\w+) action=([\w-]+) kind=(tap|text|back) once=true(?: bounds=Rect\((-?\d+), (-?\d+) - (-?\d+), (-?\d+)\))?",log))
    req([(a.group(2),a.group(3)) for a in actions]==list(ACTIONS) and all(a.group(1)==mode for a in actions),"exact physical editor/tab/clear/Back inputs, once")
    for a in actions:
        if a.group(3)=="tap":
            rect=a.group(4,5,6,7)
            req(all(x is not None for x in rect) and int(rect[0])>=0 and int(rect[1])>=0 and int(rect[2])>int(rect[0]) and int(rect[3])>int(rect[1]),"actual bounded tap rectangle")
        else:req(a.group(4) is None,"non-tap event")
    for i,(f,c,(text,tab,ime,focus)) in enumerate(zip(frames,captures,EXPECTED)):
        expected=text or "-"
        req(fields(f,"ui","editor","model")== (expected,)*3 and f["state"]==state(year,text,tab),f["phase"]+" independent exact measured state")
        req(fields(f,"selected","page","modelTab","mask")== (str(tab),str(tab),str(tab),str(1<<tab)),f["phase"]+" actual tab/pager/model selection")
        req(fields(f,"ime","tabs","pager","iconified")== (val(ime),val(bool(text)),val(bool(text)),"false") and (not focus or f["focus"]=="true"),f["phase"]+" actual IME and tab/pager visibility")
        if f["phase"].startswith("clear"):
            req(f["x"] in ("NONE:absent","EMPTY:absent") and f["y"] in ("NONE:absent","EMPTY:absent"),"source-observed clear results absent")
        phase_samples=[s for s in samples if s["phase"]==f["phase"]]
        req(len(phase_samples)>=3 and all(s.start()<f.start() for s in phase_samples) and all(s.groupdict()==f.groupdict() for s in phase_samples[-3:]) and c.groupdict()==f.groupdict() and f.start()<c.start(),"three stable actual observations and identical after capture")
        if i:
            req(captures[i-1].start()<actions[i-1].start()<phase_samples[0].start()<f.start(),"ordered real input then state")
    req(len(samples)==sum(1 for s in samples if s["phase"] in PHASES),"only known observation phases")
    req(frames[0]["state"]==frames[-1]["state"],"exact original measured state restored")
    home=first[0]
    settled=list(re.finditer(r"CP_HOME_SETTINGS_STARTUP_SETTLED home=(\d+) deferred=(true|false) pending=false running=false optout=false stableFrames=3",log))
    ss=list(re.finditer(r"CP_HOME_SETTINGS_STARTUP_SAMPLE home=(\d+) pending=(true|false) running=(true|false) started=(\d+) optout=(true|false) focused=(true|false) visibleDownloads=(true|false) sheet=(true|false) ready=(true|false)",log))
    req(len(settled)==1 and settled[0].group(1)==home and len(ss)>=3 and all(s.group(1)==home and s.group(5)=="false" and s.start()<settled[0].start() for s in ss),"actual original startup samples")
    for s in ss:
        _,p,r,n,o,focus,vis,sheet,ready=s.groups()
        req((ready=="true")== (p==r==o=="false" and int(n)>0 and focus==vis=="true" and sheet=="false"),"independent startup classification")
    req(all(s.group(9)=="true" for s in ss[-3:]),"three startup ready samples")
    deferred=int(settled[0].group(2)=="true")
    later="CP_LEGACY_SURFACE_UPDATE_LATER clicked=true optout_untouched=true";sheet="CP_LEGACY_SURFACE_UPDATE_SHEET exact_labels=4"
    req(log.count(later)==log.count(sheet)==log.count("CP_HOME_AVATAR_UPDATE_DEFERRED")==deferred,"zero or one original Later")
    if deferred:req(log.index(sheet)<log.index(later)<settled[0].start(),"original guarded Later before inputs")
    dock=list(re.finditer(r"CP_HOME_DOCK_ROUTE_TAP key=(\w+) x=\d+ y=\d+ once=true",log));mounted=list(re.finditer(r"CP_HOME_HOST_PHYSICAL_TAP key=(\w+) once=true",log))
    req([m.group(1) for m in dock]==([] if cp else ["search","home"]) and [m.group(1) for m in mounted]==(["search","home"] if cp else []),"exact two selected dock taps")
    for key in ("REQUEST","ACK"):
        req(re.findall(r"CP_HOME_HOST_"+key+r" key=(\w+) requests=(\d+)",log)==([("search","1"),("home","2")] if cp else []),"exact original "+key)
    legacy_frames=[("search-compose-home","home"),("search-restored","home")] if cp else [("search-legacy-home","home"),("search-legacy-entry","search"),("search-legacy-return","search"),("search-legacy-home-return","home")]
    req(re.findall(r"CP_HOME_DOCK_ROUTE_FRAME stage=(\S+) selected=(\w+)",log)==legacy_frames,"original dock selected frames")
    host_frames=[("search-mounted","home","0"),("search-compose-entry","search","1"),("search-compose-return","search","1"),("search-compose-home-return","home","2")] if cp else []
    req(re.findall(r"CP_HOME_HOST_FRAME stage=(\S+) selected=(\w+) requests=(\d+)",log)==host_frames,"mounted dock frames")
    close="CP_HOME_HOST_CLOSE_STATE parentNull=true attached=false childIndex=-1 transitionRestored=true compositionDisposed=true ownerDestroyed=true scopeCancelled=true"
    req(log.count(close)==int(cp) and re.findall(r"CP_HOME_HOST_UNMOUNTED legacy=restored requests=(\d+)",log)==(["2"] if cp else []),"exact rollback")
    req(log.count("CP_HOME_HOST_MOUNTED")==int(cp) and log.count("CP_HOME_QUERY_LEGACY_INTACT noMount=true")==int(not cp),"isolated mode")
    taps=mounted if cp else dock
    ret=f"CP_HOME_QUERY_RETURN mode={mode} sameGraph=true exactMeasuredStateRestored=true"
    end=log.index(close if cp else "CP_HOME_QUERY_LEGACY_INTACT noMount=true")
    req(log.count(ret)==1 and settled[0].start()<taps[0].start()<samples[0].start()<frames[0].start()<captures[-1].start()<log.index(ret)<taps[1].start()<end<log.index("CP_HOME_QUERY_FINAL home="+home+" pending=false running=false optout=false")<log.index(marker)<log.index("CP_HOME_QUERY_CLEANUP_COMPLETE beforeFinish=true"),"ordered actual route and cleanup")
    if cp:req(settled[0].start()<log.index("CP_HOME_HOST_MOUNTED")<taps[0].start(),"mount only after startup")
    req(log.count("CP_HOME_QUERY_ROLLBACK_CAPTURE label=rollback")==int(cp),"original restored screenshot")
    labels=[mode+"-"+phase for phase in PHASES]+(["rollback"] if cp else [])
    for label in labels:
        h=(root/"screens"/("cp-home-query-"+label+".png")).read_bytes()[:24]
        req(len(h)==24 and h[:8]==b"\x89PNG\r\n\x1a\n" and h[12:16]==b"IHDR" and all(n>0 for n in struct.unpack(">II",h[16:24])),"valid focused PNG "+label)
    req(not (root/"logs/crash.txt").read_text(errors="replace").strip() and "<no ANR has occurred since boot>" in (root/"logs/last-anr.txt").read_text(errors="replace") and not re.search(r"ANR in\s+com\.cinemana\.pro",log),"no app or system ANR or crash")
    print("CP_HOME_QUERY_MODE_WITNESS_PASS",mode)
    return (ident,(root/"qa-commit.txt").read_text().strip(),year,deferred,
            tuple(fields(f,"phase","ui","editor","model","state","labels","ime","focus","tabs","pager","iconified","selected","page","modelTab","mask") for f in frames),
            tuple(fields(f,"phase","x","y") for f in frames))

if __name__=="__main__":
    mode=sys.argv[1];root=Path(sys.argv[2])
    if mode=="compare":
        a=check("legacy",root/"legacy");b=check("compose",root/"compose")
        for label,l,r in zip(("identity","QA","year","natural startup branch","exact original query/tab/IME frames","observed result wrapper snapshots"),a,b):
            req(l==r,"strict pair "+label)
        req(a==b,"exact pair tuple")
        print("CP_HOME_QUERY_WITNESS_PASS")
    else:check(mode,root)
