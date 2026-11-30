#!/usr/bin/env python3
"""Preserve the full original subtitle workload; add independent capture receipts only."""
from pathlib import Path
import subprocess,sys
base=Path("qa/home-compose-subtitle-route")
here=Path("qa/home-compose-subtitle-receipt")
for name,sha in {"SubtitleEntry.inc":"b7d7549fe2ed4f839876b5990f82d632d93bf426","derive.py":"932e5e9ab3500e1fadff3a9d036480bcbe491296","check.py":"4bc0c8a0ef14553c76c6b3b702727786fba28d6c","source-lock.json":"12902fe96c5fd4095b5d501e5f140548f4e123a0","build-probe.sh":"89cef3d172385c1a570a1def656e1637d67d77c1","run.sh":"ad2a6c93ccebe6fed99e7e08974b69cd882ee0dd","cold-boot.sh":"e77c7640a07b6c766640ed04b009d9fc1804b92f"}.items():
    assert subprocess.check_output(["git","hash-object",str(base/name)],text=True).strip()==sha,name
out=Path(sys.argv[1])
subprocess.run([sys.executable,str(base/"derive.py"),str(out)],check=True)
s=out.read_text(encoding="utf-8")
def rep(a,b):
    global s
    assert s.count(a)==1,a
    s=s.replace(a,b,1)
rep('    private void settingsCapture(String label,String component)throws Exception{',(here/"ReceiptMethods.inc").read_text(encoding="utf-8")+"\n    private void settingsCapture(String label,String component)throws Exception{")
rep("        shell(\"screencap -p /data/local/tmp/cp-home-subtitle-\"+label+\".png\");\n        if(!\"failure\".equals(label)){avatarRequireUnobstructedFirstTap();requireFocused(component);Log.i(TAG,\"CP_HOME_SUBTITLE_CAPTURE_CLEAR label=\"+label);}","        String path=\"/data/local/tmp/cp-home-subtitle-\"+label+\".png\";\n        Activity captureBefore=\"failure\".equals(label)?null:subtitleCaptureActivity(component);\n        long captureBegin=SystemClock.elapsedRealtimeNanos();\n        shell(\"screencap -p \"+path);\n        if(!\"failure\".equals(label)){\n            avatarRequireUnobstructedFirstTap();requireFocused(component);\n            subtitleReceipt(label,component,captureBefore,captureBegin,path);\n        }")
rep("            Log.i(TAG,SETTINGS_PASS);result.putString(\"stream\",SETTINGS_PASS+\"\\n\");code=Activity.RESULT_OK;","            require(subtitleCaptureReceipts.size()==SUBTITLE_CAPTURE_LABELS.length,\"all fourteen actual capture receipts\");\n            Log.i(TAG,SUBTITLE_RECEIPTS_PASS);\n            Log.i(TAG,SETTINGS_PASS);result.putString(\"stream\",SETTINGS_PASS+\"\\n\"+SUBTITLE_RECEIPTS_PASS+\"\\n\");code=Activity.RESULT_OK;")
# onStart is the final method; bound this replacement to the pinned original suffix.
original=(base/"SubtitleEntry.inc").read_text(encoding="utf-8")
assert original.count("        finish(code,result);\n    }\n")==1
anchor="        finish(code,result);\n    }\n"
assert s.endswith(original[original.index(anchor):]+"\n}\n")
s=s[:s.rfind(anchor)]+s[s.rfind(anchor):].replace(anchor,"        result.putString(\"cp_subtitle_capture_receipts\",String.join(\"\\n\",subtitleCaptureReceipts));\n        finish(code,result);\n    }\n",1)
out.write_text(s,encoding="utf-8")
print("CP_HOME_SUBTITLE_RECEIPT_DERIVE_PASS")
