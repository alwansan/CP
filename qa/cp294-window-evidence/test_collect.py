"""Offline transport tests. No Android, subprocess or remote device."""
import json
from hashlib import sha256
from pathlib import Path
import struct
import tempfile
import unittest
import zlib

from collect import Collector, Read, RECEIPT, STAGES, TARGET


def chunk(kind, body):
    return struct.pack('>I', len(body)) + kind + body + struct.pack('>I', zlib.crc32(kind + body))


PNG = (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', 640, 1160, 8, 0, 0, 0, 0)) +
       chunk(b'IDAT', zlib.compress(bytes(641 * 1160))) + chunk(b'IEND', b''))
APP = f'CompactWindowSample(owner={TARGET}, type=1, layer=2, active=true, focused=true, left=0, top=0, right=640, bottom=1160)'
EVENT = b'11-30 17:24:03.123  100  200 I am_proc_start: [0,200,1000,lab]\n'


def window(stage):
    return f'stage={stage} target={TARGET}\nbefore windows=1\n{APP}\nafter windows=1\n{APP}\nproblems=[]\n'.encode()


class Fake:
    def __init__(self, overrides=None):
        self.calls = []
        self.overrides = overrides or {}

    def __call__(self, args, timeout):
        self.calls.append(args)
        assert timeout == 20
        key = args[-1]
        if args[:1] == ('exec-out',):
            assert args[:4] == ('exec-out', 'run-as', TARGET, 'cat')
            if key == 'files/cp289-receipt.txt':
                value = (RECEIPT + '\n').encode()
            else:
                stage = next(s for s in STAGES if key in ('files/cp289-' + s + '.png', 'files/cp289-' + s + '-windows.txt'))
                value = PNG if key.endswith('.png') else window(stage)
        elif args == ('logcat', '-d', '-b', 'crash'):
            value = b''
        elif args == ('shell', 'dumpsys', '-t', '8', 'activity', 'lastanr'):
            value = b'<no ANR has occurred since boot>\n'
        elif args == ('logcat', '-d', '-b', 'events', '-v', 'threadtime'):
            value, key = EVENT, 'events'
        elif args == ('shell', 'dumpsys', '-t', '8', 'window', 'windows'):
            value = b'WINDOW MANAGER WINDOWS (dumpsys window windows)\n  mCurrentFocus=Window{lab}\n'
        else:
            raise AssertionError(f'unexpected command {args}')
        response = self.overrides.get((key, self.calls.count(args)), self.overrides.get(key, Read(0, value)))
        if isinstance(response, Exception):
            raise response
        return response


class CollectorTests(unittest.TestCase):
    def run_case(self, overrides=None, upstream=0, pre=True):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d) / 'evidence'
            fake = Fake(overrides)
            c = Collector(root, fake)
            if pre:
                c.preflight()
            ok = c.finish(upstream)
            report = json.loads((root / 'collection.json').read_text())
            self.assertEqual(ok, report['evidence_complete'])
            self.assertFalse(report['visual_qualified'])
            self.assertEqual(len(fake.calls), 21 if pre else 17)
            files = {p.name: p.read_bytes() for p in root.iterdir()}
            manifest = files.pop('SHA256SUMS.txt').decode().splitlines()
            self.assertEqual(manifest, [sha256(files[n]).hexdigest() + '  ' + n for n in sorted(files)])
            return ok, report, files

    def test_complete(self):
        ok, report, _ = self.run_case()
        self.assertTrue(ok)
        self.assertTrue(all(r['ok'] for r in report['rows']))

    def test_upstream_failure_not_overwritten(self):
        self.assertFalse(self.run_case(upstream=7)[0])

    def test_missing_window_preserves_png_and_other_stages(self):
        s = STAGES[0]
        name = 'cp289-' + s + '-windows.txt'
        ok, _, files = self.run_case({'files/' + name: Read(1, b'partial', b'not found')})
        self.assertFalse(ok)
        self.assertEqual(files[name], b'partial')
        self.assertEqual(files[name + '.stderr'], b'not found')
        self.assertEqual(files['cp289-' + s + '.png'], PNG)
        self.assertEqual(files['cp289-' + STAGES[-1] + '-windows.txt'], window(STAGES[-1]))

    def test_missing_png_preserves_window(self):
        s = STAGES[0]
        ok, _, files = self.run_case({'files/cp289-' + s + '.png': Read(1)})
        self.assertFalse(ok)
        self.assertEqual(files['cp289-' + s + '-windows.txt'], window(s))

    def test_truncated_png(self):
        self.assertFalse(self.run_case({'files/cp289-' + STAGES[0] + '.png': Read(0, PNG[:-1])})[0])

    def test_corrupt_png_crc(self):
        data = bytearray(PNG)
        data[45] ^= 1
        self.assertFalse(self.run_case({'files/cp289-' + STAGES[0] + '.png': Read(0, bytes(data))})[0])

    def test_window_parse_negatives(self):
        s = STAGES[0]
        data = window(s)
        for bad in (data.replace(b'windows=1', b'windows=2', 1), data.replace(b'problems=[]', b'problems=[blocked]'),
                    data.replace(s.encode(), STAGES[1].encode(), 1), data[:-1], data.replace(b'focused=true', b'focused=false'),
                    data.replace(b'after windows=1', b'after windows=0'), b'\xff'):
            with self.subTest(bad=bad[:50]):
                self.assertFalse(self.run_case({'files/cp289-' + s + '-windows.txt': Read(0, bad)})[0])

    def test_foreign_overlay_even_false_clean_summary(self):
        s = STAGES[0]
        overlay = b'CompactWindowSample(owner=android, type=3, layer=8, active=false, focused=false, left=20, top=300, right=620, bottom=900)\n'
        data = window(s).replace(b'before windows=1\n', b'before windows=2\n' + overlay)
        self.assertFalse(self.run_case({'files/cp289-' + s + '-windows.txt': Read(0, data)})[0])

    def test_anr_pre_and_post(self):
        for occurrence in (1, 2):
            with self.subTest(occurrence=occurrence):
                self.assertFalse(self.run_case({('events', occurrence): Read(0, EVENT + EVENT.replace(b'am_proc_start', b'am_anr'))})[0])

    def test_empty_events_fail_closed(self):
        self.assertFalse(self.run_case({'events': Read(0, b'--------- beginning of events\n')})[0])

    def test_post_crash(self):
        self.assertFalse(self.run_case({('crash', 2): Read(0, b'Bluetooth SIGABRT')})[0])

    def test_lastanr_failure(self):
        self.assertFalse(self.run_case({('lastanr', 2): Read(0, b'ANR in system')})[0])

    def test_missing_dumpsys(self):
        self.assertFalse(self.run_case({'windows': Read(1, b'partial window dump')})[0])

    def test_missing_semantic_receipt(self):
        self.assertFalse(self.run_case({'files/cp289-receipt.txt': Read(0, b'')})[0])

    def test_transport_exception_continues(self):
        ok, _, files = self.run_case({'files/cp289-' + STAGES[0] + '.png': TimeoutError('synthetic timeout')})
        self.assertFalse(ok)
        self.assertIn(b'synthetic timeout', files['cp289-' + STAGES[0] + '.png.stderr'])
        self.assertIn('post-events.txt', files)

    def test_no_preflight(self):
        self.assertFalse(self.run_case(pre=False)[0])

    def test_fresh_destination_and_single_finalization(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d) / 'new'
            c = Collector(root, Fake())
            with self.assertRaises(FileExistsError):
                Collector(root, Fake())
            c.preflight()
            with self.assertRaises(RuntimeError):
                c.preflight()
            self.assertTrue(c.finish(0))
            with self.assertRaises(RuntimeError):
                c.finish(0)


if __name__ == '__main__':
    unittest.main(verbosity=2)
