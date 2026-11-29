#!/usr/bin/env python3
"""Replay exact successful settled Compose artifact and diagnose only Legacy."""
import hashlib,io,json,os,stat,subprocess,sys
from pathlib import Path,PurePosixPath
import urllib.error,urllib.parse,urllib.request,zipfile
HERE=Path(__file__).resolve().parent
LOCK=json.loads((HERE/"lock.json").read_text())
ROOT=Path.cwd()
PAIR=ROOT/"pair"
OUT=ROOT/"comparison"
CHECK=ROOT/"qa/home-compose-search-query-settled/check.py"
RUN=ROOT/"qa/home-compose-search-query-settled/run.sh"
def require(ok,reason):
    if not ok:raise RuntimeError(reason)
def sha(data):return hashlib.sha256(data).hexdigest()
def git(*args):return subprocess.check_output(["git",*args],text=True).strip()
def pinned():
    require(sys.flags.optimize==0 and os.environ["GITHUB_REPOSITORY"]==LOCK["repository"]=="alwansan/CP","exact repo")
    require(git("rev-parse","HEAD")==LOCK["runtime_qa"],"exact pinned runtime checkout")
    require(git("hash-object",str(CHECK))==LOCK["runtime_checker_blob"],"unchanged strict checker")
def runtime_env():
    # This records the actual pinned source checkout, not the outer workflow ref.
    return dict(os.environ,GITHUB_SHA=LOCK["runtime_qa"],EXPECTED_JAVA_SHA=LOCK["generated_java_sha256"])
def checker(*args):
    subprocess.run([sys.executable,str(CHECK),*map(str,args)],env=runtime_env(),check=True)
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None

def download_compose():
    item = LOCK["compose"]
    api = "https://api.github.com/repos/" + LOCK["repository"]
    opener = urllib.request.build_opener(NoRedirect())
    def request(path):
        return urllib.request.Request(api + path, headers={
            "Authorization": "Bearer " + os.environ["GH_TOKEN"],
            "Accept": "application/vnd.github+json", "X-GitHub-Api-Version": "2022-11-28",
            "User-Agent": "cp-query-exact-resume"})
    def get(path):
        with opener.open(request(path), timeout=30) as response:
            data = response.read(4_000_001)
            require(len(data) <= 4_000_000, "bounded metadata")
            return json.loads(data)

    run = get(f"/actions/runs/{item['run_id']}")
    require(run["id"] == item["run_id"] and run["head_sha"] == item["workflow_qa"]
            and run["head_branch"] == "qa/visual-smoke-45879366577"
            and run["status"] == "completed", "exact original completed run")
    jobs = get(f"/actions/runs/{item['run_id']}/attempts/{item['attempt']}/jobs?per_page=100")
    require(jobs["total_count"] == len(jobs["jobs"]), "complete attempt job listing")
    matched = [j for j in jobs["jobs"] if j["id"] == item["job_id"]]
    require(len(matched) == 1, "exact retained Compose job")
    job = matched[0]
    require(job["run_id"] == item["run_id"] and job["run_attempt"] == item["attempt"]
            and job["head_sha"] == item["workflow_qa"] and job["name"] == item["job_name"]
            and job["status"] == "completed" and job["conclusion"] == item["github_conclusion"],
            "exact successful Compose job, original pair failure preserved")
    require([s["name"] for s in job["steps"] if s["conclusion"] == "failure"] ==
            [], "no failed steps in retained Compose job")
    require(any(s["name"] == item["runtime_step"] and s["conclusion"] == "success" for s in job["steps"]), "actual Compose runtime step success")
    listed = get(f"/actions/runs/{item['run_id']}/artifacts?per_page=100")
    require(listed["total_count"] == len(listed["artifacts"]), "complete artifact listing")
    matches = [a for a in listed["artifacts"] if a["id"] == item["artifact_id"]]
    require(len(matches) == 1, "exact retained ID")
    a = matches[0]
    require(a["name"] == item["name"] and a["size_in_bytes"] == item["bytes"]
            and a["digest"] == "sha256:" + item["sha256"] and a["expired"] is False,
            "exact original metadata")
    require(a["workflow_run"]["id"] == item["run_id"]
            and a["workflow_run"]["head_sha"] == item["workflow_qa"]
            and a["workflow_run"]["head_branch"] == "qa/visual-smoke-45879366577",
            "exact artifact provenance")
    require(job["started_at"] <= a["created_at"] <= job["completed_at"], "artifact time within original job")
    size = item["bytes"]
    require(0 < size <= 4_000_000, "bounded archive")
    try:
        with opener.open(request(f"/actions/artifacts/{item['artifact_id']}/zip"), timeout=30) as response:
            data = response.read(size + 1)
    except urllib.error.HTTPError as e:
        require(e.code in (301, 302, 303, 307, 308), "download redirect")
        location = e.headers.get("Location", "")
        require(urllib.parse.urlsplit(location).scheme == "https", "HTTPS storage")
        with urllib.request.urlopen(urllib.request.Request(location, headers={"User-Agent": "cp-query-exact-resume"}), timeout=45) as response:
            require(urllib.parse.urlsplit(response.geturl()).scheme == "https", "HTTPS final storage")
            data = response.read(size + 1)
    require(len(data) == size and sha(data) == item["sha256"], "exact archive SHA256 and bytes")
    folder = PAIR / "compose"
    folder.mkdir(parents=True, exist_ok=False)
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        infos = archive.infolist()
        require(len(infos) == item["entries"] and len({x.filename for x in infos}) == len(infos), "exact entry count")
        require(sum(x.file_size for x in infos) <= 32_000_000, "bounded extracted bytes")
        for info in infos:
            p = PurePosixPath(info.filename)
            require(not p.is_absolute() and ".." not in p.parts and "\\" not in info.filename
                    and not stat.S_ISLNK(info.external_attr >> 16), "safe archive paths")
        require(archive.testzip() is None, "all ZIP CRCs")
        archive.extractall(folder)
    print(f"CP_HOME_QUERY_RETAINED_COMPOSE_EXACT_ID id={item['artifact_id']} sha256={item['sha256']} github_conclusion=success", flush=True)
    return folder

def prepare():
    pinned()
    require(git("hash-object",str(RUN))==LOCK["runtime_run_blob"],"unchanged original run wrapper")
    OUT.mkdir(exist_ok=False)
    checker("selftest")
    folder=download_compose()
    require("Runtime exit: 0" in (folder/"REPORT.md").read_text().splitlines(),"retained runtime exit zero")
    checker("compose",folder)
    require("<no ANR has occurred since boot>" in (folder/"cold-boot/final-lastanr.txt").read_text(),"retained final no ANR")
    log=(folder/"logs/logcat.txt").read_text()
    require("deferred=false pending=false running=false optout=false stableFrames=3" in log,"retained natural startup false")
    record={"runtime_qa":LOCK["runtime_qa"],"workflow_qa":os.environ["GITHUB_SHA"],"workflow_run":os.environ["GITHUB_RUN_ID"],"workflow_attempt":os.environ["GITHUB_RUN_ATTEMPT"],"generated_java_sha256":LOCK["generated_java_sha256"],"compose":LOCK["compose"],"failed_legacy":LOCK["failed_legacy"]}
    (OUT/"selection.json").write_text(json.dumps(record,indent=2)+"\n")
    print("CP_HOME_QUERY_RETAINED_SETTLED_COMPOSE_PASS",flush=True)
def patch():
    pinned()
    require(git("hash-object",str(RUN))==LOCK["runtime_run_blob"],"exact original run wrapper before patch")
    old=RUN.read_text()
    changes=[
        ('adb logcat -c\ncollect(){','adb logcat -c\nime_pid=\ncollect(){'),
        ('    set +e\n    timeout 20 adb logcat -d','    set +e\n    if [[ -n "$ime_pid" ]]; then\n        kill -TERM "$ime_pid" 2>/dev/null || rc=1\n        wait "$ime_pid" || rc=1\n        timeout 10 adb shell dumpsys -t 8 input_method > evidence/ime-diagnostic/after-input-method.txt 2>&1 || rc=1\n    fi\n    timeout 20 adb logcat -d'),
        ('trap collect EXIT\npython3 qa/home-compose-search-query-settled/offline.py observe','trap collect EXIT\nmkdir -p evidence/ime-diagnostic\nfor key in default_input_method show_ime_with_hard_keyboard; do timeout 10 adb shell settings get secure "$key" > "evidence/ime-diagnostic/$key.txt"; done\ntimeout 10 adb shell dumpsys -t 8 input_method > evidence/ime-diagnostic/before-input-method.txt\npython3 "$IME_DIAG_DIR/ime_trace.py" evidence/ime-diagnostic &\nime_pid=$!\npython3 qa/home-compose-search-query-settled/offline.py observe')]
    new=old
    for a,b in changes:
        require(new.count(a)==1,"unique passive trace anchor")
        new=new.replace(a,b,1)
    RUN.write_text(new)
    subprocess.run(["bash","-n",str(RUN)],check=True)
    (OUT/"wrapper-patch.json").write_text(json.dumps({"old_blob":LOCK["runtime_run_blob"],"new_sha256":sha(RUN.read_bytes()),"scope":"read-only IME trace and transition snapshot; original gates/physical input unchanged"},indent=2)+"\n")
def compare():
    pinned()
    record=json.loads((OUT/"selection.json").read_text())
    require(record["runtime_qa"]==LOCK["runtime_qa"] and record["workflow_qa"]==os.environ["GITHUB_SHA"] and record["workflow_run"]==os.environ["GITHUB_RUN_ID"] and record["workflow_attempt"]==os.environ["GITHUB_RUN_ATTEMPT"],"same run provenance")
    folder=ROOT/"evidence"
    require((folder/"workflow-commit.txt").read_text().strip()==os.environ["GITHUB_SHA"],"actual outer workflow SHA")
    require("<no ANR has occurred since boot>" in (folder/"cold-boot/final-lastanr.txt").read_text(),"fresh Legacy final no ANR")
    trace=json.loads((folder/"ime-diagnostic/trace-status.json").read_text())
    require(trace["clean_stop"] and trace["focus_tap"] and trace["visible"] and trace["type_started"],"actual passive IME trace captured complete successful Legacy sequence")
    (PAIR/"legacy").symlink_to(folder,target_is_directory=True)
    checker("compare",PAIR)
    print("CP_HOME_QUERY_RETAINED_SETTLED_PAIR_PASS scope=editor-clear-ime tabSwitch=NOT_TESTED",flush=True)
if __name__=="__main__":
    {"prepare":prepare,"patch":patch,"compare":compare}[sys.argv[1]]()
