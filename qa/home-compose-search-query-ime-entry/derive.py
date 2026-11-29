#!/usr/bin/env python3
"""Exact settled Java, plus read-only entry IMMS transaction readiness."""
from pathlib import Path
import hashlib,subprocess,sys
out=Path(sys.argv[1])
subprocess.run([sys.executable,"qa/home-compose-search-query-settled/derive.py",str(out)],check=True)
raw=out.read_bytes()
assert hashlib.sha256(raw).hexdigest()=="6284c1cac34b02b414b8a32f1300191c539453a076d4f0435364e8bf2b83063c","exact settled Java"
text=raw.decode("utf-8")
marker="    private void queryTap(HomeDockObserver o,String mode,String action,QueryFrame f,Rect bounds)throws Exception{"
assert text.count(marker)==1
text=text.replace(marker,(Path("qa/home-compose-search-query-ime-entry")/"EntryGuard.inc").read_text()+marker,1)
changes=[["        QueryFrame previous=null,first=entry;","        QueryFrame previous=null,first=entry;int sampleIndex=0;"],["                queryLog(\"CP_HOME_QUERY_SAMPLE\",mode,phase,f);","                sampleIndex++;\n                queryLog(\"CP_HOME_QUERY_SAMPLE\",mode,phase,f);"],["                streak=ready?(f.same(previous)?streak+1:1):0;\n                if(streak>=3){","                if(ready&&phase.equals(\"before\"))ready=queryImeEntryObserve(observer,mode,\"sample\",sampleIndex,f);\n                if(SystemClock.elapsedRealtime()>deadline)break;\n                streak=ready?(f.same(previous)?streak+1:1):0;\n                if(streak>=3){"],["                    require(captured!=null&&f.same(captured),\"unchanged actual query/tab/IME state after focused capture\");","                    if(captured!=null&&!f.same(captured))queryLog(\"CP_HOME_QUERY_CAPTURE_MISMATCH\",mode,phase,captured);\n                    if(captured==null)Log.e(TAG,\"CP_HOME_QUERY_CAPTURE_MISSING mode=\"+mode+\" phase=\"+phase);\n                    require(captured!=null&&f.same(captured),\"unchanged actual query/tab/IME state after focused capture\");"],["        require(now!=null&&f.same(now),\"unchanged original query witness immediately before \"+action);","        require(now!=null&&f.same(now),\"unchanged original query witness immediately before \"+action);\n        if(\"focus\".equals(action))require(queryImeEntryObserve(o,mode,\"pre-tap\",0,now),\"original entry IME transactions complete before the one physical focus tap\");"]]
for before,after in changes:
    assert text.count(before)==1,before
    text=text.replace(before,after,1)
out.write_text(text,encoding="utf-8")
print("CP_HOME_QUERY_IME_ENTRY_DERIVE_PASS",hashlib.sha256(out.read_bytes()).hexdigest())
