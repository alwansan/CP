#!/usr/bin/env python3
"""Replay the original strict checker on exact successful artifacts, no emulator."""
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

def require(ok, reason):
    if not ok:
        raise RuntimeError(reason)

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None

def main():
    require(sys.flags.optimize == 0, "preflight assertions must be enabled")
    lock = json.loads(Path(__file__).with_name("lock.json").read_text())
    require(lock["schema"] == 1 and lock["repository"] == os.environ["GITHUB_REPOSITORY"] == "alwansan/CP", "exact repository")
    require(set(lock["artifacts"]) == {"legacy", "compose"}, "two explicit modes")
    require(len({x["id"] for x in lock["artifacts"].values()}) == 2, "distinct artifact IDs")
    source = Path(sys.argv[1]).resolve()
    pair = Path(sys.argv[2]).resolve()
    output = Path(sys.argv[3]).resolve()
    require(subprocess.check_output(["git", "-C", str(source), "rev-parse", "HEAD"], text=True).strip() == lock["qa_sha"], "exact pinned original checker")
    token = os.environ["GH_TOKEN"]
    api = "https://api.github.com/repos/" + lock["repository"]
    opener = urllib.request.build_opener(NoRedirect())

    def request(path):
        return urllib.request.Request(api + path, headers={"Authorization": "Bearer " + token,
            "Accept": "application/vnd.github+json", "X-GitHub-Api-Version": "2022-11-28",
            "User-Agent": "cp-exact-pair-replay"})

    def get(path):
        with opener.open(request(path), timeout=30) as response:
            data = response.read(4_000_001)
            require(len(data) <= 4_000_000, "bounded metadata")
            return json.loads(data)

    def download(artifact_id, size):
        require(0 < size <= 4_000_000, "bounded ZIP")
        try:
            with opener.open(request(f"/actions/artifacts/{artifact_id}/zip"), timeout=30) as response:
                return response.read(size + 1)
        except urllib.error.HTTPError as error:
            require(error.code in (301, 302, 303, 307, 308), "artifact download failed")
            location = error.headers.get("Location", "")
            require(urllib.parse.urlsplit(location).scheme == "https", "HTTPS artifact redirect")
        # Never forward the repository token to blob storage.
        with urllib.request.urlopen(urllib.request.Request(location, headers={"User-Agent": "cp-exact-pair-replay"}), timeout=45) as response:
            require(urllib.parse.urlsplit(response.geturl()).scheme == "https", "HTTPS artifact storage")
            return response.read(size + 1)

    run = get(f"/actions/runs/{lock['run_id']}")
    require(run["id"] == lock["run_id"] and run["head_sha"] == lock["qa_sha"] and run["status"] == "completed" and run["head_branch"] == "qa/visual-smoke-45879366577", "exact completed source run")
    listed = get(f"/actions/runs/{lock['run_id']}/artifacts?per_page=100")
    require(listed["total_count"] == len(listed["artifacts"]), "complete bounded artifact listing")
    pair.mkdir(parents=True, exist_ok=False)
    output.mkdir(parents=True, exist_ok=True)
    selections = {}
    for mode, item in lock["artifacts"].items():
        jobs = get(f"/actions/runs/{lock['run_id']}/attempts/{item['attempt']}/jobs?per_page=100")
        require(jobs["total_count"] == len(jobs["jobs"]), "complete attempt job listing")
        matched = [j for j in jobs["jobs"] if j["id"] == item["job_id"]]
        require(len(matched) == 1, "exact successful job ID")
        job = matched[0]
        require(job["run_id"] == lock["run_id"] and job["run_attempt"] == item["attempt"] and job["head_sha"] == lock["qa_sha"] and job["name"] == f"contract ({mode})" and job["status"] == "completed" and job["conclusion"] == "success", "successful original mode job")
        name = f"CP-QA-home-compose-search-filter-api35-{mode}"
        matched = [a for a in listed["artifacts"] if a["id"] == item["id"]]
        require(len(matched) == 1, "exact artifact ID, never select by duplicate name")
        artifact = matched[0]
        require(artifact["name"] == name and artifact["size_in_bytes"] == item["bytes"] and artifact["digest"] == "sha256:" + item["sha256"] and artifact["expired"] is False, "exact metadata")
        require(artifact["workflow_run"]["id"] == lock["run_id"] and artifact["workflow_run"]["head_sha"] == lock["qa_sha"] and artifact["workflow_run"]["head_branch"] == "qa/visual-smoke-45879366577", "artifact provenance")
        require(job["started_at"] <= artifact["created_at"] <= job["completed_at"], "artifact created during exact successful job")
        data = download(item["id"], item["bytes"])
        require(len(data) == item["bytes"] and hashlib.sha256(data).hexdigest() == item["sha256"], "independent ZIP digest")
        folder = pair / name
        folder.mkdir()
        with zipfile.ZipFile(io.BytesIO(data)) as archive:
            infos = archive.infolist()
            require(len(infos) == item["entries"] and len({x.filename for x in infos}) == len(infos), "exact ZIP entry count")
            require(sum(x.file_size for x in infos) <= 32_000_000, "bounded unpacked data")
            for info in infos:
                p = PurePosixPath(info.filename)
                require(not p.is_absolute() and ".." not in p.parts and "\\" not in info.filename and not stat.S_ISLNK(info.external_attr >> 16), "safe archive member")
            require(archive.testzip() is None, "all ZIP CRCs clean")
            archive.extractall(folder)
        ident = json.loads((folder / "identity.json").read_text())
        require((folder / "qa-commit.txt").read_text().strip() == lock["qa_sha"] and ident["source_commit"] == lock["source_commit"] and ident["artifact_id"] == lock["candidate_artifact"] and ident["apk_sha256"] == lock["apk_sha256"], "artifact contents identity")
        # Re-execute the original launcher preflight checker against raw samples.
        spec = importlib.util.spec_from_file_location("original_preflight", source / "qa/home-compose-nested-reselect/preflight.py")
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        module.ROOT = folder / "preflight"
        module.verify()
        selections[mode] = {"artifact_id": item["id"], "attempt": item["attempt"], "job_id": item["job_id"], "zip_sha256": item["sha256"], "bytes": len(data), "entries": item["entries"]}
        print(f"CP_SEARCH_PAIR_EXACT_ARTIFACT mode={mode} id={item['id']} job={item['job_id']} attempt={item['attempt']} sha256={item['sha256']}", flush=True)
    (output / "selection.json").write_text(json.dumps({"source_run": lock["run_id"], "qa_sha": lock["qa_sha"], "artifacts": selections}, indent=2) + "\n")
    # Exact unchanged checker and strict cross-mode tuple; no semantic rerun.
    subprocess.run([sys.executable, str(source / "qa/home-compose-search-filter/check.py"), "compare", str(pair)], check=True)
    print("CP_HOME_SEARCH_EXACT_ID_REPLAY_PASS", flush=True)

if __name__ == "__main__":
    main()
