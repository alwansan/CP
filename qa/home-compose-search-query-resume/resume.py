#!/usr/bin/env python3
"""Preserve the failed CI conclusion; replay the exact retained Legacy runtime."""
import hashlib
import importlib.util
import io
import json
import os
from pathlib import Path, PurePosixPath
import re
import stat
import subprocess
import sys
import urllib.error
import urllib.parse
import urllib.request
import zipfile

HERE = Path(__file__).resolve().parent
LOCK = json.loads((HERE / "lock.json").read_text())
ROOT = Path.cwd()
PAIR = ROOT / "pair"
OUT = ROOT / "comparison"
CHECK = ROOT / "qa/home-compose-search-query/check.py"
PREFLIGHT = ROOT / "qa/home-compose-nested-reselect/preflight.py"

def require(ok, reason):
    if not ok:
        raise RuntimeError(reason)

def sha(data):
    return hashlib.sha256(data).hexdigest()

def git(*args):
    return subprocess.check_output(["git", *args], text=True).strip()

def pinned():
    require(sys.flags.optimize == 0, "assertions enabled")
    require(os.environ["GITHUB_REPOSITORY"] == LOCK["repository"] == "alwansan/CP", "repository")
    require(git("rev-parse", "HEAD") == LOCK["runtime_qa"], "exact original runtime checkout")

def correct_checker():
    require(git("hash-object", str(CHECK)) == LOCK["original_checker_blob"], "exact old checker")
    old = CHECK.read_text()
    start = '            rect=a.group(4,5,6,7)\n'
    end = '        else:req(a.group(4) is None,"non-tap event")'
    require(old.count(start) == old.count(end) == 1, "unique correction anchors")
    left, tail = old.split(start, 1)
    middle, right = tail.split(end, 1)
    require(len(re.findall(r"\brect\b", middle)) == 7, "exact seven local references")
    changed = left + start.replace("rect=", "tap_rect=") + re.sub(r"\brect\b", "tap_rect", middle) + end + right
    require(changed == (HERE / "check_corrected.py").read_text(), "only the local tuple name changed")
    CHECK.write_text(changed)
    compile(changed, str(CHECK), "exec")
    return sha(CHECK.read_bytes())

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None

def download_legacy():
    item = LOCK["legacy"]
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
    require(run["id"] == item["run_id"] and run["head_sha"] == LOCK["runtime_qa"]
            and run["head_branch"] == "qa/visual-smoke-45879366577"
            and run["status"] == "completed", "exact original completed run")
    jobs = get(f"/actions/runs/{item['run_id']}/attempts/{item['attempt']}/jobs?per_page=100")
    require(jobs["total_count"] == len(jobs["jobs"]), "complete attempt job listing")
    matched = [j for j in jobs["jobs"] if j["id"] == item["job_id"]]
    require(len(matched) == 1, "exact Legacy job")
    job = matched[0]
    require(job["run_id"] == item["run_id"] and job["run_attempt"] == item["attempt"]
            and job["head_sha"] == LOCK["runtime_qa"] and job["name"] == "contract (legacy)"
            and job["status"] == "completed" and job["conclusion"] == item["github_conclusion"],
            "preserved failed CI job, NOT relabeled success")
    require([s["name"] for s in job["steps"] if s["conclusion"] == "failure"] ==
            ["Observe original physical query editing clear and IME from fresh install"], "exact failed step")
    listed = get(f"/actions/runs/{item['run_id']}/artifacts?per_page=100")
    require(listed["total_count"] == len(listed["artifacts"]), "complete artifact listing")
    matches = [a for a in listed["artifacts"] if a["id"] == item["artifact_id"]]
    require(len(matches) == 1, "exact retained ID")
    a = matches[0]
    require(a["name"] == item["name"] and a["size_in_bytes"] == item["bytes"]
            and a["digest"] == "sha256:" + item["sha256"] and a["expired"] is False,
            "exact original metadata")
    require(a["workflow_run"]["id"] == item["run_id"]
            and a["workflow_run"]["head_sha"] == LOCK["runtime_qa"]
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
    folder = PAIR / "legacy"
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
    print(f"CP_HOME_QUERY_RETAINED_LEGACY_EXACT_ID id={item['artifact_id']} sha256={item['sha256']} github_conclusion=failure", flush=True)
    return folder

def verify_raw(folder):
    identity = json.loads((folder / "identity.json").read_text())
    require((identity["source_commit"], identity["artifact_id"], identity["apk_sha256"]) ==
            (LOCK["source_commit"], LOCK["candidate_artifact"], LOCK["apk_sha256"]), "candidate identity")
    require((folder / "qa-commit.txt").read_text().strip() == LOCK["runtime_qa"], "runtime source commit")
    require((folder / "probe-sha256.txt").read_text().split()[0] == LOCK["generated_java_sha256"], "same generated instrumentation source")
    cert = "Signer #1 certificate SHA-256 digest: e0e4879ed041af1273691e3c6965f966ab0daa51cb8d7647accc881cfc7d8eee"
    for p in ("candidate-signature.txt", "probe-signature.txt"):
        lines = (folder / p).read_text().splitlines()
        require("Verifies" in lines and cert in lines and "Verified using v3 scheme (APK Signature Scheme v3): true" in lines, "recorded original signatures")
        if p.startswith("candidate"):
            require(all(s in lines for s in ("Verified using v1 scheme (JAR signing): true",
                    "Verified using v2 scheme (APK Signature Scheme v2): true")), "candidate signature schemes")
    spec = importlib.util.spec_from_file_location("original_preflight", PREFLIGHT)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    module.ROOT = folder / "preflight"
    module.verify()

def checker(*args):
    subprocess.run([sys.executable, str(CHECK), *map(str, args)], check=True)

def prepare():
    pinned()
    OUT.mkdir(exist_ok=False)
    corrected = correct_checker()
    checker("selftest")
    folder = download_legacy()
    verify_raw(folder)
    checker("legacy", folder)
    record = {"runtime_qa": LOCK["runtime_qa"], "workflow_qa": os.environ["GITHUB_SHA"],
              "workflow_run": os.environ["GITHUB_RUN_ID"], "workflow_attempt": os.environ["GITHUB_RUN_ATTEMPT"],
              "original_checker_blob": LOCK["original_checker_blob"], "corrected_checker_sha256": corrected,
              "generated_java_sha256": LOCK["generated_java_sha256"], "legacy": LOCK["legacy"],
              "blocked_compose": LOCK["blocked_compose"]}
    (OUT / "selection.json").write_text(json.dumps(record, indent=2) + "\n")
    print("CP_HOME_QUERY_RETAINED_LEGACY_REPLAY_PASS", flush=True)

def compare():
    pinned()
    record = json.loads((OUT / "selection.json").read_text())
    require(sha(CHECK.read_bytes()) == record["corrected_checker_sha256"], "same corrected checker")
    require(record["workflow_qa"] == os.environ["GITHUB_SHA"] and record["workflow_run"] == os.environ["GITHUB_RUN_ID"]
            and record["workflow_attempt"] == os.environ["GITHUB_RUN_ATTEMPT"], "same workflow and attempt")
    folder = ROOT / "evidence"
    require((folder / "workflow-commit.txt").read_text().strip() == os.environ["GITHUB_SHA"], "real workflow commit separately recorded")
    verify_raw(PAIR / "legacy")
    verify_raw(folder)
    (PAIR / "compose").symlink_to(folder, target_is_directory=True)
    checker("compare", PAIR)
    print("CP_HOME_QUERY_COMPOSE_ONLY_EXACT_REPLAY_PAIR_PASS", flush=True)

if __name__ == "__main__":
    {"prepare": prepare, "compare": compare}[sys.argv[1]]()
