#!/usr/bin/env python3
"""Test exact build archive admission; negative cases are in-memory or temporary."""
import sys
import tempfile
from pathlib import Path
import admit

p = Path(sys.argv[1])
files = admit.admit(p)
print('PASS actual pinned archive')


def reject(label, op):
    try:
        op()
    except ValueError as e:
        print('REJECT', label+':', e)
    else:
        raise AssertionError('accepted '+label)


with tempfile.TemporaryDirectory() as d:
    target = Path(d)/'tampered.zip'
    raw = bytearray(p.read_bytes())
    raw[100] ^= 1
    target.write_bytes(raw)
    reject('archive byte mutation', lambda: admit.admit(target))
    target.write_bytes(p.read_bytes()[:-1])
    reject('archive truncation', lambda: admit.admit(target))

mutations = [
    ('APK bytes', 'fixture.apk', lambda b: b[:-1]+bytes([b[-1]^1])),
    ('QA mismatch', 'qa-commit.txt', lambda b: b.replace(b'db1bd54', b'0000000')),
    ('permissions', 'permissions.txt', lambda b: b+b"uses-permission: name='android.permission.INTERNET'\n"),
    ('manifest exported', 'manifest.xml', lambda b: b.replace(b'android:exported="false"', b'android:exported="true"', 1)),
    ('manifest wrong package', 'manifest.xml', lambda b: b.replace(b'package="com.alwansan.cp.syntheticplayerdisplay"', b'package="com.cinemana.pro"')),
    ('signature receipt', 'debug-signature.txt', lambda b: b.replace(admit.CERT.encode(), b'0'*64)),
    ('model receipt', 'model-lock.txt', lambda b: b.replace(b': OK', b': FAILED')),
    ('isolation receipt', 'isolation.txt', lambda b: b.replace(b'permissions=0', b'permissions=1')),
]
for label, key, mutate in mutations:
    changed = files.copy()
    changed[key] = mutate(changed[key])
    assert changed[key] != files[key]
    reject(label, lambda: admit.check_receipts(changed))
changed = files.copy()
changed.pop('model-lock.txt')
reject('missing receipt', lambda: admit.check_receipts(changed))
print('CP_PLAYER_HANDOFF_LOCAL_PASS archive=1 negatives=11 runtime=not_run')
