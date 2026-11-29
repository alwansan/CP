#!/usr/bin/env python3
"""Exact original observer and existing guarded startup; new isolated runtime exercise."""
from pathlib import Path
import subprocess, sys
base=Path("qa/home-compose-avatar-lifecycle")
here=Path("qa/home-compose-nested-reselect")
out=Path(sys.argv[1])
# Refuse silent drift from the already verified loaded-lifecycle observer.
old=Path("qa/home-compose-avatar/derive.py").read_text(encoding="utf-8")
a="9ad0fbefafb61f5957dfe0b878613f4d4f76b60e"
b="c88acc8b3a17bdc03c4131c637b58afb4d7967da"
assert old.count(a)==1
assert (base/"derive_base.py").read_text(encoding="utf-8")==old.replace(a,b,1)
subprocess.run([sys.executable,str(base/"derive_base.py"),str(out)],check=True)
s=out.read_text(encoding="utf-8")
marker="    @Override public void onStart(){"
assert s.count(marker)==1
# No launcher ANR action. Only the existing exact optional Later guard is
# permitted in the original Home startup before ANY navigation input.
start=s.index("    private void openSurfaceHome(Context ctx,HomeDockObserver observer)")
end=s.index("    private static final String AVATAR_EDITOR=",start)
piece=s[start:end]
anchor="                if(recoverLauncher(root))continue;"
assert piece.count(anchor)==1
piece=piece.replace(anchor,"                // Observe only: system ANR obstruction fails closed.",1)
# The signed source starts its original update AsyncTask in Home.onCreate.
# A drawn dock is not completion: require the actual original optional sheet
# and the already strict, single Later before any comparison input. If absent
# within the existing startup deadline this scenario is inconclusive, not a
# retry or a reason to synthesize a result.
drawn="                // The original exact visible text and focus requirements remain mandatory."
assert piece.count(drawn)==1
piece=piece.replace(drawn,'''                if(!deferred){
                    SystemClock.sleep(250);
                    continue;
                }
'''+drawn,1)
focus="                    requireFocused(HOME);\n                    return;"
assert piece.count(focus)==1
piece=piece.replace(focus,'''                    requireFocused(HOME);
                    Log.i(TAG,"CP_HOME_NESTED_STARTUP_UPDATE_SETTLED deferred=true originalHomeFocused=true");
                    return;''',1)
piece=piece.replace('missing drawn text التنزيلات after optional update check','original startup optional update not settled with visible التنزيلات before input',1)
s=s[:start]+piece+s[end:]
out.write_text(s.split(marker,1)[0]+(here/"NestedEntry.inc").read_text(encoding="utf-8")+"\n}\n",encoding="utf-8")
