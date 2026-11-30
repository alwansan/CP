"""CP294 isolated evidence collector core. No live ADB adapter or entry point."""
from dataclasses import dataclass
from hashlib import sha256
from pathlib import Path
import json
import re
import struct
import zlib

TARGET = 'com.alwansan.cinemana.composelab'
STAGES = ('01-header-and-wrap', '02-later-row', '03-cancel-dialog',
          '04-cancel-return', '05-confirm-dialog', '06-confirm-return')
RECEIPT = 'CP_289_COMPACT_DOWNLOAD_ROUTE_PASS synthetic=true real_dialog=true rtl=true actual_viewport=true cancel=1 confirm=1'
SAMPLE = re.compile(r'CompactWindowSample\(owner=([A-Za-z0-9_.]+), type=(-?\d+), layer=(-?\d+), active=(true|false), focused=(true|false), left=(-?\d+), top=(-?\d+), right=(-?\d+), bottom=(-?\d+)\)')


@dataclass(frozen=True)
class Read:
    code: int
    stdout: bytes = b''
    stderr: bytes = b''


def png_ok(data):
    """Check complete PNG framing/CRC and exact fixture dimensions, not pixels."""
    if not data.startswith(b'\x89PNG\r\n\x1a\n'):
        return False
    pos, first, idat = 8, True, False
    while pos + 12 <= len(data):
        size = struct.unpack_from('>I', data, pos)[0]
        end = pos + 12 + size
        if end > len(data):
            return False
        kind, body = data[pos+4:pos+8], data[pos+8:end-4]
        if zlib.crc32(kind + body) != struct.unpack_from('>I', data, end-4)[0]:
            return False
        if first:
            if kind != b'IHDR' or size != 13 or struct.unpack_from('>II', body) != (640, 1160):
                return False
            first = False
        elif kind == b'IHDR':
            return False
        if kind == b'IDAT' and size:
            idat = True
        if kind == b'IEND':
            return idat and size == 0 and end == len(data)
        pos = end
    return False


def windows_ok(data, stage):
    """Verify receipt framing, counts and conservative recorded-window conditions."""
    lines = data.decode('utf-8', errors='strict').splitlines()
    if not data.endswith(b'\n') or not lines or lines[0] != f'stage={stage} target={TARGET}':
        return False
    i = 1
    for phase in ('before', 'after'):
        if i >= len(lines):
            return False
        n = re.fullmatch(phase + r' windows=([1-9]\d*)', lines[i])
        if not n:
            return False
        count = int(n[1])
        i += 1
        if count > len(lines) - i:
            return False
        samples = []
        for line in lines[i:i+count]:
            m = SAMPLE.fullmatch(line)
            if not m:
                return False
            owner, typ, layer, active, focus, l, t, r, b = m.groups()
            samples.append((owner, int(typ), int(layer), active == 'true', focus == 'true',
                            int(l), int(t), int(r), int(b)))
        i += count
        focused = [x for x in samples if x[4]]
        active = [x for x in samples if x[3]]
        if len(focused) != 1 or active != focused:
            return False
        owner, typ, layer, _, _, l, t, r, b = focused[0]
        if owner != TARGET or typ != 1 or r <= l or b <= t:
            return False
        dx, dy = (r-l)//10, (b-t)//10
        if any(o != TARGET and z >= layer and rr > ll and bb > tt and
               ll < r-dx and rr > l+dx and tt < b-dy and bb > t+dy
               for o, _, z, _, _, ll, tt, rr, bb in samples):
            return False
    return lines[i:] == ['problems=[]']


def events_ok(data):
    text = data.decode('utf-8', errors='strict')
    # Require observed event rows, not an empty/failed logcat treated as clean.
    return bool(re.search(r'^\d\d-\d\d \d\d:\d\d:\d\d\.\d+\s+\d+\s+\d+\s+[VDIWEFAS]\s+[^:]+:', text, re.M)) and not re.search(r'\bam_anr\b', text, re.I)


class Collector:
    """Caller supplies read-only transport for an independently admitted guest.

    read(argv_tuple, timeout_seconds) -> Read, retaining partial stdout/stderr
    on timeout. No subprocess/ADB, install, boot, cleanup or mutation here.
    preflight before install; finish before uninstall even after route failure.
    A True result is evidence completeness only, not visual or runtime approval.
    """
    def __init__(self, root, read):
        self.root = Path(root)
        self.root.mkdir(exist_ok=False)
        self.read = read
        self.rows = []
        self.pre = None
        self.done = False

    def take(self, name, args, valid):
        try:
            result = self.read(tuple(args), 20)
            if not isinstance(result, Read):
                raise TypeError('expected Read')
        except Exception as exc:
            result = Read(-1, b'', str(exc).encode('utf-8', errors='replace'))
        # Keep failed/partial outputs under their actual names, with status and stderr.
        (self.root / name).write_bytes(result.stdout)
        (self.root / (name + '.stderr')).write_bytes(result.stderr)
        error = None
        try:
            ok = result.code == 0 and not result.stderr and bool(valid(result.stdout))
        except Exception as exc:
            ok, error = False, type(exc).__name__
        self.rows.append(dict(file=name, argv=list(args), code=result.code,
                              bytes=len(result.stdout), ok=ok, parse_error=error))
        return ok

    def system(self, phase):
        checks = [
            ('crash.txt', ('logcat', '-d', '-b', 'crash'), lambda b: b == b''),
            ('lastanr.txt', ('shell', 'dumpsys', '-t', '8', 'activity', 'lastanr'),
             lambda b: b'<no ANR has occurred since boot>' in b),
            ('events.txt', ('logcat', '-d', '-b', 'events', '-v', 'threadtime'), events_ok),
            ('windows.txt', ('shell', 'dumpsys', '-t', '8', 'window', 'windows'),
             lambda b: b'WINDOW MANAGER WINDOWS' in b and b'mCurrentFocus=' in b),
        ]
        return all([self.take(phase + '-' + name, args, valid) for name, args, valid in checks])

    def preflight(self):
        if self.pre is not None or self.done:
            raise RuntimeError('preflight already recorded or finished')
        self.pre = self.system('pre')
        return self.pre

    def finish(self, upstream_exit):
        if self.done:
            raise RuntimeError('already finalized')
        self.done = True
        checks = []
        for stage in STAGES:
            for suffix, valid in (('.png', png_ok), ('-windows.txt', lambda b, s=stage: windows_ok(b, s))):
                name = 'cp289-' + stage + suffix
                checks.append(self.take(name, ('exec-out', 'run-as', TARGET, 'cat', 'files/' + name), valid))
        checks.append(self.take('cp289-receipt.txt', ('exec-out', 'run-as', TARGET, 'cat', 'files/cp289-receipt.txt'),
                                lambda b: RECEIPT in b.decode('utf-8', errors='strict').splitlines()))
        post = self.system('post')
        ok = upstream_exit == 0 and self.pre is True and all(checks) and post
        report = dict(upstream_exit=upstream_exit, pre=self.pre, post=post, evidence_complete=ok,
                      visual_qualified=False, rows=self.rows)
        (self.root / 'collection.json').write_text(json.dumps(report, indent=2) + '\n', encoding='utf-8')
        entries = sorted(self.root.iterdir())
        (self.root / 'SHA256SUMS.txt').write_text(''.join(sha256(p.read_bytes()).hexdigest() + '  ' + p.name + '\n' for p in entries), encoding='utf-8')
        return ok
