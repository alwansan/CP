#!/usr/bin/env python3
"""Pure synthetic thought experiment derived from exact audited pager and filter anchors.
No production code import or actual catalogue, no renderer or authorization claim.
"""
def distinct(labels):
    return list(dict.fromkeys(labels))
def legacy_pages(labels):
    return [str(i+1) for i in range(len(distinct(labels)))]
def visible_rows(rows, season):
    return [r for r in rows if r[1]==season]
def evaluate(labels):
    old=legacy_pages(labels)
    exact=distinct(labels)
    return old, exact, [s for s in exact if s not in old], [s for s in old if s not in exact]
cases=[
 ('contiguous',['1','2','2','3'],['1','2','3'],['1','2','3'],[],[]),
 ('zero',['0','1','1'],['1','2'],['0','1'],['0'],['2']),
 ('gap',['1','3','3'],['1','2'],['1','3'],['3'],['2']),
 ('leading_zero',['01','1','2'],['1','2','3'],['01','1','2'],['01'],['3']),
 ('special',['special','1'],['1','2'],['special','1'],['special'],['2']),
 ('empty',[],[],[],[],[]),
]
for name, labels, old, exact, missing, extra in cases:
    assert evaluate(labels)==(old,exact,missing,extra),name
    print('PASS synthetic_'+name)
rows=[('opaque-A','01'),('opaque-B','1'),('opaque-C','special'),('opaque-D','01')]
assert [r[0] for r in visible_rows(rows,'01')]==['opaque-A','opaque-D']
assert [r[0] for r in visible_rows(rows,'1')]==['opaque-B']
print('PASS synthetic_exact_string_filter')
print('CP_QA_SYNTHETIC_SEASON_SHAPE_PASS checks=7 actual_catalog_shape_unknown=true')
