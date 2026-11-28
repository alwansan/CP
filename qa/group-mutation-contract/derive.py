#!/usr/bin/env python3
"""Reuse pinned synthetic fixture helpers, replace only the test entry point."""
from pathlib import Path
import subprocess
import sys

out=Path(sys.argv[1])
subprocess.run([sys.executable,"qa/group-mutation-baseline/derive.py",str(out)],check=True)
base=out.read_text()
marker="    @Override public void onStart(){"
assert base.count(marker)==1
entry=Path("qa/group-mutation-contract/ContractEntry.inc").read_text()
assert entry.count(marker)==1
assert "CP_LEGACY_GROUP_MUTATION_PASS" not in entry
out.write_text(base.split(marker,1)[0]+entry.rstrip()+"\n}\n")
