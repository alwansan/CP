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
entry=Path("qa/item-delete-shared/SharedEntry.inc").read_text()
positive=Path("qa/item-delete-positive/DeleteEntry.inc").read_text()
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
setup=setup.replace(guard,guard+"        postcommitAwaitNaturalWindow(f);\n")
old='File dir=ctx.getFilesDir().getCanonicalFile(),file=new File(dir,"cp-owner-item-ui-witness.bin");'
new='''File storage=new File(android.os.Environment.getExternalStorageDirectory().getCanonicalFile(),"Cinemana").getCanonicalFile();
        require(storage.equals(new File(android.os.Environment.getExternalStorageDirectory().getCanonicalFile(),"Cinemana"))&&storage.isDirectory(),"existing canonical Cinemana root");
        File dir=new File(storage,"cp-qa-shared-delete-147");
        require(dir.equals(dir.getCanonicalFile())&&!dir.exists()&&dir.mkdir(),"new dedicated shared fixture directory");
        File file=new File(dir,"cp-qa-shared-witness.mp4");'''
if setup.count(old)!=1:raise ValueError("fixture file anchor")
setup=setup.replace(old,new)
setup=setup.replace(before,'        sharedState(f,expected,original,data,file,sha,mtime,"seed");\n')
cleanup=cleanup.replace("CP_REAL_OWNER_ITEM_UI_CLEANUP_PASS","CP_LEGACY_ITEM_DELETE_CLEANUP_PASS")
field="    private java.lang.reflect.Field unknownField("
_,fieldTail=split(idle,field)
fieldBody,_=split(fieldTail,"    private void unknownMissing(")
_,idleTail=split(idle,"    private void postcommitAwaitNaturalWindow(")
idleBody,_=split(idleTail,"    private void itemMembershipUnknown(")
idleHelpers=(field+fieldBody+"    private void postcommitAwaitNaturalWindow("+idleBody).replace("CP_ITEM_POSTCOMMIT_","CP_ITEM_SHARED_")
legacyHelpers,_=split(legacy,"    private void sheetClick(")
parityHelpers,_=split(parity,marker)
surfaceHelpers,_=split(surface,"    // UI-only baseline of legacy management affordances.")
if entry.count("/* FIXTURE_SETUP */")!=1 or entry.count("/* FIXTURE_CLEANUP */")!=0:
    raise ValueError("entry shape")
entry=entry.replace("/* FIXTURE_SETUP */",setup)
out=Path(sys.argv[1]);out.parent.mkdir(parents=True,exist_ok=True)
# Change fixture seeding in generated probe only. Shared owner 4 has
# its own distinct task identity; both app owners bind the same exact file.
anchor='item.getField("path").set(e,mutationPath!=null&&n==2?mutationPath:"");'
if source.count(anchor)!=1:raise ValueError("fixture shared binding anchor")
source=source.replace(anchor,'item.getField("path").set(e,mutationPath!=null&&(n==2||n==4)?mutationPath:"");')
_,helpers=split(positive,"    // Read-only full-column witness.")
helpers,_=split(helpers,"    private void deleteState(")
helpers="    // Read-only full-column witness."+helpers
anchor='(n==2?target.getAbsolutePath():"").equals(path)'
if helpers.count(anchor)!=1:raise ValueError("shared full-row witness anchor")
helpers=helpers.replace(anchor,'((n==2||(app&&n==4))?target.getAbsolutePath():"").equals(path)')
out.write_text(derive(source,parityHelpers+surfaceHelpers+legacyHelpers+idleHelpers+helpers+entry))
