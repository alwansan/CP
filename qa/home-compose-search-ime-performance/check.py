#!/usr/bin/env python3
"""Recompute raw Android window FrameMetrics; no speed threshold or phone claim."""
from pathlib import Path
import json,math,re,sys
from check_core import centers
root=Path("evidence")
log=(root/"logs/logcat.txt").read_text(errors="replace")
inst=(root/"instrumentation.txt").read_text(errors="replace")
motion=(root/"motion.txt").read_text().strip()
assert motion in ("on","off")
enabled="true" if motion=="on" else "false"
def req(ok,msg):
    print(msg,bool(ok))
    if not ok: raise AssertionError(msg)
def quantiles(values):
    v=sorted(values)
    return {f"p{p}":round(v[math.ceil(len(v)*p/100)-1]/1e6,3) for p in (50,95,99)}
marker="CP_HOME_SEARCH_IME_PERF_PASS blocks=4 measuredTaps=24 warmupTaps=8 composeRequests=16 rollback=verified"
req(log.count(marker)==inst.count(marker)==1 and "INSTRUMENTATION_CODE: -1" in inst,"exact runtime pass")
for fail in ("CP_HOME_SEARCH_IME_PERF_FAIL","CP_HOME_PERF_CLEANUP_FAIL","CP_HOME_HOST_ROLLBACK","CP_NATIVE_GATE_LAUNCHER_ANR_RECOVERED","INSTRUMENTATION_FAILED","Process crashed"):
    req(fail not in log+inst,"absent "+fail)
req(log.count("CP_HOME_PERF_MOTION enabled="+enabled)==1,"actual system motion policy after focused Home settled")
scale=1 if motion=="on" else 0
keys=("animator_duration_scale","window_animation_scale","transition_animation_scale")
for key in keys:
    req(float((root/"logs"/(key+".txt")).read_text().strip())==scale and float((root/"logs"/(key+".final.txt")).read_text().strip())==scale,"runner requested scale unchanged "+key)
raw_scales=re.findall(r"CP_HOME_PERF_SYSTEM_SCALE key=(\w+) value=([0-9.]+)",log)
req([(k,float(v)) for k,v in raw_scales]==[(k,float(scale)) for k in keys],"actual process reads requested system scales")
early=list(re.finditer(r"CP_HOME_PERF_POLICY_EARLY expected=(true|false) actual=(true|false)",log))
req(len(early)==1 and early[0].group(1)==enabled,"early sample diagnostic only, not invariant")
req(log.count("CP_HOME_HOST_MOUNTED legacy=hidden owner=original motion="+enabled)==1,"actual mounted motion policy")
modes=["legacy","compose","compose","legacy"]
begins=list(re.finditer(r"CP_HOME_PERF_BEGIN block=(\d+) mode=(\w+) home=(\d+) pid=(\d+) motion=(true|false) startNs=(\d+)",log))
ends=list(re.finditer(r"CP_HOME_PERF_END block=(\d+) mode=(\w+) endNs=(\d+) callbacks=(\d+) inRange=(\d+) dropped=(\d+) overflow=(true|false) cpuMs=(\d+) pssBeforeKb=(\d+) pssAfterKb=(\d+)",log))
req([(b.group(1),b.group(2),b.group(5)) for b in begins]==[(str(i+1),m,enabled) for i,m in enumerate(modes)] and len({b.group(3,4) for b in begins})==1,"ABBA same Home and target process")
req([(e.group(1),e.group(2)) for e in ends]==[(str(i+1),m) for i,m in enumerate(modes)],"four complete measured blocks")
home=begins[0].group(3)
settled=list(re.finditer(r"CP_HOME_SETTINGS_STARTUP_SETTLED home=(\d+) deferred=(true|false) pending=false running=false optout=false stableFrames=3",log))
req(len(settled)==1 and settled[0].group(1)==home,"same startup Home settled")
samples=list(re.finditer(r"CP_HOME_SETTINGS_STARTUP_SAMPLE home=(\d+) pending=(true|false) running=(true|false) started=(\d+) optout=(true|false) focused=(true|false) visibleDownloads=(true|false) sheet=(true|false) ready=(true|false)",log))
req(len(samples)>=3 and all(s.group(1)==home and s.group(5)=="false" and s.start()<settled[0].start() for s in samples),"same Home raw startup observations")
for s in samples:
    _,p,r,n,o,f,v,sh,ready=s.groups()
    req((ready=="true")==(p=="false" and r=="false" and int(n)>0 and f=="true" and v=="true" and sh=="false"),"startup sample reclassification")
req(all(s.group(9)=="true" for s in samples[-3:]),"three settled samples")
later="CP_LEGACY_SURFACE_UPDATE_LATER clicked=true optout_untouched=true"
sheet="CP_LEGACY_SURFACE_UPDATE_SHEET exact_labels=4"
count=int(settled[0].group(2)=="true")
req(log.count(later)==log.count(sheet)==log.count("CP_HOME_AVATAR_UPDATE_DEFERRED")==count,"zero or one original Later")
if count:req(log.index(sheet)<log.index(later)<settled[0].start(),"Later strictly before input")
taps=list(re.finditer(r"CP_HOME_PERF_TAP block=(\d+) phase=(\w+) index=(\d+) mode=(\w+) key=(\w+) x=(\d+) y=(\d+) once=true",log))
expected=[(str(b+1),phase,str(i+1),m,"search" if i%2==0 else "home") for b,m in enumerate(modes) for phase,num in (("warmup",2),("measure",6)) for i in range(num)]
req([t.groups()[:5] for t in taps]==expected and settled[0].start()<taps[0].start(),"32 exact physical taps in ABBA order")
offline=list(re.finditer(r"CP_HOME_SEARCH_IME_PERF_OFFLINE block=(\d+) phase=(\w+) index=(\d+) airplane=(\d+) wifi=(\d+) active=(true|false) internet=(\d+) unknown=(\d+)",log))
req([x.groups()[:3] for x in offline]==[x[:3] for x in expected]+[("0","final","0")],"all actual app offline samples in order")
req(all(x.groups()[3:]==("1","1","false","0","0") for x in offline),"actual airplane, disabled WiFi, no active/internet/unknown network")
req(all(o.start()<t.start() and (i==0 or taps[i-1].start()<o.start()) for i,(o,t) in enumerate(zip(offline,taps))),"offline sample before each physical tap")
routes=list(re.finditer(r"CP_HOME_SEARCH_IME_PERF_ROUTE key=(\w+) leafClass=([\w.$]+)",log))
req([r.group(1) for r in routes]==[x[4] for x in expected],"actual original settled destination for each tap")
classes={k:{r.group(2) for r in routes if r.group(1)==k} for k in ("search","home")}
req(all(len(v)==1 for v in classes.values()) and classes["search"]!=classes["home"],"two distinct stable original fragment classes")
req(classes["search"]=={"com.shabakaty.downloader.du3"},"actual original search root")
children=list(re.finditer(r"CP_HOME_SEARCH_IME_PERF_CHILD dest=3101 depth=1 root=du3 child=yy3 shown=true queryShown=true ime=(true|false)",log))
search_pairs=[(t,r) for t,r in zip(taps,routes) if t.group(5)=="search"]
req(len(children)==len(search_pairs)==16 and all(t.start()<s.start()<r.start() for s,(t,r) in zip(children,search_pairs)),"16 actual original nested search child observations")
req(len({s.group(1) for s in children})==1,"identical observed IME state in all search visits; no forcing or normalization")
policy=list(re.finditer(r"CP_HOME_PERF_POLICY_SAMPLE seq=(\d+) home=(\d+) focused=(true|false) expected=(true|false) actual=(true|false) ready=(true|false)",log))
policy_settled=list(re.finditer(r"CP_HOME_PERF_POLICY_SETTLED home=(\d+) expected=(true|false) stableFrames=3",log))
req(len(policy_settled)==1 and policy_settled[0].groups()==(home,enabled),"requested motion settled on same actual Home")
req(len(policy)>=3 and [int(p.group(1)) for p in policy]==list(range(1,len(policy)+1)),"ordered raw motion samples")
req(all(p.group(2)==home and p.group(4)==enabled and (p.group(6)=="true")==(p.group(3)=="true" and p.group(5)==enabled) and settled[0].start()<p.start()<policy_settled[0].start() for p in policy),"independent main-thread policy sample reclassification")
req(all(p.group(6)=="true" for p in policy[-3:]) and early[0].start()<settled[0].start()<policy[0].start()<policy_settled[0].start()<taps[0].start(),"three matching focused main-thread samples before first input")
checks=list(re.finditer(r"CP_HOME_PERF_POLICY phase=([\w-]+) expected=(true|false) actual=(true|false)",log))
phases=["settled"]+[f"block-{i}-{phase}" for i in range(1,5) for phase in ("before-warmup","before-measure","after-measure")]+["final"]
req([c.groups() for c in checks]==[(phase,enabled,enabled) for phase in phases],"actual expected policy at all block boundaries and final")
req(policy[-1].start()<checks[0].start()<policy_settled[0].start(),"final main-thread startup policy check")
for i,(b,e) in enumerate(zip(begins,ends)):
    c1,c2,c3=checks[1+3*i:4+3*i]
    block_taps=[t for t in taps if t.group(1)==str(i+1)]
    req(c1.start()<block_taps[0].start()<block_taps[1].start()<c2.start()<b.start()<block_taps[2].start()<e.start()<c3.start(),"policy checks bracket identical block "+str(i+1))
lat=list(re.finditer(r"CP_HOME_PERF_LATENCY block=(\d+) phase=(\w+) index=(\d+) elapsedNs=(\d+)",log))
req([x.groups()[:3] for x in lat]==[x[:3] for x in expected] and all(int(x.group(4))>0 for x in lat),"actual latency per input")
req(all(t.start()<r.start()<v.start() and (i==len(taps)-1 or v.start()<taps[i+1].start()) for i,(t,r,v) in enumerate(zip(taps,routes,lat))),"each actual route and latency after matching input")
old_frames=re.findall(r"CP_HOME_DOCK_ROUTE_FRAME stage=(\S+) selected=(\w+)",log)
new_frames=re.findall(r"CP_HOME_HOST_FRAME stage=(\S+) selected=(\w+) requests=(\d+)",log)
def labels(b):
    return [(f"perf-{b}-initial","home")]+[(f"perf-{b}-{phase}-{i+1}","search" if i%2==0 else "home") for phase,n in (("warmup",2),("measure",6)) for i in range(n)]
req(old_frames==labels(1)+[("perf-restored","home")]+labels(4),"actual legacy frames and rollback")
req(new_frames==[(s,k,str(base+i)) for b,base in ((2,0),(3,8)) for i,(s,k) in enumerate(labels(b))],"actual mounted semantics/selected frames")
actual_bounds={}
for line in log.splitlines():
    if "CP_HOME_DOCK_ROUTE_FRAME stage=perf-" in line or "CP_HOME_HOST_FRAME stage=perf-" in line:
        match=re.search(r"stage=(\S+) selected=\w+ .*bounds=(.*)$",line)
        req(match is not None and match.group(1) not in actual_bounds,"unique actual dock bounds frame")
        actual_bounds[match.group(1)]=centers(match.group(2))
for t in taps:
    b,phase,idx,mode,key,x,y=t.groups();i=int(idx)
    prior=f"perf-{b}-initial" if phase=="warmup" and i==1 else f"perf-{b}-warmup-2" if phase=="measure" and i==1 else f"perf-{b}-{phase}-{i-1}"
    req(actual_bounds[prior][2 if key=="search" else 0]==(int(x),int(y)),"physical tap matches prior actual dock bounds "+b+"/"+phase+"/"+idx)
for k in ("REQUEST","ACK"):
    req(re.findall(r"CP_HOME_HOST_"+k+r" key=(\w+) requests=(\d+)",log)==[("search" if i%2==0 else "home",str(i+1)) for i in range(16)],"16 exact "+k)
close="CP_HOME_HOST_CLOSE_STATE parentNull=true attached=false childIndex=-1 transitionRestored=true compositionDisposed=true ownerDestroyed=true scopeCancelled=true"
req(log.count(close)==1 and re.findall(r"CP_HOME_HOST_UNMOUNTED legacy=restored requests=(\d+)",log)==["16"],"atomic rollback")
req(ends[0].start()<log.index("CP_HOME_HOST_MOUNTED")<begins[1].start()<ends[1].start()<begins[2].start()<ends[2].start()<log.index(close)<begins[3].start()<ends[3].start()<log.index(marker),"counterbalanced measure/mount/close order")
final="CP_HOME_PERF_FINAL home="+home+" motion="+enabled+" pending=false running=false optout=false"
final_observed=re.findall(r"CP_HOME_PERF_FINAL_OBSERVED home=(\d+) sameHome=true focused=true pending=false running=false started=(\d+) optout=false recoveries=0",log)
req(len(final_observed)==1 and final_observed[0][0]==home and int(final_observed[0][1])>0,"actual final same Home and startup state")
req(log.count(final)==1 and ends[-1].start()<checks[-2].start()<log.index("CP_HOME_PERF_FINAL_OBSERVED")<checks[-1].start()<log.index(final)<log.index(marker)<log.index("CP_HOME_PERF_CLEANUP_COMPLETE beforeFinish=true"),"final state and cleanup")
frame_rows=list(re.finditer(r"CP_HOME_PERF_FRAME block=(\d+) seq=(\d+) vsyncNs=(-?\d+) totalNs=(-?\d+) deadlineNs=(-?\d+) firstDraw=(-?\d+)",log))
reports=[]
for b,e in zip(begins,ends):
    ident=b.group(1); start=int(b.group(6)); end=int(e.group(3))
    rows=[f for f in frame_rows if f.group(1)==ident]
    req(start<end and len(rows)==int(e.group(4)) and [int(f.group(2)) for f in rows]==list(range(1,len(rows)+1)) and e.group(6)=="0" and e.group(7)=="false","complete frame callbacks block "+ident)
    # Include only frames with intended vsync in the measured interval and
    # positive durations/deadlines. Count every excluded or unavailable sample.
    within=[tuple(map(int,f.groups()[2:])) for f in rows if start<=int(f.group(3))<=end]
    valid=[f for f in within if f[1]>0 and f[2]>0]
    req(len(valid)==int(e.group(5))>=6 and all(b.start()<f.start()<e.start() for f in rows),"valid measured frame count "+ident)
    ll=[int(v.group(4)) for v in lat if v.group(1)==ident and v.group(2)=="measure"]
    req(len(ll)==6 and all(b.start()<t.start()<e.start() for t in taps if t.group(1)==ident and t.group(2)=="measure"),"six measured latencies block "+ident)
    reports.append({"block":int(ident),"mode":b.group(2),"duration_ms":round((end-start)/1e6,3),"raw_callbacks":len(rows),"valid_frames":len(valid),"outside_interval":len(rows)-len(within),"unavailable_in_interval":len(within)-len(valid),"first_draw_frames":sum(f[3]==1 for f in valid),"frame_total_ms":quantiles([f[1] for f in valid]),"over_deadline":sum(f[1]>f[2] for f in valid),"over_deadline_pct":round(100*sum(f[1]>f[2] for f in valid)/len(valid),2),"observed_settle_ms":quantiles(ll),"process_cpu_ms":int(e.group(8)),"process_pss_kb_before":int(e.group(9)),"process_pss_kb_after":int(e.group(10))})
req(len(frame_rows)==sum(r["raw_callbacks"] for r in reports),"all raw frame rows accounted")
for report in reports:
    ident=str(report["block"])
    for key in ("search","home"):
        samples=[int(v.group(4)) for t,v in zip(taps,lat) if t.group(1)==ident and t.group(2)=="measure" and t.group(5)==key]
        req(len(samples)==3,"three measured latencies per destination "+ident+"/"+key)
        report[key+"_settle_ms"]=quantiles(samples)
        report[key+"_sample_count"]=len(samples)
req(offline[-1].start()<log.index(final),"final offline before final Home witness")
req((root/"fresh-install.txt").read_text().strip()=="fresh_app_absent=true","fresh target absent before install")
def monotonic_file(name): return int((root/name).read_text().strip())
def shell_samples(folder): return [json.loads(p.read_text()) for p in sorted((root/folder).glob("sample-*.json"))]
before=shell_samples("offline-before-install"); middle=shell_samples("offline"); after=shell_samples("offline-after-runtime")
req(len(before)>=3 and len(middle)>=3 and len(after)>=3 and before[-1]["end_ns"]<monotonic_file("install-start.ns")<middle[0]["start_ns"]<middle[-1]["end_ns"]<monotonic_file("preflight/instrumentation-start.txt")<monotonic_file("runtime-return.ns")<after[0]["start_ns"],"offline observations bracket install and runtime")
req(not (root/"logs/crash.txt").read_text(errors="replace").strip(),"empty crash buffer")
req("<no ANR has occurred since boot>" in (root/"logs/last-anr.txt").read_text(errors="replace") and not re.search(r"ANR in\s+com\.cinemana\.pro",log),"no app or system ANR")
req(not any(p.suffix.lower() in (".png",".mp4",".webm") for p in root.rglob("*")),"no successful measurement screen captures or video")
(root/"metrics.json").write_text(json.dumps({"motion":motion,"device":"API35 x86_64 software GPU","scope":"same Home offline search/home task, ABBA with additional focus/insets tracing and fixed 600ms post-settle observation; observed settle includes shell, tracing and polling; FrameMetrics total duration vs deadline, not Android jank classification; process CPU/PSS includes probe; no performance threshold or phone claim","search_child_ime":children[0].group(1),"blocks":reports},indent=2)+"\n")
print(json.dumps(reports,indent=2))
print("CP_HOME_SEARCH_IME_PERF_WITNESS_PASS")
