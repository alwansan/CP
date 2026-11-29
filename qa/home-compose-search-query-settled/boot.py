#!/usr/bin/env python3
"""Read-only cold-boot witness: no key input, unlock, ANR recovery or app start."""
import importlib.util,json,re,subprocess,sys,time
from pathlib import Path
SOURCE=Path("qa/home-compose-nested-reselect/preflight.py")
spec=importlib.util.spec_from_file_location("original_preflight",SOURCE)
pre=importlib.util.module_from_spec(spec);spec.loader.exec_module(pre)
ROOT=Path("evidence/cold-boot/readiness")
BUDGET=90
MAX=40
HIST=re.compile(r"(?m)^(\s*)\* Hist\s+#\d+:\s+(ActivityRecord\{[^\n]+\})\s*$")
DRAW=re.compile(r"\bmNumInterestingWindows=(\d+) mNumDrawnWindows=(\d+) allDrawn=true\b")
FOCUSED=re.compile(r"(?m)^\s*mFocusedApp=(ActivityRecord\{[^\n]+\})\s*$")
def classify(sample):
    state,reason=pre.classify(sample)
    if state!="ready":return state,reason
    focused=FOCUSED.findall(sample["window"])
    if len(focused)!=1:return "wait","one focused launcher activity required"
    # Associate draw fields with exactly the actual focused ActivityRecord,
    # not another task's drawn window or a wallpaper.
    activities=sample["activities"]
    matches=list(HIST.finditer(activities))
    blocks=[]
    for m in matches:
        if m.group(2)!=focused[0]:continue
        indent=len(m.group(1).split("\n")[-1])
        # Restrict to consecutive indented fields of this history entry.
        lines=[]
        for line in activities[m.end():].splitlines():
            if line.strip() and len(line)-len(line.lstrip(" "))<=indent:break
            lines.append(line)
        blocks.append("\n".join(lines))
    if len(blocks)!=1:return "wait","focused launcher history not uniquely observed"
    block=blocks[0]
    draw=DRAW.findall(block)
    if not (len(draw)==1 and int(draw[0][0])>0 and int(draw[0][0])==int(draw[0][1])
            and "reportedDrawn=true reportedVisible=true" in block
            and "firstWindowDrawn=true" in block
            and re.search(r"(?m)^\s*isKeyguardShowing=false\s*$",sample["window"])
            and re.search(r"(?m)^\s*mAwake=true mScreenOnEarly=true mScreenOnFully=true\s*$",sample["window"])):
        return "wait","actual focused launcher window not fully drawn and visible"
    return "ready","original healthy launcher plus actual focused drawn window"
def put(path,value):path.write_text(json.dumps(value,indent=2)+"\n")
def observe():
    ROOT.mkdir(parents=True,exist_ok=False)
    deadline=time.monotonic()+BUDGET
    streak=0
    try:
        for i in range(1,MAX+1):
            s={"index":i,"start_ns":time.monotonic_ns()}
            try:
                for name,args in pre.COMMANDS.items():
                    remaining=deadline-time.monotonic()
                    if remaining<=0:raise TimeoutError("cold boot readiness deadline")
                    s[name]=subprocess.run(["adb","shell",*args],check=True,capture_output=True,text=True,errors="replace",timeout=min(10,remaining)).stdout
                state,reason=classify(s)
            except Exception as exc:state,reason="blocked",type(exc).__name__+": "+str(exc)
            s.update(end_ns=time.monotonic_ns(),state=state,reason=reason)
            put(ROOT/f"sample-{i:02d}.json",s)
            print("CP_HOME_QUERY_COLD_BOOT_SAMPLE",i,state,reason,flush=True)
            if state=="blocked":raise RuntimeError(reason)
            streak=streak+1 if state=="ready" else 0
            if streak==3 and time.monotonic()<=deadline:
                put(ROOT/"status.json",{"status":"pass","samples":i})
                print("CP_HOME_QUERY_COLD_BOOT_READY",flush=True)
                return
            if time.monotonic()+2>=deadline:break
            time.sleep(2)
        raise RuntimeError("cold boot never naturally established focused drawn launcher")
    except Exception as exc:
        put(ROOT/"status.json",{"status":"blocked","reason":str(exc)})
        try:
            data=subprocess.run(["adb","exec-out","screencap","-p"],check=True,capture_output=True,timeout=10).stdout
            if data.startswith(b"\x89PNG\r\n\x1a\n"):(ROOT/"blocked.png").write_bytes(data)
        except Exception:pass
        raise
def verify(root):
    folder=root/"cold-boot"/"readiness"
    status=json.loads((folder/"status.json").read_text())
    samples=[json.loads(p.read_text()) for p in sorted(folder.glob("sample-*.json"))]
    assert status["status"]=="pass" and status["samples"]==len(samples) and 3<=len(samples)<=MAX
    prev=0
    for i,s in enumerate(samples,1):
        state,reason=classify(s)
        assert s["index"]==i and prev<s["start_ns"]<s["end_ns"]
        assert state!="blocked" and (state,reason)==(s["state"],s["reason"])
        prev=s["end_ns"]
    assert [s["state"] for s in samples[-3:]]==["ready"]*3
    assert prev-samples[0]["start_ns"]<=BUDGET*1_000_000_000
    started=int((root/"cold-boot"/"start-query.ns").read_text())
    offline=json.loads((root/"offline"/"sample-01.json").read_text())
    assert 0<started-prev<=5_000_000_000 and started<offline["start_ns"]
    assert (root/"cold-boot"/"launch-command.txt").read_text().strip()=="emulator -port 5554 -avd cp-query-cold -no-window -gpu swiftshader_indirect -no-snapshot -noaudio -no-boot-anim"
    assert (root/"cold-boot"/"identity.txt").read_text().splitlines()==["api=35","abi=x86_64","qemu=1","profile=pixel_6","cpu=2"]
    assert re.fullmatch(r"libpulse0 \S+\n?",(root/"cold-boot"/"host-libpulse.txt").read_text())
    assert "libpulse.so.0 " in (root/"cold-boot"/"host-libraries-after.txt").read_text()
    for name in ("image-source.properties","emulator-source.properties"):
        assert "Pkg.Revision=" in (root/"cold-boot"/name).read_text()
    print("CP_HOME_QUERY_COLD_BOOT_WITNESS_PASS")
def selftest():
    activity="ActivityRecord{abc u0 com.google.android.apps.nexuslauncher/.NexusLauncherActivity t7}"
    window="mCurrentFocus=Window{def u0 com.google.android.apps.nexuslauncher/.NexusLauncherActivity}\nmFocusedApp="+activity+"\n  mAwake=true mScreenOnEarly=true mScreenOnFully=true\n  isKeyguardShowing=false\n"
    records="  topResumedActivity="+activity+"\n  * Hist  #0: "+activity+"\n    reportedDrawn=true reportedVisible=true\n    mNumInterestingWindows=1 mNumDrawnWindows=1 allDrawn=true lastAllDrawn=false)\n    startingData=null firstWindowDrawn=true mIsExiting=false\n  * Task{other}\n"
    good={"boot":"1\n","window":window,"activities":records,"lastanr":"<no ANR has occurred since boot>\n"}
    assert classify(good)[0]=="ready"
    assert classify(dict(good,lastanr="ANR in launcher"))[0]=="blocked"
    assert classify(dict(good,activities=records.replace("mNumDrawnWindows=1","mNumDrawnWindows=0")))[0]=="wait"
    assert classify(dict(good,window=window.replace("isKeyguardShowing=false","isKeyguardShowing=true")))[0]=="wait"
    assert classify(dict(good,activities=records.replace("* Hist  #0: "+activity,"* Hist  #0: ActivityRecord{other u0 com.other/.Main t8}")))[0]=="wait"
    assert classify(dict(good,activities=records.replace("reportedDrawn=true","reportedDrawn=false")))[0]=="wait"
    print("CP_HOME_QUERY_COLD_BOOT_SELFTEST_PASS")
if __name__=="__main__":
    if sys.argv[1]=="selftest":selftest()
    elif sys.argv[1]=="observe":observe()
    else:verify(Path(sys.argv[2]))
