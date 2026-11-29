#!/usr/bin/env python3
"""Observe actual emulator network convergence; never toggle or connect here."""
import json,re,subprocess,sys,time
from pathlib import Path
ROOT=Path("evidence/offline")
COMMANDS={
    "airplane":["settings","get","global","airplane_mode_on"],
    "wifi_setting":["settings","get","global","wifi_on"],
    "mobile_data":["settings","get","global","mobile_data"],
    "wifi":["cmd","wifi","status"],
    "connectivity":["dumpsys","-t","8","connectivity"],
}
def classify(s):
    if not all(isinstance(s.get(k),str) for k in COMMANDS):
        return False
    wifi=re.findall(r"(?mi)^\s*Wifi is (enabled|disabled)\s*$",s["wifi"])
    default=re.findall(r"(?m)^\s*Active default network:\s*(\S+)\s*$",s["connectivity"])
    return s["airplane"].strip()=="1" and s["wifi_setting"].strip()=="0" and wifi==["disabled"] and default==["none"]
def put(p,obj):p.write_text(json.dumps(obj,indent=2)+"\n")
def observe():
    ROOT.mkdir(parents=True,exist_ok=False)
    deadline=time.monotonic()+40
    streak=0
    try:
        for i in range(1,13):
            s={"index":i,"start_ns":time.monotonic_ns()}
            try:
                for key,cmd in COMMANDS.items():
                    remaining=deadline-time.monotonic()
                    if remaining<=0:raise TimeoutError("offline deadline")
                    s[key]=subprocess.run(["adb","shell",*cmd],capture_output=True,text=True,errors="replace",check=True,timeout=min(10,remaining)).stdout
                s["ready"]=classify(s)
            except Exception as e:
                s["ready"]=False
                s["error"]=type(e).__name__+": "+str(e)
            s["end_ns"]=time.monotonic_ns()
            put(ROOT/f"sample-{i:02d}.json",s)
            if "error" in s:raise RuntimeError(s["error"])
            streak=streak+1 if s["ready"] else 0
            print("CP_HOME_QUERY_OFFLINE_SHELL_SAMPLE",i,s["ready"],flush=True)
            if streak==3 and time.monotonic()<=deadline:
                put(ROOT/"status.json",{"status":"pass","samples":i})
                print("CP_HOME_QUERY_OFFLINE_SHELL_PASS",flush=True)
                return
            if time.monotonic()+1>=deadline:break
            time.sleep(1)
        raise RuntimeError("actual emulator offline convergence not established")
    except Exception as e:
        put(ROOT/"status.json",{"status":"blocked","reason":str(e)})
        raise
def verify(root):
    status=json.loads((root/"status.json").read_text())
    assert status["status"]=="pass","offline shell never passed"
    samples=[json.loads(p.read_text()) for p in sorted(root.glob("sample-*.json"))]
    assert 3<=len(samples)<=12 and status["samples"]==len(samples)
    prev=0
    for i,s in enumerate(samples,1):
        assert s["index"]==i and prev<s["start_ns"]<s["end_ns"] and "error" not in s
        assert s["ready"]==classify(s),"raw shell offline classification"
        prev=s["end_ns"]
    assert all(s["ready"] for s in samples[-3:])
    assert samples[-1]["end_ns"]-samples[0]["start_ns"]<=40_000_000_000
    print("CP_HOME_QUERY_OFFLINE_SHELL_WITNESS_PASS")
def selftest():
    s={"airplane":"1\n","wifi_setting":"0\n","mobile_data":"0\n","wifi":"Wifi is disabled\nWifi scanning is only available when wifi is enabled\n","connectivity":"Active default network: none\n"}
    assert classify(s)
    assert not classify(dict(s,wifi_setting="1"))
    assert not classify(dict(s,wifi="Wifi is enabled\n"))
    assert not classify(dict(s,connectivity="Active default network: 101\n"))
    assert not classify(dict(s,connectivity="unknown"))
    assert not classify(dict(s,airplane="0"))
    print("CP_HOME_QUERY_OFFLINE_SHELL_SELFTEST_PASS")
if __name__=="__main__":
    mode=sys.argv[1]
    if mode=="observe":observe()
    elif mode=="selftest":selftest()
    else:verify(Path(sys.argv[2]))
