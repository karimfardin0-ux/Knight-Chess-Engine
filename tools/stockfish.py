"""Build the same unmodified Stockfish revision for Android and optional Linux checks."""
import argparse
import hashlib
import os
from pathlib import Path
import platform
import shutil
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
REV = "03e27488f3d21d8ff4dbf3065603afa21dbd0ef3"
REPO = "https://github.com/official-stockfish/Stockfish.git"
NETWORKS = ("nn-1c0000000000.nnue", "nn-37f18f62d772.nnue")
TREE = ROOT / "vendor/Stockfish"
SRC = TREE / "src"
MAIN = ROOT / "app/src/main"
ENGINE = MAIN / "jniLibs/arm64-v8a/libstockfish.so"
ASSETS = MAIN / "assets/stockfish"
NDK = "27.2.12479018"


def run(args, cwd=ROOT):
    subprocess.run([str(x) for x in args], cwd=cwd, check=True)


def sha(path):
    with path.open("rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()


def fetch():
    marker = TREE.parent / "REVISION"
    if not TREE.exists():
        TREE.parent.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryDirectory(dir=TREE.parent) as d:
            run(["git", "clone", "--depth", "1", "--branch", "sf_17.1", REPO, "checkout"], d)
            repo = Path(d) / "checkout"
            revision = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=repo, text=True).strip()
            if revision != REV:
                raise RuntimeError("Unexpected Stockfish revision " + revision)
            shutil.copytree(repo, TREE, ignore=shutil.ignore_patterns(".git"))
            marker.write_text(REV + "\n")
    if marker.read_text().strip() != REV:
        raise RuntimeError("Check vendor/REVISION")
    evidence = [REPO, "sf_17.1 " + REV]
    for name in NETWORKS:
        p = SRC / name
        prefix = name[3:15]
        if not p.exists():
            tmp = p.with_suffix(".part")
            for base in ("https://raw.githubusercontent.com/official-stockfish/networks/master/",
                         "https://tests.stockfishchess.org/api/nn/"):
                try:
                    run(["curl", "--fail", "--location", "--retry", "3", "--max-time", "300",
                         "--silent", "--show-error", "-o", tmp, base + name])
                    if sha(tmp).startswith(prefix):
                        tmp.replace(p)
                        break
                except subprocess.CalledProcessError:
                    continue
            else:
                raise RuntimeError("No verified download for " + name)
        digest = sha(p)
        if not digest.startswith(prefix):
            raise RuntimeError("Invalid network " + name)
        evidence.append(digest + "  " + name)
    ASSETS.mkdir(exist_ok=True, parents=True)
    for name in ("Copying.txt", "AUTHORS", "README.md"):
        shutil.copy2(TREE / name, ASSETS / name)
    shutil.copy2(ROOT / "STOCKFISH-NOTICE.txt", ASSETS / "NOTICE.txt")
    (ASSETS / "BUILD.txt").write_text("\n".join(evidence) + "\n")


def build(host):
    # Running in src lets Stockfish's .incbin find both original NNUE files.
    sources = sorted(str(p.relative_to(SRC)) for p in SRC.rglob("*.cpp"))
    if "main.cpp" not in sources:
        raise RuntimeError("Missing Stockfish sources")
    common = ["-std=c++17", "-O3", "-DNDEBUG", "-DIS_64BIT", "-DUSE_PTHREADS",
              "-pthread", "-fno-strict-aliasing"]
    if host:
        flags = [os.getenv("CXX", "g++"), "-DUSE_SSE2", "-msse2"]
        output = ROOT / "out/stockfish"
    else:
        sdk = os.getenv("ANDROID_HOME") or os.getenv("ANDROID_SDK_ROOT")
        if not sdk:
            raise RuntimeError("Set ANDROID_HOME to the SDK containing NDK " + NDK)
        system = platform.system()
        suffix = ".exe" if system == "Windows" else ""
        tag = {"Linux": "linux", "Windows": "windows", "Darwin": "darwin"}[system] + "-x86_64"
        folder = Path(sdk) / "ndk" / NDK / "toolchains/llvm/prebuilt" / tag / "bin"
        flags = [folder / ("clang++" + suffix), "--target=aarch64-linux-android26",
                 "-march=armv8-a", "-DUSE_NEON=8", "-DUSE_POPCNT", "-fPIE", "-pie",
                 "-static-libstdc++", "-Wl,-z,max-page-size=16384", "-Wl,--build-id=sha1", "-s"]
        output = ENGINE
    output.parent.mkdir(parents=True, exist_ok=True)
    run(flags + common + sources + ["-o", output], SRC)
    if output.stat().st_size < sum((SRC / n).stat().st_size for n in NETWORKS):
        raise RuntimeError("Missing embedded NNUE networks")
    print(output, sha(output), flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--host", action="store_true", help="Build Linux x86_64 test engine instead")
    args = parser.parse_args()
    fetch()
    build(args.host)
