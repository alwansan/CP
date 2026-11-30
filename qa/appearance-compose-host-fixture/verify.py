import hashlib,json,re,struct,sys,zlib
from pathlib import Path
from offline import require as offline,selftest
r=Path(sys.argv[1])
if len(sys.argv)==2 and sys.argv[1]=="selftest":
    selftest()
    sys.exit()
if len(sys.argv)==5 and sys.argv[2]=="offline":
    offline(r,sys.argv[3],sys.argv[4])
    sys.exit()
s=(r/'instrumentation.txt').read_text()
assert 'INSTRUMENTATION_CODE: -1' in s and 'OK (4 tests)' in s,s
assert 'FAILURES!!!' not in s and 'INSTRUMENTATION_FAILED' not in s
l=(r/'logcat.txt').read_text()
prefix='CP_APPEARANCE_FIXTURE_BASELINE_ACCESSIBILITY flags='
assert l.count(prefix)==3
assert len(re.findall(re.escape(prefix)+r'[01],[01],[01][ \t]*$',l,re.M))==3
for marker,n in [
('CP_APPEARANCE_LABEL_CONTRACT_PASS modes=3 negative=6',1),
('CP_APPEARANCE_FIXTURE_REJECT_PASS shape=3',1),
('CP_APPEARANCE_FIXTURE_MOUNT_PASS readOnly=true oldRows=same header=same clicks=0 doubleClose=true pauseRollback=true',1),
('CP_APPEARANCE_HOST_MOUNTED readOnly=true rows=3 header=original',3),
('CP_APPEARANCE_HOST_CLOSED parentNull=true attached=false disposed=true ownerDestroyed=true scopeCancelled=true',3),
('CP_APPEARANCE_GEOMETRY_MATCH_PASS rows=3',1),
('CP_APPEARANCE_FIXTURE_BACK_PASS actualTouch=true headerCalls=1 rowCalls=0 activityDestroyed=true originalRowsRestored=true parentNull=true attached=false disposed=true',1),
('CP_APPEARANCE_FIXTURE_PREFS_CLEANUP_PASS empty=true',1)]:
    assert l.count(marker)==n,(marker,l.count(marker))
prefs=re.findall(r'CP_APPEARANCE_FIXTURE_PREFS phase=(before|during|after) entries=3 diskSha=([0-9a-f]{64}) changes=0[ \t]*$',l,re.M)
assert [x[0] for x in prefs]==['before','during','after'],prefs
assert len({x[1] for x in prefs})==1,prefs
measure=re.findall(r'CP_APPEARANCE_MEASURE index=(\d+) originalWidth=(\d+) originalHeight=(\d+) originalBaseline=(\d+) childHeight=(\d+) childBaseline=(\d+) placedTop=(\d+)',l)
assert {int(x[0]) for x in measure}=={0,1,2},measure
for index,width,height,baseline,child_height,child_baseline,top in (tuple(map(int,x)) for x in measure):
    assert width>0 and 0<baseline<height and 0<child_baseline<child_height
    assert top+child_baseline==baseline and top+child_height<=height
uninstall=(r/'uninstall-witness.txt').read_text()
assert uninstall.splitlines()==['Success','Success','CP_APPEARANCE_FIXTURE_UNINSTALL_PASS packagesAbsent=true'],uninstall
assert (r/'packages-after-uninstall.txt').read_text().strip()==''
assert 'CP_APPEARANCE_HOST_ABORT' not in l
assert 'FATAL EXCEPTION' not in (r/'crash.txt').read_text()
anr=(r/'lastanr.txt').read_text()
assert 'no anr has occurred since boot' in anr.lower(),anr
for phase in ['before','pre-runtime','after']:
    for n in range(1,4):
        offline(r/f'{phase}-offline-{n}.txt',r/f'{phase}-settings-{n}.txt',r/f'{phase}-wifi-{n}.txt')
rows=[]
for label in ['fixture-original','fixture-compose','fixture-restored']:
    b=(r/f'{label}.png').read_bytes()
    assert b[:8]==b'\x89PNG\r\n\x1a\n'
    i=8; chunks=[]; dims=None
    while i<len(b):
        assert i+12<=len(b)
        n=struct.unpack_from('>I',b,i)[0]
        assert i+12+n<=len(b)
        t=b[i+4:i+8]; d=b[i+8:i+8+n]
        assert zlib.crc32(t+d)&0xffffffff==struct.unpack_from('>I',b,i+8+n)[0]
        chunks.append(t)
        if t==b'IHDR':
            assert n==13 and dims is None
            dims=struct.unpack_from('>II',d)
        i+=12+n
        if t==b'IEND':
            assert n==0 and i==len(b)
            break
    assert chunks[0]==b'IHDR' and chunks[-1]==b'IEND' and b'IDAT' in chunks
    assert dims and dims[0]>=480 and dims[1]>=800
    rows.append(dict(label=label,bytes=len(b),sha256=hashlib.sha256(b).hexdigest(),width=dims[0],height=dims[1]))
assert len({(x['width'],x['height']) for x in rows})==1
assert rows[0]['sha256']!=rows[1]['sha256'],rows
(r/'png-witness.json').write_text(json.dumps(rows,indent=2)+'\n')
from visual import verify_visual
verify_visual(r,l)
print('CP_APPEARANCE_FIXTURE_WITNESS_PASS tests=4 mounts=3 closes=3 png=3 geometry=3 back=actual prefs=3 uninstall=2 scope=synthetic-only')
