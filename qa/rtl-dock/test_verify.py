import copy
import hashlib
import tempfile
import unittest
import zipfile
from pathlib import Path
import verify as v

class LockTest(unittest.TestCase):
    def setUp(self):
        self.c={"schema":1,"source_commit":v.TARGET_SOURCE,"source_run_id":v.TARGET_RUN,
                "run_attempt":1,"artifact_id":123,"zip_sha256":"a"*64,"apk_sha256":"b"*64}
        self.run={"id":v.TARGET_RUN,"head_sha":v.TARGET_SOURCE,"head_branch":"Native-Compose",
                  "status":"completed","conclusion":"success","run_attempt":1}
        self.art={"id":123,"name":v.ARTIFACT_NAME,"expired":False,"digest":"sha256:"+"a"*64,
                  "workflow_run":{"id":v.TARGET_RUN,"head_sha":v.TARGET_SOURCE}}
    def test_lock(self):
        self.assertEqual(v.check_lock(self.c),self.c)
        for k,x in [("source_commit","0"*40),("source_commit","b503d8a3d6ec58a6f45ec9eb4729d3b966c3f712"),("source_run_id",46219424413),("source_commit","556c1896f6b9569fee56313b92a3c8ef0ac36955"),("source_run_id",46229612871),("run_attempt",2),
                    ("artifact_id",0),("zip_sha256","x"),("apk_sha256","0"*63),("schema",2)]:
            bad={**self.c,k:x}
            with self.assertRaises(ValueError):v.check_lock(bad)
        with self.assertRaises(ValueError):v.check_lock({**self.c,"extra":True})
    def test_metadata(self):
        v.verify_metadata(self.c,self.run,self.art)
        for k,x in [("status","in_progress"),("conclusion","failure"),("run_attempt",2),("head_sha","0"*40),("head_branch","main")]:
            with self.assertRaises(ValueError):v.verify_metadata(self.c,{**self.run,k:x},self.art)
        for k,x in [("id",999),("name","other"),("expired",True),("digest","sha256:"+"0"*64),
                    ("workflow_run",{"id":2,"head_sha":v.TARGET_SOURCE})]:
            with self.assertRaises(ValueError):v.verify_metadata(self.c,self.run,{**self.art,k:x})
    def test_archive(self):
        with tempfile.TemporaryDirectory() as t:
            root=Path(t);z=root/"a.zip";payload=b"synthetic test bytes"
            sha=hashlib.sha256(payload).hexdigest()
            for tag,source,p,extra in [("good",v.TARGET_SOURCE,payload,False),("wrong-source","0"*40,payload,False),
                                      ("wrong-apk",v.TARGET_SOURCE,b"other",False),("extra",v.TARGET_SOURCE,payload,True)]:
                with zipfile.ZipFile(z,"w") as out:
                    out.writestr(v.APK,p);out.writestr("SOURCE_COMMIT.txt",source)
                    out.writestr("SHA256SUMS.txt",sha+"  "+v.APK+"\n")
                    if extra:out.writestr("../unexpected","x")
                c={**self.c,"zip_sha256":v.digest(z),"apk_sha256":sha}
                if tag=="good":
                    self.assertEqual(v.extract_candidate(c,z,root/tag).read_bytes(),payload)
                    with self.assertRaises(ValueError):v.extract_candidate(c,z,root/tag)
                    with self.assertRaises(ValueError):v.extract_candidate({**c,"zip_sha256":"0"*64},z,root/"badzip")
                else:
                    with self.assertRaises(ValueError):v.extract_candidate(c,z,root/tag)
if __name__=="__main__":
    unittest.main()
