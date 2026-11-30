"""Strict actual PNG measurement for the isolated fixture; no OCR or external dependencies."""
import json,re,struct,zlib

THRESHOLDS=(96,128,160,192,224)

def paeth(a,b,c):
    p=a+b-c
    pa,pb,pc=abs(p-a),abs(p-b),abs(p-c)
    return a if pa<=pb and pa<=pc else b if pb<=pc else c

def decode(path):
    b=path.read_bytes()
    assert b[:8]==b'\x89PNG\r\n\x1a\n'
    offset=8; parts=[]; dims=None; end=False
    while offset<len(b):
        size=struct.unpack_from('>I',b,offset)[0]
        typ=b[offset+4:offset+8]; data=b[offset+8:offset+8+size]
        assert len(data)==size and zlib.crc32(typ+data)&0xffffffff==struct.unpack_from('>I',b,offset+8+size)[0]
        offset+=size+12
        if typ==b'IHDR':
            assert dims is None and size==13
            w,h,depth,kind,compression,filter_method,interlace=struct.unpack('>IIBBBBB',data)
            assert depth==8 and kind in (2,6) and (compression,filter_method,interlace)==(0,0,0)
            dims=(w,h,3 if kind==2 else 4)
        elif typ==b'IDAT':
            parts.append(data)
        elif typ==b'IEND':
            assert not size and offset==len(b)
            end=True; break
    assert dims and parts and end
    w,h,channels=dims; stride=w*channels
    raw=zlib.decompress(b''.join(parts))
    assert len(raw)==h*(stride+1)
    prev=bytearray(stride); rows=[]
    for y in range(h):
        pos=y*(stride+1); kind=raw[pos]
        line=bytearray(raw[pos+1:pos+1+stride])
        if kind==1:
            for i in range(channels,stride):
                line[i]=(line[i]+line[i-channels])&255
        elif kind==2:
            for i in range(stride):
                line[i]=(line[i]+prev[i])&255
        elif kind==3:
            for i in range(stride):
                line[i]=(line[i]+((line[i-channels] if i>=channels else 0)+prev[i])//2)&255
        elif kind==4:
            for i in range(stride):
                line[i]=(line[i]+paeth(line[i-channels] if i>=channels else 0,prev[i],prev[i-channels] if i>=channels else 0))&255
        else:
            assert kind==0,kind
        prev=line
        if channels==4:
            assert all(a==255 for a in line[3::4]),'fixture screenshot must be opaque'
            rgb=bytearray(w*3); rgb[0::3]=line[0::4]; rgb[1::3]=line[1::4]; rgb[2::3]=line[2::4]
            rows.append(bytes(rgb))
        else:
            rows.append(bytes(line))
    return w,h,rows

def ink(rows,rect,threshold,split):
    left,top,width,height=rect
    points=[]
    for y in range(top,top+height):
        row=rows[y]
        for x in range(left,left+width):
            i=x*3
            if row[i]>=threshold and row[i+1]>=threshold and row[i+2]>=threshold:
                points.append((x,y))
    assert points,(rect,threshold)
    groups=[points]
    if split:
        xs=sorted({x for x,y in points})
        assert len(xs)>1
        gap=max(zip(xs,xs[1:]),key=lambda p:p[1]-p[0])
        assert gap[1]-gap[0]>1
        groups=[[p for p in points if p[0]<=gap[0]],[p for p in points if p[0]>=gap[1]]]
    return [{'x':[min(x for x,y in g),max(x for x,y in g)],
             'y':[min(y for x,y in g),max(y for x,y in g)],'pixels':len(g)} for g in groups]

def fill_runs(rows,x,top,bottom):
    good=[y for y in range(top,bottom) if rows[y][3*x:3*x+3]==bytes((36,36,36))]
    runs=[]
    for y in good:
        if runs and y==runs[-1][1]+1: runs[-1][1]=y
        else: runs.append([y,y])
    return runs

def verify_visual(report,log):
    originals=re.findall(r'CP_APPEARANCE_ORIGINAL_GEOMETRY index=(\d+) left=(\d+) top=(\d+) screenLeft=(\d+) screenTop=(\d+) width=(\d+) height=(\d+) baseline=(\d+) lineBaseline=(\d+) lineHeight=(\d+) fontPadding=(true|false)',log)
    composed=re.findall(r'CP_APPEARANCE_COMPOSE_GEOMETRY index=(\d+) left=([\d.]+) top=([\d.]+) right=([\d.]+) bottom=([\d.]+)',log)
    assert len(originals)==len(composed)==3,(originals,composed)
    rects=[]
    for index,(o,c) in enumerate(zip(originals,composed)):
        n,left,top,sx,sy,width,height,baseline,linebaseline,lineheight=map(int,o[:-1])
        assert n==int(c[0])==index
        assert tuple(map(float,c[1:]))==(left,top,left+width,top+height),(o,c)
        assert 0<baseline<height and 0<linebaseline<lineheight
        rects.append((sx,sy,width,height))
    labels=['fixture-original','fixture-compose','fixture-restored']
    images={name:decode(report/(name+'.png')) for name in labels}
    assert len({v[:2] for v in images.values()})==1
    w,h,orig=images[labels[0]]; _,_,comp=images[labels[1]]; _,_,rest=images[labels[2]]
    assert all(0<=x<x+rw<=w and 0<=y<y+rh<=h for x,y,rw,rh in rects)
    assert all(r[0]==rects[0][0] and r[2]==rects[0][2] for r in rects)
    first,last=rects[0],rects[-1]
    y0=first[1]; y1=last[1]+last[3]
    cols=[first[0]+8,first[0]+first[2]//2,first[0]+first[2]-9]
    assert all(0<=x<w for x in cols)
    measured={}
    for name,(_,_,rows) in images.items():
        bounds={}
        for threshold in THRESHOLDS:
            groups=[]
            for i,rect in enumerate(rects):
                groups.extend(ink(rows,rect,threshold,i==1))
            bounds[str(threshold)]=dict(zip(('Default','Dark','checkmark','OLED'),groups))
        measured[name]={'ink':bounds,'fill':{str(x):fill_runs(rows,x,max(0,y0-2),min(h,y1+10)) for x in cols}}
    def different(a,b):
        return sum(sum(x[i:i+3]!=y[i:i+3] for i in range(0,len(x),3)) for x,y in zip(a,b))
    witness={'dimensions':[w,h],'rects':rects,'measurements':measured,
             'original_restored_diff':different(orig,rest),
             'original_compose_diff':different(orig,comp),
             'header_diff':different(orig[:y0],comp[:y0])}
    (report/'visual-measurement.json').write_text(json.dumps(witness,indent=2)+'\n')
    assert witness['original_restored_diff']==0,witness['original_restored_diff']
    assert witness['header_diff']==0,witness['header_diff']
    assert witness['original_compose_diff']==0,witness['original_compose_diff']
    assert measured[labels[0]]==measured[labels[2]],'rollback image geometry changed'
    assert measured[labels[0]]['ink']==measured[labels[1]]['ink'],'ink alignment/coverage mismatch; inspect visual-measurement.json'
    assert measured[labels[0]]['fill']==measured[labels[1]]['fill'],'row fill boundaries mismatch; inspect visual-measurement.json'
    print('CP_APPEARANCE_VISUAL_MEASURE_PASS thresholds=5 groups=4 fillColumns=3 rollbackExact=true')
