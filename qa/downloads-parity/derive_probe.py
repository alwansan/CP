#!/usr/bin/env python3
"""Derive a separate instrumentation APK from the exact historical test fixture.
The candidate APK is never rebuilt or edited. No source outside the test APK changes.
"""
import argparse
from pathlib import Path

def derive(source, methods):
    marker = "    @Override public void onStart(){"
    if source.count(marker) != 1 or not source.rstrip().endswith("}"):
        raise ValueError("Pinned GateInstrumentation structure changed")
    required = ["private final class UiFixture", "void seed()throws Exception",
                "void advance()throws Exception", "void cleanup()throws Exception",
                "refuse preexisting rows", "offline emulator required",
                "private void requireFocused(", "private void clickText("]
    if not all(s in source for s in required):
        raise ValueError("Pinned fixture or safety guard missing")
    if methods.count(marker) != 1:
        raise ValueError("Expected a single dedicated entry point")
    return source.split(marker, 1)[0] + methods.rstrip() + "\n}\n"

def main():
    p = argparse.ArgumentParser()
    p.add_argument("source", type=Path)
    p.add_argument("methods", type=Path)
    p.add_argument("output", type=Path)
    a = p.parse_args()
    a.output.parent.mkdir(parents=True, exist_ok=True)
    a.output.write_text(derive(a.source.read_text(), a.methods.read_text()))

if __name__ == "__main__":
    main()
