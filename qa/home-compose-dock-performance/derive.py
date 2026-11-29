#!/usr/bin/env python3
from pathlib import Path
import subprocess,sys
base=Path("qa/home-compose-settings-route")
here=Path("qa/home-compose-dock-performance")
out=Path(sys.argv[1])
for name,sha in {"derive.py":"0488b35d3ba60c9b04210be083e663353058ecb8","SettingsEntry.inc":"c6e72a11435348aeb256cecacabdb3349c655739"}.items():
    assert subprocess.check_output(["git","hash-object",str(base/name)],text=True).strip()==sha,name
subprocess.run([sys.executable,str(base/"derive.py"),str(out)],check=True)
text=out.read_text(encoding="utf-8")
marker="    @Override public void onStart(){"
assert text.count(marker)==1
prefix=text.split(marker,1)[0]
anchor='remuxUi="true".equals(args.getString("remux_ui"));start();}'
assert prefix.count(anchor)==1
prefix=prefix.replace(anchor,'remuxUi="true".equals(args.getString("remux_ui"));perfMotionArg=args.getString("perf_motion");start();}')
out.write_text(prefix+(here/"PerformanceEntry.inc").read_text(encoding="utf-8")+"\n}\n",encoding="utf-8")
