#!/usr/bin/env python3
"""Independent replay of exact raw view and text geometry; no synthetic runtime data."""
import math,re,sys,json
from pathlib import Path
ROLES=("language_chip_arabic","language_chip_english","theme_chip_dark","theme_chip_light")
EXPECTED=[(phase,key) for phase in ("legacy-general","compose-general") for key in ROLES]
CHIP="com.google.android.material.chip.Chip"
def req(x,label):
    if not x:raise AssertionError(label)
def ints(s,n):
    a=tuple(map(int,s.split(",")));req(len(a)==n,"integer tuple");return a
def finite(*a):return all(math.isfinite(x) for x in a)
def contains(a,b):return a[0]<=b[0]<b[2]<=a[2] and a[1]<=b[1]<b[3]<=a[3]
def view(s):
    cls,ident,size,scroll,lv,local,gv,glob,offset,screen,window,shown,attached,matrix,clip=s.split("|")
    return dict(cls=cls,ident=int(ident),size=ints(size,2),scroll=ints(scroll,2),lv=lv,local=ints(local,4),gv=gv,glob=ints(glob,4),offset=ints(offset,2),screen=ints(screen,2),window=ints(window,2),shown=shown,attached=attached,matrix=matrix,clip=clip)
def safe(v,state):
    a,vis,outline,anim,clip=state.split(",",4)
    return float(a)==1 and vis=="0" and outline==anim=="false" and clip=="none" and v["shown"]==v["attached"]==v["matrix"]=="true"
def full(v,state,rs,rw):
    w,h=v["size"];sx,sy=v["scroll"];x,y=v["screen"];wx,wy=v["window"];ox,oy=v["offset"]
    g=(x-rs[0],y-rs[1],x-rs[0]+w,y-rs[1]+h)
    return safe(v,state) and v["cls"]==CHIP and w>0 and h>0 and v["lv"]==v["gv"]=="true" and v["local"]==(sx,sy,sx+w,sy+h) and v["glob"]==g and (wx-rw[0],wy-rw[1])==g[:2] and tuple(q+(ox if i%2==0 else oy) for i,q in enumerate(v["local"]))==g
def parent_ok(p,state,pad,g,rs,rw):
    x,y=p["screen"];wx,wy=p["window"];w,h=p["size"];pl,pt,pr,pb=pad
    x-=rs[0];y-=rs[1]
    clip=p["clip"]
    return safe(p,state) and p["gv"]=="true" and contains(p["glob"],g) and (x,y)==(wx-rw[0],wy-rw[1]) and clip in ("true,true","true,false","false,true","false,false") and (not clip.endswith(",true") or (min(pad)>=0 and contains((x+pl,y+pt,x+w-pr,y+h-pb),g)))
def text_state(t):
    w,h=ints(t["size"],2);pl,pt,pr,pb=ints(t["pad"],4);sx,sy=ints(t["scroll"],2)
    et,eb=ints(t["ext"],2);tt,tb=ints(t["total"],2);lw,lh,lines,n=ints(t["layout"],4)
    cw=w-pl-pr;ch=h-pt-pb
    return t["chain"]==t["horizontal"]==t["same"]=="true" and all(t[k]=="false" for k in ("drawableText","spans","marquee","fade","selectable","movement","button")) and float(t["shadow"])==0 and int(t["maxLines"])==1 and int(t["gravity"])==0x800013 and n==int(t["textLength"]) and n>0 and lines==1 and lw==1048576 and lw>cw+1 and min(pl,pt,pr,pb)>=0 and cw>0 and ch>0 and 0<lh<=ch and 0<=sx<=lw-cw and sy==0 and (et,eb)==(pt,pb) and (tt,tb)==(pt+(ch-lh)//2,pb+(ch-lh)//2)
def line_ok(t,a):
    if not text_state(t):return False
    w,h=ints(t["size"],2);pl,pt,pr,pb=ints(t["pad"],4);sx,sy=ints(t["scroll"],2)
    tt,tb=ints(t["total"],2);lw,lh,lines,n=ints(t["layout"],4)
    start,end,visible=ints(a["range"],3)
    left,right,top,bottom=map(float,a["line"].split(","));advance=float(a["advance"]);maximum=float(a["max"]);d=int(a["dir"]);base=int(a["baseline"])
    if not (finite(left,right,top,bottom,advance,maximum) and (start,end,visible)==(0,n,n) and int(a["ell"])==0 and top==0 and bottom==lh and top<base<=bottom and int(t["baseline"])==tt+base and a["normal"]=="true" and ints(a["paragraph"],2)==(0,lw) and d in (-1,1) and 0<=left<right<=lw and advance>0 and maximum>0 and (right==lw if d==-1 else left==0)):return False
    extent=max(advance,maximum)
    l=min(left,right-extent) if d==-1 else left
    r=max(right,left+extent) if d==1 else right
    return pl<=pl+l-sx<pl+r-sx<=w-pr and pt<=tt+top<tt+bottom<=h-pb
def fields(s):
    pairs=[x.split("=",1) for x in s.split()]
    req(all(len(x)==2 for x in pairs) and len({x[0] for x in pairs})==len(pairs),"unique raw fields")
    return dict(pairs)
def verify(log,texts):
    records={}
    for typ in ("VIEW","PARENT","TEXT","LINE"):
        marker="CP_HOME_FONT_COVERAGE_"+typ+" "
        rows=[]
        for m in re.finditer(re.escape(marker)+r"([^\r\n]+)",log):
            f=fields(m[1]);f["_pos"]=m.start();rows.append(f)
        req(log.count(marker)==len(rows),"all raw records parsed "+typ)
        records[typ]=rows
    for typ in ("VIEW","TEXT","LINE"):
        req([(x["phase"],x["key"]) for x in records[typ]]==EXPECTED,"eight ordered exact role records "+typ)
    req(all((x["phase"],x["key"]) in EXPECTED for x in records["PARENT"]),"bounded parent roles")
    out=[]
    for i,k in enumerate(EXPECTED):
        v,t,a=(records[typ][i] for typ in ("VIEW","TEXT","LINE"))
        g=view(v["geom"]);rs=ints(v["rootScreen"],2);rw=ints(v["rootWindow"],2)
        req(full(g,v["state"],rs,rw),"exact full View proof "+str(k))
        pp=[x for x in records["PARENT"] if (x["phase"],x["key"])==k]
        req(1<=len(pp)<=32 and [int(x["depth"]) for x in pp]==list(range(1,len(pp)+1)) and [x["root"] for x in pp]==["false"]*(len(pp)-1)+["true"],"complete ordered ancestor chain "+str(k))
        req(all(parent_ok(view(x["geom"]),x["state"],ints(x["pad"],4),g["glob"],rs,rw) for x in pp),"all ancestor clips and transforms "+str(k))
        root=view(pp[-1]["geom"]);req(root["screen"]==rs and root["window"]==rw,"actual root coordinate mapping "+str(k))
        req(ints(t["size"],2)==g["size"] and ints(t["scroll"],2)==g["scroll"] and line_ok(t,a),"complete actual text advance in clip "+str(k))
        matches=[m for m in texts if (m[1],m[2])==k];req(len(matches)==1,"bind to exact original witness "+str(k));m=matches[0]
        w,h=g["size"];pl,pt,pr,pb=ints(t["pad"],4);lw,lh,lines,n=ints(t["layout"],4)
        x,y=g["screen"];actual_rect=tuple(map(int,re.findall(r"-?\d+",m[13])))
        req(actual_rect==(x,y,x+w,y+h) and tuple(map(int,m.groups()[3:11]))==(n,n,1,0,w-pl-pr,h-pt-pb,lw,lh) and math.isclose(float(m[12]),float(a["line"].split(",")[1])-float(a["line"].split(",")[0]),abs_tol=.125,rel_tol=0),"raw coverage agrees with original actual layout "+str(k))
        req(v["_pos"]<pp[0]["_pos"]<=pp[-1]["_pos"]<m.start()<t["_pos"]<a["_pos"],"same ordered actual observation "+str(k))
        out.append({"phase":k[0],"key":k[1],"view":v,"parents":pp,"text":t,"line":a})
    Path("evidence/coverage.json").write_text(json.dumps(out,indent=2)+"\n")
    print("CP_HOME_FONT_COVERAGE_WITNESS_PASS")
    return set(EXPECTED)
def selftest():
    g=view(CHIP+"|1|180,158|1048495,0|true|1048495,0,1048675,158|true|858,549,1038,707|-1047637,549|858,549|858,549|true|true|true|na")
    state="1.0,0,false,false,none";assert full(g,state,(0,0),(0,0))
    for k,bad in [("local",(1048495,0,1048674,158)),("glob",(858,549,1037,707)),("offset",(-1047636,549)),("matrix","false"),("gv","false"),("screen",(859,549)),("window",(859,549))]:
        assert not full(dict(g,**{k:bad}),state,(0,0),(0,0)),k
    assert not full(g,"1.0,0,true,false,none",(0,0),(0,0))
    assert not full(g,state,(1,0),(0,0))
    p=view("Parent|2|1080,2400|0,0|true|0,0,1080,2400|true|0,0,1080,2400|0,0|0,0|0,0|true|true|true|true,true")
    assert parent_ok(p,state,(0,0,0,0),g["glob"],(0,0),(0,0))
    assert not parent_ok(p,state,(0,0,50,0),g["glob"],(0,0),(0,0))
    assert not parent_ok(dict(p,glob=(0,0,1037,2400)),state,(0,0,0,0),g["glob"],(0,0),(0,0))
    t=dict(size="180,158",pad="49,21,50,21",scroll="1048495,0",ext="21,21",total="56,56",layout="1048576,46,1,4",textLength="4",baseline="90",chain="true",drawableText="false",horizontal="true",maxLines="1",gravity=str(0x800013),same="true",spans="false",marquee="false",fade="false",shadow="0.0",selectable="false",movement="false",button="false")
    a=dict(range="0,4,4",ell="0",line="1048496.0,1048576.0,0,46",baseline="34",advance="80.0",max="80.0",dir="-1",paragraph="0,1048576",normal="true")
    assert line_ok(t,a)
    for k,bad in [("advance","82"),("max","82"),("line","1048494.0,1048576.0,0,46"),("line","1048496,1048576,0,47"),("ell","1"),("range","0,3,3"),("range","0,4,3"),("dir","1"),("normal","false"),("advance","nan")]:
        assert not line_ok(t,dict(a,**{k:bad})),k
    for k,bad in [("scroll","1048494,0"),("scroll","1048495,1"),("layout","1048575,46,1,4"),("total","55,56"),("chain","false"),("horizontal","false"),("drawableText","true"),("marquee","true"),("fade","true"),("button","true"),("same","false"),("spans","true")]:
        assert not line_ok(dict(t,**{k:bad}),a),k
    print("CP_HOME_FONT_COVERAGE_SELFTEST_PASS")
if __name__=="__main__":
    req(sys.argv[1:]==["selftest"],"selftest only")
    selftest()
