"""Fail-closed fixture offline witness; no setting changes here."""
import re
from pathlib import Path


def network_empty(s):
    lines = s.splitlines()
    defaults = [line for line in lines if line.startswith('Active default network:')]
    starts = [i for i, line in enumerate(lines) if line == 'Current Networks:']
    if defaults != ['Active default network: none'] or len(starts) != 1:
        return False
    # The first nonblank line after an empty section must be a known next
    # top-level section, not a network entry or a missing/truncated dump.
    following = next((line for line in lines[starts[0]+1:] if line.strip()), None)
    return following in ('Status for known UIDs:', 'Network Requests:')


def classify(connectivity, settings, wifi):
    # AOSP Android 15 WifiSettingsStore: 0=disabled, 3=disabled by APM.
    # Both must be corroborated by live wifi status and no active network.
    return (settings.split() in (['1', '0'], ['1', '3'])
            and re.findall(r'(?mi)^Wifi is (enabled|disabled)[ \t]*$', wifi) == ['disabled']
            and network_empty(connectivity))


def require(connectivity, settings, wifi):
    assert classify(*(Path(p).read_text() for p in (connectivity, settings, wifi))), connectivity


def selftest():
    sample = 'Active default network: none\n\nCurrent Networks:\n\nStatus for known UIDs:\n  UID=1000\n'
    wifi = 'Wifi is disabled\nWifi scanning is only available when wifi is enabled\n'
    assert classify(sample, '1\n0\n', wifi)
    assert classify(sample, '1\n3\n', wifi)
    bad = [
        (sample, '0\n3\n', wifi),
        (sample, '1\n1\n', wifi),
        (sample, '1\n2\n', wifi),
        (sample, '1\n3\n', 'Wifi is enabled\n'),
        (sample, '1\n3\n', ''),
        (sample, '1\n3\n', wifi + 'Wifi is enabled\n'),
        (sample.replace('network: none', 'network: 100'), '1\n3\n', wifi),
        (sample.replace('Current Networks:\n\n', 'Current Networks:\n  NetworkAgentInfo{network{100}}\n'), '1\n3\n', wifi),
        (sample.replace('Current Networks:', 'Unknown section:'), '1\n3\n', wifi),
        (sample.split('Status for known UIDs:')[0], '1\n3\n', wifi),
        (sample + 'Active default network: 100\n', '1\n3\n', wifi),
        (sample + 'Current Networks:\n', '1\n3\n', wifi),
    ]
    assert all(not classify(*case) for case in bad)
    print('CP_APPEARANCE_OFFLINE_SELFTEST_PASS positive=2 negative=12')
