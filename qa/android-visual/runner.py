#!/usr/bin/env python3
"""Exact-build Android QA. No real credentials, media downloads or destructive clicks."""
import argparse, hashlib, json, os, pathlib, re, shutil, statistics, subprocess, time
import xml.etree.ElementTree as ET

P = pathlib.Path
PNG = b"\x89PNG\r\n\x1a\n"
BOUNDS = re.compile(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]")
NAV = {"home": ("navigation_home", "الرئيسية"), "categories": ("navigation_categories", "الأقسام"),
       "search": ("navigation_search", "بحث"), "account": ("navigation_profile", "الحساب"),
       "downloads": ("navigation_downloads", "التنزيلات")}

def config(path):
    c = json.loads(P(path).read_text())
    assert c["schema"] == 1
    assert re.fullmatch(r"[1-9][0-9]{0,19}", c["source_run_id"])
    assert re.fullmatch(r"[a-zA-Z0-9_. -]{1,120}", c["artifact_name"])
    assert re.fullmatch(r"[a-zA-Z0-9_.-]{1,120}\.apk", c["apk_name"])
    assert re.fullmatch(r"[0-9a-f]{64}", c["expected_sha256"])
    assert re.fullmatch(r"[0-9a-f]{40}", c["source_commit"])
    assert re.fullmatch(r"[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+", c["package"])
    assert c["scenario"] in ("cinemana", "generic")
    assert c["profile"] in ("all", "visual", "performance")
    assert c["network"] == "offline", "Offline only: real service availability is out of scope"
    assert 1 <= len(c["api_levels"]) <= 3 and all(type(x) is int and 28 <= x <= 36 for x in c["api_levels"])
    for k in ("deep", "video", "layout_variants"):
        assert type(c[k]) is bool
    return c

def digest(p):
    h=hashlib.sha256()
    with p.open("rb") as f:
        for chunk in iter(lambda: f.read(1024*1024), b""):
            h.update(chunk)
    return h.hexdigest()

def verify(c, directory, out):
    d=P(directory); out=P(out); out.mkdir(parents=True,exist_ok=True)
    p=d/c["apk_name"]
    actual=digest(p)
    if actual != c["expected_sha256"]:
        raise RuntimeError("APK SHA256 mismatch: "+actual)
    manifest=d/"SHA256SUMS.txt"
    if not manifest.is_file() or not any(l.split()[:2]==[actual,c["apk_name"]] or l.split()[:2]==[actual,"*"+c["apk_name"]] for l in manifest.read_text().splitlines()):
        raise RuntimeError("Missing or inconsistent original checksum manifest")
    commit=(d/"SOURCE_COMMIT.txt").read_text().strip()
    if commit!=c["source_commit"]: raise RuntimeError("Source commit mismatch")
    identity={"sha256":actual,"bytes":p.stat().st_size,"source_run_id":c["source_run_id"],"source_commit":commit,"apk_name":p.name,"package":c["package"]}
    (out/"identity.json").write_text(json.dumps(identity,indent=2)+"\n")
    print("EXACT_APK_VERIFIED",actual,flush=True)
    return p

def norm(s):
    return re.sub(r"[\u064b-\u065f\u0670\u0640]", "", s or "").strip().casefold().translate(str.maketrans("أإآى","اااي"))

def center(n):
    m=BOUNDS.fullmatch(n.get("bounds",""))
    if m:
        x1,y1,x2,y2=map(int,m.groups())
        if x2>x1 and y2>y1: return ((x1+x2)//2,(y1+y2)//2)
    return None

def select(root, package, ids=(), labels=(), allow=()):
    """Select by actual ID first, then normalized exact text or description; climb to clickable ancestor."""
    if root is None: return None
    nodes=list(root.iter("node"))
    parents={child: parent for parent in root.iter() for child in parent}
    packages=(package,)+tuple(allow)
    def clickable(n):
        while n is not None and n.tag=="node":
            if n.get("package") not in packages: return None
            if n.get("enabled")=="false": return None
            if n.get("clickable")=="true" and center(n): return n
            n=parents.get(n)
        return None
    for rid in ids:
        for n in nodes:
            if n.get("package") in packages and n.get("resource-id","").split("/")[-1]==rid:
                target=clickable(n)
                if target is not None: return target
    for label in labels:
        for n in nodes:
            if n.get("package") in packages and norm(label) in (norm(n.get("text")),norm(n.get("content-desc"))):
                target=clickable(n)
                if target is not None: return target
    return None

def parse_start(s):
    def field(name):
        m=re.search(r"^"+re.escape(name)+r":\s*(\d+)",s,re.M)
        return int(m.group(1)) if m else None
    return {k:field(k) for k in ("TotalTime","WaitTime","ThisTime")}

def parse_gfx(s):
    result={}
    for label, pattern in {
        "frames":r"Total frames rendered:\s*(\d+)",
        "janky_frames":r"Janky frames:\s*(\d+)",
        "p50_ms":r"50th percentile:\s*([\d.]+)ms",
        "p90_ms":r"90th percentile:\s*([\d.]+)ms",
        "p95_ms":r"95th percentile:\s*([\d.]+)ms",
        "p99_ms":r"99th percentile:\s*([\d.]+)ms"}.items():
        m=re.search(pattern,s)
        if m: result[label]=float(m.group(1)) if "." in m.group(1) else int(m.group(1))
    if result.get("frames") and "janky_frames" in result:
        result["janky_percent"]=round(100*result["janky_frames"]/result["frames"],2)
    return result

class QA:
    def __init__(self,c,apk,out,mode):
        self.c=c; self.apk=P(apk).resolve(); self.out=P(out); self.out.mkdir(parents=True,exist_ok=True)
        self.mode=mode; self.pkg=c["package"]; self.events=[]; self.checks=[]; self.seq=0; self.launcher=None
        self.starts=[]; self.metrics={}
        for name in ("screens","trees","video","logs","metrics"): (self.out/name).mkdir(exist_ok=True)
    def adb(self,*args,timeout=35,check=True):
        r=subprocess.run(["adb",*map(str,args)],capture_output=True,timeout=timeout)
        if check and r.returncode: raise RuntimeError("ADB failed: "+" ".join(args[:3])+" "+r.stderr.decode(errors="replace")[-400:])
        return r.stdout
    def shell(self,*args,**kwargs):
        return self.adb("shell",*args,**kwargs).decode(errors="replace")
    def write(self,path,data):
        p=self.out/path
        if isinstance(data,bytes): p.write_bytes(data)
        else: p.write_text(data,encoding="utf-8")
    def event(self,event,**kw):
        d={"event":event,"at":time.time(),**kw}; self.events.append(d)
        self.write("events.json",json.dumps(self.events,ensure_ascii=False,indent=2))
        print(json.dumps(d,ensure_ascii=False),flush=True)
    def check(self,name,state,detail=""):
        self.checks.append({"name":name,"state":state,"detail":detail})
        self.event("check",name=name,state=state,detail=detail)
    def tree(self):
        for attempt in range(2):
            try:
                self.shell("uiautomator","dump","/sdcard/cp-qa.xml",timeout=25)
                raw=self.adb("exec-out","cat","/sdcard/cp-qa.xml")
                root=ET.fromstring(raw)
                return raw,root
            except Exception as e: self.event("tree_retry",attempt=attempt+1,error=str(e))
        return b"",None
    def focus(self):
        s=self.shell("dumpsys","window",check=False)
        return "\n".join(l.strip() for l in s.splitlines() if "mCurrentFocus" in l or "mFocusedApp" in l)
    def labels(self,root):
        return sorted({n.get("text") or n.get("content-desc") for n in root.iter("node") if n.get("package")==self.pkg and (n.get("text") or n.get("content-desc"))}) if root is not None else []
    def snap(self,name,delay=1.2):
        time.sleep(delay); self.seq+=1; key=f"{self.seq:03d}-{name}"
        image=self.adb("exec-out","screencap","-p",timeout=30)
        if not image.startswith(PNG): raise RuntimeError("screencap returned no PNG")
        self.write(f"screens/{key}.png",image)
        raw,root=self.tree()
        self.write(f"trees/{key}.xml",raw)
        self.event("capture",name=key,focus=self.focus(),labels=self.labels(root),tree=bool(raw))
        return root
    def tap(self,ids=(),labels=(),allow=(),root=None):
        if root is None: _,root=self.tree()
        n=select(root,self.pkg,ids,labels,allow)
        if n is None:
            self.event("target_not_found",ids=list(ids),labels=list(labels)); return False
        x,y=center(n)
        self.shell("input","tap",str(x),str(y))
        self.event("tap",id=n.get("resource-id",""),label=n.get("text") or n.get("content-desc") or "",x=x,y=y)
        return True
    def back(self): self.shell("input","keyevent","4"); time.sleep(.7)
    def scroll(self):
        s=self.shell("wm","size")
        sizes=re.findall(r"(\d+)x(\d+)",s)
        w,h=map(int,sizes[-1]) if sizes else (1080,2400)
        if "rotation=1" in self.shell("dumpsys","input",check=False): w,h=min(w,h),max(w,h)
        self.shell("input","swipe",str(w//2),str(int(h*.75)),str(w//2),str(int(h*.32)),"450")
        time.sleep(.7)
    def start(self,force=True,record=False):
        if force: self.shell("am","force-stop",self.pkg)
        s=self.shell("am","start","-W","-n",self.launcher,timeout=90)
        self.event("launch",result=s)
        if "Status: ok" not in s: raise RuntimeError("Launcher did not start")
        if record: self.starts.append(parse_start(s))
        return s
    def setup(self):
        self.shell("svc","wifi","disable",check=False); self.shell("svc","data","disable",check=False)
        self.shell("cmd","connectivity","airplane-mode","enable",check=False)
        airplane=self.shell("settings","get","global","airplane_mode_on",check=False).strip()
        self.event("network",policy="offline",airplane_mode=airplane,service_failure_not_app_defect=True)
        if airplane!="1": raise RuntimeError("Could not verify airplane mode on clean emulator")
        for name,args in {"device":("getprop",),"screen":("wm","size"),"density":("wm","density"),"connectivity":("dumpsys","connectivity")}.items():
            self.write(f"logs/{name}.txt",self.shell(*args,check=False))
        self.adb("logcat","-c",check=False)
        res=self.adb("install","-r",str(self.apk),timeout=180).decode(errors="replace")
        if "Success" not in res: raise RuntimeError("Install failed: "+res)
        self.check("install","PASS",res.strip())
        s=self.shell("cmd","package","resolve-activity","--brief",self.pkg).strip()
        self.launcher=s.splitlines()[-1]
        if not self.launcher.startswith(self.pkg+"/"): raise RuntimeError("No matching launcher: "+s)
        self.start()
        time.sleep(3)
        _,root=self.tree()
        for _ in range(3):
            if not self.tap(("permission_deny_button",),("Don't allow","عدم السماح"),("com.google.android.permissioncontroller","com.android.permissioncontroller"),root=root): break
            time.sleep(1); _,root=self.tree()
        if self.pkg not in self.focus(): raise RuntimeError("Expected app not foreground after launch")
        self.check("foreground_launch","PASS",self.focus())
    def open_tab(self,key):
        rid,label=NAV[key]
        _,root=self.tree()
        # Home can already be selected; avoid requiring clickable on selected item.
        if key=="home" and root is not None and any(n.get("resource-id","").endswith("/navigation_home") and n.get("selected")=="true" for n in root.iter("node")): return True
        if self.tap((rid,), (label,"Downloads") if key=="downloads" else (label,), root=root):
            time.sleep(1.5); return True
        self.start(); time.sleep(2)
        if key=="home": return self.pkg in self.focus()
        return self.tap((rid,), (label,"Downloads") if key=="downloads" else (label,))
    def route(self,key,name,expect=()):
        if not self.open_tab(key):
            self.check(name,"BLOCKED","Selector unavailable"); return None
        root=self.snap(name,2)
        labels=self.labels(root)
        state="PASS" if (self.pkg in self.focus() and (not expect or any(norm(t) in norm(l) for t in expect for l in labels))) else "REVIEW"
        self.check(name,state,"Visible route markers: "+", ".join(labels[:25]))
        return root
    def account_child(self,name,ids,labels,deep=False):
        if not self.open_tab("account"):
            self.check(name,"BLOCKED","Account tab unavailable"); return
        if not self.tap(ids,labels):
            self.check(name,"BLOCKED","Menu item unavailable"); return
        root=self.snap(name,2)
        if self.pkg not in self.focus():
            self.check(name,"BLOCKED","External screen; no further interaction"); self.start(); return
        self.check(name,"REVIEW","Inspect actual screenshot and hierarchy")
        if deep:
            self.scroll(); self.snap(name+"-scroll",1)
        self.back(); self.start(); time.sleep(1)
    def downloads(self,name="downloads"):
        root=self.route("downloads",name,("لا توجد تنزيلات","آخر قراءة من محرك التنزيل","صفحة"))
        if root is not None:
            if self.tap((),("تحديث",),root=root): self.snap(name+"-refresh",2)
            if not self.tap((),("إغلاق",)): self.back()
            self.snap(name+"-back",1)
    def visual(self):
        self.snap("launch-home")
        if self.c["scenario"]=="generic":
            self.scroll(); self.snap("launcher-scroll"); self.back(); self.snap("back")
            self.check("generic_exploration","REVIEW","Only launcher and safe scroll/back; custom selectors required for deeper app-specific coverage")
            return
        self.downloads()
        self.route("categories","categories")
        root=self.route("search","search",("التصفية","نتائج البحث","ابحث"))
        if root is not None and self.c["deep"]:
            if self.tap(("search_src_text",),(),root=root):
                self.shell("input","text","QA_TEST")
                self.snap("search-typed-keyboard",2); self.back(); self.snap("search-typed",1)
            if self.tap(("search_adv_filter",),("التصفية",)):
                self.snap("search-filters",2); self.scroll(); self.snap("search-filters-scroll"); self.back()
            else: self.check("search-filters","BLOCKED","Filter selector not available")
        self.route("account","account",("الاعدادات","حسابي","القوائم"))
        if self.c["deep"]:
            self.scroll(); self.snap("account-scroll")
            for name,ids,labels,deep in [
                ("settings",("profile_app_settings_item",),("الاعدادات",),True),
                ("notifications",("profile_notification_item",),("الاشعارات",),True),
                ("subscriptions",("profile_subscriptions_item",),("الإشتراكات",),False),
                ("lists",("profile_favorites_item",),("القوائم",),True),
                ("legacy-downloads",("profile_downloads_item",),("التحميلات",),True),
                ("profile-edit-readonly",("profile_edit_button",),("تعديل",),False)]:
                self.account_child(name,ids,labels,deep)
            self.check("destructive_actions","NOT_TESTED","Cache cleanup, repair, update installation, login, purchases and real downloads deliberately excluded")
        if self.c["layout_variants"]: self.variants()
        if self.c["video"]:
            self.record("navigation-downloads",lambda:(self.open_tab("downloads"),time.sleep(3),self.tap((),("تحديث",)),time.sleep(2),self.tap((),("إغلاق",))))
            self.record("account-settings",lambda:(self.open_tab("account"),time.sleep(2),self.tap(("profile_app_settings_item",),("الاعدادات",)),time.sleep(2),self.scroll()))
        self.start(); self.snap("final-home")
    def variants(self):
        size=self.shell("wm","size"); density=self.shell("wm","density")
        font=self.shell("settings","get","system","font_scale").strip()
        auto=self.shell("settings","get","system","accelerometer_rotation").strip()
        rot=self.shell("settings","get","system","user_rotation").strip()
        try:
            self.shell("settings","put","system","font_scale","1.3"); self.start(); self.snap("font-130-home")
            self.downloads("font-130-downloads")
            self.shell("settings","put","system","font_scale",font if font not in ("","null") else "1.0")
            self.shell("wm","size","720x1600"); self.shell("wm","density","280")
            self.start(); self.snap("compact-home"); self.downloads("compact-downloads")
            self.shell("wm","size","reset"); self.shell("wm","density","reset")
            self.shell("settings","put","system","accelerometer_rotation","0")
            self.shell("settings","put","system","user_rotation","1"); self.start()
            self.snap("landscape-home",2); self.downloads("landscape-downloads")
            self.check("layout_variants","REVIEW","Inspect screenshots; a portrait-locked activity may not rotate")
        finally:
            self.shell("wm","size","reset",check=False); self.shell("wm","density","reset",check=False)
            for key,value,default in [("font_scale",font,"1.0"),("accelerometer_rotation",auto,"0"),("user_rotation",rot,"0")]:
                self.shell("settings","put","system",key,value if value not in ("","null") else default,check=False)
            self.event("layout_restored",original_size=size.strip(),original_density=density.strip())
            self.start(); time.sleep(2)
    def record(self,name,action):
        self.start(); time.sleep(1)
        remote="/sdcard/cp-qa-"+name+".mp4"
        self.shell("rm","-f",remote,check=False)
        local=self.out/"video"/(name+".mp4")
        with (self.out/"logs"/(name+"-recorder.txt")).open("wb") as log:
            proc=subprocess.Popen(["adb","shell","screenrecord","--bit-rate","3000000","--time-limit","25",remote],stdout=log,stderr=subprocess.STDOUT)
            try:
                time.sleep(1.5)
                try: action()
                except Exception as e: self.event("video_action_error",name=name,error=str(e))
                try: proc.wait(timeout=35)
                except subprocess.TimeoutExpired:
                    self.shell("pkill","-INT","screenrecord",check=False)
                    try: proc.wait(timeout=5)
                    except subprocess.TimeoutExpired: proc.kill(); proc.wait()
            finally:
                if proc.poll() is None: proc.kill(); proc.wait()
        try:
            self.adb("pull",remote,str(local),timeout=90)
            if local.stat().st_size<1024: raise RuntimeError("Video too small")
            if shutil.which("ffprobe"):
                meta=subprocess.run(["ffprobe","-v","error","-show_streams","-show_format","-of","json",str(local)],capture_output=True,check=True)
                self.write("video/"+name+".json",meta.stdout)
                if not any(s.get("codec_type")=="video" for s in json.loads(meta.stdout)["streams"]): raise RuntimeError("No video stream")
            self.check("video-"+name,"PASS","Recorded actual emulator screen")
        except Exception as e:
            self.check("video-"+name,"BLOCKED",str(e))
        finally: self.shell("rm","-f",remote,check=False)
    def performance(self):
        # Separate runner/job: no screenrecord or screencap in this phase.
        for i in range(3): self.start(record=True); time.sleep(2)
        self.write("metrics/cold-start.json",json.dumps(self.starts,indent=2))
        cold=[x["TotalTime"] for x in self.starts if x["TotalTime"] is not None]
        self.metrics["cold_start_ms"]={"samples":cold,"median":statistics.median(cold) if cold else None}
        self.write("metrics/memory-before.txt",self.shell("dumpsys","meminfo",self.pkg,check=False))
        self.shell("dumpsys","gfxinfo",self.pkg,"reset",check=False)
        if self.c["scenario"]=="cinemana":
            # Coordinates resolved from actual UI before timing; no hierarchy dumps or screen recordings during timed cycles.
            _,root=self.tree()
            coords={}
            for k in ("search","account","categories","home"):
                rid,label=NAV[k]; n=select(root,self.pkg,(rid,),(label,))
                if n is not None: coords[k]=center(n)
                elif root is not None:
                    n=next((x for x in root.iter("node") if x.get("package")==self.pkg and x.get("resource-id","").endswith("/"+rid)),None)
                    if n is not None and center(n): coords[k]=center(n)
            order=[k for k in ("search","account","categories","home") if k in coords]
            self.event("performance_route_coordinates",coordinates=coords,order=order)
            self.shell("dumpsys","gfxinfo",self.pkg,"reset",check=False)
            t=time.monotonic()
            for _ in range(3):
                for key in order:
                    x,y=coords[key]; self.shell("input","tap",str(x),str(y)); time.sleep(.7)
            self.metrics["navigation"]={"cycles":3,"taps":3*len(order),"wall_seconds":round(time.monotonic()-t,3),"includes_adb_and_waits":True}
            self.check("navigation_workload","PASS" if len(order)>=3 else "BLOCKED","Coordinates resolved from live hierarchy; no screenshots/video while measuring")
        else: time.sleep(8); self.check("navigation_workload","NOT_TESTED","Generic app has no declared route selectors")
        for name,args in {"gfxinfo":("dumpsys","gfxinfo",self.pkg),"framestats":("dumpsys","gfxinfo",self.pkg,"framestats"),"memory-after":("dumpsys","meminfo",self.pkg),"cpuinfo":("dumpsys","cpuinfo"),"processes":("ps","-A")}.items():
            raw=self.shell(*args,timeout=60,check=False)
            self.write(f"metrics/{name}.txt",raw)
            if name=="gfxinfo": self.metrics["gfxinfo_first_report"]=parse_gfx(raw)
        self.metrics["caveat"]="Emulator software GPU, offline empty data; not a real phone benchmark or proof of release performance. Inspect raw per-process graphics reports."
        self.write("metrics/summary.json",json.dumps(self.metrics,indent=2))
        self.check("performance_capture","PASS","Raw startup, graphics, memory and CPU reports; inspect metrics before drawing conclusions")
    def finish(self):
        for name,cmd in {"crash":("logcat","-d","-b","crash"),"logcat":("logcat","-d","-t","3500"),"last-anr":("shell","dumpsys","activity","lastanr"),"activity":("shell","dumpsys","activity","activities"),"processes":("shell","ps","-A")}.items():
            try: self.write(f"logs/{name}.txt",self.adb(*cmd,timeout=45,check=False))
            except Exception as e: self.event("diagnostic_error",name=name,error=str(e))
        crash=self.out/"logs/crash.txt"; anr=self.out/"logs/last-anr.txt"
        crash_txt=crash.read_text(errors="replace") if crash.exists() else ""
        anr_txt=anr.read_text(errors="replace") if anr.exists() else ""
        crash_hit=re.search(r"Process:\s*"+re.escape(self.pkg)+r"(?:[: ,\n]|$)",crash_txt)
        anr_hit=self.pkg in anr_txt
        self.check("app_crash_buffer","FAIL" if crash_hit else ("PASS" if crash.exists() else "BLOCKED"),"Target package crash marker" if crash_hit else "No target package marker in captured crash buffer")
        self.check("app_last_anr","FAIL" if anr_hit else ("PASS" if anr.exists() else "BLOCKED"),"Target package in last ANR" if anr_hit else "No target package marker in last ANR snapshot; not exhaustive")
        self.write("checks.json",json.dumps(self.checks,ensure_ascii=False,indent=2))
        lines=["# CP Android QA — "+self.mode,"","Exact original APK; clean emulator, offline. Content service availability is excluded.","","PASS = observed check; REVIEW = inspect evidence; BLOCKED/NOT_TESTED = not demonstrated.","","| Check | State | Evidence |","|---|---|---|"]
        for x in self.checks: lines.append("| "+x["name"]+" | "+x["state"]+" | "+x["detail"].replace("|","/").replace("\n"," ")[:500]+" |")
        lines+=["","## Original screen captures"]+["- ["+p.name+"](screens/"+p.name+")" for p in sorted((self.out/"screens").glob("*.png"))]+["","## Video recordings"]+["- ["+p.name+"](video/"+p.name+")" for p in sorted((self.out/"video").glob("*.mp4"))]+["","## Limits","No real accounts, service calls, downloads, purchases, external network or pixel-perfect assertions. Missing UI selectors are reported, not fabricated. Performance is emulator-only."]
        self.write("REPORT.md","\n".join(lines)+"\n")
        return any(x["state"]=="FAIL" for x in self.checks)

def self_test():
    root=ET.fromstring('<hierarchy><node package="com.test.app" resource-id="com.test.app:id/parent" enabled="true" clickable="true" bounds="[0,0][100,100]"><node package="com.test.app" text="الإعدادات" enabled="true" clickable="false" bounds="[10,10][50,50]"/></node><node package="other" text="OK" enabled="true" clickable="true" bounds="[0,0][20,20]"/></hierarchy>')
    assert center(select(root,"com.test.app",labels=("الاعدادات",)))==(50,50)
    assert center(select(root,"com.test.app",ids=("parent",)))==(50,50)
    assert select(root,"com.test.app",labels=("OK",)) is None
    assert parse_start("TotalTime: 42\nWaitTime: 43\n")["TotalTime"]==42
    assert parse_gfx("Total frames rendered: 100\nJanky frames: 20 (20%)\n95th percentile: 38ms")["janky_percent"]==20
    print("SELF_TEST_PASS")

def main():
    p=argparse.ArgumentParser()
    p.add_argument("mode",choices=("prepare","verify","self-test","visual","performance"))
    p.add_argument("--config",default="qa/android-visual/config.json"); p.add_argument("--candidate",default="candidate")
    p.add_argument("--out",default="evidence"); args=p.parse_args()
    if args.mode=="self-test": self_test(); return
    c=config(args.config)
    if args.mode=="prepare":
        modes=["visual","performance"] if c["profile"]=="all" else [c["profile"]]
        outputs={"run_id":c["source_run_id"],"artifact_name":c["artifact_name"],"modes":json.dumps(modes,separators=(",",":")),"apis":json.dumps(c["api_levels"],separators=(",",":"))}
        with open(os.environ["GITHUB_OUTPUT"],"a") as f:
            for k,v in outputs.items(): f.write(k+"="+v+"\n")
        return
    apk=verify(c,args.candidate,args.out)
    if args.mode=="verify": return
    qa=QA(c,apk,args.out,args.mode)
    error=None
    try:
        qa.setup()
        if args.mode=="visual": qa.visual()
        else: qa.performance()
    except Exception as e:
        error=e; qa.check("execution","FAIL",str(e))
    finally:
        failed=qa.finish()
    if error or failed: raise SystemExit(1)

if __name__=="__main__": main()
