#!/usr/bin/env python3
"""Require the unmodified route checker AND ordered independent image receipts."""
from pathlib import Path
import hashlib,json,re,runpy,sys,subprocess
BASE=Path("qa/home-compose-appearance-route")
ROOT=Path("evidence")
LABELS=["legacy-profile","legacy-list","legacy-appearance","legacy-list-return","legacy-account-return","legacy-home-return","mounted","compose-profile","compose-list","compose-appearance","compose-list-return","compose-account-return","compose-home-return","rollback"]
R=re.compile(r"CP_HOME_APPEARANCE_CAPTURE_RECEIPT seq=([1-9]\d*) label=([a-z-]+) component=(home|settings|studio) activity=([1-9]\d*) beforeNs=([1-9]\d*) afterNs=([1-9]\d*) bytes=([1-9]\d{0,8}) sha256=([a-f0-9]{64}) postFocus=true")
PASS="CP_HOME_APPEARANCE_CAPTURE_RECEIPTS_PASS count=14"
def req(ok,msg):
    if not ok: raise AssertionError(msg)
def parse(text):
    rows=list(R.finditer(text))
    req(text.count("CP_HOME_APPEARANCE_CAPTURE_RECEIPT seq=")==len(rows),"no malformed receipt")
    return rows
def component(label):
    return "studio" if label.endswith("-appearance") else "settings" if label.endswith(("-list","-list-return")) else "home"
def validate(log,inst,images,home,legacy,compose,legacy_studio,compose_studio):
    a,b=parse(log),parse(inst)
    req(len(a)==len(b)==14,"14 log and 14 independent instrumentation receipts")
    req([m.groups() for m in a]==[m.groups() for m in b],"exact channels agree")
    req(log.count(PASS)==inst.count(PASS)==1,"exact completion both channels")
    prev=0; result=[]
    for i,(label,m) in enumerate(zip(LABELS,a),1):
        seq,got,c,activity,before,after,size,digest=m.groups()
        expected=home if c=="home" else (legacy_studio if label.startswith("legacy-") else compose_studio) if c=="studio" else (legacy if label.startswith("legacy-") else compose)
        req((int(seq),got,c,activity)==(i,label,component(label),expected),"capture order/component/activity "+label)
        req(prev<int(before)<int(after),"strict ordered nonoverlapping device intervals")
        prev=int(after)
        clear="CP_HOME_APPEARANCE_CAPTURE_CLEAR label="+label
        # Match complete label, not the prefix of list-return.
        clear_matches=list(re.finditer(re.escape(clear)+r"$",log,re.M))
        offline="CP_HOME_APPEARANCE_OFFLINE phase=capture-"+label+" component="+c+" activity="+activity+" airplane=1 wifi=disabled active=false internet=0 unknown=0"
        req(len(clear_matches)==1 and log.count(offline)==1 and log.index(offline)<clear_matches[0].start()<m.start()<log.index(PASS),"receipt after offline and original clear guard "+label)
        image=images[label]
        req(len(image)==int(size) and hashlib.sha256(image).hexdigest()==digest,"pulled PNG matches device bytes "+label)
        result.append(dict(seq=i,label=label,component=c,activity=int(activity),beforeNs=int(before),afterNs=int(after),bytes=int(size),sha256=digest))
    return result
def selftest():
    images={s:s.encode() for s in LABELS}; home,legacy,compose,legacy_studio,compose_studio="1","2","3","4","5"
    rows=[]; logs=[]
    for i,label in enumerate(LABELS,1):
        c=component(label); activity=home if c=="home" else (legacy_studio if label.startswith("legacy-") else compose_studio) if c=="studio" else (legacy if label.startswith("legacy-") else compose)
        raw=images[label]
        row=f"CP_HOME_APPEARANCE_CAPTURE_RECEIPT seq={i} label={label} component={c} activity={activity} beforeNs={i*10} afterNs={i*10+5} bytes={len(raw)} sha256={hashlib.sha256(raw).hexdigest()} postFocus=true"
        rows.append(row)
        logs.extend([f"CP_HOME_APPEARANCE_OFFLINE phase=capture-{label} component={c} activity={activity} airplane=1 wifi=disabled active=false internet=0 unknown=0",f"CP_HOME_APPEARANCE_CAPTURE_CLEAR label={label}",row])
    log="\n".join(logs+[PASS]); inst="\n".join(rows+[PASS]);assert len(validate(log,inst,images,home,legacy,compose,legacy_studio,compose_studio))==14
    cases=[(log.replace(rows[7],""),inst,images),(log,inst.replace(rows[7],""),images),(log,inst+"\n"+rows[7],images),(log,inst.replace("seq=8 label","seq=9 label"),images),(log,inst,dict(images,**{"compose-profile":b"wrong"})),(log.replace("activity=1 beforeNs=80","activity=2 beforeNs=80"),inst.replace("activity=1 beforeNs=80","activity=2 beforeNs=80"),images),(log.replace("beforeNs=80","beforeNs=75"),inst.replace("beforeNs=80","beforeNs=75"),images),(log.replace("postFocus=true","postFocus=false",1),inst,images),(log.replace("CP_HOME_APPEARANCE_CAPTURE_CLEAR label=compose-profile",""),inst,images)]
    for i,(l,s,img) in enumerate(cases):
        try:validate(l,s,img,home,legacy,compose,legacy_studio,compose_studio)
        except AssertionError:continue
        raise AssertionError("negative case accepted "+str(i))
    print("CP_HOME_APPEARANCE_CAPTURE_RECEIPT_SELFTEST_PASS cases=9")

def check_label_contract(java,route,checker,runner):
    """Compare all independent capture label lists to expanded actual call order."""
    import ast
    def literal_list(source,name):
        matches=[node.value for node in ast.parse(source).body
                 if isinstance(node,ast.Assign) and any(isinstance(t,ast.Name) and t.id==name for t in node.targets)]
        req(len(matches)==1,"exact literal label definition "+name)
        return ast.literal_eval(matches[0])
    raw=re.findall(r"APPEARANCE_CAPTURE_LABELS=\{([^}]+)\};",java)
    req(len(raw)==1,"exact Java capture label definition")
    java_labels=ast.literal_eval("["+raw[0]+"]")
    route_labels=literal_list(route,"labels")
    checker_labels=literal_list(checker,"LABELS")
    pulls=re.findall(r"^\s*for label in ([a-z -]+); do$",runner,re.M)
    req(len(pulls)==1,"exact shell pull list")
    pull_labels=pulls[0].split()
    start=java.index("    private AppearanceVisit settingsExercise(")
    end=java.index("    @Override public void onStart()",start)
    route_body=java[start:end]
    main_body=java[end:]
    route_calls=re.findall(r'settingsCapture\(mode\+"(-[a-z-]+)",([A-Z_]+)\);',route_body)
    req(len(route_calls)==5 and route_body.count("settingsCapture(")==len(route_calls),"all five mode-specific capture callers")
    events=re.findall(r'settingsExercise\([^\n;]+,"(legacy|compose)",[12]\);|settingsCapture\("([a-z-]+)",([A-Z_]+)\);',main_body)
    req(len(events)==6 and [m for m,_,_ in events if m]==["legacy","compose"],"exact main visit and capture call count")
    req(main_body.count("settingsCapture(")==5 and main_body.count('settingsCapture("failure","")')==1,"all main capture callers including diagnostic")
    req(java.count("settingsCapture(")==1+route_body.count("settingsCapture(")+main_body.count("settingsCapture("),"no unaccounted capture call sites")
    calls=[]
    for mode,label,comp in events:
        if mode:
            calls.extend((mode+suffix,kind) for suffix,kind in route_calls)
        else:
            calls.append((label,comp))
    expanded=[x[0] for x in calls]
    req(len(expanded)==len(set(expanded))==14,"exact fourteen unique expanded labels")
    req(java_labels==route_labels==checker_labels==pull_labels==expanded,"Java/route/receipt/pull/actual caller labels agree")
    components={"home":"HOME_DOCK_ACTIVITY","settings":"SETTINGS_ACTIVITY","studio":"THEME_ACTIVITY"}
    req(all(comp==components[component(label)] for label,comp in calls),"actual capture components agree with receipt classifier")
def label_selftest():
    java=(BASE/"AppearanceEntry.inc").read_text(encoding="utf-8")
    route=(BASE/"route-check.py").read_text(encoding="utf-8")
    checker=(BASE/"check.py").read_text(encoding="utf-8")
    runner=(BASE/"run.sh").read_text(encoding="utf-8")
    check_label_contract(java,route,checker,runner)
    cases=[
        (java.replace('"legacy-appearance"','"legacy-appearances"',1),route,checker,runner),
        (java.replace('"compose-appearance"','"compose-appearances"',1),route,checker,runner),
        (java,route.replace('"legacy-appearance"','"legacy-appearances"',1),checker,runner),
        (java,route,checker.replace('"compose-appearance"','"compose-appearances"',1),runner),
        (java,route,checker,runner.replace("legacy-list legacy-appearance ","legacy-list legacy-appearances ",1)),
        (java.replace('settingsCapture(mode+"-appearance",THEME_ACTIVITY);','settingsCapture(mode+"-appearances",THEME_ACTIVITY);',1),route,checker,runner),
        (java.replace('settingsCapture(mode+"-appearance",THEME_ACTIVITY);','settingsCapture(mode+"-appearance",SETTINGS_ACTIVITY);',1),route,checker,runner),
        (java.replace('"legacy-list","legacy-appearance"','"legacy-appearance","legacy-list"',1),route,checker,runner),
    ]
    for i,args in enumerate(cases):
        req(args!=(java,route,checker,runner),"negative input actually changed "+str(i))
        try:check_label_contract(*args)
        except AssertionError:continue
        raise AssertionError("negative label case accepted "+str(i))
    print("CP_HOME_APPEARANCE_CAPTURE_LABEL_SELFTEST_PASS cases=8")

if sys.argv[1:]==["selftest"]:
    label_selftest()
    subprocess.run([sys.executable,str(BASE/"route-check.py"),"selftest"],check=True)
    selftest();sys.exit(0)
# Original checker unchanged: all 14 original log markers are still required.
runpy.run_path(str(BASE/"route-check.py"),run_name="__main__")
log=(ROOT/"logs/logcat.txt").read_text(errors="replace")
inst=(ROOT/"instrumentation.txt").read_text(errors="replace")
homes=re.findall(r"CP_HOME_APPEARANCE_STARTUP_SETTLED home=(\d+) deferred=",log)
frames=re.findall(r"CP_HOME_APPEARANCE_FRAME mode=(legacy|compose) phase=list activity=(\d+) ",log)
req(len(homes)==1 and len(frames)==2 and [x[0] for x in frames]==["legacy","compose"],"actual activity identities")
images={label:(ROOT/"screens"/("cp-home-appearance-"+label+".png")).read_bytes() for label in LABELS}
studios=re.findall(r"CP_HOME_APPEARANCE_STUDIO mode=(legacy|compose) activity=(\d+) ",log)
req(len(studios)==2 and [s[0] for s in studios]==["legacy","compose"],"actual separate studio identities")
out=validate(log,inst,images,homes[0],frames[0][1],frames[1][1],studios[0][1],studios[1][1])
(ROOT/"capture-receipts.json").write_text(json.dumps(out,indent=2)+"\n")
print("CP_HOME_APPEARANCE_CAPTURE_RECEIPT_WITNESS_PASS count=14")
