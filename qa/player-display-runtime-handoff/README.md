# Player display runtime handoff — session 260

The exact disposable Android Views fixture from [run 46356379596](https://github.com/alwansan/CP/actions/runs/46356379596), [artifact 15349673345](https://github.com/alwansan/CP/actions/runs/46356379596/artifacts/15349673345) is build-qualified only. No Android device booted. Emulator 37.3.10.0 rejected -accel off as unsupported; do not use the suggested forced TCG mode, alter KVM permissions, or start another speculative run. Preserve both failures.

Python 3.13.5 local admission passed actual pinned ZIP and APK receipts, 11 negative mutations rejected. The checker verifies identity and recorded SDK evidence; it is not a local cryptographic APK signature verification. No APK or ZIP committed here. Artifact retention is finite.

Offline commands from this folder, using the downloaded original ZIP:

    python3 admit.py ARCHIVE.zip
    python3 test_admission.py ARCHIVE.zip
    bash -n run-existing.sh

Only when an explicitly authorized, already booted, disposable local API35 x86_64 emulator and existing SDK 35.0.0 are available, with no other connected devices:

    bash run-existing.sh ARCHIVE.zip NEW_OUTPUT_DIRECTORY

The handoff verifies exact run.sh/verify_manifest.py Git blobs, archive identity, actual APK with SDK apksigner/aapt2/apkanalyzer, requires a sole local emulator and a fresh crash/ANR-free environment, production and fixture absent; then invokes the exact existing fixture runner without rebuild/re-sign/reboot/permissions changes. The new output directory must not exist. No remote ADB endpoint, arbitrary physical device or forced emulator startup. This shell has syntax verification only, not device execution. Require actual instrumentation PASS, all nine cases, ten live screenshots and ten accessibility snapshots, cleanup, uninstall, no crash/ANR, checksums and visual review. Nothing here establishes original player runtime, persistence, Compose parity or performance. No workflow watches this new folder intentionally.
