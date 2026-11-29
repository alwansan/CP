#!/usr/bin/env python3
"""Isolated persisted seek-period derivative of verified read-only settings route."""
from pathlib import Path
import hashlib,subprocess,sys
out=Path(sys.argv[1])
subprocess.run([sys.executable,"qa/home-compose-settings-route/derive.py",str(out)],check=True)
raw=out.read_bytes()
assert hashlib.sha256(raw).hexdigest()=="4f7c69b32341012aab1bdd58294d74c7043946ce11dce1209bee8c42550bfa9e","exact successful settings Java"
text=raw.decode("utf-8")
changes=[("    private SettingsFrame[] settingsExercise(",Path("qa/home-compose-settings-seek/SeekEntry.inc").read_text()+"    private SettingsFrame[] settingsExercise("),("        settingsCapture(mode+\"-general\",SETTINGS_ACTIVITY);","        settingsCapture(mode+\"-general\",SETTINGS_ACTIVITY);\n        seekRoundtrip(s,profile.activity,mode,list,general);"),("CP_HOME_SETTINGS_ROUTE_PASS legacy=verified compose=verified values=equal taps=8 backs=4 requests=2 rollback=verified","CP_HOME_SETTINGS_SEEK_PASS legacy=verified compose=verified values=restored taps=18 backs=6 requests=2 rollback=verified")]
for before,after in changes:
    assert text.count(before)==1,(before,text.count(before))
    text=text.replace(before,after,1)
out.write_text(text,encoding="utf-8")
print("CP_HOME_SETTINGS_SEEK_DERIVE_PASS",hashlib.sha256(out.read_bytes()).hexdigest())
