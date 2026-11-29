#!/usr/bin/env python3
from pathlib import Path
import subprocess,sys
base=Path("qa/home-compose-search-filter")
here=Path("qa/home-compose-search-query")
out=Path(sys.argv[1])
for name,sha in {"derive.py":"881f7cf57508e011e1775a01b424e20103595aef","SearchEntry.inc":"916f2b72631284764efa2a3071196ee51acd6fd8"}.items():
    assert subprocess.check_output(["git","hash-object",str(base/name)],text=True).strip()==sha,name
subprocess.run([sys.executable,str(base/"derive.py"),str(out)],check=True)
text=out.read_text(encoding="utf-8")
def replace(s,a,b,count=1):
    assert s.count(a)==count,(a,s.count(a))
    return s.replace(a,b)
marker="    private SearchFrame[] searchExercise("
start="    @Override public void onStart(){"
assert text.count(marker)==text.count(start)==1
prefix=text.split(marker,1)[0]
# Query testing does not tap or require filter bounds. The original graph/ID
# check stays in place; only the unused filter's full-visible rectangle is optional.
prefix=replace(prefix,'                require(row!=null&&row.getId()==0x7f0a03df,"actual filter button ID");\n                f.row=settingsBounds(row);\n                if(f.row==null)return;\n                f.controls="-";','                require(row!=null&&row.getId()==0x7f0a03df,"actual filter button ID");\n                f.row=settingsBounds(row);\n                f.controls="-";')
tail=start+text.split(start,1)[1]
tail=replace(tail,"searchExercise(observer,mode);","queryExercise(observer,mode);",2)
tail=replace(tail,'setStage("search-legacy-filter")','setStage("query-legacy-edit")')
tail=replace(tail,'setStage("search-compose-filter")','setStage("query-compose-edit")')
tail=replace(tail,'/data/local/tmp/cp-home-search-rollback.png','/data/local/tmp/cp-home-query-rollback.png')
tail=replace(tail,'CP_HOME_SEARCH_CAPTURE label=rollback','CP_HOME_QUERY_ROLLBACK_CAPTURE label=rollback')
tail=replace(tail,'try{searchCapture("failure",null);diagnose();}','try{shell("screencap -p /data/local/tmp/cp-home-query-failure.png");diagnose();}')
tail=replace(tail,'String pass=FILTER_PASS+" mode="+mode+" originalDialog=verified sameGraph=true exactDismissDelta=true taps=3 backs=1 requests="+','String pass="CP_HOME_QUERY_PASS mode="+mode+" sameGraph=true exactMeasuredStateRestored=true taps=4 backs=2 textInputs=1 requests="+')
tail=tail.replace("CP_HOME_SEARCH_LEGACY_INTACT","CP_HOME_QUERY_LEGACY_INTACT").replace("CP_HOME_SEARCH_FINAL","CP_HOME_QUERY_FINAL").replace("CP_HOME_SEARCH_FILTER_FAIL","CP_HOME_QUERY_FAIL").replace("CP_HOME_SEARCH_CLEANUP","CP_HOME_QUERY_CLEANUP")
assert "searchExercise(" not in prefix+tail
out.write_text(prefix+(here/"QueryEntry.inc").read_text(encoding="utf-8")+"\n"+tail,encoding="utf-8")
