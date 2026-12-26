"""Check the signed APK's payload and assemble the distribution set."""
from pathlib import Path
import shutil
import zipfile
from stockfish import ROOT, ENGINE, NETWORKS, ASSETS, sha

dist = ROOT / "dist"
dist.mkdir(exist_ok=True)
apk = dist / "Knight-arm64-v8a.apk"
shutil.copy2(ROOT / "app/build/outputs/apk/debug/app-debug.apk", apk)
with zipfile.ZipFile(apk) as z:
    libs = {p for p in z.namelist() if p.startswith("lib/") and p.endswith(".so")}
    if {p.split("/")[1] for p in libs} != {"arm64-v8a"}:
        raise ValueError(libs)
    for name in ("libknight.so", "libstockfish.so"):
        data = z.read("lib/arm64-v8a/" + name)
        if data[:5] != b"\x7fELF\x02" or int.from_bytes(data[18:20], "little") != 183:
            raise ValueError("Expected a 64-bit AArch64 ELF: " + name)
        if name == ENGINE.name and data != ENGINE.read_bytes():
            raise ValueError("Stockfish executable changed during packaging")
    for name in ("NOTICE.txt","AUTHORS","Copying.txt","BUILD.txt"):
        if z.read("assets/stockfish/"+name) != (ASSETS/name).read_bytes():
            raise ValueError(name)

source = dist / "Knight-Corresponding-Source.zip"
with zipfile.ZipFile(source, "w", zipfile.ZIP_DEFLATED, compresslevel=2) as z:
    for folder in ("app/src","tools","tests","gradle/wrapper","vendor",".github/workflows"):
        for path in sorted((ROOT/folder).rglob("*")):
            if path.is_file() and "jniLibs" not in path.parts and "__pycache__" not in path.parts:
                z.write(path, path.relative_to(ROOT))
    for name in ("README.md","STOCKFISH-NOTICE.txt","app/build.gradle","gradle.properties",
                 "gradlew","gradlew.bat","settings.gradle",".gitignore",".gitattributes"):
        z.write(ROOT/name,name)
with zipfile.ZipFile(source) as z:
    for name in NETWORKS:
        z.getinfo("vendor/Stockfish/src/"+name)
    if z.testzip():
        raise ValueError("Damaged source archive")
for name in ("NOTICE.txt","AUTHORS","Copying.txt","BUILD.txt"):
    shutil.copy2(ASSETS/name, dist/name)
(dist/"SHA256SUMS").write_text("".join(sha(p)+"  "+p.name+"\n" for p in (apk,source)))
