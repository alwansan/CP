#!/usr/bin/env python3
"""Recover the R8 mapping only from an exact, unsigned reproduction of fixed DEX.
No original-app assembly, signing, installation, or relaxed ABI checks.
"""
import hashlib,json,re,sys,zipfile
from pathlib import Path

FIXED_APK="ddb61181f6be3735d9c36f7d67aa7a374255679a9fc6defcf73ccc508612ebfe"
FIXED_DEX="32b93b69f79af5aed2ac1b2548c4e203f79fc944832a744de7d20683b7d1c837"
PREFIX="com.alwansan.cinemana.uiisolated."
# Exact changed old types from independently inspected artifact 15344933116.
AFFECTED={PREFIX+x for x in ("Rd","yi","hb","Pv","X9","nt","Bi","M8")}
HEADER=re.compile(r"^(\S+) -> (\S+):$")

def require(ok,msg):
    if not ok: raise ValueError(msg)

def sha(data):return hashlib.sha256(data).hexdigest()

def names(text):
    result={}
    for line in text.splitlines():
        m=HEADER.fullmatch(line)
        if m:
            src,dst=m.groups()
            require(src not in result or result[src]==dst,"inconsistent class mapping: "+src)
            result[src]=dst
    require(result,"empty R8 class mapping")
    return result

def service_aliases(z):
    files=sorted(n for n in z.namelist() if n.startswith("META-INF/services/"+PREFIX))
    require(len(files)==2,"unexpected fixed service entries")
    result=set()
    for n in files:
        result.add(n.rsplit("/",1)[1])
        providers=[x.split("#",1)[0].strip() for x in z.read(n).decode("utf-8").splitlines()]
        providers=[x for x in providers if x]
        require(providers and all(x.startswith(PREFIX) for x in providers),"unexpected provider namespace")
        result.update(providers)
    return result

def targeted(before,after,targets):
    result=[]
    for alias in sorted(targets):
        left={src for src,dst in before.items() if dst==alias}
        right={src for src,dst in after.items() if dst==alias}
        result.append({"alias":alias,"baseline_count":len(left),"new_count":len(right),"exact_source_set":bool(left) and left==right})
    return result

def attest(candidate,baseline,mapping,out):
    require(sha(candidate.read_bytes())==FIXED_APK,"fixed APK identity")
    with zipfile.ZipFile(candidate) as c,zipfile.ZipFile(baseline) as b:
        require(c.testzip() is None and b.testzip() is None,"baseline ZIP CRC")
        fixed=c.read("classes12.dex")
        require(sha(fixed)==FIXED_DEX,"fixed DEX identity")
        dex_names=[n for n in b.namelist() if re.fullmatch(r"classes(?:\d+)?\.dex",n)]
        require(dex_names==["classes.dex"],"baseline DEX count")
        actual=b.read("classes.dex")
        m=mapping.read_bytes(); old=names(m.decode("utf-8"))
        targets=AFFECTED|service_aliases(c)
        rows=targeted(old,old,targets)
        report={"fixed_dex_sha256":sha(fixed),"reproduced_dex_sha256":sha(actual),"dex_byte_identical":fixed==actual,"mapping_sha256":sha(m),"mapping_class_entries":len(old),"targets":rows}
    (out/"baseline-mapping.json").write_text(json.dumps(report,indent=2)+"\n")
    require(report["dex_byte_identical"],"baseline DEX reproduction differs; no mapping reuse")
    require(all(x["exact_source_set"] for x in rows),"baseline mapping target absent")
    print("CP_APPEARANCE_BASELINE_MAPPING_ATTESTED",json.dumps({"dex_sha256":FIXED_DEX,"mapping_sha256":sha(m),"targets":len(rows)}))

def verify(candidate,oldmap,newmap,out):
    proof=json.loads((out/"baseline-mapping.json").read_text())
    old=oldmap.read_bytes(); new=newmap.read_bytes()
    require(proof["dex_byte_identical"] is True and proof["fixed_dex_sha256"]==FIXED_DEX and proof["reproduced_dex_sha256"]==FIXED_DEX and proof["mapping_sha256"]==sha(old),"baseline mapping attestation mismatch")
    require(sha(candidate.read_bytes())==FIXED_APK,"candidate changed")
    with zipfile.ZipFile(candidate) as c:targets=AFFECTED|service_aliases(c)
    rows=targeted(names(old.decode("utf-8")),names(new.decode("utf-8")),targets)
    summary={"old_mapping_sha256":sha(old),"new_mapping_sha256":sha(new),"targets":rows,"all_exact":all(x["exact_source_set"] for x in rows)}
    (out/"mapping-continuity.json").write_text(json.dumps(summary,indent=2)+"\n")
    require(summary["all_exact"],"previous ABI/service alias maps to different original source class set")
    print("CP_APPEARANCE_MAPPING_CONTINUITY_PASS",json.dumps({"aliases":len(rows),"old_map_sha256":sha(old),"new_map_sha256":sha(new)}))

def selftest():
    a=names("# R8\na.A -> x:\n    int f -> a\na.B -> x:\na.C -> y:\n")
    require(all(x["exact_source_set"] for x in targeted(a,a,{"x","y"})),"positive alias check")
    for bad in ({"a.A":"x","a.C":"y"},{"a.A":"x","a.B":"z","a.C":"y"},{**a,"a.D":"x"},{**a,"a.C":"x"}):
        require(not all(x["exact_source_set"] for x in targeted(a,bad,{"x","y"})),"bad alias assignment accepted")
    require(not targeted(a,a,{"missing"})[0]["exact_source_set"],"missing alias accepted")
    try:names("a.A -> x:\na.A -> y:\n")
    except ValueError:pass
    else:raise ValueError("conflicting mapping accepted")
    print("CP_APPEARANCE_MAPPING_SELFTEST_PASS positive=1 negative=6")

if __name__=="__main__":
    if sys.argv[1:]==["selftest"]:selftest()
    else:
        require(len(sys.argv)==6,"usage: mapping.py attest|verify APK BASELINE_OR_OLDMAP MAP OUT")
        fn={"attest":attest,"verify":verify}[sys.argv[1]]
        fn(*map(Path,sys.argv[2:]))
