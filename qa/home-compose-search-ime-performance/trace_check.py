#!/usr/bin/env python3
"""Independently classify the actual focus/insets trace, preserving diagnostics on failure."""
import collections,json,re,sys
from pathlib import Path
pattern=re.compile(r"CP_HOME_SEARCH_IME_TRACE block=(\d+) phase=(\w+) index=(\d+) key=(\w+) kind=(pre|poll|post) seq=(\d+) ns=(\d+) sameHome=(true|false) focused=(true|false) ime=(true|false|unknown) bottom=(-?\d+) root=([\w.$]+) focusClass=([\w.$]+) focusId=(-?\d+) focusAttached=(true|false) queryShown=(true|false) queryHasFocus=(true|false) focusInQuery=(true|false)")
fields="block phase index key kind seq ns sameHome focused ime bottom root focusClass focusId focusAttached queryShown queryHasFocus focusInQuery".split()
def parse(log):
    rows=[]
    for m in pattern.finditer(log):
        row=dict(zip(fields,m.groups()));row["position"]=m.start()
        for f in ("block","index","seq","ns","bottom","focusId"):row[f]=int(row[f])
        rows.append(row)
    return rows
def key(row): return tuple(row[x] for x in ("block","phase","index","key"))
def req(condition,message):
    print(message,bool(condition))
    if not condition: raise AssertionError(message)
def selftest():
    s="CP_HOME_SEARCH_IME_TRACE block=1 phase=warmup index=1 key=search kind=post seq=7 ns=1234 sameHome=true focused=true ime=false bottom=0 root=com.shabakaty.downloader.du3 focusClass=android.view.View focusId=-1 focusAttached=true queryShown=true queryHasFocus=false focusInQuery=false"
    rows=parse(s);assert len(rows)==1 and key(rows[0])==(1,"warmup",1,"search") and rows[0]["ns"]==1234 and rows[0]["focusId"]==-1
    assert not parse(s.replace("ime=false","ime=bad"))
    assert parse(s.replace("ime=false","ime=true"))[0]["ime"]=="true"
    print("CP_HOME_SEARCH_IME_TRACE_SELFTEST_PASS")
def main():
    root=Path("evidence")
    log=(root/"logs/logcat.txt").read_text(errors="replace")
    rows=parse(log); grouped=collections.defaultdict(list)
    for r in rows:grouped[key(r)].append(r)
    # Preserve all actual outcomes, including mismatches, before fail-closed assertions.
    visits=[]
    for k,rs in grouped.items():
        visits.append({"key":k,"samples":rs,
            "ime_by_kind":{kind:[r["ime"] for r in rs if r["kind"]==kind] for kind in ("pre","poll","post")}})
    (root/"ime-trace.json").write_text(json.dumps({"scope":"diagnostic view focus/insets only; no query text; trace adds sampling overhead","visits":visits},indent=2)+"\n")
    req(len(rows)==log.count("CP_HOME_SEARCH_IME_TRACE block="),"all trace rows parsed")
    req(all(a["ns"]<b["ns"] for a,b in zip(rows,rows[1:])),"global monotonic actual main-thread observations")
    taps=list(re.finditer(r"CP_HOME_PERF_TAP block=(\d+) phase=(\w+) index=(\d+) mode=(\w+) key=(\w+) x=\d+ y=\d+ once=true",log))
    routes=list(re.finditer(r"CP_HOME_SEARCH_IME_PERF_ROUTE key=(\w+) leafClass=([\w.$]+)",log))
    children=list(re.finditer(r"CP_HOME_SEARCH_IME_PERF_CHILD dest=3101 depth=1 root=du3 child=yy3 shown=true queryShown=true ime=(true|false)",log))
    lat=list(re.finditer(r"CP_HOME_PERF_LATENCY block=(\d+) phase=(\w+) index=(\d+) elapsedNs=(\d+)",log))
    expected=[(b,phase,i,"search" if i%2 else "home") for b in range(1,5) for phase,n in (("warmup",2),("measure",6)) for i in range(1,n+1)]
    req(list(grouped)==expected and len(taps)==len(routes)==len(lat)==32 and len(children)==16,"32 ordered visits and 16 original child records")
    outcomes={"search":[],"home":[]}; child_idx=0
    for i,(k,t,route,elapsed) in enumerate(zip(expected,taps,routes,lat)):
        rs=grouped[k];pre=[r for r in rs if r["kind"]=="pre"];poll=[r for r in rs if r["kind"]=="poll"];post=[r for r in rs if r["kind"]=="post"]
        req((int(t[1]),t[2],int(t[3]),t[5])==k and (int(elapsed[1]),elapsed[2],int(elapsed[3]))==k[:3] and route[1]==k[3],"matching physical route identity "+str(k))
        req(len(pre)==1 and len(poll)>=2 and len(post)==7 and rs==pre+poll+post and all([r["seq"] for r in part]==list(range(1,len(part)+1)) for part in (pre,poll,post)),"complete ordered pre/poll/seven post "+str(k))
        req(pre[0]["position"]<t.start()<poll[0]["position"]<=poll[-1]["position"]<route.start()<elapsed.start()<post[0]["position"]<=post[-1]["position"] and (i==31 or post[-1]["position"]<taps[i+1].start()),"trace brackets actual physical input and settle "+str(k))
        req(post[-1]["ns"]-post[0]["ns"]>=600_000_000 and all(b["ns"]-a["ns"]>=100_000_000 for a,b in zip(post,post[1:])),"fixed observation dwell no early selection "+str(k))
        req(all(r["sameHome"]==r["focused"]=="true" and r["ime"] in ("true","false") and r["bottom"]>=0 for r in pre+post+poll[-2:]),"known actual focused window "+str(k))
        req(all(r["root"]==route[2] for r in post+poll[-2:]),"same original root throughout settled observation "+str(k))
        settled_ime=poll[-1]["ime"]
        if k[3]=="search":
            child=children[child_idx];child_idx+=1
            req(poll[-1]["position"]<child.start()<route.start() and child[1]==settled_ime and all(r["queryShown"]=="true" for r in post+poll[-2:]),"child and window IME agree, original query visible "+str(k))
        req(all(r["ime"]==settled_ime and r["bottom"]==poll[-1]["bottom"] for r in post+poll[-2:]),"settled insets unchanged through fixed dwell "+str(k))
        outcomes[k[3]].append((settled_ime,poll[-1]["bottom"]))
    req(all(len(set(v))==1 for v in outcomes.values()),"strict same settled IME/inset state for every visit of each route; no exclusion or normalization")
    print("CP_HOME_SEARCH_IME_TRACE_WITNESS_PASS")
if __name__=="__main__":
    selftest() if len(sys.argv)>1 and sys.argv[1]=="selftest" else main()
