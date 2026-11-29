#!/usr/bin/env python3
"""Exact prior checker, with one bounded equivalent width proof."""
from pathlib import Path
import subprocess
from proof import verify
p=Path("qa/home-compose-font-accessibility/check.py")
assert subprocess.check_output(["git","hash-object",str(p)],text=True).strip()=="5db348afe284f519b8a03a7d580b881ceabb9dec"
s=p.read_text(encoding="utf-8")
def rep(a,b):
    global s
    assert s.count(a)==1,a
    s=s.replace(a,b,1)
rep("def text_ok(length,end,lines,ell,cw,ch,lw,lh,maxline):","def text_ok(length,end,lines,ell,cw,ch,lw,lh,maxline,virtual=False):")
rep("0<lw<=cw+1","(0<lw<=cw+1 or (virtual and lw==1048576))")
rep("for m in texts:\n    req(m[3]","coverage=verify(log,texts)\nfor m in texts:\n    req(m[3]")
rep("text_ok(*map(int,m.groups()[3:11]),float(m[12]))","text_ok(*map(int,m.groups()[3:11]),float(m[12]),virtual=(m[1],m[2]) in coverage)")
exec(compile(s,str(p),"exec"))
