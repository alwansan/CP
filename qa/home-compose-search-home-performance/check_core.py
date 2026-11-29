#!/usr/bin/env python3
"""Geometry parser for actual Android Rect.toString() witnesses, fail closed."""
import re
RECT=re.compile(r"Rect\((-?\d+),\s*(-?\d+)\s*-\s*(-?\d+),\s*(-?\d+)\)")
def centers(text):
    rows=[tuple(map(int,m.groups())) for m in RECT.finditer(text)]
    assert len(rows)==5 and all(0<=l<r and 0<=t<b for l,t,r,b in rows),"five positive actual dock rectangles"
    assert len(set(rows))==5,"unique actual dock rectangles"
    assert all(rows[i][0]>=rows[i+1][2] for i in range(4)),"actual disjoint RTL rectangles"
    return [((l+r)//2,(t+b)//2) for l,t,r,b in rows]
def selftest():
    text="[Rect(80, 1 - 100, 21), Rect(60, 1 - 80, 21), Rect(40, 1 - 60, 21), Rect(20, 1 - 40, 21), Rect(0, 1 - 20, 21)]"
    assert centers(text)==[(90,11),(70,11),(50,11),(30,11),(10,11)]
    for bad in (text.replace("80, 1 - 100","70, 1 - 100"),text.replace("0, 1 - 20","-1, 1 - 20"),text.replace("Rect(40, 1 - 60, 21), ",""),"[]"):
        try: centers(bad)
        except AssertionError: continue
        raise AssertionError("bad geometry accepted")
    print("CP_HOME_SEARCH_HOME_PERF_GEOMETRY_SELFTEST_PASS")
if __name__=="__main__":selftest()
