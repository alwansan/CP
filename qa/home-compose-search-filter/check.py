#!/usr/bin/env python3
from pathlib import Path
import sys,re,struct,hashlib,json

def req(ok,msg):
    print(msg,bool(ok))
    if not ok: raise AssertionError(msg)

def scalar(v):
    t="java.lang.Integer" if type(v) is int else "java.lang.String"
    s=str(v)
    return f"{t}:{len(s)}:{s}"

def digest(s): return hashlib.sha256(s.encode("utf-8")).hexdigest()

def state(year,n,p):
    vals=("",n,0,p,"1900",str(year),"")
    return digest("".join(f"{k}={scalar(v)};" for k,v in zip("mnoptuv",vals))+
                  f"query={scalar('')};tabs=3;selected=0;page=0;modelTab=0")

def dismiss(year):
    return digest("".join(f"{k}={scalar(v)};" for k,v in zip("mnotu",("",-1,0,"1900",str(year)))))

def check(mode,root):
    req(mode in ("legacy","compose"),"known mode")
    req((root/"mode.txt").read_text().strip()==mode and (root/"fresh-install.txt").read_text().strip()=="fresh_app_absent=true","separate fresh install")
    ident=json.loads((root/"identity.json").read_text())
    req(ident["source_commit"]=="c88acc8b3a17bdc03c4131c637b58afb4d7967da" and ident["artifact_id"]==15311175135 and ident["apk_sha256"]=="ddb61181f6be3735d9c36f7d67aa7a374255679a9fc6defcf73ccc508612ebfe","exact signed candidate")
    req((root/"logs/abi.txt").read_text().strip()=="x86_64" and (root/"logs/airplane.txt").read_text().strip()=="1","offline x86_64")
    req("CP_HOME_NESTED_PREFLIGHT_WITNESS_PASS" in (root/"preflight/witness.txt").read_text(),"independent launcher preflight")
    log=(root/"logs/logcat.txt").read_text(errors="replace")
    inst=(root/"instrumentation.txt").read_text(errors="replace")
    compose=mode=="compose"
    marker=f"CP_HOME_SEARCH_FILTER_PASS mode={mode} originalDialog=verified sameGraph=true exactDismissDelta=true taps=3 backs=1 requests={2 if compose else 0} rollback={'verified' if compose else 'notMounted'}"
    req(log.count(marker)==inst.count(marker)==1 and "INSTRUMENTATION_CODE: -1" in inst,"actual runtime pass")
    for fail in ("CP_HOME_SEARCH_FILTER_FAIL","CP_HOME_SEARCH_CLEANUP_FAIL","CP_NATIVE_GATE_LAUNCHER_ANR_RECOVERED","INSTRUMENTATION_FAILED","Process crashed"):
        req(fail not in log+inst,"absent "+fail)
    frames=list(re.finditer(r"CP_HOME_SEARCH_FRAME mode=(\w+) phase=(\w+) home=(\d+) root=(\d+) controller=(\d+) leaf=(\d+) vm=(\d+) dialog=(\d+) dest=(\d+) depth=(\d+) state=([a-f0-9]{64}) controls=([a-f0-9]{64}|-) visibleMask=(\d+) stableFrames=([23])",log))
    req([(f.group(1),f.group(2),f.group(9),f.group(10)) for f in frames]==[(mode,p,d,n) for p,d,n in (("before","3101","1"),("filter","3102","2"),("after","3101","1"))],"original graph 3101 -> 3102 -> 3101")
    a,b,c=frames
    req([f.group(14) for f in frames]==["2","3","2"],"actual stable frame counts")
    req(len({f.group(3,4,5,6,7) for f in frames})==1 and a.group(8)==c.group(8)=="0" and b.group(8)!="0","same original Home/root/controller/leaf/model and actual dialog")
    req(a.group(12,13)==c.group(12,13)==("-","0") and b.group(12)!="-" and b.group(13)=="3","actual offline dialog control digest/mask")
    typed=list(re.finditer(r"CP_HOME_SEARCH_TYPED mode=(\w+) phase=(\w+) year=(\d+) state=([a-f0-9]{64}) dismiss=([a-f0-9]{64}|-)",log))
    req([(f.group(1),f.group(2)) for f in typed]==[(mode,p) for p in ("before","filter","after")],"all typed state observations")
    year=int(typed[0].group(3))
    req(1900<=year<=2100 and all(int(f.group(3))==year for f in typed),"same bounded actual model year")
    expected=[state(year,0,0),state(year,0,0),state(year,-1,1)]
    req([f.group(11) for f in frames]==[f.group(4) for f in typed]==expected,"independent exact full state hashes: only n 0->-1 and p 0->1")
    req([f.group(5) for f in typed]==["-",dismiss(year),"-"],"independent actual dismiss control value digest")
    input_line=f"CP_HOME_SEARCH_DISMISS_INPUT mode={mode} category=-1 rating=0 textEmpty=true firstYear=1900 lastYear={year} digest={dismiss(year)}"
    ret=f"CP_HOME_SEARCH_RETURN mode={mode} sameGraph=true sameModel=true originalDialogDismissed=true exactDismissDelta=true category=0:-1 count=0:1"
    req(log.count(input_line)==log.count(ret)==1,"specific original dismiss witnessed")
    # Explicit original status/IME witness in addition to the unchanged full state checks.
    surface_pattern=r" mode=(\w+) home=(\d+) root=(\d+) controller=(\d+) leaf=(\d+) vm=(\d+) dialog=(\d+) state=([a-f0-9]{64}) mask=(\d+) category=(NONE|SUCCESS|ERROR|LOADING|EMPTY) binding=(NONE|SUCCESS|ERROR|LOADING|EMPTY) status=(NONE|SUCCESS|ERROR|LOADING|EMPTY) shown=(true|false) progress=(true|false) error=(true|false) secondary=(true|false) retry=(true|false) labels=(true|false) ime=(true|false|unknown) digest=([a-f0-9]{64}) ready=(true|false)"
    surface_samples=list(re.finditer("CP_HOME_SEARCH_SURFACE_SAMPLE"+surface_pattern,log))
    surface_settled=list(re.finditer("CP_HOME_SEARCH_SURFACE_SETTLED"+surface_pattern,log))
    surface_back=list(re.finditer("CP_HOME_SEARCH_SURFACE_PRE_BACK"+surface_pattern,log))
    req(len(surface_samples)>=3 and len(surface_settled)==len(surface_back)==1,"actual original surface samples, settled and pre-Back witness")
    for f in surface_samples+surface_settled+surface_back:
        req(f.group(1)==mode and f.group(2,3,4,5,6,7)==b.group(3,4,5,6,7,8) and f.group(8)==expected[0],"same actual original dialog and untouched state throughout natural settlement")
        req(f.group(20)==digest("|".join(f.group(i) for i in range(10,20))),"recompute status/IME digest")
        ready=f.group(9)=="3" and f.group(10,11,12,13,14,15,16,17,18,19)==("EMPTY","ERROR","ERROR","true","false","true","true","true","true","false")
        req((f.group(21)=="true")==ready,"reclassify actual separate category/binding/view/IME sample")
    sf=surface_settled[0]; sb=surface_back[0]
    req(all(f.groups()==sf.groups() for f in surface_samples[-3:]) and sf.group(21)=="true" and sb.groups()==sf.groups(),"three consecutive same settled category EMPTY, binding/view ERROR/no-IME samples and unchanged pre-Back")
    req(all(f.start()<sf.start() for f in surface_samples) and sf.start()<b.start()<sb.start(),"surface evidence before Back")
    home=a.group(3)
    settled=list(re.finditer(r"CP_HOME_SETTINGS_STARTUP_SETTLED home=(\d+) deferred=(true|false) pending=false running=false optout=false stableFrames=3",log))
    req(len(settled)==1 and settled[0].group(1)==home,"actual startup settled on same Home")
    samples=list(re.finditer(r"CP_HOME_SETTINGS_STARTUP_SAMPLE home=(\d+) pending=(true|false) running=(true|false) started=(\d+) optout=(true|false) focused=(true|false) visibleDownloads=(true|false) sheet=(true|false) ready=(true|false)",log))
    req(len(samples)>=3 and all(s.group(1)==home and s.group(5)=="false" and s.start()<settled[0].start() for s in samples),"actual startup raw observations")
    for s in samples:
        _,p,r,n,o,f,v,sh,ready=s.groups()
        req((ready=="true")== (p=="false" and r=="false" and int(n)>0 and f=="true" and v=="true" and sh=="false"),"reclassify startup sample")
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
    req([x.group(1) for x in dock]==([] if compose else ["search","home"]) and [x.group(1) for x in cp]==(["search","home"] if compose else []),"two actual dock taps in selected mode only")
    req([x.group(1) for x in rows]==[mode] and [x.group(1) for x in backs]==[mode],"one actual filter tap and Back")
    for k in ("REQUEST","ACK"):
        req(re.findall(r"CP_HOME_HOST_"+k+r" key=(\w+) requests=(\d+)",log)==([("search","1"),("home","2")] if compose else []),"exact original "+k)
    legacy_frames=[("search-compose-home","home"),("search-restored","home")] if compose else [("search-legacy-home","home"),("search-legacy-entry","search"),("search-legacy-return","search"),("search-legacy-home-return","home")]
    req(re.findall(r"CP_HOME_DOCK_ROUTE_FRAME stage=(\S+) selected=(\w+)",log)==legacy_frames,"actual original dock frames")
    mounted=[("search-mounted","home","0"),("search-compose-entry","search","1"),("search-compose-return","search","1"),("search-compose-home-return","home","2")] if compose else []
    req(re.findall(r"CP_HOME_HOST_FRAME stage=(\S+) selected=(\w+) requests=(\d+)",log)==mounted,"actual mounted semantics frames")
    close="CP_HOME_HOST_CLOSE_STATE parentNull=true attached=false childIndex=-1 transitionRestored=true compositionDisposed=true ownerDestroyed=true scopeCancelled=true"
    req(log.count(close)==int(compose) and re.findall(r"CP_HOME_HOST_UNMOUNTED legacy=restored requests=(\d+)",log)==(["2"] if compose else []),"exact atomic rollback only if mounted")
    req(log.count("CP_HOME_HOST_MOUNTED")==int(compose) and log.count("CP_HOME_SEARCH_LEGACY_INTACT noMount=true")==int(not compose),"isolated mode")
    req(rows[0].start()<surface_samples[0].start()<sf.start()<b.start()<log.index(input_line)<sb.start()<backs[0].start(),"actual surface observations between physical filter tap and Back")
    taps=cp if compose else dock
    end=log.index(close if compose else "CP_HOME_SEARCH_LEGACY_INTACT noMount=true")
    req(settled[0].start()<taps[0].start()<a.start()<rows[0].start()<b.start()<log.index(input_line)<backs[0].start()<c.start()<log.index(ret)<taps[1].start()<end<log.index("CP_HOME_SEARCH_FINAL home="+home+" pending=false running=false optout=false")<log.index(marker)<log.index("CP_HOME_SEARCH_CLEANUP_COMPLETE beforeFinish=true"),"ordered actual inputs/dialog/rollback/final")
    if compose:req(settled[0].start()<log.index("CP_HOME_HOST_MOUNTED")<taps[0].start(),"mount after settled startup before input")
    labels=[mode+"-before",mode+"-filter",mode+"-after"]+(["rollback"] if compose else [])
    req(re.findall(r"CP_HOME_SEARCH_CAPTURE label=(\S+)",log)==labels,"all focused actual captures")
    for label in labels:
        h=(root/"screens"/("cp-home-search-"+label+".png")).read_bytes()[:24]
        req(len(h)==24 and h[:8]==b"\x89PNG\r\n\x1a\n" and h[12:16]==b"IHDR" and all(n>0 for n in struct.unpack(">II",h[16:24])),"valid PNG "+label)
    req(not (root/"logs/crash.txt").read_text(errors="replace").strip(),"empty crash buffer")
    req("<no ANR has occurred since boot>" in (root/"logs/last-anr.txt").read_text(errors="replace") and not re.search(r"ANR in\s+com\.cinemana\.pro",log),"no app or system ANR")
    print("CP_HOME_SEARCH_FILTER_MODE_WITNESS_PASS",mode)
    return (ident,(root/"qa-commit.txt").read_text().strip(),year,expected,b.group(12,13),dismiss(year),sf.group(20),count)

if __name__=="__main__":
    mode=sys.argv[1]
    root=Path(sys.argv[2])
    if mode=="compare":
        left=check("legacy",root/"CP-QA-home-compose-search-filter-api35-legacy")
        right=check("compose",root/"CP-QA-home-compose-search-filter-api35-compose")
        keys=("identity","QA","year","state sequence","controls/mask","dismiss digest","settled surface digest","startup branch")
        for k,x,y in zip(keys,left,right):
            req(x==y,"pair identical "+k)
        req(left==right,"identical candidate/QA, natural initial state, exact controls, exact after state, settled surface and startup branch")
        print("CP_HOME_SEARCH_FILTER_WITNESS_PASS exactDismissDelta=true freshEquivalentStarts=true")
    else:
        check(mode,root)
