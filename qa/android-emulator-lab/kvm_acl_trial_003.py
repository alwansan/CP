#!/usr/bin/env python3
"""One authorised named-user KVM ACL experiment; no Android guest without a pinned SDK."""
import errno
import fcntl
import hashlib
import json
import os
import pathlib
import platform
import re
import signal
import stat
import subprocess
import sys
import time
from host_gate import snapshot, need, REMOTE, accel_valid

DEV = '/dev/kvm'
BASE = ['user::rw-', 'group::rw-', 'other::---']
KEYS = ('mode', 'uid', 'gid', 'inode', 'device', 'rdev')
ENV = ('GITHUB_REPOSITORY', 'GITHUB_REF', 'GITHUB_SHA', 'GITHUB_RUN_ID',
       'GITHUB_RUN_ATTEMPT', 'GITHUB_JOB', 'RUNNER_ENVIRONMENT', 'RUNNER_OS',
       'RUNNER_ARCH', 'ImageOS', 'ImageVersion')
def now():
    return time.strftime('%Y-%m-%dT%H:%M:%SZ', time.gmtime())

def stable(a, b):
    return all(a[k] == b[k] for k in KEYS)

def lines(s):
    return [x.strip() for x in s.splitlines() if x.strip()]

def deny():
    try:
        fd = os.open(DEV, os.O_RDWR | os.O_CLOEXEC | os.O_NOFOLLOW)
    except PermissionError as e:
        need(e.errno == errno.EACCES, 'unexpected denial type')
        return e.errno
    os.close(fd)
    raise RuntimeError('non-root device access was not denied')

def interrupted(signum, frame):
    raise RuntimeError('interrupted by signal %d' % signum)

def sha(path):
    with path.open('rb') as f:
        return hashlib.file_digest(f, 'sha256').hexdigest()

def experiment():
    uid = os.getuid()
    r = dict(kind='single_user_acl_kvm_003', started_utc=now(),
             environment={k: os.environ.get(k) for k in ENV},
             uid=uid, euid=os.geteuid(), gid=os.getgid(), groups=os.getgroups(),
             kernel=platform.release(), machine=platform.machine(),
             status='BLOCKED_BEFORE_GUEST', commands=[], grant_attempted=False,
             empty_vm_created=False, guest_attempted=False, apk_attempted=False,
             adb_started=False, cp_guest_qualified=False,
             guest_blocker='No immutable official SDK/image manifest or licensed pinned system image established; no SDK download/install.')
    before = None
    restore = False
    passed = False
    def cmd(args, stdin=None, check=True, timeout=12):
        p = subprocess.run(args, input=stdin, text=True, capture_output=True, timeout=timeout)
        v = dict(argv=args, rc=p.returncode, stdout=p.stdout, stderr=p.stderr, utc=now())
        r['commands'].append(v)
        if check:
            need(p.returncode == 0, 'command failed: ' + args[0])
        return v
    def acl():
        return cmd(['/usr/bin/getfacl', '-cpn', DEV])['stdout']
    def identity():
        return snapshot()
    try:
        e = r['environment']
        need(platform.system() == 'Linux' and r['machine'] == 'x86_64', 'unexpected architecture')
        need(uid == os.geteuid() and uid > 0, 'non-root required')
        need(e['GITHUB_REPOSITORY'] == 'alwansan/CP' and e['GITHUB_REF'] == 'refs/heads/qa/android-emulator-lab'
             and e['GITHUB_RUN_ATTEMPT'] == '1' and e['RUNNER_ENVIRONMENT'] == 'github-hosted'
             and e['RUNNER_OS'] == 'Linux' and e['RUNNER_ARCH'] == 'X64'
             and e['ImageOS'] == 'ubuntu24' and e['ImageVersion'] == '20261122.23.1', 'unexpected runner/image')
        r['os_release'] = pathlib.Path('/etc/os-release').read_text()
        need('VERSION_ID="24.04"' in r['os_release'], 'unexpected OS release')
        need(not any(os.environ.get(k) for k in REMOTE), 'remote ADB or TCG override')
        need(not any(os.environ.get(k) for k in ('ADB_SERVER_PORT','ADB_SERVER_HOST')), 'ADB override')
        names = []
        for p in pathlib.Path('/proc').iterdir():
            if p.name.isdigit():
                try:
                    n = (p / 'comm').read_text().strip()
                    if re.match(r'^(adb|emulator|qemu)(?:$|[-_])', n):
                        names.append(n)
                except FileNotFoundError:
                    pass
        r['conflicting_process_names'] = names
        need(not names, 'existing emulator/adb/qemu')
        r['acl_package'] = cmd(['/usr/bin/dpkg-query','-W','-f=${Version}','acl'])['stdout']
        need(r['acl_package'] == '2.3.2-1build1.1', 'unverified acl package')
        before = r['kvm_before'] = identity()
        need(stat.S_ISCHR(int(before['mode'], 8)) and stat.S_IMODE(int(before['mode'], 8)) == 0o660,
             'unexpected device type or permissions')
        need(before['uid'] == 0 and before['gid'] not in set(r['groups'] + [r['gid']])
             and before['acl_hex'] is None, 'unexpected device owner/group/ACL')
        original = r['acl_before'] = acl()
        need(lines(original) == BASE, 'non-minimal ACL; no mutation')
        r['denied_before_errno'] = deny()
        sdk = pathlib.Path('/usr/local/lib/android/sdk')
        r['sdk_inventory'] = {}
        for rel in ('emulator/emulator','emulator/package.xml','emulator/source.properties',
                    'platform-tools/adb','platform-tools/package.xml','platform-tools/source.properties',
                    'system-images/android-35/google_apis/x86_64/package.xml',
                    'system-images/android-35/google_apis/x86_64/source.properties'):
            p = sdk / rel
            r['sdk_inventory'][rel] = dict(present=p.is_file())
            if p.is_file():
                r['sdk_inventory'][rel]['sha256'] = sha(p)
                if p.name == 'source.properties':
                    r['sdk_inventory'][rel]['content'] = p.read_text()
        # Check named-user grant without expanding the pre-existing group mask or others.
        spec = 'u:%d:rw,m::rw' % uid
        cmd(['/usr/bin/setfacl', '--test', '-n', '-m', spec, DEV])
        need(identity() == before and lines(acl()) == BASE, 'device changed during preflight')
        restore = True
        r['grant_attempted'] = True
        cmd(['/usr/bin/sudo','-n','--','/usr/bin/setfacl','-n','-m',spec,DEV])
        granted = r['kvm_granted'] = identity()
        r['acl_granted'] = acl()
        expected = ['user::rw-', 'user:%d:rw-' % uid, 'group::rw-', 'mask::rw-', 'other::---']
        need(stable(before, granted) and granted['acl_hex'] is not None
             and lines(r['acl_granted']) == expected, 'grant was not strictly individual')
        need(os.getuid() == os.geteuid() == uid and uid != 0, 'identity changed')
        fd = os.open(DEV, os.O_RDWR | os.O_CLOEXEC | os.O_NOFOLLOW)
        try:
            st = os.fstat(fd)
            need((st.st_dev, st.st_ino, st.st_rdev) ==
                 (before['device'], before['inode'], before['rdev']), 'device replaced')
            r['kvm_api_version'] = fcntl.ioctl(fd, 0xAE00, 0)
            need(r['kvm_api_version'] == 12, 'unexpected KVM API')
            # Documented KVM_CREATE_VM: no vCPU, no memory, no guest execution.
            vmfd = fcntl.ioctl(fd, 0xAE01, 0)
            try:
                need(vmfd >= 0, 'invalid VM fd')
                r['empty_vm_created'] = True
            finally:
                os.close(vmfd)
                r['empty_vm_fd_closed'] = True
        finally:
            os.close(fd)
            r['kvm_fd_closed'] = True
        emulator = sdk / 'emulator/emulator'
        if emulator.is_file() and os.access(emulator, os.X_OK):
            version = cmd([str(emulator), '-version'])
            r['emulator_version'] = version
            a = cmd([str(emulator), '-accel-check'], check=False)
            r['accel_check'] = a
            need(accel_valid(a['rc'], a['stdout'], a['stderr']), 'Android acceleration check failed')
        else:
            r['accel_check'] = 'NOT_RUN_NO_PREINSTALLED_EMULATOR'
        passed = True
    except Exception as exc:
        r['reason'] = '%s: %s' % (type(exc).__name__, exc)
    finally:
        if restore:
            try:
                current = identity()
                need(stable(before, current), 'device identity changed; refuse to change replacement')
                # Restore exact base ACL, including removal of named entry and mask.
                cmd(['/usr/bin/sudo','-n','--','/usr/bin/setfacl','--set-file=-',DEV],
                    stdin='\n'.join(BASE) + '\n')
                after = r['kvm_after'] = identity()
                r['acl_after'] = acl()
                r['denied_after_errno'] = deny()
                need(stable(before, after) and before['acl_hex'] == after['acl_hex']
                     and lines(r['acl_after']) == BASE, 'original permissions not restored')
                r['cleanup_verified'] = True
            except Exception as exc:
                r['cleanup_verified'] = False
                r['cleanup_reason'] = '%s: %s' % (type(exc).__name__, exc)
        elif before is not None:
            try:
                r['kvm_after'] = identity()
                r['unchanged_without_grant'] = r['kvm_after'] == before
            except Exception as exc:
                r['cleanup_reason'] = str(exc)
        if passed and r.get('cleanup_verified'):
            r['status'] = 'KVM_ACL_HOST_PASS_ANDROID_BLOCKED'
        elif restore and not r.get('cleanup_verified'):
            r['status'] = 'ACL_CLEANUP_UNVERIFIED'
        r['ended_utc'] = now()
    return r

if __name__ == '__main__':
    signal.signal(signal.SIGTERM, interrupted)
    signal.signal(signal.SIGINT, interrupted)
    r = experiment()
    payload = json.dumps(r, sort_keys=True, indent=2) + '\n'
    print(payload, end='')
    print('ACL_REPORT_SHA256=' + hashlib.sha256(payload.encode()).hexdigest())
    sys.exit(0 if r['status'] == 'KVM_ACL_HOST_PASS_ANDROID_BLOCKED' else 1)
