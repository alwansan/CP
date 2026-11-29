#!/usr/bin/env python3
"""Reclassify raw coordinate evidence, never replace the prior strict checker."""
import collections,json,re,sys
from pathlib import Path
keys=["language_chip_arabic","language_chip_english","theme_chip_dark","theme_chip_light","settings_seek_period"]
def req(ok,label):
    print(label,bool(ok))
    if not ok:raise AssertionError(label)
def ints(v,n):
    a=list(map(int,v.split(",")))
    assert len(a)==n
    return a
def view(s):
    cls,id_,size,scroll,lv,local,gv,glob,offset,screen,window,shown,attached,matrix,clip=s.split("|")
    assert all(v in ("true","false") for v in (lv,gv,shown,attached,matrix))
    w,h=ints(size,2);sx,sy=ints(scroll,2);l=ints(local,4);g=ints(glob,4);ox,oy=ints(offset,2)
    scr=ints(screen,2);win=ints(window,2)
    nonempty=w>0 and h>0 and l[0]<l[2] and l[1]<l[3]
    strict=lv==shown==attached=="true" and nonempty and l==[0,0,w,h]
    scroll_full=lv==shown==attached=="true" and nonempty and l==[sx,sy,sx+w,sy+h]
    translate=l==[g[0]-ox,g[1]-oy,g[2]-ox,g[3]-oy] if lv==gv=="true" else None
    return {"class":cls,"id":int(id_),"size":[w,h],"scroll":[sx,sy],"local_visible":lv=="true","local":l,"global_visible":gv=="true","global":g,"offset":[ox,oy],"screen":scr,"window":win,"shown":shown=="true","attached":attached=="true","identity_matrix":matrix=="true","clip":clip,"prior_strict_full":strict,"scroll_relative_full_diagnostic":scroll_full,"local_global_translation_matches":translate}
if len(sys.argv)>1 and sys.argv[1]=="selftest":
    x=view("Chip|1|160,140|0,0|true|0,0,160,140|true|500,600,660,740|500,600|500,600|500,600|true|true|true|na")
    assert x["prior_strict_full"] and x["local_global_translation_matches"]
    x=view("Chip|1|160,140|3,-2|true|3,-2,163,138|true|500,600,660,740|497,602|500,600|500,600|true|true|true|na")
    assert not x["prior_strict_full"] and x["scroll_relative_full_diagnostic"] and x["local_global_translation_matches"]
    x=view("Chip|1|160,140|0,0|true|0,0,160,130|true|500,600,660,730|500,600|500,600|500,600|true|true|true|na")
    assert not x["prior_strict_full"] and not x["scroll_relative_full_diagnostic"]
    print("CP_HOME_FONT_GEOM_SELFTEST_PASS");sys.exit(0)
root=Path("evidence");log=(root/"logs/logcat.txt").read_text(errors="replace");inst=(root/"instrumentation.txt").read_text(errors="replace")
samples=[];parents=[];attempts=[];faults=[];done=[]
for m in re.finditer(r"CP_HOME_FONT_GEOM_SAMPLE phase=(\S+) kind=(before|after-fault) seq=(\d+) ns=(\d+) activity=(\d+) key=(\S+) view=(\S+) rootScreen=(\S+) fontMilli=(\d+) pad=(\S+) layout=(\S+) textLength=(\d+) offline=(true|false)",log):
    phase,kind,seq,ns,activity,key,v,rs,font,pad,layout,length,offline=m.groups()
    row={"phase":phase,"kind":kind,"seq":int(seq),"ns":int(ns),"activity":int(activity),"key":key,"view":view(v),"root_screen":ints(rs,2),"font_milli":int(font),"pad":ints(pad,4),"layout":None if layout=="none" else ints(layout,6),"text_length":int(length),"offline":offline=="true","pos":m.start()}
    samples.append(row)
for m in re.finditer(r"CP_HOME_FONT_GEOM_PARENT phase=(\S+) kind=(before|after-fault) seq=(\d+) ns=(\d+) key=(\S+) depth=(\d+) view=(\S+)",log):
    phase,kind,seq,ns,key,depth,v=m.groups()
    parents.append({"phase":phase,"kind":kind,"seq":int(seq),"ns":int(ns),"key":key,"depth":int(depth),"view":view(v),"pos":m.start()})
for m in re.finditer(r"CP_HOME_FONT_GEOM_ATTEMPT phase=(\S+) key=(\S+)",log):attempts.append({"phase":m[1],"key":m[2],"pos":m.start()})
for m in re.finditer(r"CP_HOME_FONT_GEOM_FAULT phase=(\S+) key=(\S+) activity=(\d+) originalFailurePreserved=true",log):faults.append({"phase":m[1],"key":m[2],"activity":int(m[3]),"pos":m.start()})
for m in re.finditer(r"CP_HOME_FONT_GEOM_FAULT_OBSERVED phase=(\S+) samples=7 noInput=true",log):done.append({"phase":m[1],"pos":m.start()})
# Retain observed data before validation. No altered classifications grant PASS.
(root/"geometry.json").write_text(json.dumps({"scope":"diagnostic only; prior strict visibility is unchanged","samples":samples,"parents":parents,"attempts":attempts,"faults":faults,"done":done},indent=2)+"\n")
for marker,rows in [("SAMPLE",samples),("PARENT",parents),("ATTEMPT",attempts),("FAULT",faults),("FAULT_OBSERVED",done)]:
    req(log.count("CP_HOME_FONT_GEOM_"+marker+" ")==len(rows),"all "+marker+" records parsed")
req(samples and not "CP_HOME_FONT_GEOM_DIAGNOSTIC_FAIL" in log,"diagnostic recorded without error")
groups=collections.defaultdict(list)
for x in samples:groups[(x["phase"],x["kind"],x["seq"])].append(x)
req(all([x["key"] for x in rs]==keys and len({(x["ns"],x["activity"]) for x in rs})==1 for rs in groups.values()),"all five original controls in every same-thread sample")
req(all(x["font_milli"]==1300 and x["offline"] and x["view"]["class"]!="none" and x["view"]["local_global_translation_matches"] is not False for x in samples),"actual unchanged config, offline and raw local/global consistency")
for x in samples:
    pp=[p for p in parents if (p["phase"],p["kind"],p["seq"],p["ns"],p["key"])==(x["phase"],x["kind"],x["seq"],x["ns"],x["key"])]
    req(1<=len(pp)<=6 and [p["depth"] for p in pp]==list(range(1,len(pp)+1)) and all(p["pos"]>x["pos"] for p in pp),"bounded actual ancestor sequence "+x["phase"]+"/"+x["kind"]+"/"+str(x["seq"])+"/"+x["key"])
req(all(b[0]["ns"]>a[0]["ns"] for a,b in zip(list(groups.values()),list(groups.values())[1:])),"monotonic raw samples")
before=[k[0] for k in groups if k[1]=="before"]
req(before in (["legacy-general"],["legacy-general","compose-general"]),"ordered original general visits")
for phase in before:
    rs=groups[(phase,"before",1)]
    aa=[a for a in attempts if a["phase"]==phase]
    req(bool(aa) and [a["key"] for a in aa]==keys[:len(aa)] and rs[-1]["pos"]<aa[0]["pos"],"all five observed before strict attempts "+phase)
    ff=[f for f in faults if f["phase"]==phase]
    if not ff:req(len(aa)==5,"complete strict attempts for nonfailed general "+phase)
    else:req(len(ff)==1 and ff[0]["key"]==aa[-1]["key"] and ff[0]["pos"]>aa[-1]["pos"],"first exact failed key retained")
if faults:
    req(len(faults)==len(done)==1 and faults[0]["phase"]==done[0]["phase"]==before[-1],"single actual first fault")
    f=faults[0];phase=f["phase"];after=[groups[(phase,"after-fault",i)] for i in range(1,8)]
    req(len(groups)==len(before)+7 and all(rs[0]["activity"]==f["activity"] for rs in after),"same actual focused activity seven observations")
    req(f["pos"]<after[0][0]["pos"]<after[-1][-1]["pos"]<done[0]["pos"] and all(b[0]["ns"]-a[0]["ns"]>=100_000_000 for a,b in zip(after,after[1:])),"fixed post-fault interval no selected later sample")
    req(not re.search(r"CP_HOME_(?:DOCK_ROUTE_TAP|HOST_PHYSICAL_TAP|SETTINGS_ROW_TAP|SETTINGS_BACK|HOST_MOUNTED)",log[f["pos"]:]),"no further input or mount after fault")
    req("CP_HOME_SETTINGS_ROUTE_FAIL" in inst and "INSTRUMENTATION_CODE: 0" in inst and "CP_HOME_FONT_PASS" not in inst,"original failure and code preserved")
    p=root/"screens/cp-home-font-geometry-first-failure.png"
    req(p.is_file() and p.read_bytes()[:8]==b"\x89PNG\r\n\x1a\n","actual first fault capture")
    print("CP_HOME_FONT_GEOM_FAILURE_DIAGNOSTICS_COMPLETE")
else:
    req(before==["legacy-general","compose-general"] and len(groups)==2 and not done and "CP_HOME_FONT_PASS" in inst and "INSTRUMENTATION_CODE: -1" in inst,"both strict general visits complete, original checker still required")
    print("CP_HOME_FONT_GEOM_SUCCESS_DIAGNOSTICS_COMPLETE")
