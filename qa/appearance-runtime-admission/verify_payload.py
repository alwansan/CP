#!/usr/bin/env python3
"""Read-only admission verifier. Never assembles, signs or installs an APK."""
import argparse, hashlib, io, json, re, struct, subprocess, warnings, zipfile
from pathlib import Path

FIXED = 'ddb61181f6be3735d9c36f7d67aa7a374255679a9fc6defcf73ccc508612ebfe'
OLD = '32b93b69f79af5aed2ac1b2548c4e203f79fc944832a744de7d20683b7d1c837'
NEW = '890153f3b09781f7c19cfad47e6d6eed898ff7150c3a97744fbbd7ad6b3f8af4'
CERT = 'e0e4879ed041af1273691e3c6965f966ab0daa51cb8d7647accc881cfc7d8eee'
LOCKS = {'AndroidManifest.xml':'cc7cf16a923b202eb97d8e0790041bb11e655ec40dcbb92885840df35fbce113',
         'resources.arsc':'6f3b782b4bb8f53ee87a78ece34283438f4e8ad98640cd25ab43dbf322025b58',
         'classes12.dex':OLD}
SIGNATURE = {'META-INF/ANDROIDD.SF','META-INF/ANDROIDD.RSA','META-INF/MANIFEST.MF'}
DEX = 'classes12.dex'

def need(ok, why):
    if not ok:
        raise ValueError(why)

def sha(b):
    return hashlib.sha256(b).hexdigest()

def scan(raw, aligned=True):
    with zipfile.ZipFile(io.BytesIO(raw)) as z:
        entries = z.infolist()
        names = [i.filename for i in entries]
        need(len(names)==len(set(names)), 'duplicate ZIP entry')
        need(z.testzip() is None, 'ZIP CRC failure')
        rows = {}
        for i in entries:
            n = i.filename
            need(not i.is_dir() and not n.startswith('/') and '\\' not in n and
                 all(p not in ('','.','..') for p in n.split('/')), 'unsafe ZIP entry')
            need(i.compress_type in (0,8) and not i.flag_bits & 1, 'unsupported compression or encryption')
            need((i.external_attr >> 16) & 0o170000 != 0o120000, 'symlink entry')
            h=i.header_offset
            need(raw[h:h+4]==b'PK\x03\x04', 'local header mismatch')
            flags,method=struct.unpack_from('<HH',raw,h+6)
            need(flags==i.flag_bits and method==i.compress_type, 'local/central metadata mismatch')
            off=h+30+sum(struct.unpack_from('<HH',raw,h+26))
            need(off+i.compress_size <= z.start_dir, 'payload exceeds central directory')
            if aligned and i.compress_type==0:
                need(off%4==0, 'stored entry not 4-byte aligned: '+n)
                if n.startswith('lib/') and n.endswith('.so'):
                    need(off%16384==0, 'stored native library not 16KiB aligned: '+n)
            data=z.read(i)
            rows[n]=(sha(data),i.compress_type,len(data))
        return rows

def compare(old,new,new_dex):
    need(set(old)==set(new), 'entry set changed')
    need(SIGNATURE <= set(old), 'signature entry set changed')
    need(old[DEX][0]!=new_dex and new[DEX][0]==new_dex, 'wrong new DEX digest')
    for n in sorted(set(old)-SIGNATURE):
        if n==DEX:
            need(old[n][1]==new[n][1], 'DEX compression changed')
        else:
            need(old[n]==new[n], 'retained payload or compression changed: '+n)
    return len(old)-len(SIGNATURE)-1

def cert_receipt(log):
    for scheme in (1,2,3):
        need(re.search(r'^Verified using v'+str(scheme)+r' scheme[^\n]*: true\s*$',log,re.M),
             'missing verified signature scheme v'+str(scheme))
    need(re.findall(r'^Number of signers: (\d+)\s*$',log,re.M)==['1'], 'wrong signer count')
    need(re.findall(r'^Signer #\d+ certificate SHA-256 digest: ([0-9a-f]+)\s*$',log,re.M)==[CERT], 'wrong signing certificate')
    return True

def verify_signature(tool,path):
    p=subprocess.run([str(tool),'verify','--verbose','--print-certs',str(path)],
                     capture_output=True,text=True,check=True)
    cert_receipt(p.stdout)
    return {'verified_v1_v2_v3':True,'signer_count':1,'certificate_sha256':CERT}

def baseline(raw):
    need(sha(raw)==FIXED,'wrong fixed APK')
    rows=scan(raw)
    need(len(rows)==2699 and SIGNATURE <= rows.keys(),'fixed inventory changed')
    need({n:rows[n][0] for n in LOCKS}==LOCKS,'fixed identity changed')
    payload={n:rows[n] for n in sorted(rows) if n not in SIGNATURE}
    return rows, {'apk_sha256':FIXED,'entries':len(rows),'payload_entries':len(payload),
                  'stored_entries':sum(v[1]==0 for v in rows.values()),
                  'stored_native_libraries':sum(n.startswith('lib/') and n.endswith('.so') and v[1]==0 for n,v in rows.items()),
                  'inventory_sha256':sha(json.dumps(payload,separators=(',',':'),sort_keys=True).encode()),
                  'identity_locks':LOCKS,'alignment_checked':True}

def selftest():
    # Synthetic ZIPs only. No real APK is altered or generated.
    base={DEX:b'old','AndroidManifest.xml':b'manifest','resources.arsc':b'resources',
          'META-INF/services/example':b'provider','lib/a/test.so':b'library',
          **{n:b'signature-placeholder' for n in SIGNATURE}}
    def make(d,duplicate=False,stored=False):
        f=io.BytesIO()
        with zipfile.ZipFile(f,'w',compression=zipfile.ZIP_DEFLATED) as z:
            for n,b in d.items():z.writestr(n,b,compress_type=0 if stored and n=='resources.arsc' else 8)
            if duplicate:
                with warnings.catch_warnings():
                    warnings.simplefilter('ignore');z.writestr(DEX,b'duplicate')
        return scan(f.getvalue(),aligned=False)
    old=make(base);good=dict(base);good[DEX]=b'new'
    need(compare(old,make(good),sha(b'new'))==4,'positive compare failed')
    log='\n'.join([f'Verified using v{i} scheme (test): true' for i in (1,2,3)]+['Number of signers: 1','Signer #1 certificate SHA-256 digest: '+CERT])
    need(cert_receipt(log),'positive cert parser failed')
    tests=[lambda:compare(old,make(base),sha(b'new')),
           lambda:compare(old,make({**good,'AndroidManifest.xml':b'changed'}),sha(b'new')),
           lambda:compare(old,make({**good,'resources.arsc':b'changed'}),sha(b'new')),
           lambda:compare(old,make({**good,'extra':b'x'}),sha(b'new')),
           lambda:compare(old,make({n:b for n,b in good.items() if n!='META-INF/services/example'}),sha(b'new')),
           lambda:compare(old,make(good,stored=True),sha(b'new')),
           lambda:make(good,duplicate=True),lambda:make({**good,'../escape':b'x'}),
           lambda:cert_receipt(log.replace(CERT,'0'*64)),lambda:cert_receipt(log.replace('Number of signers: 1','Number of signers: 2')),
           lambda:cert_receipt(log.replace('v3 scheme (test): true','v3 scheme (test): false'))]
    for i,t in enumerate(tests):
        try:t()
        except ValueError:continue
        raise AssertionError('negative test accepted: '+str(i))
    return {'synthetic_positive':2,'synthetic_negative':len(tests)}

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('mode',choices=['selftest','baseline','compare'])
    p.add_argument('--fixed',type=Path);p.add_argument('--derived',type=Path);p.add_argument('--apksigner',type=Path)
    a=p.parse_args()
    if a.mode=='selftest': result=selftest()
    else:
        need(a.fixed is not None,'fixed path required')
        fixed=a.fixed.read_bytes();old,result=baseline(fixed)
        if a.mode=='compare':
            need(a.derived is not None and a.apksigner is not None,'signed derivative and SDK apksigner required')
            need(a.fixed.resolve()!=a.derived.resolve(),'derivative must be distinct')
            derived=a.derived.read_bytes();new=scan(derived)
            result['retained_payloads_identical']=compare(old,new,NEW)
            result['new_dex_sha256']=NEW;result['derived_sha256']=sha(derived)
            result['fixed_signature']=verify_signature(a.apksigner,a.fixed)
            result['derived_signature']=verify_signature(a.apksigner,a.derived)
            need(a.derived.read_bytes()==derived,'derivative changed during check')
        else:
            result['fixed_signature']=verify_signature(a.apksigner,a.fixed) if a.apksigner else 'not checked; SDK unavailable'
        need(a.fixed.read_bytes()==fixed,'fixed candidate changed during check')
        result['runtime_tested']=False
    print(json.dumps(result,sort_keys=True,indent=2))

if __name__=='__main__': main()
