#!/usr/bin/env python3
"""Independent numerical checks; original settings checker is also required."""
import math,re,sys,json,struct
from pathlib import Path
def req(ok,label):
    print(label,bool(ok))
    if not ok:raise AssertionError(label)
rect_re=r"Rect\((-?\d+), (-?\d+) - (-?\d+), (-?\d+)\)"
def rect(s):
    m=re.fullmatch(rect_re,s)
    assert m,s
    return tuple(map(int,m.groups()))
def contains(a,b):return a[0]<=b[0]<b[2]<=a[2] and a[1]<=b[1]<b[3]<=a[3]
def target_ok(r,a,d,minimum):
    return d>0 and minimum==math.ceil(48*d/160) and contains(a,r) and r[2]-r[0]>=minimum and r[3]-r[1]>=minimum
def text_ok(length,end,lines,ell,cw,ch,lw,lh,maxline):
    return length>0 and end==length and lines>0 and ell==0 and cw>0 and ch>0 and 0<lw<=cw+1 and 0<lh<=ch+1 and math.isfinite(maxline) and 0<=maxline<=cw+1
if len(sys.argv)>1 and sys.argv[1]=="selftest":
    assert rect("Rect(0, 1 - 120, 122)")==(0,1,120,122)
    assert target_ok((0,0,120,120),(0,0,500,150),400,120)
    assert not target_ok((0,0,119,120),(0,0,500,150),400,120)
    assert not target_ok((-1,0,120,120),(0,0,500,150),400,120)
    assert text_ok(12,12,1,0,200,40,200,39,180.5)
    assert not text_ok(12,11,1,0,200,40,200,39,180.5)
    assert not text_ok(12,12,1,1,200,40,200,39,180.5)
    assert not text_ok(12,12,1,0,200,40,200,45,180.5)
    print("CP_HOME_FONT_CHECK_SELFTEST_PASS")
    sys.exit(0)
root=Path("evidence")
log=(root/"logs/logcat.txt").read_text(errors="replace")
inst=(root/"instrumentation.txt").read_text(errors="replace")
marker="CP_HOME_FONT_PASS scale=1300 dockFrames=9 targets=45 textViews=22 captures=14 inputs=12 rollback=verified"
req(log.count(marker)==inst.count(marker)==1 and "INSTRUMENTATION_CODE: -1" in inst,"exact enlarged runtime marker")
req((root/"fresh-install.txt").read_text().strip()=="fresh_app_absent=true","fresh target")
req(all(abs(float((root/f"font-scale-{x}.txt").read_text())-1.3)<.001 for x in ("before","after")),"unchanged test-only system font scale")
req(all(float((root/"logs"/(k+s+".txt")).read_text())==1 for k in ("animator_duration_scale","window_animation_scale","transition_animation_scale") for s in ("",".final")),"system animation policy unchanged")
stages=[
("settings-legacy-home","legacy","home"),("settings-legacy-account","legacy","account"),
("settings-legacy-return","legacy","account"),("settings-legacy-home-return","legacy","home"),
("settings-mounted","compose","home"),("settings-compose-account","compose","account"),
("settings-compose-return","compose","account"),("settings-compose-home-return","compose","home"),
("settings-restored","legacy","home")]
keys=["home","categories","search","downloads","account"]
labels=["الرئيسية","الأقسام","بحث","التنزيلات","الحساب"]
matches=list(re.finditer(r"CP_HOME_FONT_TARGET stage=(\S+) mode=(\w+) key=(\w+) label=(\S+) selected=(true|false) clickable=(true|false) action=(true|false) densityDpi=(\d+) minPx=(\d+) rect=(Rect\([^)]*\)) area=(Rect\([^)]*\))",log))
req(len(matches)==45,"45 actual accessible targets")
targets={}
for i,(stage,mode,selected) in enumerate(stages):
    rows=matches[5*i:5*i+5]
    boxes=[]
    for m,k,label in zip(rows,keys,labels):
        s,mo,key,lab,sel,click,act,d,minimum,b,a=m.groups()
        req((s,mo,key,lab,sel)==(stage,mode,k,label,str(k==selected).lower()),"actual semantic label and selected state "+stage+"/"+k)
        req(k==selected or click==act=="true","unselected actual action "+k)
        req(target_ok(rect(b),rect(a),int(d),int(minimum)),"full visible 48dp target "+k)
        boxes.append(rect(b))
    req(len({m[11] for m in rows})==len({m[8] for m in rows})==1 and all(boxes[j-1][0]>=boxes[j][2] for j in range(1,5)),"one RTL surface, disjoint targets")
    targets[stage]=boxes
    # The original route geometry, not a second synthetic representation.
    pat=r"CP_HOME_(?:DOCK_ROUTE|HOST)_FRAME stage="+re.escape(stage)+r" selected=\w+ .*bounds=(.*)$"
    original=re.findall(pat,log,re.M)
    req(len(original)==1 and [rect(m[0]) for m in re.finditer(r"(Rect\([^)]*\))",original[0])]==boxes,"same original observed dock bounds "+stage)
captures=["legacy-profile","legacy-list","legacy-general","legacy-list-return","legacy-account-return","legacy-home-return","mounted","compose-profile","compose-list","compose-general","compose-list-return","compose-account-return","compose-home-return","rollback"]
expected_text=[]
for p in captures:
    if p.endswith("-profile") or p.endswith("-account-return"):expected_text.append((p,"profile-settings"))
    elif p.endswith("-general"):expected_text.extend((p,k) for k in ("language_chip_arabic","language_chip_english","theme_chip_dark","theme_chip_light","settings_seek_period"))
    elif p.endswith("-list") or p.endswith("-list-return"):expected_text.extend((p,k) for k in ("general-row","download-count"))
texts=list(re.finditer(r"CP_HOME_FONT_TEXT phase=(\S+) key=(\S+) fontMilli=(\d+) length=(\d+) end=(\d+) lines=(\d+) ellipsis=(\d+) contentW=(-?\d+) contentH=(-?\d+) layoutW=(\d+) layoutH=(\d+) maxLine=(\S+) rect=(Rect\([^)]*\))",log))
req(len(expected_text)==22 and [(m[1],m[2]) for m in texts]==expected_text,"22 exact ordered original text layouts")
for m in texts:
    req(m[3]=="1300" and text_ok(*map(int,m.groups()[3:11]),float(m[12])),"complete actual text layout "+m[1]+"/"+m[2])
    r=rect(m[13]);req(r[2]-r[0]>=int(m[8]) and r[3]-r[1]>=int(m[9]),"measured visible view bounds")
configs=list(re.finditer(r"CP_HOME_FONT_CONFIG phase=(\S+) component=(home|settings) activity=(\d+) fontMilli=(\d+) decorFontMilli=(\d+) densityDpi=(\d+) offline=(true|false)",log))
expected_config={("dock-"+s,"home") for s,_,_ in stages}
for p in captures:expected_config.add(("capture-"+p,"settings" if p.endswith(("-list","-general","-list-return")) else "home"))
for mode in ("legacy","compose"):
    for p in ("dock-account","settings","dock-home"):expected_config.add(("input-"+mode+"-"+p,"home"))
    for p in ("general","back-general","back-list"):expected_config.add(("input-"+mode+"-"+p,"settings"))
req(len(configs)==35 and {(m[1],m[2]) for m in configs}==expected_config,"35 exact configuration/offline observations")
req(all(m[4]==m[5]=="1300" and int(m[6])>0 and m[7]=="true" for m in configs),"actual activity and decor enlarged and offline")
req(len({m[3] for m in configs if m[2]=="home"})==1 and len({m[3] for m in configs if m[2]=="settings"})==2,"same Home, two original SettingsActivity instances")
cfg={m[1]:m for m in configs}
for stage,_,_ in stages:
    rr=[m for m in matches if m[1]==stage]
    req(cfg["dock-"+stage].start()<rr[0].start() and all(m[8]==cfg["dock-"+stage][6] for m in rr),"actual configuration before dock target records")
for p in captures:
    m=re.search(r"CP_HOME_SETTINGS_CAPTURE_CLEAR label="+re.escape(p)+r"(?=\s|$)",log)
    req(m is not None and cfg["capture-"+p].start()<m.start() and all(cfg["capture-"+p].start()<t.start()<m.start() for t in texts if t[1]==p),"actual configuration and text preceding capture "+p)
    b=(root/"screens"/("cp-home-settings-"+p+".png")).read_bytes()[:24]
    req(b[:8]==b"\x89PNG\r\n\x1a\n" and b[12:16]==b"IHDR" and min(struct.unpack(">II",b[16:24]))>0,"actual PNG "+p)
# Each guard precedes the specific physical input, not simply an unordered count.
inputs=[]
for mode in ("legacy","compose"):
    prefix="CP_HOME_DOCK_ROUTE_TAP" if mode=="legacy" else "CP_HOME_HOST_PHYSICAL_TAP"
    for target in ("account","home"):
        found=list(re.finditer(prefix+r" key="+target+r" .*once=true",log))
        req(len(found)==1,"exact physical dock input")
        inputs.append((f"input-{mode}-dock-{target}",found[0]))
    for target in ("settings","general"):
        found=re.search(r"CP_HOME_SETTINGS_ROW_TAP mode="+mode+r" target="+target+r" .*once=true",log);req(found is not None,"actual row input")
        inputs.append((f"input-{mode}-{target}",found))
    for phase in ("general","list"):
        found=re.search(r"CP_HOME_SETTINGS_BACK mode="+mode+r" phase="+phase+r" once=true",log);req(found is not None,"actual Back input")
        inputs.append((f"input-{mode}-back-{phase}",found))
for p,m in inputs:
    start=cfg[p].start()
    req(start<m.start() and not any(start<x.start()<m.start() for x in configs),"input guard directly precedes "+p)
# Independent monotonic ordering; existing offline verifier checks raw shell predicate for all three groups.
def ns(name):return int((root/name).read_text().strip())
def samples(group):return [json.loads(p.read_text()) for p in sorted((root/group).glob("sample-*.json"))]
before,middle,after=[samples(g) for g in ("offline-before-install","offline","offline-after-runtime")]
req(len(before)>=3 and len(middle)>=3 and len(after)>=3 and before[-1]["end_ns"]<ns("install-start.ns")<middle[0]["start_ns"]<middle[-1]["end_ns"]<ns("preflight/instrumentation-start.txt")<ns("runtime-return.ns")<after[0]["start_ns"],"offline observations bracket install and runtime")
req(not (root/"logs/crash.txt").read_text(errors="replace").strip() and "<no ANR has occurred since boot>" in (root/"logs/last-anr.txt").read_text(errors="replace"),"clean crash and ANR")
req(not any(p.suffix.lower() in (".mp4",".webm") for p in root.rglob("*")),"no video")
print("CP_HOME_FONT_WITNESS_PASS")
