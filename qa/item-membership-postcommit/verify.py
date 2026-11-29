#!/usr/bin/env python3
"""Fail-closed exact candidate lock for postcommit acknowledgement deadline. No fallback APK."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import zipfile

REPO = "alwansan/CP"
TARGET_SOURCE = "b503d8a3d6ec58a6f45ec9eb4729d3b966c3f712"
TARGET_RUN = 46219424413
ARTIFACT_NAME = "CP-Native-Compose-Phone-Candidate"
APK = "Cinemana-Pro-Native-Compose-Candidate.apk"
LOCK = Path("qa/item-membership-postcommit/candidate-lock.json")
FIELDS = {"schema", "source_commit", "source_run_id", "run_attempt", "artifact_id", "zip_sha256", "apk_sha256"}

def require(ok, message):
    if not ok:
        raise ValueError(message)

def check_lock(c):
    require(isinstance(c, dict) and set(c) == FIELDS and c["schema"] == 1, "exact lock schema")
    require(c["source_commit"] == TARGET_SOURCE and c["source_run_id"] == TARGET_RUN, "wrong candidate source/run; no older fallback")
    require(type(c["run_attempt"]) is int and c["run_attempt"] == 1, "exact verified successful attempt 1 required")
    require(type(c["artifact_id"]) is int and 0 < c["artifact_id"] < 10**20, "artifact id")
    for key in ("zip_sha256", "apk_sha256"):
        require(isinstance(c[key], str) and re.fullmatch(r"[0-9a-f]{64}", c[key]) is not None, key)
    return c

def lock():
    require(LOCK.is_file(), "no verified candidate lock; comparison not authorized")
    return check_lock(json.loads(LOCK.read_text()))

def digest(p):
    h = hashlib.sha256()
    with Path(p).open("rb") as f:
        for block in iter(lambda: f.read(1024*1024), b""):
            h.update(block)
    return h.hexdigest()

def verify_metadata(c, run, artifact):
    require(run["id"] == c["source_run_id"] and run["head_sha"] == c["source_commit"] and run["head_branch"] == "Native-Compose", "source run binding")
    require(run["status"] == "completed" and run["conclusion"] == "success" and run["run_attempt"] == c["run_attempt"], "source gate not successful at locked attempt")
    require(artifact["id"] == c["artifact_id"] and artifact["name"] == ARTIFACT_NAME and not artifact["expired"], "artifact identity")
    require(artifact["digest"] == "sha256:"+c["zip_sha256"], "GitHub artifact digest")
    binding=artifact["workflow_run"]
    require(binding["id"] == c["source_run_id"] and binding["head_sha"] == c["source_commit"], "artifact source binding")

def extract_candidate(c, archive, dest):
    require(digest(archive) == c["zip_sha256"], "actual ZIP SHA256")
    with zipfile.ZipFile(archive) as z:
        require(sorted(z.namelist()) == sorted([APK, "SHA256SUMS.txt", "SOURCE_COMMIT.txt"]), "unexpected archive entries")
        require(all(0 < i.file_size <= 250*1024*1024 for i in z.infolist()), "archive size bounds")
        require(z.getinfo("SOURCE_COMMIT.txt").file_size < 128 and z.getinfo("SHA256SUMS.txt").file_size < 1024, "metadata size")
        require(z.testzip() is None, "ZIP CRC")
        require(z.read("SOURCE_COMMIT.txt").decode("ascii").strip() == c["source_commit"], "embedded source SHA")
        manifest=z.read("SHA256SUMS.txt").decode("ascii").split()
        require(len(manifest)==2 and manifest[0]==c["apk_sha256"] and manifest[1].lstrip("*")==APK, "embedded APK checksum")
        dest=Path(dest)
        require(not dest.exists(), "refuse existing candidate directory")
        dest.mkdir()
        for name in (APK,"SHA256SUMS.txt","SOURCE_COMMIT.txt"):
            with z.open(name) as f,(dest/name).open("wb") as out:
                while True:
                    b=f.read(1024*1024)
                    if not b: break
                    out.write(b)
    require(digest(dest/APK)==c["apk_sha256"], "actual APK SHA256")
    return dest/APK

def get_json(path):
    return json.loads(subprocess.check_output(["gh","api",path],text=True,timeout=60))

def main():
    p=argparse.ArgumentParser()
    p.add_argument("mode",choices=["status","download"])
    a=p.parse_args()
    if a.mode=="status":
        if not LOCK.exists():
            print("false")
            return
        lock()
        print("true")
        return
    c=lock()
    require(bool(os.environ.get("GH_TOKEN")), "GitHub read token required")
    run=get_json(f"repos/{REPO}/actions/runs/{c['source_run_id']}")
    artifact=get_json(f"repos/{REPO}/actions/artifacts/{c['artifact_id']}")
    verify_metadata(c,run,artifact)
    archive=Path(os.environ["RUNNER_TEMP"])/"cp-item-membership-postcommit-candidate.zip"
    require(not archive.exists(),"refuse existing ZIP")
    # curl drops Authorization when redirected to another host; do not use
    # --location-trusted and never print the ephemeral signed download URL.
    subprocess.run(["curl","--fail","--silent","--show-error","--location",
        "--proto","=https","--proto-redir","=https","--max-time","180","--retry","2",
        "-H","Authorization: Bearer "+os.environ["GH_TOKEN"],
        "-H","Accept: application/vnd.github+json",
        "-o",str(archive),f"https://api.github.com/repos/{REPO}/actions/artifacts/{c['artifact_id']}/zip"],check=True)
    apk=extract_candidate(c,archive,Path("candidate"))
    out=Path("evidence");out.mkdir(exist_ok=True)
    (out/"identity.json").write_text(json.dumps({**c,"bytes":apk.stat().st_size,"apk_name":APK,"package":"com.cinemana.pro"},indent=2)+"\n")
    print("CP_ITEM_POSTCOMMIT_EXACT_APK_VERIFIED",c["apk_sha256"],"source",c["source_commit"])
if __name__=="__main__":
    main()
