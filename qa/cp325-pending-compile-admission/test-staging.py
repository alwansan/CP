#!/usr/bin/env python3
"""Exercise the exact staging script with disposable synthetic Git trees only."""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
D = 'patches/compose-lab/app/src/main/java/com/alwansan/cinemana/composelab'
A = 'patches/compose-lab/app/src/androidTest/java/com/alwansan/cinemana/composelab'
F = D + '/OwnerReadPanel.kt'


def git(root, *args):
    return subprocess.check_output(['git', '-C', str(root), *args], text=True, stderr=subprocess.PIPE).strip()


def put(root, name, content):
    p = root / name
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(content, encoding='utf-8')


def commit(root):
    git(root, 'add', '.')
    git(root, 'commit', '-qm', 'synthetic fixture')
    return git(root, 'rev-parse', 'HEAD')


def fixture(root):
    s, q, runner = (root / n for n in ('source', 'qa', 'runner'))
    for r in (s, q):
        r.mkdir()
        git(r, 'init', '-q')
        git(r, 'config', 'user.name', 'CP325 fixture')
        git(r, 'config', 'user.email', 'fixture@example.invalid')
    runner.mkdir()
    shutil.copyfile(HERE / 'stage-inputs.sh', runner / 'stage-inputs.sh')
    put(s, F, 'base panel\n')
    put(s, A + '/ExistingTest.kt', '// fixture\n')
    base = commit(s)
    panel = git(s, 'hash-object', F)
    patches = []
    for cp in range(304, 325):
        put(s, F, f'panel {cp}\n')
        name = f'qa/cp{cp}-fixture/OwnerReadPanel.patch'
        put(q, name, git(s, 'diff', '--', F) + '\n')
        patches.append(f'PATCH {git(q, "hash-object", name)} {git(s, "hash-object", F)} {name}')
        commit(s)
    git(s, 'checkout', '--detach', base)
    copies = []
    for kind, cp, filename in [('MAIN', 305, 'HelperA.kt'), ('MAIN', 306, 'HelperB.kt'), ('MAIN', 324, 'HelperC.kt'), ('TEST', 322, 'CaseA.kt'), ('TEST', 323, 'CaseB.kt'), ('TEST', 324, 'CaseC.kt')]:
        name = f'qa/cp{cp}-fixture/{filename}'
        put(q, name, f'// {filename}\n')
        copies.append(f'{kind} {git(q, "hash-object", name)} - {name}')
    qa = commit(q)
    git(q, 'checkout', '--detach', qa)
    manifest = [f'BASE {base} - -', f'QA {qa} - -', f'PANEL {panel} - -', *patches, *copies]
    return s, q, runner, manifest


def invoke(s, q, runner, manifest, consent=True):
    put(runner, 'inputs.txt', '\n'.join(manifest) + '\n')
    env = dict(os.environ)
    env.pop('CP325_DISPOSABLE_SOURCE', None)
    if consent:
        env['CP325_DISPOSABLE_SOURCE'] = '1'
    return subprocess.run(['bash', str(runner / 'stage-inputs.sh'), str(s), str(q)], env=env, text=True, capture_output=True)


def require_refused(r, s, expected):
    assert r.returncode != 0, r.stdout
    assert expected in r.stderr, r.stderr
    assert not git(s, 'status', '--porcelain=v1'), 'unexpected source mutation'


with tempfile.TemporaryDirectory(prefix='cp325-fixture-') as tmp:
    s, q, runner, manifest = fixture(Path(tmp))
    require_refused(invoke(s, q, runner, manifest, False), s, 'explicit CP325_DISPOSABLE_SOURCE')
    print('PASS explicit disposable admission')
    put(q, 'untracked.txt', 'dirty\n')
    require_refused(invoke(s, q, runner, manifest), s, 'dirty checkout')
    (q / 'untracked.txt').unlink()
    print('PASS dirty QA refusal')
    bad = manifest.copy(); bad[1] = 'QA ' + '0'*40 + ' - -'
    require_refused(invoke(s, q, runner, bad), s, 'pinned checkout mismatch')
    print('PASS wrong QA pin refusal')
    bad = manifest.copy(); fields = bad[3].split(); fields[1] = '0'*40; bad[3] = ' '.join(fields)
    require_refused(invoke(s, q, runner, bad), s, 'input hash')
    print('PASS wrong patch hash refusal before staging')
    bad = manifest.copy(); bad[4], bad[5] = bad[5], bad[4]
    require_refused(invoke(s, q, runner, bad), s, 'patch order')
    print('PASS reordered patch refusal before staging')
    r = invoke(s, q, runner, manifest)
    assert r.returncode == 0, r.stdout + r.stderr
    assert 'CP325_SOURCE_STAGING_PASS source_only=true compiled=false android_runtime=false' in r.stdout
    assert len([x for x in r.stdout.splitlines() if x.startswith('PATCH ')]) == 21
    assert len([x for x in r.stdout.splitlines() if x.startswith('COPY ')]) == 6
    assert (s / F).read_text() == 'panel 324\n'
    assert not git(q, 'status', '--porcelain=v1')
    print('PASS 21 actual git applies + 6 copies; exact cumulative hashes and final scope')
    assert not (s / 'patches/compose-lab/app/build').exists()
    assert not (s / 'signing/checkpoint145-debug.keystore').exists()
    print('PASS no build/signing outputs')
print('CP325_STAGING_FIXTURE_PASS checks=7 synthetic_only=true actual_CP_source_staging=false compiled=false android_runtime=false')
