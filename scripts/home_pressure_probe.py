"""Re-run the signed app navigation probe under bounded emulator CPU contention."""
import argparse
import pathlib
import subprocess
import sys
import time


def shell(*args):
    return subprocess.check_output(["adb", "shell", *args], timeout=15).strip()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("evidence", type=pathlib.Path)
    args = parser.parse_args()
    evidence = args.evidence / "synthetic-cpu"
    evidence.mkdir(parents=True, exist_ok=True)
    if shell("getprop", "ro.kernel.qemu") != b"1" or shell("getprop", "ro.build.version.sdk") != b"35":
        raise RuntimeError("synthetic load is restricted to the Android 15 emulator")
    pid = shell("pidof", "com.cinemana.pro").decode()
    shell("dumpsys", "gfxinfo", pid, "reset")
    # Device-side timeout bounds the load even if the host adb connection drops.
    command = "timeout 45 yes >/dev/null"
    started = time.monotonic()
    workers = [
        subprocess.Popen(["adb", "shell", command], stdout=subprocess.DEVNULL)
        for _ in range(2)
    ]
    try:
        time.sleep(1)
        if any(worker.poll() is not None for worker in workers):
            raise RuntimeError("emulator CPU fixture did not stay active")
        script = pathlib.Path(__file__).with_name("home_navigation_probe.py")
        subprocess.run([sys.executable, str(script), str(evidence)], check=True, timeout=40)
        if any(worker.poll() is not None for worker in workers):
            raise RuntimeError("emulator CPU fixture ended before navigation completed")
        if shell("pidof", "com.cinemana.pro").decode() != pid:
            raise RuntimeError("application process changed under CPU fixture")
        frames = shell("dumpsys", "gfxinfo", pid, "framestats")
        (evidence / "framestats.txt").write_bytes(frames)
        print(f"CP_HOME_SYNTHETIC_CPU_NAVIGATION_PASS workers=2 elapsed={time.monotonic() - started:.2f}s")
    finally:
        # A bounded wait lets the emulator timeout clean its own processes.
        for worker in workers:
            try:
                worker.wait(timeout=47)
            except subprocess.TimeoutExpired:
                worker.kill()
                worker.wait()


if __name__ == "__main__":
    main()
