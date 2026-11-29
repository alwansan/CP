#!/usr/bin/env python3
"""Verify exact original signatures and retained QA helpers; derive boot launcher only."""
import hashlib,json,subprocess,sys
from pathlib import Path
p=Path("qa/download-metadata-art")
lock=json.loads((p/"source-lock.json").read_text())
def require(ok,msg):
    if not ok: raise RuntimeError(msg)
def sha(path):
    b=path.read_bytes()
    return hashlib.sha1(("blob "+str(len(b))+"\0").encode()+b).hexdigest()
require(subprocess.check_output(["git","-C","pinned","rev-parse","HEAD"],text=True).strip()==lock["source"],"source commit")
for root,entries in ((Path("pinned"),lock["blobs"]),(Path("."),lock["qa_helpers"])):
    for name,want in entries.items():
        require(sha(root/name)==want,"source/helper drift: "+name)
boot=Path("qa/home-compose-settings-seek/cold-boot.sh").read_text()
before='bash "qa/home-compose-settings-seek/run.sh"'
after='bash "qa/download-metadata-art/run.sh"'
require(boot.count(before)==1,"cold boot anchor")
out=Path(sys.argv[1])
out.write_text(boot.replace(before,after,1))
print("CP_DOWNLOAD_METADATA_PINNED_PASS source_blobs=32 qa_helpers=6")
