"""Pack the staged Gradle APKs with the smallest verified lossless streams."""

import concurrent.futures
import copy
import hashlib
import lzma
import os
from pathlib import Path
import struct
import subprocess
import sys
import xml.etree.ElementTree as ET
import zipfile as z
import zlib

stage, cache, seven = map(Path, sys.argv[1:])
sys.path.insert(0, str(cache / "deps"))
import zopfli.zlib

os.chdir(stage)
sdk = Path(os.environ["ANDROID_HOME"]) / "build-tools/36.0.0"
source = stage / "android/app/build/outputs/apk/release"
assets = stage / "android/app/src/main/assets"
streams = cache / "deflate"
streams.mkdir(exist_ok=True)

# Keep the app's locale list in sync, including Android's legacy Indonesian tag.
tags = ET.parse(assets.parent / "res/xml/locales_config.xml")
configs = []
for item in tags.getroot():
    tag = item.attrib["{http://schemas.android.com/apk/res/android}name"]
    lang, *parts = tag.split("-")
    lang = {"id": "in", "he": "iw", "yi": "ji"}.get(lang, lang)
    configs.append(lang)
    if tag not in ("en-US", "fa-IR") and parts:
        configs.append("b+" + "+".join([lang, *parts]))
locales = ",".join(dict.fromkeys(configs))


def compress(data):
    digest = hashlib.sha256(data).hexdigest()
    dest = streams / (digest + ".15")
    if dest.exists():
        try:
            if zlib.decompress(dest.read_bytes(), -15) == data:
                return
        except zlib.error:
            pass
    temp = dest.with_suffix(f".{os.getpid()}.tmp")
    temp.write_bytes(zopfli.zlib.compress(data, numiterations=15)[2:-4])
    temp.replace(dest)


def prepare():
    archive = source / "app-universal-release-unsigned.apk"
    with archive.open("rb") as fp:
        key = hashlib.file_digest(fp, "sha256").hexdigest()
    cached = cache / (key + ".zip")
    with z.ZipFile(archive) as apk:
        names = apk.namelist()
        for f in assets.rglob("*"):
            if not f.is_file():
                continue
            path = "assets/" + f.relative_to(assets).as_posix()
            original = f.read_bytes()
            if path.startswith("assets/fonts/") and f.suffix in (".otf", ".ttf"):
                path += "." + hashlib.sha256(original).hexdigest() + ".xz"
                actual = lzma.decompress(apk.read(path))
            else:
                actual = apk.read(path)
            if actual != original:
                raise ValueError(f"Asset mismatch: {f}")
        if apk.read("assets/voices.json") != (assets / "voices.json").read_bytes():
            raise ValueError("Voice catalogue mismatch")
        for name in names:
            if name.startswith(("lib/", "assets/fonts/")) or name.endswith(".dex"):
                apk.extract(name, "pack")
        # Compress shared entries once across all ABI splits, largest first.
        entries = sorted(apk.infolist(), key=lambda i: -i.file_size)
        seen = set()
        with concurrent.futures.ThreadPoolExecutor(4) as pool:
            jobs = []
            for entry in entries:
                if entry.compress_type != z.ZIP_DEFLATED:
                    continue
                data = apk.read(entry)
                digest = hashlib.sha256(data).digest()
                if digest not in seen:
                    seen.add(digest)
                    jobs.append(pool.submit(compress, data))
            for job in jobs:
                job.result()
    if cached.is_file() and z.is_zipfile(cached):
        return cached
    subprocess.run(
        [
            seven,
            "a",
            "../maximum.zip",
            "-tzip",
            "-mm=Deflate",
            "-mx=9",
            "-mfb=258",
            "-mpass=15",
            "-mmt=5",
            "lib",
            "*.dex",
            "assets",
            "-bso0",
        ],
        cwd="pack",
        check=True,
    )

    Path("maximum.zip").replace(cached)
    return cached


maximum_archive = prepare()


def raw(archive, name):
    info = archive.getinfo(name)
    fp = archive.fp
    fp.seek(info.header_offset + 26)
    n, m = struct.unpack("<HH", fp.read(4))
    fp.seek(n + m, 1)
    return fp.read(info.compress_size)


def pack(abi):
    orig = source / f"app-{abi}-release-unsigned.apk"
    filtered = f"{abi}-filtered.apk"
    subprocess.run(
        [
            sdk / "aapt2.exe",
            "optimize",
            "-c",
            locales,
            "--enable-sparse-encoding",
            "-o",
            filtered,
            orig,
        ],
        check=True,
    )

    def locales_in(path):
        output = subprocess.check_output([sdk / "aapt.exe", "dump", "badging", path])
        line = next(row for row in output.splitlines() if row.startswith(b"locales:"))
        return {word.strip("'") for word in line.decode().split()[1:]}

    expected = {c.removeprefix("b+").replace("+", "-") for c in configs}
    missing = (locales_in(orig) & expected) - locales_in(filtered)
    if missing:
        raise ValueError(f"Missing Android locales: {missing}")
    tmp = f"{abi}-repacked.zip"
    with (
        z.ZipFile(orig) as old,
        z.ZipFile(filtered) as opt,
        z.ZipFile(maximum_archive) as maximum,
        z.ZipFile(tmp, "w") as out,
    ):
        for arch in (["arm64-v8a", "armeabi-v7a", "x86", "x86_64"] if abi == "universal" else [abi]):
            libs = ["libsherpa-onnx-jni.so", "libtranslate_jni.so"]
            if arch == "x86":  # Other ABIs link ONNX Runtime statically.
                libs.append("libonnxruntime.so")
            for lib in libs:
                old.getinfo(f"lib/{arch}/{lib}")
        assert set(old.namelist()) == set(opt.namelist())
        for i in old.infolist():
            name = i.filename
            src = opt if name == "resources.arsc" else old
            entry = copy.copy(src.getinfo(name))
            data = src.read(name)
            candidates = [raw(src, name)]
            if entry.compress_type == 8:
                if name in maximum.NameToInfo and maximum.read(name) == data:
                    candidates.append(raw(maximum, name))
                strong = streams / hashlib.sha256(data).hexdigest()
                for stream in (strong, strong.with_suffix(".15")):
                    if stream.is_file():
                        candidates.append(stream.read_bytes())
                if len(data) < 1000000:
                    candidates.append(zlib.compress(data, 9, wbits=-15))
            b = min(candidates, key=len)
            entry.compress_size = len(b)
            entry.flag_bits = 0
            entry.extra = b""
            entry.header_offset = out.fp.tell()
            out.fp.write(entry.FileHeader(False))
            out.fp.write(b)
            out.filelist.append(entry)
            out.NameToInfo[name] = entry
            out.start_dir = out.fp.tell()
            out._didModify = True
    target = f"{abi}-packed.apk"
    subprocess.run(
        [sdk / "zipalign.exe", "-f", "-P", "16", "4", tmp, target], check=True
    )
    with (
        z.ZipFile(orig) as old,
        z.ZipFile(filtered) as opt,
        z.ZipFile(target) as result,
    ):
        assert len(old.infolist()) == len(result.infolist())
        for name in old.namelist():
            assert result.read(name) == (opt if name == "resources.arsc" else old).read(
                name
            ), name
        print(abi, orig.stat().st_size, Path(target).stat().st_size, flush=True)


for abi in ("arm64-v8a", "armeabi-v7a", "universal"):
    pack(abi)
