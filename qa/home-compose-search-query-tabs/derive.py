#!/usr/bin/env python3
"""Isolated tab-switch derivative of the verified editor/IME runtime."""
from pathlib import Path
import hashlib,json,subprocess,sys
out=Path(sys.argv[1])
subprocess.run([sys.executable,"qa/home-compose-search-query-ime-entry/derive.py",str(out)],check=True)
raw=out.read_bytes()
assert hashlib.sha256(raw).hexdigest()=="1c3880697d14805715c00102258f52b4936f49dc5830a24930270dd868ab8ae4","exact successful editor Java"
text=raw.decode("utf-8")
changes=json.loads(Path("qa/home-compose-search-query-tabs/java-changes.json").read_text())
for before,after in changes:
    assert text.count(before)==1,(before,text.count(before))
    text=text.replace(before,after,1)
out.write_text(text,encoding="utf-8")
print("CP_HOME_QUERY_TABS_DERIVE_PASS",hashlib.sha256(out.read_bytes()).hexdigest())
