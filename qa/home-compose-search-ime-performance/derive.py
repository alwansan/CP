#!/usr/bin/env python3
from pathlib import Path
import subprocess,sys
base=Path("qa/home-compose-settings-route")
here=Path("qa/home-compose-search-ime-performance")
original=Path("qa/home-compose-dock-performance")
for name,sha in {"PerformanceEntry.inc":"58cc6084881157402d292fe3149c2e20b3b6521b","derive.py":"3b68774ed2a1b600bac162a5c3931067da3e4ffe","check.py":"c7fb0bddd4337624defd03c2b28c8502de5ea88a"}.items():
    assert subprocess.check_output(["git","hash-object",str(original/name)],text=True).strip()==sha,name
previous=Path("qa/home-compose-categories-performance")
for name,sha in {"PerformanceEntry.inc":"4edad0335f785d66253858808389763b56961201","check.py":"f0895ef404fb60f38dd96dcee6ea913ba0044089","derive.py":"71770f07b041aac9633839e1ff7841c1a0ac0cd3","check_core.py":"3823516365c9029066bc96220fb0878c1e820e0b"}.items():
    assert subprocess.check_output(["git","hash-object",str(previous/name)],text=True).strip()==sha,name
search_previous=Path("qa/home-compose-search-home-performance")
for name,sha in {"PerformanceEntry.inc":"8289eb68d941aca6227117cd0c272540409f4ced","check.py":"8282af730969d1d26cf91829191b3b9f65d559e8","derive.py":"4b809b0c76aadc7b1614c4c902c37f897f44be7c","check_core.py":"7da517ee57e8009f8acc781dc978d46f41cf445a"}.items():
    assert subprocess.check_output(["git","hash-object",str(search_previous/name)],text=True).strip()==sha,name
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
