#!/usr/bin/env python3
"""Read-only hosted Linux KVM access gate; never creates a VM or starts ADB."""
import errno
import fcntl
import hashlib
import json
import os
import pathlib
import platform
import re
import stat
import subprocess
import sys
import time

DEVICE = pathlib.Path('/dev/kvm')
REMOTE = ('ADB_SERVER_SOCKET', 'ANDROID_ADB_SERVER_ADDRESS', 'ANDROID_ADB_SERVER_PORT',
          'ANDROID_SERIAL', 'ADB_VENDOR_KEYS', 'ANDROID_I_WANT_MY_TCG')


def need(ok, reason):
    if not ok:
        raise RuntimeError(reason)


def snapshot():
    s = DEVICE.lstat()
    try:
        acl = os.getxattr(DEVICE, 'system.posix_acl_access', follow_symlinks=False).hex()
    except OSError as exc:
        if exc.errno != errno.ENODATA:
            raise
        acl = None
    return dict(mode=oct(s.st_mode), uid=s.st_uid, gid=s.st_gid, inode=s.st_ino,
                device=s.st_dev, rdev=s.st_rdev, ctime_ns=s.st_ctime_ns, acl_hex=acl)


def accel_valid(rc, stdout, stderr):
    return (rc == 0 and not stderr.strip() and stdout.splitlines() ==
            ['accel:', '0', 'KVM (version 12) is installed and usable.', 'accel'])


def command(executable, option):
    p = subprocess.run([str(executable), option], text=True, capture_output=True, timeout=20)
    return dict(rc=p.returncode, stdout=p.stdout, stderr=p.stderr)


def report():
    r = dict(kind='host_access_only', guest_attempted=False, apk_attempted=False,
             cp_guest_qualified=False, started_utc=time.strftime('%Y-%m-%dT%H:%M:%SZ', time.gmtime()),
             uid=os.getuid(), euid=os.geteuid(), groups=os.getgroups(), machine=platform.machine(),
             kernel=platform.release(), environment={k: os.environ.get(k) for k in
             ('GITHUB_REPOSITORY','GITHUB_REF','GITHUB_SHA','GITHUB_RUN_ID','GITHUB_RUN_ATTEMPT',
              'RUNNER_ENVIRONMENT','RUNNER_OS','RUNNER_ARCH','ImageOS','ImageVersion')})
    before = None
    try:
        need(platform.system() == 'Linux' and r['machine'] == 'x86_64', 'not Linux x86_64')
        need(r['uid'] == r['euid'] and r['euid'] != 0, 'non-root identity required')
        e = r['environment']
        need(e['GITHUB_REPOSITORY'] == 'alwansan/CP' and e['GITHUB_REF'] == 'refs/heads/qa/android-emulator-lab'
             and e['GITHUB_RUN_ATTEMPT'] == '1' and e['RUNNER_ENVIRONMENT'] == 'github-hosted'
             and e['RUNNER_OS'] == 'Linux' and e['RUNNER_ARCH'] == 'X64'
             and e['ImageOS'] == 'ubuntu24' and bool(e['ImageVersion']), 'unexpected runner identity')
        need(not any(os.environ.get(k) for k in REMOTE), 'ADB or acceleration override present')
        names = []
        for proc in pathlib.Path('/proc').iterdir():
            if proc.name.isdigit():
                try:
                    names.append((proc / 'comm').read_text().strip())
                except FileNotFoundError:
                    pass
        r['conflicting_process_names'] = sorted(n for n in names if re.match(r'^(adb|emulator|qemu)(?:$|[-_])', n))
        need(not r['conflicting_process_names'], 'existing emulator/ADB process')
        before = r['kvm_before'] = snapshot()
        fd = os.open(DEVICE, os.O_RDWR | os.O_CLOEXEC | os.O_NOFOLLOW)
        try:
            s = os.fstat(fd)
            need(stat.S_ISCHR(s.st_mode) and (s.st_dev, s.st_ino, s.st_rdev) ==
                 (before['device'], before['inode'], before['rdev']), 'KVM device identity mismatch')
            r['kvm_api_version'] = fcntl.ioctl(fd, 0xAE00, 0)
            need(r['kvm_api_version'] == 12, 'unexpected KVM API version')
        finally:
            os.close(fd)
        root = os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT')
        need(bool(root), 'no preinstalled Android SDK')
        emulator = pathlib.Path(root) / 'emulator/emulator'
        need(emulator.is_file() and os.access(emulator, os.X_OK), 'no preinstalled emulator; no install attempted')
        r['emulator_sha256'] = hashlib.sha256(emulator.read_bytes()).hexdigest()
        r['emulator_version'] = command(emulator, '-version')
        need(r['emulator_version']['rc'] == 0, 'emulator version failed')
        r['accel_check'] = command(emulator, '-accel-check')
        need(accel_valid(**r['accel_check']), 'KVM acceleration not proven')
        r['status'] = 'HOST_ACCESS_ONLY_PASS'
    except (OSError, RuntimeError, subprocess.SubprocessError, ValueError) as exc:
        r.update(status='BLOCKED_BEFORE_GUEST', reason=f'{type(exc).__name__}: {exc}')
    finally:
        if before is not None:
            try:
                r['kvm_after'] = snapshot()
                r['metadata_unchanged'] = r['kvm_after'] == before
                need(r['metadata_unchanged'], 'KVM metadata changed')
            except (OSError, RuntimeError) as exc:
                r.update(status='BLOCKED_BEFORE_GUEST', cleanup_reason=str(exc))
        r['ended_utc'] = time.strftime('%Y-%m-%dT%H:%M:%SZ', time.gmtime())
    return r


if __name__ == '__main__':
    result = report()
    payload = json.dumps(result, sort_keys=True, indent=2) + '\n'
    print(payload, end='')
    print('HOST_REPORT_SHA256=' + hashlib.sha256(payload.encode()).hexdigest())
    sys.exit(0 if result['status'] == 'HOST_ACCESS_ONLY_PASS' else 1)
