#!/usr/bin/env python3
"""Use the verified IMMS and settled observers with the new nine-phase core."""
from pathlib import Path
import importlib.util,json,subprocess,sys
import check_core as core
BASE=Path("qa/home-compose-search-query-ime-entry/check.py")
spec=importlib.util.spec_from_file_location("verified_entry",BASE)
entry=importlib.util.module_from_spec(spec);spec.loader.exec_module(entry)
# Original on-disk checker and closed editor evidence remain untouched.
entry.original=core
entry.settled.old=core
entry.settled.BUDGET={"typed":90000,"typed-back":20000,"tab-1":20000,"tab-2":20000,"tab-0":20000}
req=core.req
def main():
    mode=sys.argv[1]
    if mode=="selftest":
        subprocess.run([sys.executable,str(BASE),"selftest"],check=True)
        subprocess.run([sys.executable,str(Path(__file__).with_name("check_core.py")),"selftest"],check=True)
        sample={"tabs":"true","pager":"true","ime":"false","focus":"false","scroll":"0","minhit":"24","tab0":"200,10,300,70","tab1":"100,10,200,70","tab2":"0,10,100,70"}
        req(core.tab_targets(sample),"fully visible disjoint RTL tabs")
        req(not core.tab_targets(dict(sample,tab1="90,10,210,70")) and not core.tab_targets(dict(sample,tab2="none")) and not core.tab_targets(dict(sample,scroll="2")),"reject overlap hidden and unsettled tab targets")
        print("CP_HOME_QUERY_TABS_SELFTEST_PASS");return
    root=Path(sys.argv[2])
    if mode=="bootstrap":entry.verify_bootstrap(root);return
    if mode!="compare":entry.check(mode,root);return
    a=entry.check("legacy",root/"legacy");b=entry.check("compose",root/"compose")
    for name in ("identity.txt","avd-config.ini","image-source.properties","emulator-source.properties","emulator-version.txt","launch-command.txt","host-libpulse.txt"):
        req((root/"legacy"/"cold-boot"/name).read_bytes()==(root/"compose"/"cold-boot"/name).read_bytes(),"same actual cold boot environment "+name)
    names=("identity","QA","year","natural startup branch","exact original query/tab/IME frames","observed result wrapper snapshots","actual tab bounds and pager scroll")
    equality={name:l==r for name,l,r in zip(names,a,b)}
    Path("comparison/all-equalities.json").write_text(json.dumps({"strict_equalities":equality,"legacy_deferred":bool(a[3]),"compose_deferred":bool(b[3]),"legacy_result_snapshots":a[5],"compose_result_snapshots":b[5],"legacy_tab_geometry":a[6],"compose_tab_geometry":b[6],"all_equal":a==b},indent=2)+"\n")
    for name,value in equality.items():req(value,"strict pair "+name)
    req(a==b,"exact tab pair tuple")
    print("CP_HOME_QUERY_TABS_STRICT_PAIR_PASS scope=offline-physical-tabs order=0,1,2,0")
if __name__=="__main__":main()
