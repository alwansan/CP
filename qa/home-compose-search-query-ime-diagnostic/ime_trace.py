#!/usr/bin/env python3
"""Passive Android IME trace. At most one read-only snapshot after spontaneous hide."""
import json,re,signal,subprocess,sys,threading,time
from pathlib import Path
FOCUS="CP_HOME_QUERY_INPUT mode=legacy action=focus kind=tap once=true"
TYPE="CP_HOME_QUERY_INPUT mode=legacy action=type kind=text once=true"
SAMPLE=re.compile(r"CP_HOME_QUERY_SAMPLE mode=legacy phase=focus .*? ime=(true|false|unknown) focus=(true|false)")
class Watch:
    def __init__(self):
        self.state={"focus_tap":False,"visible":False,"unexpected_hide":False,"type_started":False}
    def step(self,line):
        if FOCUS in line:self.state["focus_tap"]=True
        if TYPE in line:self.state["type_started"]=True
        m=SAMPLE.search(line)
        if not m or not self.state["focus_tap"] or self.state["type_started"]:return False
        if m.group(1)=="true":self.state["visible"]=True
        if m.groups()==("false","true") and self.state["visible"] and not self.state["unexpected_hide"]:
            self.state["unexpected_hide"]=True
            return True
        return False
def snapshot(root,line):
    (root/"unexpected-hide-trigger.txt").write_text(line)
    result={}
    for name,command in (("input-method",["dumpsys","-t","8","input_method"]),("window",["dumpsys","-t","8","window","displays"])):
        try:
            r=subprocess.run(["adb","shell",*command],capture_output=True,timeout=10)
            (root/("unexpected-hide-"+name+".txt")).write_bytes(r.stdout+r.stderr)
            result[name]=r.returncode
        except Exception as e:result[name]=str(e)
    (root/"unexpected-hide-status.json").write_text(json.dumps(result,indent=2)+"\n")
def observe(root):
    root.mkdir(parents=True,exist_ok=True)
    watch=Watch();worker=None;stopped=False;overflow=False
    tags=["CPNativeGate:I","ImeTracker:V","InputMethodManager:V","InputMethodManagerService:V","ImeFocusController:V","InputMethodService:V","InsetsController:V","ImeInsetsSourceProvider:V","LatinIME:V","WindowManager:I","*:"+ "S"]
    with (root/"trace-stderr.txt").open("w") as err,(root/"trace.txt").open("w",encoding="utf-8") as out:
        p=subprocess.Popen(["adb","logcat","-b","main","-b","system","-v","threadtime","-T","1","-s",*tags],stdout=subprocess.PIPE,stderr=err,text=True,errors="replace",bufsize=1)
        def stop(sig,frame):
            nonlocal stopped
            stopped=True
            if p.poll() is None:p.terminate()
        signal.signal(signal.SIGTERM,stop)
        signal.signal(signal.SIGINT,stop)
        (root/"trace-start.ns").write_text(str(time.monotonic_ns())+"\n")
        try:
            size=0
            for line in p.stdout:
                size+=len(line.encode("utf-8"))
                if size>8_000_000:overflow=True;break
                out.write(line);out.flush()
                if watch.step(line):
                    worker=threading.Thread(target=snapshot,args=(root,line),daemon=False)
                    worker.start()
        finally:
            if p.poll() is None:p.terminate()
            try:code=p.wait(timeout=5)
            except subprocess.TimeoutExpired:p.kill();code=p.wait()
            if worker:worker.join()
            watch.state.update(clean_stop=stopped and not overflow,logcat_exit=code,overflow=overflow)
            (root/"trace-status.json").write_text(json.dumps(watch.state,indent=2)+"\n")
    if not watch.state["clean_stop"]:raise RuntimeError("passive IME trace stopped unexpectedly")
def selftest():
    w=Watch();prefix="CP_HOME_QUERY_SAMPLE mode=legacy phase=focus home=1 "
    assert not w.step(FOCUS)
    assert not w.step(prefix+" ime=false focus=true")
    assert not w.step(prefix+" ime=true focus=true")
    assert w.step(prefix+" ime=false focus=true")
    assert not w.step(prefix+" ime=false focus=true")
    w=Watch();w.step(FOCUS);w.step(prefix+" ime=true focus=true");w.step(TYPE)
    assert not w.step(prefix+" ime=false focus=true")
    print("CP_HOME_QUERY_IME_TRACE_SELFTEST_PASS")
if __name__=="__main__":
    if sys.argv[1]=="selftest":selftest()
    else:observe(Path(sys.argv[1]))
