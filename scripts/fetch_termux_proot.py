#!/usr/bin/env python3
"""Fetch the official Termux aarch64 proot package and its runtime .so dependencies."""
import gzip
import hashlib
import os
import re
import shutil
import subprocess
import tempfile
import urllib.request
from pathlib import Path

BASE = "https://packages.termux.dev/apt/termux-main"
INDEX = BASE + "/dists/stable/main/binary-aarch64/Packages.gz"
OUT = Path("app/src/main/assets/proot/aarch64")
LIB_OUT = OUT / "lib"
WORK = Path("/tmp/cursedarmy-termux")
WORK.mkdir(parents=True, exist_ok=True)
OUT.mkdir(parents=True, exist_ok=True)
LIB_OUT.mkdir(parents=True, exist_ok=True)

def fetch(url, dest):
    req = urllib.request.Request(url, headers={"User-Agent": "CursedArmy-build/1.0"})
    with urllib.request.urlopen(req, timeout=60) as response, open(dest, "wb") as f:
        shutil.copyfileobj(response, f)

index_path = WORK / "Packages.gz"
fetch(INDEX, index_path)
with gzip.open(index_path, "rt", encoding="utf-8", errors="replace") as f:
    raw = f.read()

packages = {}
for stanza in re.split(r"\n\s*\n", raw):
    fields = {}
    key = None
    for line in stanza.splitlines():
        if line.startswith(" ") and key:
            fields[key] += " " + line.strip()
        elif ": " in line:
            key, value = line.split(": ", 1)
            fields[key] = value.strip()
    if fields.get("Architecture") in ("aarch64", "all") and fields.get("Package"):
        packages[fields["Package"]] = fields

needed = ["proot"]
selected = set()
while needed:
    name = needed.pop()
    if name in selected or name not in packages:
        continue
    selected.add(name)
    deps = packages[name].get("Depends", "")
    for part in deps.split(","):
        # For alternatives select the first named dependency in the repository index.
        candidates = re.findall(r"[A-Za-z0-9+_.-]+", part.split("|")[0].split("(")[0])
        if candidates:
            dep = candidates[0]
            if dep in packages and dep not in selected:
                needed.append(dep)

extract = WORK / "extract"
if extract.exists():
    shutil.rmtree(extract)
extract.mkdir()
for name in sorted(selected):
    meta = packages[name]
    filename = meta["Filename"]
    deb = WORK / (name + ".deb")
    fetch(BASE + "/" + filename, deb)
    expected = meta.get("SHA256")
    if expected:
        actual = hashlib.sha256(deb.read_bytes()).hexdigest()
        if actual.lower() != expected.lower():
            raise SystemExit(f"SHA256 mismatch for {name}")
    target = WORK / ("pkg-" + name)
    target.mkdir(exist_ok=True)
    subprocess.run(["dpkg-deb", "-x", str(deb), str(target)], check=True)
    for binary in (target / "data/data/com.termux/files/usr/bin/proot",
                   target / "usr/bin/proot"):
        if binary.is_file():
            shutil.copy2(binary, OUT / "proot")
    lib_dirs = [
        target / "data/data/com.termux/files/usr/lib",
        target / "usr/lib",
    ]
    for lib_dir in lib_dirs:
        if lib_dir.exists():
            for lib in lib_dir.glob("*.so*"):
                if lib.is_file():
                    shutil.copy2(lib, LIB_OUT / lib.name)

binary = OUT / "proot"
if not binary.is_file():
    # Some .deb extraction tools strip the Termux prefix from data.tar; search package tree.
    matches = list(WORK.glob("pkg-*/**/proot"))
    if matches:
        shutil.copy2(matches[0], binary)
if not binary.is_file():
    raise SystemExit("Termux proot executable was not found in downloaded package.")
binary.chmod(0o755)
jni_dir = Path("app/src/main/jniLibs/arm64-v8a")
jni_dir.mkdir(parents=True, exist_ok=True)
shutil.copy2(binary, jni_dir / "libproot.so")
(jni_dir / "libproot.so").chmod(0o755)
print(f"Prepared {binary}, jniLibs/libproot.so and {len(list(LIB_OUT.glob('*')))} shared libraries.")
