#!/usr/bin/env python3
"""Exact ordered stage evidence, not merely an instrumentation exit code."""
from pathlib import Path
import re
p=Path("evidence");log=(p/"logs/logcat.txt").read_text()
assert "CP_ITEM_MEMBERSHIP_MODE_FAIL" not in log
assert "CP_ITEM_MEMBERSHIP_CONTRACT_PASS originalNestedRollback=verified originalCommit=verified casRollback=verified wrongTask=verified staleSource=verified missingDestination=verified unassign=verified assign=verified return=verified file=stable" in log
assert "CP_ITEM_MEMBERSHIP_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed" in log
rows=re.findall(r"CP_REAL_OWNER_MUTATION_STATE stage=item-([a-z-]+) groups=(\[[^\]]+\]) bindings=(\[[^\]]+\]) otherData=([0-9a-f]{64}) file=([0-9a-f]{64}) length=4096 mtime=([0-9]+)",log)
a="[850001, 850001, 850002, 0]"; b="[850001, 850002, 850002, 0]"; z="[850001, 0, 850002, 0]"; e="[850001, 850003, 850002, 0]"
expected=[("seed",a),("original-inner",b),("original-rollback",a),("original-commit-inner",b),("original-commit",b),("cas-negative",b),("cas-inner",z),("cas-rollback",b),("unassign-inner",z),("unassign",z),("assign-inner",e),("assign",e),("return-inner",a),("return",a)]
assert [(r[0],r[2]) for r in rows]==expected
assert all(r[1]=="[850001, 850002, 850003]" for r in rows)
assert len({r[3:] for r in rows})==1 and int(rows[0][-1])>0
assert rows[0][4]=="12f51875c1545afac5b3bd4b3fd5131a9ed9f50ff248b84b01986d0934716f68"
assert not (p/"logs/crash.txt").read_text().strip()
anr=(p/"logs/last-anr.txt").read_text()
assert "ACTIVITY MANAGER LAST ANR" in anr and not re.search(r"ANR in com\.cinemana\.pro|Application Not Responding: com\.cinemana\.pro",anr,re.I)
print("CP_ITEM_MEMBERSHIP_WITNESS_PASS stages=14 exactBindings=true otherData=stable file=stable")
