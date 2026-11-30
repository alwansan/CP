#!/usr/bin/env python3
"""Offline evidence verifier; never launches Android or accesses the network."""
import hashlib
import json
import pathlib
import sys
import zipfile

EXPECTED = {
    15301572556: '522ad7f624d10628a09cd765e73f08f6fd1fc063bca2eb7b788360017cc5395d',
    15347189468: '5a5a04b41b229d11a7e4218692a0f9eeb8918ac4ed4cf14a011ce3f34a13b61a',
    15347653691: 'abf4694aa92c42a6455062425dcfd74dfd0f33dfed44d4b8f5235d476e8049b7',
}


def require(condition, detail):
    if not condition:
        raise ValueError(detail)


def audit(directory):
    result = {'kind': 'historical_reference_only', 'cp_guest_qualified': False, 'artifacts': {}}
    for ident, expected in EXPECTED.items():
        path = directory / f'github-actions-artifact-{ident}.zip'
        digest = hashlib.sha256(path.read_bytes()).hexdigest()
        require(digest == expected, f'{ident}: ZIP digest mismatch')
        with zipfile.ZipFile(path) as archive:
            require(archive.testzip() is None, f'{ident}: invalid ZIP member')
            if ident == 15301572556:
                def txt(name):
                    return archive.read(name).decode('utf-8')
                require(txt('kvm-check.txt').splitlines() == ['accel:', '0', 'KVM (version 12) is installed and usable.', 'accel'], 'RAFT KVM')
                require('Android reported sys.boot_completed=1' in txt('runner.log'), 'RAFT boot')
                require(txt('gles-result.txt').splitlines() == ['gles=passed', 'abi=x86_64'], 'RAFT GLES')
                require(txt('result.txt').splitlines() == ['phase=passed', 'exit=0'], 'RAFT outcome')
                facts = {'boot': True, 'kvm': True, 'synthetic_gles': True, 'abi': 'x86_64', 'permission_unchanged_proven': False}
            else:
                a = json.loads(archive.read('aggregate.json'))
                if ident == 15347189468:
                    require(a['evidenceKind'] == 'clean_stock_avds_only' and a['hostKvmApiVersion'] == 12 and a['emulatorAccelerationUsable'] is True, 'BLACK stock KVM')
                    require(a['twoDistinctOnlineSerials'] is True and len(a['roles']) == 2, 'BLACK serials')
                    for role in a['roles'].values():
                        require(role['abi']['kernelMachine'] == 'x86_64' and role['abi']['nativeArmVerified'] is False, 'BLACK ABI')
                        require(role['foregroundDiagnostic']['settingsConfirmed'] is True and role['foregroundDiagnostic']['afterCapture']['settingsConfirmed'] is True, 'BLACK foreground')
                    require(a['nativeArmExecutionVerified'] is False and a['bothArm64CpuViaTranslationVerified'] is True, 'BLACK translation scope')
                    require(a['gameApkBuilt'] is False and a['gameApkInstalled'] is False, 'BLACK no game APK')
                    facts = {'stock_x86_64': True, 'boot_seconds': [a['roles'][r]['bootWaitSeconds'] for r in ('host', 'guest')], 'native_arm': False, 'permission_unchanged_proven': False}
                else:
                    require(a['hostMachine'] == 'aarch64' and a['nativeLinuxArmCpu']['verified'] is True, 'BLACK host ARM')
                    require(a['kvm']['outcome'] == 'missing_kvm_device' and a['emulator']['accelerationUsable'] is False, 'BLACK ARM KVM')
                    require(a['androidGuest']['attempted'] is False and a['androidGuest']['nativeArmAndroidBootVerified'] is False, 'BLACK ARM guest scope')
                    facts = {'native_linux_arm_cpu': True, 'kvm': False, 'android_guest_attempted': False}
            result['artifacts'][str(ident)] = {'sha256': digest, 'facts': facts}
    return result


if __name__ == '__main__':
    if len(sys.argv) != 2:
        sys.exit('usage: python3 verify_reference.py DIRECTORY_WITH_ORIGINAL_ZIPS')
    try:
        print(json.dumps(audit(pathlib.Path(sys.argv[1])), indent=2, sort_keys=True))
    except (OSError, ValueError, KeyError, zipfile.BadZipFile) as error:
        sys.exit(f'FAIL: {error}')
