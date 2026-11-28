#!/usr/bin/env python3
"""Optional derived overview from original PNG/MP4 evidence, never a substitute for originals."""
import pathlib, shutil, subprocess, sys
out=pathlib.Path(sys.argv[1])
frames=out/"video"/"frames"
ffmpeg=shutil.which("ffmpeg")
if ffmpeg:
    for video in sorted((out/"video").glob("*.mp4")):
        dest=frames/video.stem
        dest.mkdir(parents=True,exist_ok=True)
        result=subprocess.run([ffmpeg,"-nostdin","-v","error","-y","-i",str(video),"-vf","fps=1/2","-frames:v","15",str(dest/"frame-%02d.png")],capture_output=True)
        if result.returncode: print("Frame extraction unavailable:",video.name,result.stderr.decode(errors="replace")[-500:])
try:
    from PIL import Image,ImageOps,ImageDraw
except ImportError:
    print("Pillow not available; original screenshots remain in screens/")
    raise SystemExit(0)
shots=sorted((out/"screens").glob("*.png"))
if shots:
    cols=4
    for offset in range(0,len(shots),12):
        batch=shots[offset:offset+12]; rows=(len(batch)+cols-1)//cols
        sheet=Image.new("RGB",(cols*290,rows*660),"#161616")
        draw=ImageDraw.Draw(sheet)
        for i,p in enumerate(batch):
            with Image.open(p) as image:
                img=ImageOps.contain(image.convert("RGB"),(270,610))
                x=(i%cols)*290+(290-img.width)//2; y=(i//cols)*660+12
                sheet.paste(img,(x,y))
            draw.text(((i%cols)*290+9,(i//cols)*660+630),p.stem[:36],fill="white")
        sheet.save(out/f"contact-sheet-{offset//12+1:02d}.png")
