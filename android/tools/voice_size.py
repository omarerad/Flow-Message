"""Report compressed APK contributions and ELF LOAD minimum alignment."""
import struct
import zipfile
from pathlib import Path

def alignment(data):
    wide = data[4] == 2
    def value(fmt, offset):
        return struct.unpack_from("<"+fmt,data,offset)[0]
    start = value("Q",32) if wide else value("I",28)
    step, count = value("H",54), value("H",56)
    if not wide:
        step, count = value("H",42), value("H",44)
    return min(value("Q",i+48) if wide else value("I",i+28)
               for i in range(start,start+step*count,step) if value("I",i)==1)

build = Path(__file__).resolve().parents[1]/"app/build"
with zipfile.ZipFile(build/"voices/sherpa-static.aar") as z:
    for entry in z.infolist():
        if entry.filename.endswith(".so"):
            print(entry.filename,entry.file_size,alignment(z.read(entry)))
for apk in sorted((build/"outputs/apk/release").glob("*.apk")):
    with zipfile.ZipFile(apk) as z:
        def total(suffixes):
            return sum(f.compress_size for f in z.infolist() if f.filename.endswith(suffixes))
        print(apk.name,apk.stat().st_size,total(".dex"),total(("libonnxruntime.so",
              "libsherpa-onnx-jni.so","libsherpa-onnx-c-api.so","libsherpa-onnx-cxx-api.so")),
              total("voices.json"))
