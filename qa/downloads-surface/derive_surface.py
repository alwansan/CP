#!/usr/bin/env python3
"""Create a disposable management-surface entry point from the verified parity helpers.
No repository source is modified outside the runner checkout.
"""
from pathlib import Path
p=Path("qa/downloads-parity/ParityMethods.inc")
entry=Path("qa/downloads-surface/SurfaceEntry.inc").read_text()
marker="    @Override public void onStart(){"
source=p.read_text()
if source.count(marker)!=1 or entry.count(marker)!=1:
    raise RuntimeError("Pinned parity helper or new entry shape changed")
p.write_text(source.split(marker,1)[0]+entry)
