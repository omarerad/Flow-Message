"""Verify official Kitten v0.8 archives and speaker rows before cataloguing them."""
import hashlib, io, json, struct, tarfile, urllib.request, zipfile
from pathlib import Path

root = Path(__file__).resolve().parents[1] / "app"
cache = root / "build/voices"
cache.mkdir(parents=True, exist_ok=True)
versions = {
    "nano-0.8-int8": "84781d74e29ee25217551556398b42f80593a813",
    "micro-0.8": "1ccf72b2c2048fd17efac7de2fab32d10e225084",
    "mini-0.8": "c02725660cea441db4c383af69f1f26f5cd00947",
}

def fetch(url, file):
    if not file.exists():
        urllib.request.urlretrieve(url, file)
    return file.read_bytes()

def verify(variant, rev):
    name = variant.split("-")[0]
    key = f"kitten-{name}-en-v0_8" + ("-int8" if name == "nano" else "")
    url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/" + key + ".tar.bz2"
    hf = f"https://huggingface.co/KittenML/kitten-tts-{variant}/resolve/{rev}/"
    aliases = json.loads(fetch(hf+"config.json", cache/(rev+".json")))["voice_aliases"]
    order = [f"expr-voice-{i}-{sex}" for i in range(2,6) for sex in "mf"]
    speakers = [next(k for k,v in aliases.items() if v == code) for code in order]
    rows = bytearray()
    with zipfile.ZipFile(io.BytesIO(fetch(hf+"voices.npz", cache/(rev+".npz")))) as z:
        for code in order:
            data = z.read(code+".npy")
            rows.extend(data[10+struct.unpack_from("<H",data,8)[0]:])
    archive = fetch(url, cache/(key+".tar.bz2"))
    files = {}
    fingerprints = {}
    with tarfile.open(fileobj=io.BytesIO(archive),mode="r:bz2") as t:
        for entry in t:
            if entry.isdir():
                continue
            path = entry.name.removeprefix(key+"/")
            if not entry.isfile() or path == entry.name or ".." in path or path in files:
                raise ValueError(entry.name)
            data = t.extractfile(entry).read()
            if path == "voices.bin" and data != rows:
                raise ValueError("Unexpected speaker order")
            if path == "LICENSE" and b"Apache License" not in data:
                raise ValueError("Review license")
            files[path] = len(data)
            fingerprints[path] = hashlib.sha256(data).digest()
    model, = [x for x in files if x.endswith(".onnx")]
    if not {"LICENSE","tokens.txt","voices.bin","espeak-ng-data/phondata"} <= files.keys():
        raise ValueError(key)
    fingerprint = hashlib.sha256(b"".join(fingerprints[n] for n in sorted(files))).hexdigest()
    return dict(id=key, revision=rev, url=url, model=model, size=len(archive), fingerprint=fingerprint,
                unpacked=sum(files.values()), sha=hashlib.sha256(archive).hexdigest(),
                speakers=speakers, files=files, family="KittenTTS", language="en",
                license="Apache-2.0 (KittenML) · eSpeak NG (GPL-3.0-or-later)",
                runtime="1.13.3", version="0.8", name=name.title()+(" INT8" if name=="nano" else ""))

if __name__ == "__main__":
    from voice_families import additional
    catalog = additional() + [verify(k,v) for k,v in versions.items()]
    target = root/"src/main/assets/voices.json"
    target.parent.mkdir(parents=True,exist_ok=True)
    target.write_text(json.dumps(catalog,indent=2)+"\n", encoding="utf8")
