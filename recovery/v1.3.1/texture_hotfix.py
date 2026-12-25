#!/usr/bin/env python3
"""Reproduce the surgical texture guard on the exact Rise City 1.3.1 build 136.

Usage: python3 texture_hotfix.py BASE.apk UNSIGNED.apk
Then zipalign and sign using the existing Rise City signing configuration.
No game assets are included; all untouched ZIP entries come from BASE.apk.
"""
import hashlib
import sys
import zipfile
from pathlib import Path

BASE_SHA = "dfb69452176c29e0bc95f97b770627af1b204e9480eb8c2f48b6b2db1001be85"
# Each tuple: file offset, expected instruction bytes, corrected instruction bytes.
# Skip player/playerhi in findOverlay; fail closed if the DXT quartet is incomplete.
PATCHES = {
    "lib/arm64-v8a/libsamp.so": (
        "8011902c0dd07b25011ef8280062ce850f8144711ba0cffc487d32c456895be0",
        [(0xdbdec, "130c00f0", "0c000014"), (0xdb324, "00020036", "00070036")],
    ),
    "lib/armeabi-v7a/libsamp.so": (
        "3cc14199dd4be532eeeb4c41d73fd297657fa749eaae91f7e6d4f6294f51b2c4",
        [(0x7f1f0, "3546", "0ce0"), (0x7ea34, "10b1", "e0b3")],
    ),
}

def patch(name, data):
    expected, edits = PATCHES[name]
    if hashlib.sha256(data).hexdigest() != expected:
        raise ValueError(f"Unexpected library: {name}")
    result = bytearray(data)
    for offset, old, new in edits:
        old, new = bytes.fromhex(old), bytes.fromhex(new)
        if len(old) != len(new) or result[offset:offset+len(old)] != old:
            raise ValueError(f"Unexpected instruction at {offset:#x}")
        result[offset:offset+len(old)] = new
    return result

def main(base, output):
    if base.resolve() == output.resolve():
        raise ValueError("Use a distinct output path")
    if hashlib.sha256(base.read_bytes()).hexdigest() != BASE_SHA:
        raise ValueError("Only the verified 1.3.1 build 136 is supported")
    with zipfile.ZipFile(base) as src, zipfile.ZipFile(output, "x") as dst:
        for item in src.infolist():
            if item.filename.startswith("META-INF/") and item.filename.upper().endswith(
                (".SF", ".RSA", ".DSA", ".EC", "MANIFEST.MF")
            ):
                continue
            data = src.read(item.filename)
            if item.filename in PATCHES:
                data = patch(item.filename, data)
            dst.writestr(item, data)

if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit(__doc__)
    main(Path(sys.argv[1]), Path(sys.argv[2]))
