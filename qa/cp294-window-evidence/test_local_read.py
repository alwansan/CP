import hashlib
import os
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch

from collect import Collector, Read
from local_read import ALLOWED, BOOT, FORBIDDEN_ENV, READY, LocalRead, process

ID = '12345678-1234-1234-1234-123456789abc'
DEV = b'List of devices attached\nemulator-5554 device product:sdk transport_id:7\n\n'
CRASH = ('logcat', '-d', '-b', 'crash')


class Fake:
    def __init__(self):
        self.calls = []
        self.edits = {}

    def __call__(self, argv, timeout, env):
        self.calls.append((argv, timeout))
        self.assert_args(argv)
        n = len(self.calls)
        if n in self.edits:
            return self.edits[n]
        if argv[-2:] == ('devices', '-l'):
            return Read(0, DEV)
        if argv[-len(BOOT):] == BOOT:
            return Read(0, ID.encode() + b'\n')
        if argv[-len(READY):] == READY:
            return Read(0, b'1\n')
        return Read(0)

    @staticmethod
    def assert_args(argv):
        assert argv[1:5] == ('-H', '127.0.0.1', '-P', '5037')
        assert argv[5:] == ('devices', '-l') or argv[5:7] == ('-t', '7')


class Test(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.fake = Fake()
        self.env = patch.dict(os.environ, {k: '' for k in FORBIDDEN_ENV})
        self.env.start()
        self.addCleanup(self.env.stop)
        self.read = LocalRead(sys.executable, 7, ID, self.root/'audit', self.fake)

    def test_allowlist_and_identity_bracket(self):
        self.assertEqual(len(ALLOWED), 17)
        for req in ALLOWED:
            self.assertEqual(self.read(req, 20), Read(0))
        self.assertEqual(len(self.fake.calls), 17*7)

    def test_mutating_and_traversal_rejected(self):
        self.assertNotEqual(self.read(('shell', 'pm', 'clear', 'x'), 20).code, 0)
        self.assertNotEqual(self.read(CRASH, 20).code, 0)
        self.assertEqual(self.fake.calls, [])

    def test_path_traversal_rejected(self):
        self.assertNotEqual(self.read(('exec-out','run-as','com.alwansan.cinemana.composelab',
                                      'cat','files/../secret'),20).code,0)
        self.assertFalse(self.fake.calls)

    def test_malformed_tuple_refused(self):
        self.assertNotEqual(self.read(([],),20).code,0)
        self.assertFalse(self.fake.calls)
        self.assertTrue(self.read.blocked)

    def test_invalid_budget_refused(self):
        self.assertNotEqual(self.read(CRASH,21).code,0)
        self.assertFalse(self.fake.calls)

    def test_override_refused(self):
        with patch.dict(os.environ, {'ADB_SERVER_SOCKET':'tcp:remote:5037'}):
            self.assertNotEqual(self.read(CRASH,20).code,0)
        self.assertFalse(self.fake.calls)

    def test_second_device_refused(self):
        self.fake.edits[1] = Read(0, DEV + b'other device transport_id:8\n')
        self.assertNotEqual(self.read(CRASH,20).code,0)
        self.assertEqual(len(self.fake.calls),1)

    def test_transport_change_refused(self):
        self.fake.edits[1] = Read(0, DEV.replace(b':7', b':8'))
        self.assertNotEqual(self.read(CRASH,20).code,0)
        self.assertEqual(len(self.fake.calls),1)

    def test_duplicate_transport_field_refused(self):
        self.fake.edits[1] = Read(0, DEV.replace(b':7', b':7 transport_id:7'))
        self.assertNotEqual(self.read(CRASH,20).code,0)

    def test_boot_changed_before(self):
        self.fake.edits[2] = Read(0, b'other\n')
        self.assertNotEqual(self.read(CRASH,20).code,0)
        self.assertEqual(len(self.fake.calls),2)

    def test_boot_not_complete(self):
        self.fake.edits[3] = Read(0, b'\n')
        self.assertNotEqual(self.read(CRASH,20).code,0)
        self.assertEqual(len(self.fake.calls),3)

    def test_identity_changed_after_retains_bytes_and_latches(self):
        self.fake.edits[4] = Read(0,b'partial image')
        self.fake.edits[6] = Read(0,b'other\n')
        r = self.read(CRASH,20)
        self.assertNotEqual(r.code,0)
        self.assertEqual(r.stdout,b'partial image')
        self.assertEqual((self.root/'audit/001-read.out').read_bytes(),r.stdout)
        self.assertNotEqual(self.read(CRASH,20).code,0)
        self.assertEqual(len(self.fake.calls),6)

    def test_missing_file_keeps_partial_and_allows_forensics(self):
        self.fake.edits[4] = Read(1,b'partial',b'missing')
        self.assertEqual(self.read(CRASH,20),Read(1,b'partial',b'missing'))
        self.assertEqual(self.read(CRASH,20),Read(0))

    def test_timeout_budget_and_partial(self):
        tick = iter([0,1,2,3,4,21])
        self.read.clock = lambda: next(tick)
        self.fake.edits[4] = Read(124,b'part',b'err')
        r = self.read(CRASH,20)
        self.assertNotEqual(r.code,0)
        self.assertEqual(r.stdout,b'part')
        self.assertIn(b'err',r.stderr)
        self.assertEqual([t for _,t in self.fake.calls],[19,18,17,16])
        self.assertTrue(self.read.blocked)

    def test_actual_subprocess_partial_timeout_no_adb(self):
        r = process((sys.executable,'-c', 'import sys,time; print("out",flush=True); print("err",file=sys.stderr,flush=True); time.sleep(8)'),2.5,dict(os.environ))
        self.assertEqual(r,Read(124,b'out\n',b'err\n'))

    def test_audit_manifest_and_real_collector_contract(self):
        c = Collector(self.root/'collector', self.read)
        self.assertFalse(c.preflight())  # fake missing lastanr/events/window, not clean
        self.assertFalse(c.finish(9))
        self.assertEqual(len(self.fake.calls),21*7)
        audit = self.root/'audit'
        rows = (audit/'SHA256SUMS.txt').read_text().splitlines()
        self.assertEqual(len(rows),len(list(audit.iterdir()))-1)
        for line in rows:
            digest,name = line.split('  ',1)
            self.assertEqual(hashlib.sha256((audit/name).read_bytes()).hexdigest(),digest)
        self.assertIn('"visual_qualified": false',(self.root/'collector/collection.json').read_text())


if __name__ == '__main__':
    unittest.main()
