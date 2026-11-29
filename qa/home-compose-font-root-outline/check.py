#!/usr/bin/env python3
"""Reuse prior font checker with the local root-outline proof module."""
from pathlib import Path
import subprocess
p=Path("qa/home-compose-font-coverage/check.py")
assert subprocess.check_output(["git","hash-object",str(p)],text=True).strip()=="a9b83a9904f6730ddbb9bc33fdae217189885c93"
exec(compile(p.read_text(encoding="utf-8"),str(p),"exec"))
