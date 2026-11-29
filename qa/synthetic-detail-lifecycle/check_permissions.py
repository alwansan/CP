#!/usr/bin/env python3
"""Exact per-APK manifest permission sets; only the test APK can reorder tasks."""
import re
import sys
from pathlib import Path

PKG = 'com.alwansan.cp.syntheticdetailowner'
OWN = PKG + '.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'
EXPECTED = {
    'main': (PKG, {OWN}, {OWN}),
    'test': (PKG + '.test', set(), {'android.permission.REORDER_TASKS'}),
}


def validate(name, text):
    expected_pkg, expected_declared, expected_requested = EXPECTED[name]
    package, declared, requested = [], [], []
    for line in text.splitlines():
        if not line.strip():
            continue
        match = re.fullmatch(r'package: (\S+)', line)
        if match:
            package.append(match.group(1))
            continue
        match = re.fullmatch(r'permission: (\S+)', line)
        if match:
            declared.append(match.group(1))
            continue
        match = re.fullmatch(r"uses-permission: name='([^']+)'", line)
        if match:
            requested.append(match.group(1))
            continue
        raise AssertionError((name, 'unexpected manifest permission record', line))
    assert package == [expected_pkg], (name, 'package', package)
    assert len(declared) == len(expected_declared) and set(declared) == expected_declared, (name, 'declared', declared)
    assert len(requested) == len(expected_requested) and set(requested) == expected_requested, (name, 'requested', requested)


def selftest():
    main = f"package: {PKG}\npermission: {OWN}\nuses-permission: name='{OWN}'\n"
    test = f"package: {PKG}.test\nuses-permission: name='android.permission.REORDER_TASKS'\n"
    validate('main', main)
    validate('test', test)
    bad = [('main', main + test.splitlines()[1] + '\n'), ('test', test.replace('REORDER_TASKS', 'INTERNET')),
           ('main', main + "uses-permission: name='android.permission.READ_EXTERNAL_STORAGE'\n"),
           ('test', test + "uses-permission-sdk-23: name='android.permission.INTERNET'\n"),
           ('test', test.replace(PKG + '.test', 'com.cinemana.pro')),
           ('main', main.replace('permission: ' + OWN + '\n', '')),
           ('test', test + test.splitlines()[1] + '\n'), ('test', test.splitlines()[0] + '\n')]
    for name, value in bad:
        try:
            validate(name, value)
        except AssertionError:
            continue
        raise AssertionError('invalid permission evidence accepted: ' + name)
    print('CP_SYNTHETIC_PERMISSION_SELFTEST_PASS negative_cases=8')


if __name__ == '__main__':
    selftest()
    if len(sys.argv) == 2:
        root = Path(sys.argv[1])
        for name in EXPECTED:
            validate(name, (root / (name + '-permissions.txt')).read_text())
        print('CP_SYNTHETIC_PERMISSION_ISOLATION_PASS exact_main_and_test_sets=true')
    else:
        assert len(sys.argv) == 1
