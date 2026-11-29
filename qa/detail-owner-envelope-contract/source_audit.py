#!/usr/bin/env python3
"""Exact pinned wrapper and dispatch evidence; no original code execution or data output."""
import hashlib, json, re, subprocess, sys
from pathlib import Path
lock = json.loads(Path(__file__).with_name("source-lock.json").read_text())
root = Path(sys.argv[1])
assert subprocess.check_output(["git","-C",str(root),"rev-parse","HEAD"],text=True).strip()==lock["source"]
texts={}
for path, sha in lock["blobs"].items():
    raw=(root/path).read_bytes()
    assert hashlib.sha1(("blob "+str(len(raw))+"\0").encode()+raw).hexdigest()==sha, "source drift: "+path
    texts[path]=raw.decode("utf-8")
base="Cinemana_PATCH252_Project/app/smali/"
for name, cls, method, anchors in lock["checks"]:
    path=base+("androidx/lifecycle/LiveData.smali" if cls=="@LiveData" else "com/shabakaty/downloader/"+cls+".smali")
    body=texts[path]
    if method is not None:
        matches=[m for m in re.findall(r"(?m)^\.method[^\n]*\n[\s\S]*?^\.end method$",body) if m.splitlines()[0].endswith(" "+method)]
        assert len(matches)==1, "method missing/ambiguous: "+name
        body=matches[0]
    pos=0
    for anchor in anchors:
        pos=body.find(anchor,pos)
        assert pos>=0, "ordered anchor missing: "+name
        pos+=len(anchor)
    print("PASS "+name)
assert len(lock["blobs"])==12 and len(lock["checks"])==21
print("CP_QA_DETAIL_ENVELOPE_SOURCE_PASS blobs=12 checks=21")
