#!/usr/bin/env python3
"""Offline admission of the exact disposable build from run 46356379596."""
import argparse
import hashlib
import io
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

PKG = 'com.alwansan.cp.syntheticplayerdisplay'
QA = 'db1bd54c89648deb3996cfb9af094b2d660d79c9'
ZIP_SHA = '089277cb4a366990a33d87f4ff7d4917c744904a28b7c32c5c99be748b9f9b15'
APK_SHA = 'fd2ee02a045eb48661aa5aae2fe39d5ba9caf39b1b5b3a15328e7c36433046d2'
CERT = '3230d5f00ed1a0f6d73ecb432d45e54d639fca1919a75b91c073400871fdb74f'
ENTRIES = {'SHA256SUMS.txt', 'debug-signature.txt', 'fixture.apk', 'isolation.txt',
           'manifest.xml', 'model-lock.txt', 'permissions.txt', 'qa-commit.txt'}
NS = '{http://schemas.android.com/apk/res/android}'


def require(ok, reason):
    if not ok:
        raise ValueError(reason)


def sha(data):
    return hashlib.sha256(data).hexdigest()


def receipt_manifest(data):
    root = ET.fromstring(data)
    require(root.tag == 'manifest' and root.get('package') == PKG, 'manifest package')
    require(not any('permission' in n.tag or n.tag == 'intent-filter' for n in root.iter()), 'permission or filter')
    require(len(root.findall('application')) == 1, 'application count')
    app = root.find('application')
    require(app.get(NS+'testOnly') == 'true' and app.get(NS+'debuggable') == 'true' and app.get(NS+'allowBackup') == 'false', 'fixture flags')
    require(len(app) == 2 and all(x.tag == 'activity' for x in app), 'components')
    require({x.get(NS+'name') for x in app} == {PKG+'.HostActivity', PKG+'.CoverActivity'}, 'activities')
    require(all(x.get(NS+'exported') == 'false' for x in app), 'exported activity')
    inst = root.findall('instrumentation')
    require(len(inst) == 1 and inst[0].get(NS+'targetPackage') == PKG and inst[0].get(NS+'name') == '.DisplayInstrumentation', 'instrumentation identity')
    sdk = root.findall('uses-sdk')
    require(len(sdk) == 1 and sdk[0].get(NS+'minSdkVersion') == '24' and sdk[0].get(NS+'targetSdkVersion') == '32' and root.get(NS+'compileSdkVersion') == '35', 'SDK identity')


def check_receipts(files):
    require(set(files) == ENTRIES, 'receipt set')
    apk = files['fixture.apk']
    require(len(apk) == 845433 and sha(apk) == APK_SHA, 'APK byte identity')
    with zipfile.ZipFile(io.BytesIO(apk)) as z:
        require(z.testzip() is None, 'APK CRC')
    def txt(name):
        return files[name].decode('utf-8').strip()
    require(txt('SHA256SUMS.txt') == APK_SHA+'  fixture.apk', 'APK checksum receipt')
    require(txt('qa-commit.txt') == QA, 'QA commit')
    require(txt('model-lock.txt') == '../synthetic-player-projection/PlayerProjection.kt: OK', 'model lock receipt')
    require(txt('isolation.txt') == 'CP_PLAYER_ANDROID_MANIFEST_PASS test_only=true exported_components=0 permissions=0', 'isolation receipt')
    require(txt('permissions.txt') == 'package: '+PKG, 'permissions receipt')
    receipt_manifest(files['manifest.xml'])
    lines = txt('debug-signature.txt').splitlines()
    require(lines[0] == 'Verifies' and 'Number of signers: 1' in lines, 'signature receipt status')
    require('Verified using v2 scheme (APK Signature Scheme v2): true' in lines, 'v2 receipt')
    require([x for x in lines if 'certificate SHA-256 digest:' in x] == ['Signer #1 certificate SHA-256 digest: '+CERT], 'certificate receipt')
    require('Signer #1 certificate DN: C=US, O=Android, CN=Android Debug' in lines, 'debug certificate receipt')


def admit(path):
    require(path.stat().st_size == 840156, 'archive size')
    raw = path.read_bytes()
    require(sha(raw) == ZIP_SHA, 'archive SHA256')
    with zipfile.ZipFile(io.BytesIO(raw)) as z:
        require(len(z.namelist()) == len(ENTRIES) and set(z.namelist()) == ENTRIES, 'archive entries')
        require(z.testzip() is None, 'archive CRC')
        files = {n: z.read(n) for n in ENTRIES}
    check_receipts(files)
    return files


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('archive', type=Path)
    p.add_argument('--extract-new', type=Path)
    args = p.parse_args()
    files = admit(args.archive)
    if args.extract_new is not None:
        args.extract_new.mkdir(parents=False, exist_ok=False)
        for name, data in files.items():
            with (args.extract_new/name).open('xb') as out:
                out.write(data)
    print('CP_PLAYER_ANDROID_HANDOFF_ARCHIVE_PASS exact_zip_apk_receipts=true runtime=false sdk_reverify_required=true')


if __name__ == '__main__':
    main()
