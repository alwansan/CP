#!/usr/bin/env python3
"""Independent original-route and committed guest seek-period witnesses."""
import hashlib,importlib.util,json,os,re,struct,subprocess,sys
from pathlib import Path
BASE=Path("qa/home-compose-search-query-settled/check.py")
sys.path.insert(0,str(BASE.parent))
spec=importlib.util.spec_from_file_location("settled_raw",BASE)
settled=importlib.util.module_from_spec(spec);spec.loader.exec_module(settled)
req=settled.req
OPTIONS=(2,3,5,10,15,20,25,30,45,60)
PHASES=("baseline","changed","reopened","restored")
RECT=r"Rect\((\d+), (\d+) - (\d+), (\d+)\)"
PAT=r" mode=(?P<mode>legacy|compose) phase=(?P<phase>[\w-]+) activity=(?P<activity>\d+) host=(?P<host>\d+) controller=(?P<controller>\d+) leaf=(?P<leaf>\d+) db=(?P<db>\d+) model=(?P<model>\d+) stored=(?P<stored>\d+) label=(?P<label>true|false) other=(?P<other>[a-f0-9]{64}) ui=(?P<ui>[a-f0-9]{64}) values=(?P<values>[a-f0-9]{64}) row=(?P<row>Rect\(\d+, \d+ - \d+, \d+\))"
INPUT=re.compile(r"CP_HOME_SEEK_INPUT mode=(legacy|compose) action=([\w-]+) kind=(tap|back) once=true(?: bounds=(Rect\(\d+, \d+ - \d+, \d+\)))?")
DIALOG=re.compile(r"CP_HOME_SEEK_DIALOG mode=(legacy|compose) phase=(change|restore) selected=(\d+) target=(\d+) current=(Rect\(\d+, \d+ - \d+, \d+\)) hit=(Rect\(\d+, \d+ - \d+, \d+\)) stable=3")
def rect(s):
    m=re.fullmatch(RECT,s or "")
    return tuple(map(int,m.groups())) if m else None
def bounded(s):
    r=rect(s);return r is not None and r[0]<r[2] and r[1]<r[3]
def alternative(n):return 15 if n==10 else 10
def verify(root):
    settled.verify_raw(root)
    ident=json.loads((root/"identity.json").read_text())
    req((ident["source_commit"],ident["artifact_id"],ident["apk_sha256"])==("c88acc8b3a17bdc03c4131c637b58afb4d7967da",15311175135,"ddb61181f6be3735d9c36f7d67aa7a374255679a9fc6defcf73ccc508612ebfe"),"exact candidate identity")
    req((root/"fresh-install.txt").read_text().strip()=="fresh_app_absent=true","fresh guest install")
    subprocess.run([sys.executable,str(Path(__file__).with_name("check_core.py"))],check=True)
    log=(root/"logs/logcat.txt").read_text(errors="replace")
    off=list(re.finditer(r"CP_HOME_SEEK_OFFLINE mode=(legacy|compose) stage=([\w-]+) airplane=(\d+) wifi=(\d+) active=(true|false) internet=(\d+) unknown=(\d+)",log))
    req(off and all(m.groups()[2:]==("1","1","false","0","0") for m in off),"actual app offline for every seek observation/action")
    allframes=list(re.finditer("CP_HOME_SEEK_FRAME"+PAT,log))
    allcaptures=list(re.finditer("CP_HOME_SEEK_CAPTURE"+PAT,log))
    allsamples=list(re.finditer("CP_HOME_SEEK_SAMPLE"+PAT,log))
    actions=list(INPUT.finditer(log));dialogs=list(DIALOG.finditer(log))
    req([(f["mode"],f["phase"]) for f in allframes]==[(m,p) for m in ("legacy","compose") for p in PHASES]==[(f["mode"],f["phase"]) for f in allcaptures],"all eight actual stored/displayed frames and captures")
    req(len(actions)==12 and len(dialogs)==4,"exact added physical events and dialogs")
    req(all(f["phase"] in PHASES for f in allsamples),"known seek sample phases")
    tuples=[]
    for mode in ("legacy","compose"):
        frames=[f for f in allframes if f["mode"]==mode];captures=[f for f in allcaptures if f["mode"]==mode]
        samples=[f for f in allsamples if f["mode"]==mode]
        ac=[m for m in actions if m.group(1)==mode];ds=[m for m in dialogs if m.group(1)==mode]
        base,change,reopen,restore=frames
        orig=int(base["model"]);alt=alternative(orig)
        req(orig in OPTIONS and alt in OPTIONS and orig!=alt,"source-defined distinct seek choices")
        expected=(orig,alt,alt,orig)
        req([int(f["model"]) for f in frames]==list(expected)==[int(f["stored"]) for f in frames] and all(f["label"]=="true" and bounded(f["row"]) for f in frames),"actual original UI/model/committed SQL values "+mode)
        graph=lambda f:tuple(f[k] for k in ("activity","host","controller","db","other"))
        req(all(graph(f)==graph(base) for f in frames+captures+samples),"same original connection and graph; unchanged other stored guest settings")
        req(base["leaf"]==change["leaf"] and reopen["leaf"]==restore["leaf"] and reopen["leaf"]!=change["leaf"],"new original general leaf after actual Back/reopen")
        req(base["ui"]==restore["ui"]!=change["ui"]==reopen["ui"] and base["values"]==restore["values"]!=change["values"]==reopen["values"],"exact UI and original measured controls restored")
        for f,c in zip(frames,captures):
            ss=[x for x in samples if x["phase"]==f["phase"]]
            req(len(ss)>=3 and all(x.start()<f.start() for x in ss) and all(x.groupdict()==f.groupdict() for x in ss[-3:]) and f.groupdict()==c.groupdict() and f.start()<c.start(),"three identical actual SQL/UI samples and unchanged capture "+mode+"/"+f["phase"])
            for x in ss:
                oo=[o for o in off if o.start()<x.start()]
                req(oo and oo[-1].groups()[:2]==(mode,f["phase"]),"actual adjacent offline sample")
        req([(a.group(2),a.group(3)) for a in ac]==[("open-change","tap"),("choose-change","tap"),("back-for-reopen","back"),("reopen-general","tap"),("open-restore","tap"),("choose-restore","tap")],"exact added ordered physical actions "+mode)
        req([(d.group(2),int(d.group(3)),int(d.group(4))) for d in ds]==[("change",orig,alt),("restore",alt,orig)],"actual original single checked choice then physical target")
        for d,a in zip(ds,(ac[1],ac[5])):
            req(bounded(d.group(5)) and bounded(d.group(6)) and d.group(6)==a.group(4),"physical selection uses actual original dialog target")
        rr=list(re.finditer(r"CP_HOME_SEEK_REOPEN_ROW mode="+mode+r" activity=(\d+) host=(\d+) controller=(\d+) row=(Rect\(\d+, \d+ - \d+, \d+\)) stable=3",log))
        req(len(rr)==1 and rr[0].groups()[:3]==(base["activity"],base["host"],base["controller"]) and rr[0].group(4)==ac[3].group(4),"actual original list reentry row")
        req(ac[0].group(4)==base["row"] and ac[4].group(4)==reopen["row"] and ac[2].group(4) is None,"physical dialog opens from observed seek row")
        req(captures[0].start()<ac[0].start()<ds[0].start()<ac[1].start()<frames[1].start()<captures[1].start()<ac[2].start()<rr[0].start()<ac[3].start()<frames[2].start()<captures[2].start()<ac[4].start()<ds[1].start()<ac[5].start()<frames[3].start()<captures[3].start(),"actual ordered mutation, commit, reentry and restoration")
        witness=f"CP_HOME_SEEK_ROUNDTRIP mode={mode} original={orig} changed={alt} restored={orig} other={base['other']} db={base['db']} sameGraph=true reopenedLeaf=true"
        req(log.count(witness)==1 and captures[-1].start()<log.index(witness),"actual complete guest setting roundtrip")
        for phase in PHASES+("dialog-change","dialog-restore"):
            h=(root/"screens"/f"cp-home-seek-{mode}-{phase}.png").read_bytes()[:24]
            req(len(h)==24 and h[:8]==b"\x89PNG\r\n\x1a\n" and h[12:16]==b"IHDR" and all(n>0 for n in struct.unpack(">II",h[16:24])),"actual seek PNG "+mode+"/"+phase)
        tuples.append((orig,alt,base["other"],tuple((f["phase"],f["model"],f["stored"],f["ui"],f["values"],f["row"]) for f in frames)))
    req(tuples[0]==tuples[1],"strict legacy/Compose measured guest seek roundtrip equality")
    print("CP_HOME_SETTINGS_SEEK_WITNESS_PASS scope=committed-guest-seek-period-and-general-reentry")
if __name__=="__main__":
    if len(sys.argv)>1 and sys.argv[1]=="selftest":
        req(len(OPTIONS)==10 and all(alternative(n) in OPTIONS and alternative(n)!=n for n in OPTIONS),"distinct reversible source choices")
        req(bounded("Rect(1, 2 - 40, 50)") and not bounded("Rect(1, 2 - 1, 50)"),"physical bounds")
        print("CP_HOME_SETTINGS_SEEK_SELFTEST_PASS")
    else:verify(Path("evidence"))
