#!/usr/bin/env python3
"""Independent exact avatar action, persisted original and actual pixel witness."""
from pathlib import Path
import re,struct
root=Path("evidence")
log=(root/"logs/logcat.txt").read_text(errors="replace")
inst=(root/"instrumentation.txt").read_text(errors="replace") if (root/"instrumentation.txt").is_file() else ""
seed_inst=(root/"seed-instrumentation.txt").read_text(errors="replace") if (root/"seed-instrumentation.txt").is_file() else ""
def req(ok,msg):
    print(msg,bool(ok))
    if not ok: raise AssertionError(msg)
passed="CP_HOME_LOADED_AVATAR_LIFECYCLE_PASS seed=originalPickerSave background=stopped resume=sameInstance recreate=newInstance remount=explicit oldLease=released finalCallback=restored profile=unchanged taps=2"
# Seed must be the actual original private editor invocation, with no
# Home, no mounting and no optional update action. Digests prove the exact
# original saved bytes and URI persist into a different process.
seed_pat=r"CP_HOME_AVATAR_SEED_PASS pid=(\d+) profileDigest=([0-9a-f]{64}) uriDigest=([0-9a-f]{64}) originalEditor=true systemPicker=true saved=true homeCreated=0"
seed=re.findall(seed_pat,log)
req(len(seed)==1 and re.findall(seed_pat,seed_inst)==seed and "INSTRUMENTATION_CODE: -1" in seed_inst,"exact original-editor seed success in both streams")
req(log.count("CP_HOME_AVATAR_SEED_CLEANUP_COMPLETE beforeFinish=true")==1,"seed cleanup before finish")
req(not re.search(r"CP_HOME_AVATAR_SEED_(?:FAIL|CLEANUP_FAIL)|INSTRUMENTATION_FAILED|Process crashed",log+seed_inst),"no seed failure")
starts=re.findall(r"CP_HOME_AVATAR_LIFE_START pid=(\d+) seed=originalEditor",log)
req(len(starts)==1 and starts[0]!=seed[0][0],"distinct lifecycle target process")
reopened=re.findall(r"CP_HOME_AVATAR_SEED_REOPENED pid=(\d+) profileDigest=([0-9a-f]{64}) uriDigest=([0-9a-f]{64}) originalBytes=true inputRemoved=true",log)
req(reopened==[(starts[0],seed[0][1],seed[0][2])],"exact persisted original profile and URI, input absent")
start=log.index("CP_HOME_AVATAR_LIFE_START ")
seed_log=log[:start]
req(log.index("CP_HOME_AVATAR_SEED_PASS ")<log.index("CP_HOME_AVATAR_SEED_CLEANUP_COMPLETE")<start<log.index("CP_HOME_AVATAR_SEED_REOPENED ")<log.index("CP_HOME_HOST_MOUNTED"),"seed, process restart, persisted profile, then Home mount")
req(not any(m in seed_log for m in ("CP_HOME_AVATAR_LIFE_EVENT","CP_HOME_HOST_MOUNTED","CP_HOME_HOST_PHYSICAL_TAP","CP_LEGACY_SURFACE_UPDATE_LATER")),"no Home creation/mount/input/update action in seed")
req("CP_HOME_AVATAR_ACTION" not in log[start:] and "profile_saved count=" not in log[start:] and "account_picker_result code=" not in log[start:],"no editor/picker/Save replay in lifecycle")
# Observe each exact restoration predicate without weakening the success gate.
restore_re=r"CP_HOME_AVATAR_LIFE_RESTORE_STATE phase=(\S+) homeId=(\d+) navId=(\d+) legacyId=(\d+) avatarId=(\d+) composeId=(\d+) requests=(\d+) expectedRequests=(\d+) destroyed=(\w+) expectedDestroyed=(\w+) children=(\d+) legacyIndex=(-?\d+) composeIndex=(-?\d+) legacyFirst=(\w+) composeParent=(\w+) composeAttached=(\w+) composeVisibility=(\d+) navAttached=(\w+) legacyAttached=(\w+) legacyVisibility=(\d+) accessibility=(\d+) expectedAccessibility=(\d+) avatarParentMatches=(\w+) avatarParentId=(\d+) profileId=(\d+) avatarAttached=(\w+) layoutTransition=(\w+) drawableId=(\d+) drawableVisible=(\w+) callback=(\w+) restored=(\w+)"
snapshots=re.findall(restore_re,log)
def restored_state(s):
    return s[6]==s[7] and s[8]==s[9] and s[10]=="1" and s[13]=="true" and s[14]=="none" and s[19]=="0" and s[20]==s[21] and s[22]=="true"
for s in snapshots:
    req((s[-1]=="true")==restored_state(s),"restore predicates independently recomputed "+s[0])
if "CP_HOME_AVATAR_LIFE_NEW_LEGACY_DIAGNOSTIC " in log:
    req([s[0] for s in snapshots]==["before-destroy","post-destroy","after-new-focus"],"exact destruction diagnostic phases")
    req(snapshots[0][1:6]==snapshots[1][1:6]==snapshots[2][1:6],"same exact destroyed host/owner/Compose references")
    req(snapshots[0][8:10]==("false","false") and all(s[8:10]==("true","true") for s in snapshots[1:]),"actual destroyed activity state")
    req(snapshots[0][6:8]==("2","2") and snapshots[0][10:15]==("2","0","1","true","nav"),"actual before-destruction mount")
    d=re.findall(r"CP_HOME_AVATAR_LIFE_NEW_LEGACY_DIAGNOSTIC oldHome=(\d+) newHome=(\d+) oldAvatar=(\d+) newAvatar=(\d+) pixels=(\d+) profileUnchanged=true newLegacyOnly=true oldFailureRetained=true",log)
    req(len(d)==1 and d[0][0]==snapshots[2][1] and d[0][2]==snapshots[2][4] and d[0][0]!=d[0][1] and d[0][2]!=d[0][3] and int(d[0][4])>=100,"new original legacy diagnostic only")
    req(log.count("CP_HOME_HOST_UNMOUNTED legacy=restored requests=2")==1 and log.count("CP_HOME_HOST_MOUNTED legacy=hidden owner=original motion=true")==1,"no second mount after old failure")
    req(log.count("CP_HOME_HOST_PHYSICAL_TAP key=account once=true")==1 and log.count("CP_HOME_HOST_PHYSICAL_TAP key=home once=true")==1 and log.count("profile_saved count=1")==1,"no repeated input or Save")
    req("INSTRUMENTATION_CODE: 0" in inst and passed not in inst and "CP_HOME_LOCAL_AVATAR_FAIL" in inst,"old failure retained")
    req(log.index("CP_HOME_HOST_UNMOUNTED legacy=restored requests=2")<log.index("CP_HOME_AVATAR_LIFE_RESTORE_STATE phase=post-destroy")<log.index("CP_HOME_AVATAR_LIFE_RESTORE_STATE phase=after-new-focus")<log.index("CP_HOME_AVATAR_LIFE_NEW_LEGACY_DIAGNOSTIC ")<log.index("CP_HOME_AVATAR_CLEANUP_COMPLETE beforeFinish=true"),"destruction diagnostic ordering")
    p=root/"screens/cp-home-avatar-diagnostic-recreated-legacy.png"
    req(p.is_file(),"new original legacy diagnostic screenshot")
    with p.open("rb") as f: h=f.read(24)
    req(len(h)==24 and h[:8]==b"\x89PNG\r\n\x1a\n" and h[12:16]==b"IHDR" and all(n>0 for n in struct.unpack(">II",h[16:24])),"valid diagnostic screenshot")
    print("CP_HOME_AVATAR_LIFE_RESTORE_DIAGNOSTIC_WITNESS_PASS (not lifecycle parity)")
req(passed in inst and passed in log and "INSTRUMENTATION_CODE: -1" in inst,"actual avatar success both streams")
req([s[0] for s in snapshots]==["before-destroy","post-destroy","after-new-focus","after-final-close"],"exact successful restoration snapshots")
req(snapshots[0][1:6]==snapshots[1][1:6]==snapshots[2][1:6] and snapshots[2][-1]=="true" and snapshots[3][-1]=="true","strict old and new restoration predicates retained")
# Require actual detach and disposal at both closes, not just disappearance
# from the child list. Post-destroy may precede old decor detach, but the
# removed Compose child must already be detached and have no parent.
req(snapshots[0][6:15]==("2","2","false","false","2","0","1","true","nav") and snapshots[0][15:17]==("true","0"),"old actual mounted Compose before destruction")
req(all(s[-1]=="true" and s[10:17]==("1","0","-1","true","none","false","8") for s in snapshots[1:]),"all three restoration snapshots: exact legacy child, Compose gone, parent null, detached")
req(snapshots[1][6:10]==snapshots[2][6:10]==("2","2","true","true") and snapshots[3][6:10]==("0","0","false","false"),"exact destruction and live final-close state")
req(all(s[26]=="true" for s in snapshots),"original API22+ LayoutTransition still present")
req(snapshots[2][17:19]==("false","false") and snapshots[2][25]=="false" and snapshots[2][28]=="false" and snapshots[2][29] in ("original","none"),"old detached nav/legacy/avatar and inactive original callback after new focus")
req(snapshots[3][17:19]==("true","true") and snapshots[3][25]=="true" and snapshots[3][29]=="original","final close restores visible attached original owner")
req(all(a!=b for a,b in zip(snapshots[2][1:6],snapshots[3][1:6])),"new Home/nav/legacy/avatar/Compose are distinct")
close_prefix="CP_HOME_HOST_CLOSE_STATE "
close_expected="parentNull=true attached=false childIndex=-1 transitionRestored=true compositionDisposed=true ownerDestroyed=true scopeCancelled=true"
close_states=re.findall(r"CP_HOME_HOST_CLOSE_STATE ([^\r\n]+)",log)
req(close_states==[close_expected,close_expected],"two exact production close records: disposal, detachment, transition, owner and scope")
close_offsets=[m.start() for m in re.finditer(re.escape(close_prefix+close_expected),log)]
req(log.index("CP_HOME_AVATAR_LIFE_RESTORE_STATE phase=before-destroy")<close_offsets[0]<log.index("CP_HOME_HOST_UNMOUNTED legacy=restored requests=2")<log.index("CP_HOME_AVATAR_LIFE_RESTORE_STATE phase=post-destroy")<log.index("CP_HOME_AVATAR_LIFE_RESTORE_STATE phase=after-new-focus"),"old close before both read-only observations")
req(log.index("CP_HOME_AVATAR_LIFE_PIXELS phase=remounted")<close_offsets[1]<log.index("CP_HOME_HOST_UNMOUNTED legacy=restored requests=0")<log.index("CP_HOME_AVATAR_LIFE_RESTORE_STATE phase=after-final-close")<log.index("CP_HOME_AVATAR_LIFE_PIXELS phase=rollback"),"explicit remount and live close ordering")
req("CP_HOME_AVATAR_LIFE_RESTORE_OBSERVATION_FAIL" not in log,"post-destroy observation succeeded")
for m in ("CP_HOME_LOCAL_AVATAR_FAIL","CP_HOME_AVATAR_CLEANUP_FAIL","CP_HOME_HOST_ROLLBACK","CP_HOME_AVATAR_LIFE_LATE_UPDATE_BLOCK","INSTRUMENTATION_FAILED"):
    req(m not in log+inst,"absent "+m)
req(log.count("CP_HOME_AVATAR_CLEANUP_COMPLETE beforeFinish=true")==1,"cleanup before finish")
req((root/"input-cleanup.txt").read_text().strip()=="CP_HOME_AVATAR_INPUT_CLEANUP_PASS","only synthetic input removed")
req((root/"fixture-sha256.txt").read_text().split()[0]==(root/"fixture-device-sha256.txt").read_text().split()[0]=="b14181107430333a430733962367b2a2747f1534b31ec24dc48e9d9a558edea0","actual locked fixture identity")
req(re.findall(r"CP_HOME_HOST_MOUNTED legacy=hidden owner=original motion=(\w+)",log)==["true","true"],"two explicit motion-enabled mounts")
req(re.findall(r"CP_HOME_HOST_UNMOUNTED legacy=restored requests=(\d+)",log)==["2","0"],"one destruction restore and one explicit close")
req(re.findall(r"CP_HOME_HOST_PHYSICAL_TAP key=(\w+) once=true",log)==["account","home"],"one account tap and one Home tap")
for key in ("REQUEST","ACK"):
    req(re.findall(r"CP_HOME_HOST_"+key+r" key=(\w+) requests=(\d+)",log)==[("account","1"),("home","2")],"exact original "+key)
req(re.findall(r"CP_HOME_HOST_FRAME stage=([^ ]+) selected=(\w+) requests=(\d+)",log)==[("life-mounted","home","0"),("avatar-account","account","1"),("loaded-resumed","account","1"),("loaded-before-recreate","home","2"),("loaded-remounted","home","0")],"exact actual selected frames")
actions=re.findall(r"CP_HOME_AVATAR_ACTION label=(.+?) once=true",log)
required=["تغيير الصورة","الملفات","fixture-document","حفظ التغييرات"]
optional={"notification-deny","documents-roots","documents-downloads"}
req([a for a in actions if a not in optional]==required and all(actions.count(a)<=1 for a in required+sorted(optional)),"single ordered actual UI actions")
req(log.count("CP_HOME_AVATAR_GRID_GUARD_PASS assertions=8")==1,"strict grid label positives and negatives")
rect=r"Rect\((-?\d+), (-?\d+) - (-?\d+), (-?\d+)\)"
target=re.findall(r"CP_HOME_AVATAR_PICKER_TARGET stableFrames=2 filename=CP-Dock-Avatar-164\.png bytes=222 tile="+rect+r" preview="+rect+r" sample="+rect+r" pixels=(\d+)",log)
taps=re.findall(r"CP_HOME_AVATAR_PICKER_PHYSICAL_TAP x=(\d+) y=(\d+) once=true",log)
req(len(target)==1 and len(taps)==1,"exact one stable physical file selection")
l,t,r,b,pl,pt,pr,pb,sl,st,sr,sb,pixels=map(int,target[0])
x,y=map(int,taps[0])
req(l<=pl<pr<=r and t<=pt<pb<=b,"preview inside exact tile")
req(l<=sl<sr<=r and t<=st<sb<=b and (sl,st,sr,sb)==(x-8,y-8,x+8,y+8),"safe sample inside tile")
req(sr<=pl or sl>=pr or sb<=pt or st>=pb,"no preview overlap")
req(230<=pixels<=256,"actual synthetic pixels at selected point")
req(log.find("CP_HOME_AVATAR_PICKER_TARGET stableFrames=2")<log.find("CP_HOME_AVATAR_PICKER_PHYSICAL_TAP")<log.find("account_picker_result code=1"),"witness before one tap and original picker result")
req(log.count("CP_HOME_AVATAR_PICKER_PASS exactFixture=true systemDocuments=true")==1,"original system picker")
req(log.count("account_picker_result code=1")==1,"actual picker result")
req(log.count("profile_saved count=1")==1,"actual profile save")
preview=re.findall(r"CP_HOME_AVATAR_EDITOR_PREVIEW_PASS pixels=(\d+) notSaved=true",log)
req(len(preview)==1 and int(preview[0])>=500,"original editor preview not persisted")
req(log.count("CP_HOME_AVATAR_STORE_PASS jpeg=96x96 contentHash=verified nameUnchanged=true")==1,"original persisted JPEG and unchanged name")
# The six phase-specific loadedLifePixels witnesses below replace the
# redundant pre-exercise draw in the former combined seed+Home invocation.
# All new lifecycle phases are distinct from the successful seed gate.
records=re.findall(r"CP_HOME_AVATAR_LIFE_PIXELS phase=(\S+) homeId=(\d+) avatarId=(\d+) rootId=(\d+) controllerId=(\d+) resultId=(\d+) actualId=(\d+) callbackId=(\d+) callback=(\w+) requests=(\d+) owner=(\d+) screen=(\d+) uriMatchesSaved=true",log)
req([s[0] for s in records]==["initial","resumed","before-recreate","recreated-legacy","remounted","rollback"],"six actual loaded owner/screen phases")
req(all(min(map(int,s[10:12]))>=100 for s in records),"actual owner and visible screen pixels at every lifecycle phase")
req([s[8:10] for s in records]==[("chained","1"),("chained","1"),("chained","2"),("original","0"),("chained","0"),("original","0")],"exact callback and dispatch phases")
a,b,c,d,e,f=records
req(a[1:4]==b[1:4]==c[1:4] and a[7]==b[7]==c[7],"same original Home/avatar/root and scoped callback on resumed mount")
req(d[1:4]==e[1:4]==f[1:4] and all(a[i]!=d[i] for i in (1,2,3)) and c[4]!=d[4],"fresh actual original Home/avatar/root/controller after recreation")
req(d[7]==d[2] and f[7]==f[2] and a[7]!=a[2] and e[7]!=e[2] and e[7]!=c[7],"direct original callbacks and distinct new lease")
req(e[1:7]==f[1:7],"foreground close preserves exact new loaded controller/root/result/actual drawable")
background=f"CP_HOME_AVATAR_LIFE_BACKGROUND_PASS homeId={a[1]} avatarId={a[2]} rootId={a[3]} paused=true stopped=true sameMount=true callbackReleased=true controllerInactive=true samples=3 requests=1"
recreated=f"CP_HOME_AVATAR_LIFE_RECREATE_PASS oldHome={a[1]} newHome={d[1]} oldAvatar={a[2]} newAvatar={d[2]} destroyed=true saved=true sameTask=true oldLeaseReleased=true oldRestored=true newLegacyOnly=true"
closed="CP_HOME_AVATAR_LIFE_ROLLBACK_PASS sameLoadedOwner=true callbackRestored=true doubleCloseIdempotent=true requests=0"
for marker in (background,recreated,closed):
    req(log.count(marker)==1,marker)
req(re.findall(r"CP_HOME_AVATAR_LIFE_STORE phase=(\S+) unchanged=true",log)==["initial","resumed","recreated","rollback"],"exact unchanged persisted profile at four phases")
old_events=re.findall(r"CP_HOME_AVATAR_LIFE_EVENT event=(\w+) instance="+a[1]+r" count=(\d+)",log)
new_events=re.findall(r"CP_HOME_AVATAR_LIFE_EVENT event=(\w+) instance="+d[1]+r" count=(\d+)",log)
req(old_events.count(("created","1"))==1 and old_events.count(("destroyed","1"))==1 and any(x[0]=="saved" for x in old_events) and new_events.count(("created","1"))==1 and any(x[0]=="resumed" for x in new_events),"actual lifecycle events for old and new Home")
initial=log.index("CP_HOME_AVATAR_LIFE_PIXELS phase=initial")
bg=log.index(background)
resume=log.index("CP_HOME_AVATAR_LIFE_PIXELS phase=resumed")
req(initial<bg<resume<log.index("CP_HOME_HOST_PHYSICAL_TAP key=home once=true")<log.index("CP_HOME_AVATAR_LIFE_PIXELS phase=before-recreate")<log.index("CP_HOME_HOST_UNMOUNTED legacy=restored requests=2")<log.index(recreated)<log.index("CP_HOME_AVATAR_LIFE_PIXELS phase=remounted")<log.index("CP_HOME_HOST_UNMOUNTED legacy=restored requests=0")<log.index(closed)<log.index("CP_HOME_AVATAR_CLEANUP_COMPLETE beforeFinish=true"),"actual lifecycle/cleanup ordering")
for event in ("paused","stopped"):
    req(re.search(r"CP_HOME_AVATAR_LIFE_EVENT event="+event+r" instance="+a[1]+r" count=\d+",log[initial:bg]) is not None,"observed "+event+" during actual background")
for event in ("started","resumed"):
    req(re.search(r"CP_HOME_AVATAR_LIFE_EVENT event="+event+r" instance="+a[1]+r" count=\d+",log[bg:resume]) is not None,"observed "+event+" after task foreground")
later="CP_LEGACY_SURFACE_UPDATE_LATER clicked=true optout_untouched=true"
sheet="CP_LEGACY_SURFACE_UPDATE_SHEET exact_labels=4"
deferred=re.findall(r"CP_HOME_AVATAR_UPDATE_DEFERRED phase=(life-initial-legacy|life-mounted) instance=(\d+) count=1 optout_untouched=true",log)
req(log.count(later)==log.count(sheet)==log.count("CP_HOME_AVATAR_UPDATE_DEFERRED")==len(deferred)<=1,"single guarded optional Later or none, lifecycle pre-input only")
if deferred:
    phase,instance=deferred[0]
    req(start<log.index(sheet)<log.index(later)<log.index("CP_HOME_AVATAR_UPDATE_DEFERRED")<log.index("CP_HOME_HOST_FRAME stage=life-mounted")<log.index("CP_HOME_HOST_PHYSICAL_TAP"),"optional Later only in lifecycle, before accepted count-zero frame and first Home input")
    mount=log.index("CP_HOME_HOST_MOUNTED")
    req((log.index(later)<mount)==(phase=="life-initial-legacy"),"optional Later phase matches actual mount ordering")
for label in ("editor","picker","preview","saved","seeded-legacy","mounted-avatar","background","resumed","before-recreate","recreated-legacy","remounted","rollback"):
    p=root/"screens"/("cp-home-avatar-"+label+".png")
    req(p.is_file(),"capture "+label)
    with p.open("rb") as f: h=f.read(24)
    req(len(h)==24 and h[:8]==b"\x89PNG\r\n\x1a\n" and h[12:16]==b"IHDR" and all(n>0 for n in struct.unpack(">II",h[16:24])),"valid PNG "+label)
crash=(root/"logs/crash.txt").read_text(errors="replace")
anr=(root/"logs/last-anr.txt").read_text(errors="replace")
req(not crash.strip(),"empty crash buffer")
req(not re.search(r"(ANR in|Process:)\s*com\.cinemana\.pro(?:[:\s,]|$)",log+"\n"+crash+"\n"+anr),"no app ANR")
print("CP_HOME_LOADED_AVATAR_LIFECYCLE_WITNESS_PASS")
