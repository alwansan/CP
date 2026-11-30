#!/usr/bin/env python3
"""Reuse pinned read-only launcher readiness before fixture isolation."""
import json, os, sys
from pathlib import Path


def verify(root, boot, require_start=True):
    folder = root / 'cold-readiness'
    status = json.loads((folder / 'status.json').read_text())
    samples = [json.loads(p.read_text()) for p in sorted(folder.glob('sample-*.json'))]
    assert status['status'] == 'pass' and status['samples'] == len(samples)
    assert 3 <= len(samples) <= boot.MAX
    prev = 0
    for i, sample in enumerate(samples, 1):
        state, reason = boot.classify(sample)
        assert sample['index'] == i and prev < sample['start_ns'] < sample['end_ns']
        assert state != 'blocked' and (state, reason) == (sample['state'], sample['reason'])
        prev = sample['end_ns']
    assert [s['state'] for s in samples[-3:]] == ['ready'] * 3
    assert prev - samples[0]['start_ns'] <= boot.BUDGET * 1_000_000_000
    if require_start:
        start = int((root / 'isolation-start.ns').read_text())
        assert 0 < start - prev <= 5_000_000_000
    print('CP_APPEARANCE_COLD_READINESS_WITNESS_PASS', flush=True)


def main():
    mode = sys.argv[1]
    root = Path(sys.argv[2]).resolve() if len(sys.argv) == 3 else None
    os.chdir(Path(__file__).resolve().parents[2])
    sys.path.insert(0, str(Path('qa/home-compose-search-query-settled').resolve()))
    import boot
    if mode == 'selftest':
        boot.pre.selftest()
        boot.selftest()
    elif mode == 'observe':
        assert root is not None
        boot.ROOT = root / 'cold-readiness'
        boot.observe()
        verify(root, boot, require_start=False)
    elif mode == 'verify':
        assert root is not None
        verify(root, boot)
    else:
        raise ValueError(mode)


if __name__ == '__main__':
    main()
