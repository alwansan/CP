import sys
import xml.etree.ElementTree as ET
from pathlib import Path
p = "com.alwansan.cp.syntheticplayerdisplay"
ns = "{http://schemas.android.com/apk/res/android}"
root = ET.parse(sys.argv[1]).getroot()
assert root.attrib["package"] == p
assert not [x for x in root.iter() if "permission" in x.tag or x.tag == "intent-filter"]
assert len(root.findall("application")) == 1
app = root.find("application")
assert app.attrib.get(ns+"testOnly") == "true"
assert app.attrib.get(ns+"allowBackup") == "false"
assert all(x.tag in ("activity", "meta-data") for x in app)
assert {x.attrib[ns+"name"].split(".")[-1] for x in app.findall("activity")} == {"HostActivity", "CoverActivity"}
assert len(app.findall("activity")) == 2
assert all(x.attrib.get(ns+"exported") == "false" for x in app.findall("activity"))
inst = root.findall("instrumentation")
assert len(inst) == 1 and inst[0].attrib.get(ns+"targetPackage") == p
assert inst[0].attrib[ns+"name"].split(".")[-1] == "DisplayInstrumentation"
assert Path(sys.argv[2]).read_text().strip() == "package: "+p
print("CP_PLAYER_ANDROID_MANIFEST_PASS test_only=true exported_components=0 permissions=0")
