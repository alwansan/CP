#!/usr/bin/env python3
import importlib.util,re
from pathlib import Path
root=Path("evidence")
def load(name,path):
    spec=importlib.util.spec_from_file_location(name,path)
    m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m);return m
boot=load("boot","qa/home-compose-search-query-settled/boot.py")
offline=load("offline","qa/home-compose-search-query-settled/offline.py")
pre=load("pre","qa/home-compose-nested-reselect/preflight.py")
boot.verify(root);offline.verify(root/"offline");offline.verify(root/"offline-final");pre.verify()
text=(root/"instrumentation.txt").read_text()
expected=[("initial-empty",0),("base",5),("arabic-query",2),("ascii-query",2),("invalid-query",0),("clear",5),("active-query",2),("replacement-filtered",2),("replacement-clear",3)]
records=re.findall(r"(?m)^CP_DETAIL_ART_STAGE (\d+) ([a-z-]+) rows=(\d+) exact_order=true selection=unchanged$",text)
assert records==[(str(i),name,str(n)) for i,(name,n) in enumerate(expected,1)],"exact ordered stage transcript"
assert re.findall(r"(?m)^CP_DETAIL_ART_OFFLINE (\w+) active=false internet=0 unknown=0$",text)==["before","after"]
for marker in ["CP_DETAIL_ART_IDENTITY exact_nb=true alias_collision=true fallback_collision=true title_only_equal=true download_change=true","CP_DETAIL_ART_CLEANUP detached=true actions=0 exact_fixture_state_removed=true","CP_DETAIL_ART_PASS stages=9 identity=verified actions=0 cleanup=verified offline=before_after","INSTRUMENTATION_CODE: -1"]:
    assert text.splitlines().count(marker)==1,marker
assert not re.search(r"CP_DETAIL_ART_FAIL|INSTRUMENTATION_FAILED|Process crashed",text)
assert not (root/"logs/crash.txt").read_text().strip()
assert re.search(r"(?m)^\s*<no ANR has occurred since boot>\s*$",(root/"logs/last-anr.txt").read_text())
print("CP_DETAIL_ART_WITNESS_PASS stages=9 original_adapter=true actual_owner=false actual_view=false")
