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
assert 'INSTRUMENTATION_CODE: -1' in s and 'OK (3 tests)' in s,s
assert 'FAILURES!!!' not in s and 'INSTRUMENTATION_FAILED' not in s
l=(r/'logcat.txt').read_text()
prefix='CP_APPEARANCE_FIXTURE_BASELINE_ACCESSIBILITY flags='
assert l.count(prefix)==2
assert len(re.findall(re.escape(prefix)+r'[01],[01],[01][ \t]*for marker,n in [
('CP_APPEARANCE_LABEL_CONTRACT_PASS modes=3 negative=6',1),
('CP_APPEARANCE_FIXTURE_REJECT_PASS shape=3',1),
('CP_APPEARANCE_FIXTURE_MOUNT_PASS readOnly=true oldRows=same header=same clicks=0 doubleClose=true pauseRollback=true',1),
('CP_APPEARANCE_HOST_MOUNTED readOnly=true rows=3 header=original',2),
('CP_APPEARANCE_HOST_CLOSED parentNull=true attached=false disposed=true ownerDestroyed=true scopeCancelled=true',2)]:
    assert l.count(marker)==n,(marker,l.count(marker))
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
print('CP_APPEARANCE_FIXTURE_WITNESS_PASS tests=3 mounts=2 closes=2 png=3 scope=synthetic-only')
,l,re.M))==2
for marker,n in [
('CP_APPEARANCE_LABEL_CONTRACT_PASS modes=3 negative=6',1),
('CP_APPEARANCE_FIXTURE_REJECT_PASS shape=3',1),
('CP_APPEARANCE_FIXTURE_MOUNT_PASS readOnly=true oldRows=same header=same clicks=0 doubleClose=true pauseRollback=true',1),
('CP_APPEARANCE_HOST_MOUNTED readOnly=true rows=3 header=original',2),
('CP_APPEARANCE_HOST_CLOSED parentNull=true attached=false disposed=true ownerDestroyed=true scopeCancelled=true',2)]:
    assert l.count(marker)==n,(marker,l.count(marker))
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
print('CP_APPEARANCE_FIXTURE_WITNESS_PASS tests=3 mounts=2 closes=2 png=3 scope=synthetic-only')
