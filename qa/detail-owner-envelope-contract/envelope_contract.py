#!/usr/bin/env python3
"""Synthetic presentation-only policy; no owner integration or authorization."""
from dataclasses import dataclass

@dataclass
class Envelope:
    status: object
    payload: object

@dataclass(frozen=True)
class Projection:
    state: str
    title: str = ""
    labels: tuple = ()

def valid(s, limit):
    return type(s) is str and 0 < len(s) <= limit and bool(s.strip()) and "\x00" not in s and not any(0xD800<=ord(c)<=0xDFFF for c in s)

def project(kind, envelope, *, correlated=False, completed=False):
    # Caller must prove correlation/completion through original owner later.
    # A UI route, object reference, same ID or status by itself is NOT that proof.
    if kind not in ("header","episodes") or type(envelope) is not Envelope:
        return Projection("UNAVAILABLE")
    status=envelope.status
    if type(status) is not str or status not in ("SUCCESS","ERROR","LOADING","EMPTY"):
        return Projection("UNAVAILABLE")
    if status=="LOADING":
        return Projection("LOADING")
    if status=="ERROR":
        return Projection("ERROR")
    if not correlated:
        return Projection("UNCORRELATED")
    p=envelope.payload
    if status=="EMPTY":
        # Initial EMPTY can contain a navigation seed; null is not a completed empty list.
        if kind=="episodes" and completed and type(p) is list and len(p)==0:
            return Projection("EMPTY")
        return Projection("UNVERIFIED_EMPTY")
    if kind=="header":
        if type(p) is not dict or not valid(p.get("title"),256):
            return Projection("UNAVAILABLE")
        return Projection("OBSERVED",title=p["title"])
    if type(p) is not list or len(p)>24:
        return Projection("UNAVAILABLE")
    if not p:
        return Projection("EMPTY" if completed else "UNVERIFIED_EMPTY")
    labels=[]
    seen=set()
    for row in p:
        if type(row) is not dict or not valid(row.get("id"),512) or not valid(row.get("label"),64):
            return Projection("UNAVAILABLE")
        if row["id"] in seen:
            return Projection("UNAVAILABLE")
        seen.add(row["id"])
        labels.append(row["label"])
    # No IDs, raw wrappers, raw errors or source references escape.
    return Projection("OBSERVED",labels=tuple(labels))

def project_pair(header,episodes,*,header_correlated=False,episodes_correlated=False,episodes_completed=False):
    # Two independent status projections; no invented transactional revision or combined readiness.
    return (project("header",header,correlated=header_correlated),
            project("episodes",episodes,correlated=episodes_correlated,completed=episodes_completed))

def tests():
    n=0
    def check(name,actual,expected):
        nonlocal n
        assert actual==expected, name
        n+=1
        print("PASS "+name)
    model={"title":"Local title","id":"private-model"}
    row={"id":"private-row","label":"01","internal":"private-extra"}
    list1=[row]
    payloads=[None,[],list1,model,{"error":"private-error"},object()]
    for kind in ("header","episodes"):
        for status in ("LOADING","ERROR","UNKNOWN"):
            for i,p in enumerate(payloads):
                for corr in (False,True):
                    check(f"state_{kind}_{status}_{i}_{int(corr)}",project(kind,Envelope(status,p),correlated=corr,completed=True),Projection(status if status!="UNKNOWN" else "UNAVAILABLE"))
        for status in ("SUCCESS","EMPTY"):
            for i,p in enumerate(payloads):
                check(f"uncorrelated_{kind}_{status}_{i}",project(kind,Envelope(status,p),completed=True),Projection("UNCORRELATED"))
    check("seed_not_success",project("header",Envelope("EMPTY",model),correlated=True),Projection("UNVERIFIED_EMPTY"))
    check("initial_null_empty",project("episodes",Envelope("EMPTY",None),correlated=True,completed=True),Projection("UNVERIFIED_EMPTY"))
    check("empty_list_no_completion",project("episodes",Envelope("EMPTY",[]),correlated=True),Projection("UNVERIFIED_EMPTY"))
    check("explicit_empty_completed",project("episodes",Envelope("EMPTY",[]),correlated=True,completed=True),Projection("EMPTY"))
    check("empty_with_rows",project("episodes",Envelope("EMPTY",list1),correlated=True,completed=True),Projection("UNVERIFIED_EMPTY"))
    check("success_empty_no_completion",project("episodes",Envelope("SUCCESS",[]),correlated=True),Projection("UNVERIFIED_EMPTY"))
    check("success_empty_completed",project("episodes",Envelope("SUCCESS",[]),correlated=True,completed=True),Projection("EMPTY"))
    check("success_null_invalid",project("episodes",Envelope("SUCCESS",None),correlated=True,completed=True),Projection("UNAVAILABLE"))
    check("header_success",project("header",Envelope("SUCCESS",model),correlated=True),Projection("OBSERVED","Local title"))
    check("header_null_invalid",project("header",Envelope("SUCCESS",None),correlated=True),Projection("UNAVAILABLE"))
    check("exact_label",project("episodes",Envelope("SUCCESS",list1),correlated=True),Projection("OBSERVED",labels=("01",)))
    check("exact_id_no_normalize",project("episodes",Envelope("SUCCESS",[{"id":"01","label":"01"},{"id":"1","label":"1"}]),correlated=True),Projection("OBSERVED",labels=("01","1")))
    check("duplicates_atomic",project("episodes",Envelope("SUCCESS",[row,row]),correlated=True),Projection("UNAVAILABLE"))
    check("invalid_tail_atomic",project("episodes",Envelope("SUCCESS",[row,{"id":"x","label":None}]),correlated=True),Projection("UNAVAILABLE"))
    check("oversized_atomic",project("episodes",Envelope("SUCCESS",[{"id":str(i),"label":"x"} for i in range(25)]),correlated=True),Projection("UNAVAILABLE"))
    check("bounded_24",project("episodes",Envelope("SUCCESS",[{"id":str(i),"label":"x"} for i in range(24)]),correlated=True),Projection("OBSERVED",labels=("x",)*24))
    check("malformed_label",project("episodes",Envelope("SUCCESS",[{"id":"x","label":"a\x00"}]),correlated=True),Projection("UNAVAILABLE"))
    check("malformed_unicode",project("header",Envelope("SUCCESS",{"title":"\ud800"}),correlated=True),Projection("UNAVAILABLE"))
    check("oversized_title",project("header",Envelope("SUCCESS",{"title":"a"*257}),correlated=True),Projection("UNAVAILABLE"))
    check("wrong_wrapper",project("header",None,correlated=True),Projection("UNAVAILABLE"))
    check("unknown_status_type",project("header",Envelope(0,model),correlated=True),Projection("UNAVAILABLE"))
    env=Envelope("SUCCESS",list1)
    first=project("episodes",env,correlated=True)
    row["label"]="2"
    second=project("episodes",env,correlated=True)
    check("snapshot_not_alias",first,Projection("OBSERVED",labels=("01",)))
    check("same_wrapper_mutated_payload",second,Projection("OBSERVED",labels=("2",)))
    env.status="LOADING"
    check("same_wrapper_loading",project("episodes",env,correlated=True),Projection("LOADING"))
    env.status="ERROR"
    check("same_wrapper_error",project("episodes",env,correlated=True),Projection("ERROR"))
    env.status="SUCCESS"
    check("same_wrapper_no_correlation",project("episodes",env),Projection("UNCORRELATED"))
    check("private_fields_not_projected","private" in repr(first)+repr(second),False)
    check("independent_status",project_pair(Envelope("SUCCESS",model),Envelope("LOADING",list1),header_correlated=True,episodes_correlated=True),(Projection("OBSERVED","Local title"),Projection("LOADING")))
    check("no_inferred_pair_correlation",project_pair(Envelope("SUCCESS",model),env,header_correlated=True),(Projection("OBSERVED","Local title"),Projection("UNCORRELATED")))
    check("completed_does_not_grant_correlation",project_pair(Envelope("SUCCESS",model),Envelope("EMPTY",[]),episodes_completed=True),(Projection("UNCORRELATED"),Projection("UNCORRELATED")))
    assert n==126, n
    print("CP_QA_DETAIL_ENVELOPE_POLICY_PASS checks="+str(n))

if __name__=="__main__":
    tests()
