#!/usr/bin/env python3
"""Fail closed on Android Emulator's Intel macOS accel-check record."""
import re
import sys
from pathlib import Path


def valid(text):
    lines = text.splitlines()
    return (len(lines) == 4 and lines[0] == 'accel:' and lines[1] == '0'
            and re.fullmatch(r'Hypervisor\.Framework OS X Version [0-9]+(?:\.[0-9]+){1,2}(?: is installed and usable\.?)?', lines[2]) is not None
            and lines[3] == 'accel')


if __name__ == '__main__':
    if len(sys.argv) != 2 or not valid(Path(sys.argv[1]).read_text(encoding='utf-8')):
        raise SystemExit('CP_287_HVF_ACCEL_RECORD_REJECTED')
    print('CP_287_HVF_ACCEL_RECORD_PASS status=0 backend=Hypervisor.Framework')
