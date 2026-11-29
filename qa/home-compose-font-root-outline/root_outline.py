#!/usr/bin/env python3
"""Independent conservative proof of the observed root-only outline."""
import math,re,json,sys
from pathlib import Path
ROOT="com.android.internal.policy.DecorView"
KNOWN_BG={"none","android.graphics.drawable.ColorDrawable","android.graphics.drawable.GradientDrawable"}
def ints(s,n):
    a=tuple(map(int,s.split(",")))
    if len(a)!=n:raise AssertionError("outline integer tuple")
    return a
def inside(o,c):
    return o[0]<=c[0]<c[2]<=o[2] and o[1]<=c[1]<c[3]<=o[3]
def shape_ok(o,c,r):
    if not (math.isfinite(r) and r>=0 and inside(o,c) and r<=min(o[2]-o[0],o[3]-o[1])/2):return False
    i=math.ceil(r)
    return (o[0]+i<=c[0] and c[2]<=o[2]-i) or (o[1]+i<=c[1] and c[3]<=o[3]-i)
def parse(log):
    marker="CP_HOME_FONT_ROOT_OUTLINE "
    rows={}
    fields=set("phase key depth provider background stable origin known rectA rectB outline repeat radius radiusB alpha alphaB canClip empty same size child".split())
    for m in re.finditer(re.escape(marker)+r"([^\r\n]+)",log):
        kv=[s.split("=",1) for s in m[1].split()]
        if any(len(s)!=2 for s in kv) or len(kv)!=len(fields) or {s[0] for s in kv}!=fields:raise AssertionError("exact outline fields")
        d=dict(kv);k=(d["phase"],d["key"],int(d["depth"]))
        if k in rows:raise AssertionError("duplicate outline observation")
        d["_pos"]=m.start();rows[k]=d
    if len(rows)!=log.count(marker):raise AssertionError("all raw outline records parsed")
    return rows
def accepted(p,state,g,rs,rw,x,o):
    if p["cls"]!=ROOT or x["root"]!="true" or p["screen"]!=rs or p["window"]!=rw or p["scroll"]!=(0,0):return False
    a,v,clip,anim,custom=state.split(",",4)
    if not (float(a)==1 and v=="0" and clip=="true" and anim=="false" and custom=="none" and p["shown"]==p["attached"]==p["matrix"]=="true"):return False
    if o["provider"] not in ("background","bounds","padded") or (o["provider"]=="background" and o["background"] not in KNOWN_BG):return False
    if any(o[k]!="true" for k in ("stable","origin","known","rectA","rectB","canClip","same")) or o["empty"]!="false":return False
    ar=ints(o["outline"],4);br=ints(o["repeat"],4);r=float(o["radius"]);rb=float(o["radiusB"]);alpha=float(o["alpha"]);ab=float(o["alphaB"])
    if not (ar==br and r==rb and math.isfinite(alpha) and 0<=alpha<=1 and alpha==ab and ints(o["size"],2)==p["size"] and ints(o["child"],4)==g):return False
    return shape_ok(ar,g,r)
def check_parent(parent_ok,p,state,pad,g,rs,rw,x,outlines,consumed,end_pos):
    if parent_ok(p,state,pad,g,rs,rw):return True
    # Retain the original parent predicate for every other attribute. Only
    # represent its outline bit as accounted for after independent shape proof.
    k=(x["phase"],x["key"],int(x["depth"]))
    o=outlines.get(k)
    if o is None or k in consumed or not x["_pos"]<o["_pos"]<end_pos or not accepted(p,state,g,rs,rw,x,o):return False
    fields=state.split(",",4);fields[2]="false"
    if not parent_ok(p,",".join(fields),pad,g,rs,rw):return False
    consumed.add(k)
    return True
def finish(outlines,consumed):
    if set(outlines)!=consumed:raise AssertionError("all outline records bound to exact actual root and role")
    # On success require at least the exact observed root clipping case to be
    # proved; a run with no such observation is not this specific gate.
    if not consumed or not any(k[:2]==("legacy-general","language_chip_arabic") for k in consumed):raise AssertionError("observed failing root outline proof required")
    Path("evidence/root-outline.json").write_text(json.dumps([outlines[k] for k in sorted(consumed)],indent=2)+"\n")
    print("CP_HOME_FONT_ROOT_OUTLINE_WITNESS_PASS")
def selftest():
    assert shape_ok((0,0,1080,2400),(858,549,1038,707),0)
    assert shape_ok((0,0,1080,2400),(858,549,1038,707),100)
    assert not shape_ok((0,0,1080,2400),(980,0,1080,90),100)
    assert not shape_ok((0,0,1000,2400),(858,549,1038,707),0)
    assert not shape_ok((0,0,1080,2400),(858,549,1038,707),float("nan"))
    assert not shape_ok((0,0,1080,2400),(858,549,1038,707),541)
    assert not shape_ok((0,0,1080,2400),(980,0,1080,100),100.1)
    p=dict(cls=ROOT,screen=(0,0),window=(0,0),scroll=(0,0),size=(1080,2400),shown="true",attached="true",matrix="true")
    x={"root":"true"};g=(858,549,1038,707);state="1.0,0,true,false,none"
    o=dict(provider="background",background="android.graphics.drawable.ColorDrawable",stable="true",origin="true",known="true",rectA="true",rectB="true",outline="0,0,1080,2400",repeat="0,0,1080,2400",radius="100.0",radiusB="100.0",alpha="1.0",alphaB="1.0",canClip="true",empty="false",same="true",size="1080,2400",child="858,549,1038,707")
    assert accepted(p,state,g,(0,0),(0,0),x,o)
    for k,bad in [("provider","unsupported"),("background","arbitrary.AppDrawable"),("rectA","false"),("rectB","false"),("same","false"),("repeat","1,0,1080,2400"),("radiusB","101"),("canClip","false"),("empty","true"),("origin","false"),("stable","false"),("child","858,549,1037,707"),("alpha","nan"),("size","1080,2399")]:
        assert not accepted(p,state,g,(0,0),(0,0),x,dict(o,**{k:bad})),k
    assert not accepted(dict(p,cls="Other"),state,g,(0,0),(0,0),x,o)
    assert not accepted(p,state,g,(0,0),(0,0),{"root":"false"},o)
    assert not accepted(p,"1.0,0,true,false,0,0,1080,2400",g,(0,0),(0,0),x,o)
    assert not accepted(dict(p,scroll=(1,0)),state,g,(0,0),(0,0),x,o)
    print("CP_HOME_FONT_ROOT_OUTLINE_SELFTEST_PASS")
if __name__=="__main__":
    assert sys.argv[1:]==["selftest"]
    selftest()
