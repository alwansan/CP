#!/usr/bin/env python3
"""Independently verify actual IMMS entry evidence before original strict pair."""
from pathlib import Path
import hashlib,importlib.util,json,re,subprocess,sys,tempfile
BASE=Path("qa/home-compose-search-query-settled/check.py")
sys.path.insert(0,str(BASE.parent))
spec=importlib.util.spec_from_file_location("settled_checker",BASE)
settled=importlib.util.module_from_spec(spec);spec.loader.exec_module(settled)
original=settled.old
req=settled.req
LIVE=re.compile(r"(?m)^[ \t]*mLiveEntries: (\d+) elements[ \t]*$")
HISTORY=re.compile(r"(?m)^[ \t]*mImeTrackerService#History:[ \t]*\r?\n[ \t]*mLiveEntries: (\d+) elements[ \t]*$")
SHOWN=re.compile(r"(?m)^[ \t]*mInputShown=(true|false)[ \t]*$")
OBS=re.compile(r"CP_HOME_QUERY_IME_ENTRY_OBS mode=(legacy|compose) stage=(sample|pre-tap) index=(\d+) file=([\w-]+\.txt) live=(\d+) shown=(true|false) sameFrame=(true|false) editorFocus=(true|false) ready=(true|false)")
def parse(raw):
    live=LIVE.findall(raw);hist=HISTORY.findall(raw);shown=SHOWN.findall(raw)
    assert "DUMP TIMEOUT" not in raw and len(live)==len(hist)==len(shown)==1 and live==hist,"complete unique IMMS history and visibility"
    return int(live[0]),shown[0]=="true"
TRANSPORT=re.compile(r"CP_HOME_QUERY_IME_DUMP_TRANSPORT mode=(legacy|compose) stage=(sample|pre-tap) index=(\d+) length=(\d+) successMarker=(true|false) timeout=(true|false) filterSuccess=(true|false)")
def expected_projection(raw):
    assert 0<len(raw)<=2097152 and raw.endswith(b"\n") and b"\x00" not in raw,"bounded complete raw IMMS file"
    lines=raw.split(b"\n")[:-1]
    assert 0<len(lines)<=32768 and all(len(line)<=524288 for line in lines),"bounded raw IMMS lines"
    selected=b"".join(line+b"\n" for line in lines if line.lstrip(b" \t").startswith((b"mInputShown=",b"mLiveEntries:")) or b"DUMP TIMEOUT" in line)
    assert len(selected)<=8192,"bounded IMMS projection"
    return b"CP_IME_DUMP_EXIT=0\n"+selected+f"CP_IME_FILTER_LINES={len(lines)} bytes={len(raw)}\nCP_IME_FILTER_EXIT=0\n".encode()
def verify_projection(path):
    raw=path.read_bytes()
    transport=Path(str(path)+".transport").read_bytes()
    errors=Path(str(path)+".filter-error").read_bytes()
    req(not errors,"no bounded IMMS scan error")
    req(transport==expected_projection(raw),"entire raw IMMS file independently projects to exact transport record")
    return transport.decode("utf-8")
def verify_bootstrap(root):
    script=Path(__file__).with_name("dump-imms.sh")
    digest=hashlib.sha256(script.read_bytes()).hexdigest()
    req((root/"ime-dump-script-sha256.txt").read_text().strip()==digest,"actual pushed IMMS script matches source")
    raw=(root/"ime-dump-bootstrap.txt").read_text(errors="replace")
    shown=verify_projection(root/"ime-dump-bootstrap.txt")
    req((root/"ime-dump-bootstrap-result.txt").read_bytes()==shown.encode("utf-8"),"actual bootstrap stdout equals retained projection")
    req((root/"ime-dump-bootstrap-exit.txt").read_text().strip()=="0" and not (root/"ime-dump-bootstrap-stderr.txt").read_bytes(),"actual bootstrap exit and stderr")
    req(shown.startswith("CP_IME_DUMP_EXIT=0\n") and shown.endswith("CP_IME_FILTER_EXIT=0\n") and "DUMP TIMEOUT" not in shown,"actual bootstrap transport and bounded scan success")
    req(parse(raw)==(int(LIVE.findall(shown)[0]),SHOWN.findall(shown)[0]=="true") and len(LIVE.findall(shown))==len(SHOWN.findall(shown))==1,"actual bootstrap raw fields match transport output")
    print("CP_HOME_QUERY_IME_DUMP_BOOTSTRAP_PASS")
def check(mode,root):
    verify_bootstrap(root)
    log=(root/"logs/logcat.txt").read_text(errors="replace")
    samples=list(re.finditer("CP_HOME_QUERY_SAMPLE"+original.PAT,log))
    before=[m for m in samples if m["phase"]=="before"]
    frame=[m for m in re.finditer("CP_HOME_QUERY_FRAME"+original.PAT,log) if m["phase"]=="before"]
    capture=[m for m in re.finditer("CP_HOME_QUERY_CAPTURE"+original.PAT,log) if m["phase"]=="before"]
    obs=list(OBS.finditer(log));samples_obs=[m for m in obs if m.group(2)=="sample"]
    tap=[m for m in obs if m.group(2)=="pre-tap"]
    req(len(frame)==len(capture)==len(tap)==1 and len(before)>=3 and len(samples_obs)>=3,"before frame, stable samples and one pre-tap observation")
    indexes=[int(m.group(3)) for m in samples_obs]
    req(indexes==sorted(set(indexes)) and all(1<=i<=len(before) for i in indexes),"unique actual before sample indexes")
    req(indexes[-3:]==list(range(len(before)-2,len(before)+1)) and all(m.group(9)=="true" for m in samples_obs[-3:]),"three consecutive original before samples with no live IME transactions")
    req(tap[0].group(3)=="0" and tap[0].group(9)=="true","no pending IME transaction immediately before focus tap")
    actual_tap=re.search(r"CP_HOME_QUERY_INPUT mode="+mode+r" action=focus kind=tap once=true",log)
    req(actual_tap is not None and capture[0].start()<tap[0].start()<actual_tap.start(),"pre-tap observation after unchanged before capture and before one real tap")
    for m,i in zip(samples_obs,indexes):
        upper=before[i].start() if i<len(before) else frame[0].start()
        req(before[i-1].start()<m.start()<upper,"actual sample then read-only observation before next frame")
        req(m.group(8)==before[i-1]["focus"],"actual sampled editor focus")
    transport=list(TRANSPORT.finditer(log))
    req(len(transport)==len(obs),"one successful real dump transport per entry observation")
    for t,m in zip(transport,obs):
        req(t.groups()[:3]==m.groups()[:3] and int(t.group(4))>0 and t.groups()[4:]==("true","false","true") and t.start()<m.start(),"actual successful dump transport before parsed observation")
    files=[]
    for t,m in zip(transport,obs):
        who,stage,index,name,live,shown,same,focus,ready=m.groups()
        req(who==mode and name==f"{mode}-{stage}-{index}.txt","exact named raw IMMS observation")
        files.append(name)
        path=root/"ime-entry"/name
        projected=verify_projection(path)
        raw=path.read_text(errors="replace")
        actual=parse(raw)
        req(LIVE.findall(projected)==[live] and SHOWN.findall(projected)==[shown] and actual==(int(live),shown=="true"),"raw Android IMMS state matches projected fields and log")
        req(int(t.group(4))==len(projected.encode("utf-16-le"))//2,"actual Java transport length equals retained output")
        req((ready=="true")== (int(live)==0 and shown=="false" and same=="true" and focus=="false"),"independent entry readiness")
    expected_files={name+suffix for name in files for suffix in ("",".transport",".filter-error")}
    req(len(files)==len(set(files)) and {p.name for p in (root/"ime-entry").iterdir()}==expected_files,"every raw IMMS dump, projection and error record accounted for")
    req("CP_HOME_QUERY_CAPTURE_MISMATCH" not in log and "CP_HOME_QUERY_CAPTURE_MISSING" not in log,"no failed capture ignored")
    result=settled.check(mode,root)
    print("CP_HOME_QUERY_IME_ENTRY_MODE_PASS",mode,"samples",len(samples_obs),"pending_observations",sum(int(m.group(5))>0 for m in samples_obs))
    return result
def projection_selftest():
    # Benign synthetic text only; no reproduction or investigation of the previous tool crash.
    raw=b" header\n\tmInputShown=false\n  mImeTrackerService#History:\n    mLiveEntries: 0 elements\n  note mInputShown=true\n"
    prefix=Path(__file__).with_name("dump-imms.sh").read_text().split("# Entry point:",1)[0]
    with tempfile.TemporaryDirectory() as tmp:
        p=Path(tmp)/"raw.txt"
        p.write_bytes(raw)
        script=prefix+'\nscan_imms "$1"\nprintf "%s" "CP_IME_DUMP_EXIT=0\n${projection}CP_IME_FILTER_LINES=$scan_lines bytes=$scan_bytes\nCP_IME_FILTER_EXIT=0\n"\n'
        result=subprocess.run(["sh","-c",script,"sh",str(p)],capture_output=True,check=True,timeout=15)
        assert result.stdout==expected_projection(raw) and not result.stderr,"shell and host projection exact match"
        # The actual two bootstrap dumps contained a 159706-byte line.
        # A benign synthetic long line, not the original diagnostic crash.
        for size in (159706,524288):
            good=raw+b"ordinary long data "+b"x"*(size-19)+b"\n"
            assert len(good.split(b"\n")[-2])==size
            p.write_bytes(good)
            result=subprocess.run(["sh","-c",script,"sh",str(p)],capture_output=True,check=True,timeout=15)
            assert result.stdout==expected_projection(good) and not result.stderr,"complete valid long-line projection"
        for bad in (b"",b"missing final newline",b"x"*2097153,b"x"*524289+b"\n",b"\n"*32769):
            p.write_bytes(bad)
            result=subprocess.run(["sh","-c",script,"sh",str(p)],capture_output=True,timeout=15)
            assert result.returncode!=0 and result.stderr,"bounded scanner fails with recorded error"
    print("CP_HOME_QUERY_IME_PROJECTION_SELFTEST_PASS")
def main():
    mode=sys.argv[1]
    if mode=="selftest":
        raw="  mInputShown=false\n  mImeTrackerService#History:\n    mLiveEntries: 2 elements\n    mEntries: 4 elements\n"
        assert parse(raw)==(2,False)
        assert parse(raw.replace("2 elements","0 elements").replace("false","true"))==(0,True)
        for bad in (raw+"\n  mInputShown=true\n",raw.replace("mImeTrackerService#History:","other"),raw+"DUMP TIMEOUT",raw.replace("mLiveEntries: 2 elements","")):
            try:parse(bad)
            except AssertionError:pass
            else:raise AssertionError("malformed raw IMMS dump accepted")
        projection_selftest()
        subprocess.run([sys.executable,str(BASE),"selftest"],check=True)
        print("CP_HOME_QUERY_IME_ENTRY_SELFTEST_PASS")
        return
    root=Path(sys.argv[2])
    if mode=="bootstrap":verify_bootstrap(root);return
    if mode!="compare":check(mode,root);return
    a=check("legacy",root/"legacy");b=check("compose",root/"compose")
    subprocess.run([sys.executable,str(BASE),"compare",str(root)],check=True)
    req(a==b,"original strict tuple unchanged")
    print("CP_HOME_QUERY_IME_ENTRY_STRICT_PAIR_PASS scope=editor-clear-ime tabSwitch=NOT_TESTED")
if __name__=="__main__":main()
