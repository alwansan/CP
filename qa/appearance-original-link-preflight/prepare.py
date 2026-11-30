#!/usr/bin/env python3
"""Build-only overlay in a disposable pinned checkout; no app signing."""
import hashlib,json,re,subprocess,sys
from pathlib import Path
BASE="c88acc8b3a17bdc03c4131c637b58afb4d7967da"
FIX="b94fc866b0c248993d6e45d8fcc45b30e9686a4a"
def git(root,*args):
    return subprocess.check_output(["git","-C",str(root),*args],text=True).strip()
def replace_once(s,old,new):
    assert s.count(old)==1, "unexpected source anchor"
    return s.replace(old,new)
base,fixture,out=map(Path,sys.argv[1:])
assert git(base,"rev-parse","HEAD")==BASE and git(fixture,"rev-parse","HEAD")==FIX
assert not git(base,"status","--porcelain") and not git(fixture,"status","--porcelain")
locks={
    "AppearancePresetMount.kt":"abf985a2d1b14ec4ad950f7fca1becea21bd2fb7",
    "PresetLabels.kt":"1d40138f360307858fe6daab5c16004d4d6e0edd"
}
src=fixture/"patches/native-compose-appearance-host/app/src/main/java/com/alwansan/cinemana/appearancehost"
dst=base/"patches/compose-lab/app/src/main/java/com/alwansan/cinemana/appearancehost"
assert not dst.exists()
dst.mkdir(parents=True)
receipts={}
for name,sha in locks.items():
    p=src/name
    assert git(fixture,"hash-object",str(p.resolve()))==sha
    data=p.read_text(encoding="utf-8")
    if name=="AppearancePresetMount.kt":
        block='''        internal fun attachFixture(activity: Activity): AutoCloseable {
            check(activity.packageName == "com.alwansan.cinemana.appearanceprobe")
            check(activity.javaClass.name == "com.alwansan.cinemana.appearanceprobe.FixtureActivity")
            return attachKnownHost(activity)
        }

'''
        data=replace_once(data,block,"")
        # Remove fixture-only geometry logging; rendering is unchanged.
        data=replace_once(data,"                                        if (activity.packageName == \"com.alwansan.cinemana.appearanceprobe\") {\n                                            Log.i(\"CPAppearanceHost\", \"CP_APPEARANCE_MEASURE index=$index originalWidth=${row.widthPx} originalHeight=${row.heightPx} originalBaseline=${row.baselinePx} childHeight=${child.height} childBaseline=$childBaseline placedTop=$top\")\n                                        }\n","")
        assert "CP_APPEARANCE_MEASURE" not in data
        assert data.count("@JvmStatic fun attachReadOnly(activity: Activity): AutoCloseable")==1
        assert "attachFixture" not in data and "appearanceprobe" not in data
    (dst/name).write_text(data,encoding="utf-8")
    receipts[name]={"source_blob":sha,"overlay_sha256":hashlib.sha256((dst/name).read_bytes()).hexdigest()}
rule=base/"patches/native-compose-isolation/probe.pro"
assert git(base,"hash-object",str(rule.resolve()))=="11e445dee22b7217748a0f3ddbc3a2f906f155fe"
s=rule.read_text()
assert "AppearancePresetMount" not in s
rule.write_text(s+"\n# QA-only platform entry, never a manifest entry.\n-keep class com.alwansan.cinemana.appearancehost.AppearancePresetMount {\n    public static java.lang.AutoCloseable attachReadOnly(android.app.Activity);\n}\n")
build=base/"patches/compose-lab/app/build.gradle.kts"
assert git(base,"hash-object",str(build.resolve()))=="0c2b32aef2a830b5c7ec9c2103d8fd22425b0161"
s=build.read_text()
# Remove standalone lab signing configuration entirely in scratch. No credentials
# or key files needed, no changed signature on any existing APK.
s,n=re.subn(r"(?ms)^    signingConfigs \{\n.*?^    \}\n","",s)
assert n==1
s=replace_once(s,'        debug { signingConfig = signingConfigs.getByName("lab") }\n',"")
s=replace_once(s,'            signingConfig = signingConfigs.getByName("lab")\n',"")
s=replace_once(s,"targetSdk = 32","targetSdk = 35")
s=replace_once(s,"isMinifyEnabled = false",'isMinifyEnabled = true\n            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), rootProject.file("../native-compose-isolation/probe.pro"))')
assert "signingConfig" not in s and "KEYSTORE" not in s and "KEY_PASSWORD" not in s
build.write_text(s)
expected={"patches/compose-lab/app/build.gradle.kts","patches/native-compose-isolation/probe.pro"}
assert set(git(base,"diff","--name-only").splitlines())==expected
assert set(git(base,"ls-files","--others","--exclude-standard").splitlines())=={str((dst/n).relative_to(base)) for n in locks}
assert not git(fixture,"status","--porcelain")
out.mkdir(parents=True,exist_ok=True)
(out/"source-overlay.json").write_text(json.dumps({"candidate_source":BASE,"fixture_source":FIX,"sources":receipts,"scratch_tracked_changes":sorted(expected),"signed":False,"original_app_assembled":False},indent=2)+"\n")
print("CP_APPEARANCE_LINK_OVERLAY_PASS source_files=2 fixture_entry=absent signing=disabled")
