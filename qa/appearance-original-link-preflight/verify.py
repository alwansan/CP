#!/usr/bin/env python3
"""Conservative binary preflight; no assembly or execution of the original app."""
import hashlib,json,re,struct,sys,zipfile
from pathlib import Path
base,candidate,relocated,linked,standalone,aapt2,out=map(Path,sys.argv[1:])
sys.path[:0]=[str(base/"patches/native-compose-audit"),str(base/"patches/native-compose-resource-coexistence")]
from native_dependency_audit import dex_definitions,compare_declared,original_resources
from resource_coexistence import dump,compare,lab_body_compare
def sha(b):return hashlib.sha256(b).hexdigest()
def require(ok,msg):
    if not ok:raise ValueError(msg)
def string_types(d):
    u=lambda off:struct.unpack_from("<I",d,off)[0]
    sn,so,tn,to=u(56),u(60),u(64),u(68)
    ss=[]
    for i in range(sn):
        p=u(so+4*i)
        for _ in range(5):
            b=d[p];p+=1
            if b<128:break
        else:raise ValueError("invalid string length")
        raw=d[p:d.index(b"\0",p)].replace(b"\xc0\x80",b"\0")
        ss.append(raw.decode("utf8","surrogatepass"))
    return set(ss),{ss[u(to+4*i)] for i in range(tn)}
expected_sha="ddb61181f6be3735d9c36f7d67aa7a374255679a9fc6defcf73ccc508612ebfe"
require(sha(candidate.read_bytes())==expected_sha,"candidate SHA changed")
entry="Lcom/alwansan/cinemana/appearancehost/AppearancePresetMount;"
old_home="Lcom/alwansan/cinemana/composelab/HomeDockMount;"
old_native="Lcom/alwansan/cinemana/composelab/NativeUiProbeActivity;"
old_minimal="Lcom/alwansan/cinemana/composelab/LabMinimalApplication;"
with zipfile.ZipFile(candidate) as c,zipfile.ZipFile(relocated) as r,zipfile.ZipFile(standalone) as s:
    require(c.testzip() is None and r.testzip() is None and s.testzip() is None,"zip CRC failure")
    names=[n for n in c.namelist() if re.fullmatch(r"classes(?:\d+)?\.dex",n)]
    require(len(names)==14 and len(set(names))==14 and "classes12.dex" in names,"candidate dex layout")
    require([n for n in r.namelist() if re.fullmatch(r"classes(?:\d+)?\.dex",n)]==["classes.dex"],"expected one new isolated dex")
    old=c.read("classes12.dex");new=r.read("classes.dex")
    require(sha(old)=="32b93b69f79af5aed2ac1b2548c4e203f79fc944832a744de7d20683b7d1c837","old isolated dex SHA")
    require(old[:8]==new[:8]==b"dex\n037\0","DEX version")
    oc=dex_definitions(old);nc=dex_definitions(new)
    require(len(oc)==2467 and len(set(oc))==len(oc) and len(set(nc))==len(nc),"isolated definitions")
    retained=set();incoming=set();incoming_names=set()
    dotted={x[1:-1].replace("/","."):x for x in oc}
    for n in names:
        if n=="classes12.dex":continue
        d=c.read(n);cs=dex_definitions(d)
        require(len(cs)==len(set(cs)) and not retained.intersection(cs),"retained duplicates")
        retained.update(cs)
        strings,types=string_types(d)
        incoming.update({x.lstrip("[") for x in types}&set(oc))
        incoming_names.update(dotted[x] for x in strings if x in dotted)
        incoming_names.update(strings&set(oc))
    require(len(retained)==17763 and not retained.intersection(oc),"fixed candidate class union")
    overlap=sorted(retained.intersection(nc))
    require(not overlap,"new DEX conflicts: "+repr(overlap[:20]))
    required=incoming|incoming_names|{old_home,old_native,old_minimal}
    require(required<=set(oc) and required<=set(nc),"missing old boundary classes: "+repr(sorted(required-set(nc))))
    before=dex_definitions(old,required);after=dex_definitions(new,required|{entry})
    require(entry in after and after[entry]["flags"]&1,"missing public Appearance class")
    method="attachReadOnly(Landroid/app/Activity;)Ljava/lang/AutoCloseable;"
    require(after[entry]["methods"].get(method,0)&9==9,"missing public static platform entry")
    require(not any("attachFixture" in sig for sig in after[entry]["methods"]),"fixture method retained")
    new_strings,_=string_types(new)
    require(not any("appearanceprobe" in x or "attachFixture" in x for x in new_strings),"fixture references leaked")
    diffs=[]
    for k in sorted(required):
        diffs.extend(compare_declared(k,before[k],after[k]))
    # Allow no removed/changed old declaration. Added declarations also need review.
    (out/"boundary-abi-differences.json").write_text(json.dumps(diffs,indent=2)+"\n")
    require(not diffs,"existing boundary ABI changed: "+repr(diffs[:6]))
    libs={f"lib/{a}/libandroidx.graphics.path.so" for a in ("arm64-v8a","armeabi-v7a","x86","x86_64")}
    def services(z):return {n for n in z.namelist() if n.startswith("META-INF/services/com.alwansan.cinemana.uiisolated.")}
    selected=libs|services(c)
    require(len(services(c))==2 and services(c)==services(s),"service loader names changed")
    require(all(n in s.namelist() and c.read(n)==s.read(n) for n in selected),"JNI/service loader payload differs")
    for n in services(c):
        interface=n.split("/")[-1]
        providers=[x.split("#",1)[0].strip() for x in c.read(n).decode("utf8").splitlines()]
        providers=[x for x in providers if x]
        require(providers and all("L"+x.replace(".","/")+";" in nc for x in [interface]+providers),"service class missing")
    receipts={"fixed_dex_sha256":sha(old),"new_isolated_dex_sha256":sha(new),"retained_classes":len(retained),"new_classes":len(nc),"overlap":len(overlap),"old_boundary_classes":sorted(required),"incoming_type_count":len(incoming),"incoming_name_count":len(incoming_names),"boundary_abi_differences":len(diffs),"entry":method,"jni_service_payloads_identical":len(selected)}
    (out/"dex-summary.json").write_text(json.dumps(receipts,indent=2)+"\n")
    print("CP_APPEARANCE_LINK_DEX_PASS",json.dumps(receipts))
old_table=dump(str(aapt2),candidate);new_table=dump(str(aapt2),linked)
orig=original_resources(base/"Cinemana_PATCH252_Project/app")
old_cp={k:v for k,v in old_table.items() if k.split("/",1)[1].startswith("cpui_")}
require(len(old_cp)==263 and {k:v["id"] for k,v in old_table.items() if k not in old_cp}==orig,"fixed original resource identity")
require(set(new_table)==set(old_cp),"resource set changed")
errors=compare(new_table,old_cp,"new isolated",headers=False)
rejected=[];accepted=0
with zipfile.ZipFile(linked) as left,zipfile.ZipFile(candidate) as right:
    for issue in errors:
        _,key,kind=issue
        if kind=="value_block" and key in new_table and key in old_cp:
            same,evidence=lab_body_compare(key,new_table[key]["body"],old_cp[key]["body"],left,right)
            if same and evidence:
                accepted+=1
                continue
        rejected.append(issue)
(out/"resource-differences.json").write_text(json.dumps(rejected,indent=2)+"\n")
require(not rejected,"resource parity differences: "+repr(rejected[:12]))
require(sha(candidate.read_bytes())==expected_sha,"candidate changed")
summary={"original_resources":len(orig),"isolated_resources":len(old_cp),"resource_differences":len(rejected),"byte_identical_drawable_path_variants":accepted,"candidate_sha256":expected_sha,"signed_or_assembled_app":False,"installed":False,"runtime_linkage":False}
(out/"resource-summary.json").write_text(json.dumps(summary,indent=2)+"\n")
print("CP_APPEARANCE_LINK_PREFLIGHT_PASS",json.dumps(summary))
