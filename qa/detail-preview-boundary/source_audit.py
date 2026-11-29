#!/usr/bin/env python3
"""Pinned original binding/adapter/teardown evidence; no APK or original execution."""
import hashlib, json, re, subprocess, sys
from pathlib import Path
lock=json.loads(Path(__file__).with_name("source-lock.json").read_text())
root=Path(sys.argv[1])
def require(ok, msg):
    if not ok: raise RuntimeError(msg)
def ordered(body, anchors):
    pos=0
    for anchor in anchors:
        pos=body.find(anchor,pos)
        if pos < 0: return False
        pos+=len(anchor)
    return True
require(ordered("aa bb",["aa","bb"]) and not ordered("bb aa",["aa","bb"]) and not ordered("aa",["aa","bb"]), "anchor selftest")
require(subprocess.check_output(["git","-C",str(root),"rev-parse","HEAD"],text=True).strip()==lock["source"],"source commit")
texts={}
for key,entry in lock["files"].items():
    raw=(root/entry["path"]).read_bytes()
    require(hashlib.sha1(("blob "+str(len(raw))+"\0").encode()+raw).hexdigest()==entry["sha"],"blob drift: "+key)
    texts[key]=raw.decode("utf-8")
def method(text,name):
    matches=[m for m in re.findall(r"(?m)^\.method[^\n]*\n[\s\S]*?^\.end method$",text) if m.splitlines()[0].endswith(" "+name)]
    require(len(matches)==1,"method missing/ambiguous: "+name)
    return matches[0]
for name,key,signature,anchors in lock["checks"]:
    body=method(texts[key],signature) if signature else texts[key]
    require(ordered(body,anchors),"ordered source check: "+name)
    print("PASS "+name)
# Positive branch asymmetry: t observer does not update I even though v does.
body=method(texts["b32"],"onChanged(Ljava/lang/Object;)V")
t=body.split(":pswitch_1\n",1)[1].split(":goto_3\n",1)[0]
v=body.split(":pswitch_0\n",1)[1].split(":pswitch_1\n",1)[0]
require("->I(Ljava/lang/Boolean;)V" not in t and v.count("->I(Ljava/lang/Boolean;)V")==1,"show-all callback asymmetry")
require(len(lock["files"])==18 and len(lock["checks"])==25,"lock size")
print("CP_QA_DETAIL_PREVIEW_SOURCE_PASS blobs=18 ordered=25 asymmetry=verified")
