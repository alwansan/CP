"""Candidate CP294 read transport; not wired into any workflow or guest."""
import json
import os
import re
import subprocess
import time
from hashlib import sha256
from pathlib import Path

from collect import Read, STAGES, TARGET

ALLOWED = frozenset([
    ('logcat', '-d', '-b', 'crash'),
    ('shell', 'dumpsys', '-t', '8', 'activity', 'lastanr'),
    ('logcat', '-d', '-b', 'events', '-v', 'threadtime'),
    ('shell', 'dumpsys', '-t', '8', 'window', 'windows'),
] + [('exec-out', 'run-as', TARGET, 'cat', 'files/' + name)
     for name in ['cp289-receipt.txt'] + ['cp289-' + s + e for s in STAGES
                                       for e in ('.png', '-windows.txt')]])
FORBIDDEN_ENV = ('ADB_SERVER_SOCKET', 'ANDROID_ADB_SERVER_ADDRESS',
                 'ANDROID_ADB_SERVER_PORT', 'ADB_SERVER_PORT', 'ANDROID_SERIAL',
                 'ADB_LOCAL_TRANSPORT_MAX_PORT', 'ANDROID_I_WANT_MY_TCG')
BOOT = ('shell', 'cat', '/proc/sys/kernel/random/boot_id')
READY = ('shell', 'getprop', 'sys.boot_completed')


def process(argv, timeout, env):
    """Binary result; subprocess.run kills/reaps its child on timeout."""
    try:
        p = subprocess.run(argv, stdin=subprocess.DEVNULL, capture_output=True,
                           timeout=timeout, env=env, shell=False, check=False)
        return Read(p.returncode, p.stdout, p.stderr)
    except subprocess.TimeoutExpired as e:
        return Read(124, e.stdout or b'', e.stderr or b'')
    except OSError as e:
        return Read(-1, b'', str(e).encode('utf-8', 'replace'))


class LocalRead:
    """Single-threaded caller; caller must independently admit and own the guest.

    Pin expected transport ID and kernel boot ID from that admission, not here.
    A failed identity gate is sticky. Ordinary missing evidence is not: if the
    same guest is confirmed afterward, allow later forensic reads.
    """
    def __init__(self, adb, transport_id, boot_id, audit, run=process, clock=time.monotonic):
        p = Path(adb)
        if not p.is_absolute() or not p.is_file() or not os.access(p, os.X_OK):
            raise ValueError('absolute executable required')
        if type(transport_id) is not int or transport_id <= 0:
            raise ValueError('invalid admitted transport ID')
        if type(boot_id) is not str or not re.fullmatch(r'[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}', boot_id):
            raise ValueError('invalid admitted boot ID')
        self.base = (str(p.resolve()), '-H', '127.0.0.1', '-P', '5037')
        self.pin = self.base + ('-t', str(transport_id))
        self.transport_id, self.boot_id = transport_id, boot_id.encode('ascii')
        self.audit = Path(audit)
        self.audit.mkdir(exist_ok=False)
        self.run, self.clock = run, clock
        self.index = 0
        self.blocked = False

    def __call__(self, args, timeout):
        self.index += 1
        prefix = f'{self.index:03d}'
        trace = []
        result = Read(-1)
        reason = None
        if self.blocked:
            reason = 'prior identity or policy rejection'
        elif type(args) is not tuple or any(type(x) is not str for x in args) or args not in ALLOWED:
            reason = 'request not in fixed read allowlist'
        elif type(timeout) not in (int, float) or not 0 < timeout <= 20:
            reason = 'invalid total read budget'
        elif any(os.environ.get(k) for k in FORBIDDEN_ENV):
            reason = 'external ADB or acceleration override'
        else:
            env = dict(os.environ)
            deadline = self.clock() + timeout

            def call(label, argv):
                left = deadline - self.clock()
                try:
                    r = self.run(argv, left, env) if left > 0 else Read(124)
                    if not isinstance(r, Read):
                        raise TypeError('expected Read')
                except Exception as e:
                    r = Read(-1, b'', str(e).encode('utf-8', 'replace'))
                stem = prefix + '-' + label
                for suffix, data in (('.out', r.stdout), ('.err', r.stderr)):
                    (self.audit / (stem + suffix)).write_bytes(data)
                trace.append(dict(label=label, argv=list(argv), code=r.code,
                                  stdout_bytes=len(r.stdout), stderr_bytes=len(r.stderr)))
                return r

            def clean(r):
                return r.code == 0 and not r.stderr

            def identity(phase):
                d = call(phase + '-devices', self.base + ('devices', '-l'))
                if not clean(d):
                    return False
                lines = d.stdout.splitlines()
                rows = [x.split() for x in lines[1:] if x.strip()]
                token = ('transport_id:' + str(self.transport_id)).encode('ascii')
                if (not lines or lines[0] != b'List of devices attached' or len(rows) != 1
                        or rows[0][:2] != [b'emulator-5554', b'device']
                        or [x for x in rows[0] if x.startswith(b'transport_id:')] != [token]):
                    return False
                b = call(phase + '-boot', self.pin + BOOT)
                if not clean(b) or b.stdout.strip() != self.boot_id:
                    return False
                r = call(phase + '-ready', self.pin + READY)
                return clean(r) and r.stdout.strip() == b'1'

            if not identity('before'):
                reason = 'identity rejected before read'
            else:
                result = call('read', self.pin + args)
                if not identity('after'):
                    reason = 'identity rejected after read'
        if reason is not None:
            self.blocked = True
            result = Read(-1, result.stdout, result.stderr + b'\nCP297: ' + reason.encode('ascii'))
        (self.audit / (prefix + '.json')).write_text(json.dumps(dict(
            request=list(args) if type(args) is tuple and all(type(x) is str for x in args) else None,
            result_code=result.code, blocked=self.blocked, reason=reason, trace=trace),
            indent=2) + '\n', encoding='utf-8')
        # Separate audit manifest; raw partial bytes retained even on rejection.
        files = sorted(p for p in self.audit.iterdir() if p.name != 'SHA256SUMS.txt')
        (self.audit / 'SHA256SUMS.txt').write_text(''.join(
            sha256(p.read_bytes()).hexdigest() + '  ' + p.name + '\n' for p in files), encoding='utf-8')
        return result
