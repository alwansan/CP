#!/usr/bin/env python3
"""Strict AndroidJUnitRunner start/end witness; permits multiline stream fields."""
import re
import sys
from pathlib import Path

EXPECTED = {
    "ownerEmissionsRenderWithoutLoader",
    "stoppedViewDoesNotRenderUntilResume",
    "destroyedViewUnsubscribesAndRecreates",
    "routeReplacementRejectsStaleAndMalformed",
}
CLASS = "com.alwansan.cp.syntheticdetailowner.DetailLifecycleTest"

def validate(s):
    assert len(re.findall(r'^OK \(4 tests\)[ \t\r]*$', s, re.M)) == 1
    assert len(re.findall(r'^INSTRUMENTATION_CODE: -1[ \t\r]*$', s, re.M)) == 1
    assert not re.search(r'FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed|shortMsg=', s)
    blocks = re.split(r'^INSTRUMENTATION_STATUS_CODE: (-?\d+)[ \t\r]*$', s, flags=re.M)
    assert len(blocks) == 17, 'eight status events required'
    started, ended = set(), set()
    pending = None
    for block, code in zip(blocks[0:-1:2], blocks[1::2]):
        def field(key):
            values = re.findall(r'^INSTRUMENTATION_STATUS: '+key+r'=([^\r\n]*)$', block, re.M)
            assert len(values) == 1, 'missing or duplicate '+key
            return values[0].rstrip('\r')
        name = field('test')
        assert name in EXPECTED and field('class') == CLASS
        assert field('numtests') == '4'
        assert field('id') == 'AndroidJUnitRunner'
        if code == '1':
            assert pending is None and name not in started
            assert field('current') == str(len(started)+1)
            started.add(name)
            pending = name
        else:
            assert code == '0' and pending == name and name not in ended
            assert field('current') == str(len(started))
            ended.add(name)
            pending = None
    assert pending is None and started == ended == EXPECTED
    assert not re.search(r'^INSTRUMENTATION_STATUS:', blocks[-1], re.M)

def selftest():
    def event(name, index, code):
        return (
            'INSTRUMENTATION_STATUS: class='+CLASS+'\n'
            'INSTRUMENTATION_STATUS: current='+str(index)+'\n'
            'INSTRUMENTATION_STATUS: id=AndroidJUnitRunner\n'
            'INSTRUMENTATION_STATUS: numtests=4\n'
            'INSTRUMENTATION_STATUS: stream=\n'
            + (CLASS+':\n' if index == 1 and code == 1 else '')
            + 'INSTRUMENTATION_STATUS: test='+name+'\n'
            'INSTRUMENTATION_STATUS_CODE: '+str(code)+'\n')
    good = ''.join(event(name, i, code) for i, name in enumerate(sorted(EXPECTED), 1) for code in (1,0))
    good += 'INSTRUMENTATION_RESULT: stream=\n\nTime: 10.0\n\nOK (4 tests)\n\nINSTRUMENTATION_CODE: -1\n'
    validate(good)
    bad = [
        good.replace('INSTRUMENTATION_STATUS_CODE: 0','INSTRUMENTATION_STATUS_CODE: -2',1),
        good.replace('INSTRUMENTATION_STATUS: numtests=4','INSTRUMENTATION_STATUS: numtests=3',1),
        good.replace('INSTRUMENTATION_STATUS: current=2','INSTRUMENTATION_STATUS: current=1',1),
        good.replace('INSTRUMENTATION_STATUS: test=','INSTRUMENTATION_STATUS: wrong=',1),
        good.replace('INSTRUMENTATION_STATUS_CODE: 1','INSTRUMENTATION_STATUS_CODE: 0',1),
        good.replace('INSTRUMENTATION_CODE: -1','INSTRUMENTATION_CODE: 0'),
        good.replace('OK (4 tests)','OK (3 tests)'),
        good.replace(CLASS,'different.Class',1),
    ]
    for b in bad:
        try:
            validate(b)
        except AssertionError:
            continue
        raise AssertionError('invalid stream accepted')
    print('CP_SYNTHETIC_INSTRUMENTATION_SELFTEST_PASS negative_cases=8')

if __name__ == '__main__':
    selftest()
    if len(sys.argv)==2:
        validate(Path(sys.argv[1]).read_text())
        print('CP_SYNTHETIC_DETAIL_LIFECYCLE_PASS tests=4')
    else:
        assert len(sys.argv)==1
