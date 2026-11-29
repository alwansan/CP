#!/usr/bin/env python3
"""Independent exact avatar action, persisted original and actual pixel witness."""
from pathlib import Path
import re,struct
root=Path("evidence")
log=(root/"logs/logcat.txt").read_text(errors="replace")
inst=(root/"instrumentation.txt").read_text(errors="replace")
def req(ok,msg):
    print(msg,bool(ok))
    if not ok: raise AssertionError(msg)
passed="CP_HOME_LOCAL_AVATAR_PASS originalEditor=observed systemPicker=observed saved=verified sameHome=true ownerPixels=verified composePixels=verified rollbackPixels=verified taps=1"
# Diagnostic evidence is evaluated BEFORE the strict success gate, which
# remains mandatory and must fail when the mounted avatar gate failed.
if "CP_HOME_AVATAR_MOUNTED_PIXEL_TIMEOUT" in log:
    timeouts=re.findall(r"CP_HOME_AVATAR_MOUNTED_PIXEL_TIMEOUT owner=(\d+) compose=(\d+)",log)
    req(len(timeouts)==1 and min(map(int,timeouts[0]))<100,"single actual mounted pixel timeout")
    states=re.findall(r"CP_HOME_AVATAR_OWNER_STATE phase=(\S+) homeId=(\d+) avatarId=(\d+) requests=(\d+) stored=(\w+) navChildren=(\d+) legacyVisibility=(\d+)",log)
    req([s[0] for s in states]==["mounted-guest","account-guest","returned-before-draw","mounted-timeout","restored-first","restored-final"],"exact owner diagnostic stages")
    req(len({(s[1],s[2]) for s in states})==1,"same original Home and avatar")
    req([s[3:] for s in states]==[("0","false","2","4"),("1","false","2","4"),("1","true","2","4"),("1","true","2","4"),("1","true","1","0"),("1","true","1","0")],"owner diagnostics exact visibility, request and profile state")
    outcome=re.findall(r"CP_HOME_AVATAR_RESTORED_DIAGNOSTIC firstPixels=(\d+) finalPixels=(\d+) sameHome=true requests=1 originalOnly=true mountedFailureRetained=true",log)
    req(len(outcome)==1,"observed natural original restored image")
    req(log.count("CP_HOME_HOST_UNMOUNTED legacy=restored requests=1")==1,"one original restoration")
    req(log.index("CP_HOME_AVATAR_MOUNTED_PIXEL_TIMEOUT")<log.index("CP_HOME_HOST_UNMOUNTED")<log.index("CP_HOME_AVATAR_RESTORED_DIAGNOSTIC firstPixels=")<log.index("CP_HOME_AVATAR_CLEANUP_COMPLETE beforeFinish=true"),"diagnostic observes only after mounted failure and before finish")
    req(log.count("CP_HOME_HOST_PHYSICAL_TAP key=account once=true")==1 and log.count("CP_HOME_AVATAR_PICKER_PHYSICAL_TAP")==1 and log.count("profile_saved count=1")==1,"no repeated input or save")
    req("CP_HOME_LOCAL_AVATAR_FAIL" in inst and "INSTRUMENTATION_CODE: 0" in inst and passed not in inst,"mounted failure retained")
    for label in ("diagnostic-restored-first","diagnostic-restored-final"):
        p=root/"screens"/("cp-home-avatar-"+label+".png")
        req(p.is_file(),"diagnostic capture "+label)
        with p.open("rb") as f: h=f.read(24)
        req(len(h)==24 and h[:8]==b"\x89PNG\r\n\x1a\n" and h[12:16]==b"IHDR" and all(n>0 for n in struct.unpack(">II",h[16:24])),"valid diagnostic PNG "+label)
    print("CP_HOME_AVATAR_OWNER_DIAGNOSTIC_WITNESS_PASS (not avatar parity)")
req(passed in inst and passed in log and "INSTRUMENTATION_CODE: -1" in inst,"actual avatar success both streams")
for m in ("CP_HOME_LOCAL_AVATAR_FAIL","CP_HOME_AVATAR_CLEANUP_FAIL","CP_HOME_HOST_ROLLBACK","INSTRUMENTATION_FAILED"):
    req(m not in log+inst,"absent "+m)
req(log.count("CP_HOME_AVATAR_CLEANUP_COMPLETE beforeFinish=true")==1,"cleanup before finish")
req((root/"input-cleanup.txt").read_text().strip()=="CP_HOME_AVATAR_INPUT_CLEANUP_PASS","only synthetic input removed")
req((root/"fixture-sha256.txt").read_text().split()[0]==(root/"fixture-device-sha256.txt").read_text().split()[0]=="b14181107430333a430733962367b2a2747f1534b31ec24dc48e9d9a558edea0","actual locked fixture identity")
req(re.findall(r"CP_HOME_HOST_MOUNTED legacy=hidden owner=original motion=(\w+)",log)==["true"],"one mount")
req(re.findall(r"CP_HOME_HOST_UNMOUNTED legacy=restored requests=(\d+)",log)==["1"],"one restore")
req(re.findall(r"CP_HOME_HOST_PHYSICAL_TAP key=(\w+) once=true",log)==["account"],"one account tap")
for key in ("REQUEST","ACK"):
    req(re.findall(r"CP_HOME_HOST_"+key+r" key=(\w+) requests=(\d+)",log)==[("account","1")],"exact original "+key)
req(re.findall(r"CP_HOME_HOST_FRAME stage=([^ ]+) selected=(\w+) requests=(\d+)",log)==[("life-mounted","home","0"),("avatar-account","account","1"),("avatar-returned","account","1")],"exact actual selected frames")
actions=re.findall(r"CP_HOME_AVATAR_ACTION label=(.+?) once=true",log)
required=["تعديل","تغيير الصورة","الملفات","fixture-document","حفظ التغييرات","رجوع"]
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
mounted=re.findall(r"CP_HOME_AVATAR_MOUNTED_PIXELS_PASS owner=(\d+) compose=(\d+)",log)
req(len(mounted)==1 and min(map(int,mounted[0]))>=100,"actual original and Compose pixels")
restored=re.findall(r"CP_HOME_AVATAR_ROLLBACK_PIXELS_PASS pixels=(\d+)",log)
req(len(restored)==1 and int(restored[0])>=100,"actual original pixels restored")
# A pixel match alone is insufficient: verify the exact original loaded
# controller/root/result/actual drawable survived close with its callback.
loaded=re.findall(r"CP_HOME_AVATAR_LOADED_OWNER phase=(\w+) homeId=(\d+) avatarId=(\d+) controllerId=(\d+) rootId=(\d+) resultId=(\d+) actualId=(\d+) requests=1 uriMatchesSaved=true attached=true submitted=true resultPresent=true callback=(\w+) legacyVisibility=(\d+)",log)
req(len(loaded)==2 and [s[0] for s in loaded]==["mounted","restored"],"actual loaded original owner before and after close")
req(loaded[0][1:7]==loaded[1][1:7] and loaded[0][7:]==("chained","4") and loaded[1][7:]==("original","0"),"same loaded owner, result and root; original callback restored")
req(log.index("CP_HOME_AVATAR_MOUNTED_PIXELS_PASS")<log.index("CP_HOME_AVATAR_LOADED_OWNER phase=mounted")<log.index("CP_HOME_HOST_UNMOUNTED")<log.index("CP_HOME_AVATAR_LOADED_OWNER phase=restored")<log.index("CP_HOME_AVATAR_ROLLBACK_PIXELS_PASS"),"actual load witness ordering")
states=re.findall(r"CP_HOME_AVATAR_OWNER_STATE phase=(\S+) homeId=(\d+) avatarId=(\d+) requests=(\d+) stored=(\w+) navChildren=(\d+) legacyVisibility=(\d+)",log)
req([s[0] for s in states]==["mounted-guest","account-guest","returned-before-draw","mounted-success","rollback-success"] and all(s[1:3]==loaded[0][1:3] for s in states),"same Home and original avatar at each success observation")
req([s[3:] for s in states]==[("0","false","2","4"),("1","false","2","4"),("1","true","2","4"),("1","true","2","4"),("1","true","1","0")],"exact mounted/rollback visibility and requests")
print("CP_HOME_AVATAR_LOADED_OWNER_WITNESS_PASS sameController=true sameRoot=true sameResult=true callbackRestored=true")
later="CP_LEGACY_SURFACE_UPDATE_LATER clicked=true optout_untouched=true"
sheet="CP_LEGACY_SURFACE_UPDATE_SHEET exact_labels=4"
deferred=re.findall(r"CP_HOME_AVATAR_UPDATE_DEFERRED phase=(life-initial-legacy|life-mounted) instance=(\d+) count=1 optout_untouched=true",log)
req(log.count(later)==log.count(sheet)==log.count("CP_HOME_AVATAR_UPDATE_DEFERRED")==len(deferred)<=1,"single guarded optional Later or none")
if deferred:
    phase,instance=deferred[0]
    req(log.index(sheet)<log.index(later)<log.index("CP_HOME_AVATAR_UPDATE_DEFERRED")<log.index("CP_HOME_HOST_FRAME stage=life-mounted")<log.index("CP_HOME_HOST_PHYSICAL_TAP"),"optional Later before accepted count-zero frame and first input")
    mount=log.index("CP_HOME_HOST_MOUNTED")
    req((log.index(later)<mount)==(phase=="life-initial-legacy"),"optional Later phase matches actual mount ordering")
for label in ("guest","editor","picker","preview","saved","returned","mounted-avatar","rollback"):
    p=root/"screens"/("cp-home-avatar-"+label+".png")
    req(p.is_file(),"capture "+label)
    with p.open("rb") as f: h=f.read(24)
    req(len(h)==24 and h[:8]==b"\x89PNG\r\n\x1a\n" and h[12:16]==b"IHDR" and all(n>0 for n in struct.unpack(">II",h[16:24])),"valid PNG "+label)
crash=(root/"logs/crash.txt").read_text(errors="replace")
anr=(root/"logs/last-anr.txt").read_text(errors="replace")
req(not crash.strip(),"empty crash buffer")
req(not re.search(r"(ANR in|Process:)\s*com\.cinemana\.pro(?:[:\s,]|$)",log+"\n"+crash+"\n"+anr),"no app ANR")
print("CP_HOME_AVATAR_WITNESS_PASS")
