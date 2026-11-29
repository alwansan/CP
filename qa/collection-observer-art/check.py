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
transcript=(root/"instrumentation.txt").read_text()
phases=[("collection-list-projection",3),("relation-display-projection",3),("selection-capture",2),("observer-forwarding",2)]
expected=["CP_COLLECTION_OBSERVER_OFFLINE before active=false internet=0 unknown=0"]+[f"CP_COLLECTION_OBSERVER_STAGE {i} {name} cases={n}" for i,(name,n) in enumerate(phases,1)]+["CP_COLLECTION_OBSERVER_OFFLINE after active=false internet=0 unknown=0","CP_COLLECTION_OBSERVER_PASS stages=4 dispatch=false screen=false offline=before_after"]
assert [x for x in transcript.splitlines() if x.startswith("CP_COLLECTION_OBSERVER_")]==expected,"exact ordered transcript"
assert transcript.splitlines().count("INSTRUMENTATION_CODE: -1")==1
assert not re.search(r"CP_COLLECTION_OBSERVER_FAIL|INSTRUMENTATION_FAILED|Process crashed",transcript)
log=(root/"logs/logcat.txt").read_text()
assert re.findall(r"(?m)\bCPCollectionObserver\s*:\s*(CP_COLLECTION_OBSERVER_[^\r\n]+)$",log)==expected,"raw Logcat transcript"
assert not (root/"logs/crash.txt").read_text().strip()
assert re.search(r"(?m)^\s*<no ANR has occurred since boot>\s*$",(root/"logs/last-anr.txt").read_text())
print("CP_COLLECTION_OBSERVER_WITNESS_PASS stages=4 fixture_only=true dispatch=false actual_screen=false actual_selection=false actual_owner=false")
