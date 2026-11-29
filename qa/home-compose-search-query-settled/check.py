#!/usr/bin/env python3
"""Keep original strict query checker; add raw offline/terminal predicates."""
import hashlib,importlib.util,json,os,re,subprocess,sys
from pathlib import Path
from offline import verify as verify_offline
from boot import verify as verify_boot
BASE=Path("qa/home-compose-search-query-match/check_corrected.py")
SHA="ba825e44edcb4ca9efa7e343ef95afe27f991728ad724358f57e5b1641eb9d13"
assert hashlib.sha256(BASE.read_bytes()).hexdigest()==SHA, "exact corrected original checker"
spec=importlib.util.spec_from_file_location("original_query_checker",BASE)
old=importlib.util.module_from_spec(spec);spec.loader.exec_module(old)
req=old.req
TERMINAL=("ERROR:absent","ERROR:absent")
BUDGET={"typed":90000,"typed-back":20000}
def terminal(x,y):return (x,y)==TERMINAL
def verify_raw(root):
    verify_boot(root)
    verify_offline(root/"offline")
    # Re-execute raw original launcher readiness, not just its marker.
    spec=importlib.util.spec_from_file_location("original_preflight",Path("qa/home-compose-nested-reselect/preflight.py"))
    pre=importlib.util.module_from_spec(spec);spec.loader.exec_module(pre)
    pre.ROOT=root/"preflight";pre.verify()
    shell_end=json.loads(sorted((root/"offline").glob("sample-*.json"))[-1].read_text())["end_ns"]
    pre_begin=json.loads((root/"preflight/sample-01.json").read_text())["start_ns"]
    req(0<pre_begin-shell_end<=5_000_000_000,"shell offline before launcher preflight")
    cert="Signer #1 certificate SHA-256 digest: e0e4879ed041af1273691e3c6965f966ab0daa51cb8d7647accc881cfc7d8eee"
    for p in ("candidate-signature.txt","probe-signature.txt"):
        lines=(root/p).read_text().splitlines()
        req("Verifies" in lines and cert in lines and "Verified using v3 scheme (APK Signature Scheme v3): true" in lines,"actual recorded signature "+p)
        if p.startswith("candidate"):
            req(all(x in lines for x in ("Verified using v1 scheme (JAR signing): true","Verified using v2 scheme (APK Signature Scheme v2): true")),"candidate original signing schemes")
    req((root/"qa-commit.txt").read_text().strip()==os.environ["GITHUB_SHA"],"actual settled QA commit")
    req((root/"probe-sha256.txt").read_text().split()[0]==os.environ["EXPECTED_JAVA_SHA"],"generated Java matches prepare")
def check(mode,root):
    verify_raw(root)
    result=old.check(mode,root)
    log=(root/"logs/logcat.txt").read_text(errors="replace")
    off=list(re.finditer(r"CP_HOME_QUERY_OFFLINE stage=([\w-]+) airplane=(-?\d+) wifiState=(-?\d+) active=(true|false) internet=(\d+) unknown=(\d+)",log))
    req(off and all(m.groups()[1:]==("1","1","false","0","0") for m in off),"actual app network-state samples all offline")
    req(off[0].group(1)=="before-home" and off[-1].group(1)=="after-home","actual offline before Home launch and after rollback")
    events=list(re.finditer(r"(?P<marker>CP_HOME_QUERY_(?:SAMPLE|FRAME|CAPTURE))"+old.PAT,log))
    phases=old.PHASES
    for event in events:
        stage=mode+"-"+event["phase"]+"-"+event["marker"]
        nearest=[m for m in off if m.start()<event.start()]
        req(nearest and nearest[-1].group(1)==stage,"adjacent actual app offline observation")
    req(sum(m.group(1)!="guard" for m in off)==len(events)+2,"one offline observation for each raw sample/frame/capture")
    req("CP_HOME_QUERY_SETTLED_TIMEOUT" not in log,"no bounded terminal timeout")
    windows=list(re.finditer(r"CP_HOME_QUERY_SETTLED_WINDOW mode=(\w+) phase=([\w-]+) budgetMs=(\d+)",log))
    accepts=list(re.finditer(r"CP_HOME_QUERY_SETTLED_ACCEPT mode=(\w+) phase=([\w-]+) elapsedMs=(\d+) x=([\w:]+) y=([\w:]+)",log))
    observations=list(re.finditer(r"CP_HOME_QUERY_SETTLED_OBS mode=(\w+) phase=([\w-]+) elapsedMs=(\d+) x=([\w:]+) y=([\w:]+)",log))
    req([(m.group(1),m.group(2),int(m.group(3))) for m in windows]==[(mode,p,b) for p,b in BUDGET.items()],"exact bounded natural observation windows")
    req([(m.group(1),m.group(2)) for m in accepts]==[(mode,p) for p in BUDGET],"both terminal accepts")
    req(all(m.group(1)==mode and m.group(2) in BUDGET for m in observations),"only actual known typed observation stages")
    for i,(phase,budget) in enumerate(BUDGET.items()):
        samples=[m for m in events if m["phase"]==phase and m["marker"].endswith("SAMPLE")]
        frames=[m for m in events if m["phase"]==phase and m["marker"].endswith("FRAME")]
        captures=[m for m in events if m["phase"]==phase and m["marker"].endswith("CAPTURE")]
        obs=[m for m in observations if m.group(2)==phase]
        win=windows[i];accept=accepts[i]
        elapsed=[int(m.group(3)) for m in obs]
        req(len(samples)==len(obs)>=3 and len(frames)==len(captures)==1,"raw observation/sample count "+phase)
        req(win.start()<samples[0].start() and all(s.start()<o.start() and (s["x"],s["y"])==o.groups()[3:] for s,o in zip(samples,obs)),"time-tagged actual wrapper states "+phase)
        req(all(obs[j].start()<samples[j+1].start() for j in range(len(obs)-1)) and obs[-1].start()<frames[0].start()<captures[0].start()<accept.start(),"ordered observation/capture/accept "+phase)
        req(elapsed==sorted(elapsed) and 0<=elapsed[0]<=elapsed[-1]<=int(accept.group(3))<=budget,"monotonic bounded elapsed "+phase)
        req(all(terminal(*o.groups()[3:]) for o in obs[-3:]) and all(terminal(f["x"],f["y"]) for f in frames+captures) and terminal(*accept.groups()[3:]),"natural ERROR absent; LOADING never accepted "+phase)
        print("CP_HOME_QUERY_SETTLED_PHASE_PASS",mode,phase,"samples",len(obs),"elapsedMs",accept.group(3))
    print("CP_HOME_QUERY_SETTLED_MODE_PASS",mode,"tabSwitch=NOT_TESTED")
    return result
def main():
    mode=sys.argv[1]
    if mode=="selftest":
        req(terminal("ERROR:absent","ERROR:absent"),"terminal offline error")
        req(not terminal("LOADING:absent","ERROR:absent") and not terminal("ERROR:present","ERROR:absent") and not terminal("EMPTY:absent","EMPTY:absent"),"reject loading/payload/empty")
        subprocess.run([sys.executable,str(BASE),"selftest"],check=True)
        print("CP_HOME_QUERY_SETTLED_SELFTEST_PASS")
        return
    root=Path(sys.argv[2])
    if mode!="compare":check(mode,root);return
    a=check("legacy",root/"legacy");b=check("compose",root/"compose")
    for file in ("identity.txt","image-source.properties","emulator-source.properties","emulator-version.txt","launch-command.txt","host-libpulse.txt"):
        req((root/"legacy"/"cold-boot"/file).read_bytes()==(root/"compose"/"cold-boot"/file).read_bytes(),"same actual cold boot environment "+file)
    names=("identity","QA","year","natural startup branch","exact original query/tab/IME frames","observed result wrapper snapshots")
    equality={name:l==r for name,l,r in zip(names,a,b)}
    record={"strict_equalities":equality,"legacy_deferred":bool(a[3]),"compose_deferred":bool(b[3]),"legacy_result_snapshots":a[5],"compose_result_snapshots":b[5],"all_equal":a==b}
    Path("comparison/all-equalities.json").write_text(json.dumps(record,indent=2)+"\n")
    for name,value in equality.items():print("CP_HOME_QUERY_SETTLED_PAIR_DIAGNOSTIC",name,value,flush=True)
    subprocess.run([sys.executable,str(BASE),"compare",str(root)],check=True)
    req(a==b,"exact original strict tuple unchanged")
    print("CP_HOME_QUERY_SETTLED_STRICT_PAIR_PASS scope=editor-clear-ime tabSwitch=NOT_TESTED")
if __name__=="__main__":main()
