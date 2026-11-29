#!/usr/bin/env python3
"""Independently check strict route markers, raw dock frames and PNGs."""
from pathlib import Path
import struct, re
root=Path("evidence")
log=(root/"logs/logcat.txt").read_text(errors="replace")
inst=(root/"instrumentation.txt").read_text(errors="replace")
stages={"home":"home","categories":"categories","search":"search","account":"account","home-return":"home","closed":"home"}
ok=True
for stage,selected in stages.items():
    pattern=r"CP_DOCK_FRAME stage="+stage+r" rtl=(true|false) selected=([^ ]+) rightToLeft=([^ ]+)"
    hits=re.findall(pattern,log)
    print(stage,hits)
    ok &= hits==[("true",selected,"home,categories,search,downloads,account")]
# Independent icon and rank observation. Do not infer rendered pixels or
# logged-in avatar parity from drawable object presence.
for stage in stages:
    obs=re.findall(r"CP_DOCK_ICON_OBS stage="+stage+r" ranks=\[([^\]]+)\] menuIcons=\[([^\]]+)\] drawableViews=\[([^\]]+)\]",log)
    print("icon_observation",stage,obs)
    if len(obs)!=1:
        ok=False
    else:
        ranks,icons,views=obs[0]
        ok &= ranks=="0, 1, 2, 3, 4"
        # Account and Downloads both have their own non-null menu icon.
        values=icons.split(", ")
        ok &= len(values)==5 and values[3:]==["true","true"]
        counts=views.split(", ")
        ok &= counts==["1"]*5
        # The actual visual icon needs independent screenshot review.
    owners=re.findall(r"CP_DOCK_ICON_OWNER stage="+stage+r" classes=\[([^\]]+)\] originalAttached=\[([^\]]+)\]",log)
    print("attached_icon_owner",stage,owners)
    expected=", ".join(["androidx.appcompat.widget.AppCompatImageView"]*4+["com.facebook.drawee.view.SimpleDraweeView"])
    ok &= owners==[(expected,"true, true, true, true, false")]
for stage in [*stages,"downloads"]:
    p=root/"screens"/("cp-parity-dock-"+stage+".png")
    if not p.is_file(): print("missing screenshot",stage);ok=False;continue
    with p.open("rb") as f: h=f.read(24)
    valid=len(h)==24 and h[:8]==b"\x89PNG\r\n\x1a\n" and h[12:16]==b"IHDR"
    if valid: valid=all(n>0 for n in struct.unpack(">II",h[16:24]))
    print("capture",stage,valid)
    ok &= valid
taps=re.findall(r"CP_DOCK_TAP key=([^ ]+) .*?once=true",log)
print("taps",taps)
ok &= taps==["categories","search","account","home","downloads"]
ok &= "CP_DOCK_DOWNLOADS_ENTRY observed=true" in log
ok &= "CP_DOCK_ORDER_GATE desired=home,categories,search,downloads,account actual=home,categories,search,downloads,account pass=true" in log
ok &= "CP_DOCK_PASS exactFive=true rtl=true searchCenter=true downloadsReturn=true" in inst and "INSTRUMENTATION_CODE: -1" in inst and "CP_DOCK_FAIL" not in inst
crash=(root/"logs/crash.txt").read_text(errors="replace")
anr=(root/"logs/last-anr.txt").read_text(errors="replace")
ok &= not re.search(r"(ANR in|Process:)\s*com\.cinemana\.pro(?:[:\s,]|$)",log+"\n"+crash+"\n"+anr)
if not ok: raise SystemExit("CP_DOCK_WITNESS_OPEN: inspect earlier failure or actual geometry mismatch")
print("CP_DOCK_WITNESS_PASS")
