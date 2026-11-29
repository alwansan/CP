#!/usr/bin/env python3
"""Derive only a disposable instrumentation APK from exact original fixtures."""
from pathlib import Path
import sys
sys.path.insert(0,"qa/downloads-parity")
from derive_probe import derive
source=Path("pinned/patches/native-compose-active-startup/GateInstrumentation.java").read_text()
parity=Path("qa/downloads-parity/ParityMethods.inc").read_text()
surface=Path("qa/downloads-surface/SurfaceEntry.inc").read_text()
legacy=Path("qa/item-membership-baseline/LegacyMembershipEntry.inc").read_text()
idle=Path("qa/item-membership-postcommit/PostCommitEntry.inc").read_text()
entry=Path("qa/item-delete-baseline/DeleteEntry.inc").read_text()
def split(s,marker):
    if s.count(marker)!=1:raise ValueError("pinned anchor "+marker)
    return s.split(marker,1)
marker="    @Override public void onStart(){"
_,rest=split(source,"    private void itemMembershipUi(Context ctx)throws Exception{")
method,_=split(rest,"    private void groupMutationIpc(Context ctx)throws Exception{")
setup,_=split(method,'        final String component="com.alwansan.cinemana.composelab.NativeUiProbeActivity";')
_,cleanup=split(method,"        // Scoped teardown only after all transactions settled, same isolated\n")
guard='        UiFixture f=new UiFixture(ctx);require(mutationCoreGroups(f).isEmpty(),"refuse existing group data");\n'
before='        mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ui-seed");\n'
if setup.count(guard)!=1 or not setup.endswith(before) or not cleanup.rstrip().endswith("}"):
    raise ValueError("pinned fixture shape")
setup=setup.replace(guard,guard+"        postcommitAwaitNaturalWindow(f);\n").replace("cp-owner-item-ui-witness.bin","cp-legacy-item-delete-witness.bin")
setup=setup.replace(before,'        deleteState(f,expected,original,data,file,sha,mtime,"seed");\n')
cleanup=cleanup.replace("CP_REAL_OWNER_ITEM_UI_CLEANUP_PASS","CP_LEGACY_ITEM_DELETE_CLEANUP_PASS")
field="    private java.lang.reflect.Field unknownField("
_,fieldTail=split(idle,field)
fieldBody,_=split(fieldTail,"    private void unknownMissing(")
_,idleTail=split(idle,"    private void postcommitAwaitNaturalWindow(")
idleBody,_=split(idleTail,"    private void itemMembershipUnknown(")
idleHelpers=(field+fieldBody+"    private void postcommitAwaitNaturalWindow("+idleBody).replace("CP_ITEM_POSTCOMMIT_","CP_ITEM_DELETE_")
legacyHelpers,_=split(legacy,"    private void sheetClick(")
parityHelpers,_=split(parity,marker)
surfaceHelpers,_=split(surface,"    // UI-only baseline of legacy management affordances.")
if entry.count("/* FIXTURE_SETUP */")!=1 or entry.count("/* FIXTURE_CLEANUP */")!=1:
    raise ValueError("entry shape")
entry=entry.replace("/* FIXTURE_SETUP */",setup).replace("/* FIXTURE_CLEANUP */",cleanup.rstrip())
out=Path(sys.argv[1]);out.parent.mkdir(parents=True,exist_ok=True)
out.write_text(derive(source,parityHelpers+surfaceHelpers+legacyHelpers+idleHelpers+entry))
