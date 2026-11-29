#!/usr/bin/env python3
"""Only derive disposable instrumentation from the locked exact source.
No mutation of the installed candidate or production sources."""
from pathlib import Path
import sys

source = Path("pinned/patches/native-compose-active-startup/GateInstrumentation.java").read_text()
entry = Path("qa/item-membership-postcommit/PostCommitEntry.inc").read_text()
begin = "    private void itemMembershipUi(Context ctx)throws Exception{"
end = "    private void groupMutationIpc(Context ctx)throws Exception{"
start = "    @Override public void onStart(){"
def split_once(s, marker):
    if s.count(marker) != 1:
        raise ValueError("pinned anchor " + marker)
    return s.split(marker, 1)
before, rest = split_once(source, begin)
method, _ = split_once(rest, end)
setup, _ = split_once(method, '        final String component="com.alwansan.cinemana.composelab.NativeUiProbeActivity";')
_, cleanup = split_once(method, "        // Scoped teardown only after all transactions settled, same isolated\n")
if not setup.endswith('        mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ui-seed");\n'):
    raise ValueError("fixture seed changed")
if not cleanup.rstrip().endswith("}"):
    raise ValueError("cleanup changed")
for guard in ("refuse preexisting rows","offline emulator required","disposable emulator required","fixture owner worker"):
    if guard not in source:
        raise ValueError("fixture guard missing " + guard)
guard = '        UiFixture f=new UiFixture(ctx);require(mutationCoreGroups(f).isEmpty(),"refuse existing group data");\n'
if setup.count(guard) != 1:
    raise ValueError("fixture empty guard changed")
setup = setup.replace(guard, guard + "        postcommitAwaitNaturalWindow(f);\n")
setup = setup.replace("cp-owner-item-ui-witness.bin","cp-owner-item-ui-postcommit-witness.bin").replace('"item-ui-seed"','"item-ui-postcommit-seed"')
cleanup = cleanup.replace("CP_REAL_OWNER_ITEM_UI_CLEANUP_PASS","CP_REAL_OWNER_ITEM_POSTCOMMIT_CLEANUP_PASS")
# Preserve original reusable helpers byte for byte; only the entry is replaced.
prefix, _ = split_once(source, start)
if entry.count("/* FIXTURE_SETUP */") != 1 or entry.count("/* FIXTURE_CLEANUP */") != 1 or entry.count(start) != 1:
    raise ValueError("test entry shape")
entry = entry.replace("/* FIXTURE_SETUP */",setup).replace("/* FIXTURE_CLEANUP */",cleanup.rstrip())
out = Path(sys.argv[1])
out.parent.mkdir(parents=True, exist_ok=True)
out.write_text(prefix + entry.rstrip() + "\n}\n")
