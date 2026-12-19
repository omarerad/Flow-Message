"""Pinned speech conversions. Run via voice_catalog.py. Never load pickled models."""
from pathlib import Path, PurePosixPath
import hashlib, json, tarfile, zipfile, urllib.request
from concurrent.futures import ThreadPoolExecutor

CACHE = Path(__file__).resolve().parents[1]/"app/build/voices"
PIPER_REV = "f91ed70ea42ea6cd64ed84e69e1d005dade0b9d7"
KOKORO_REV = "01e7505bd6a7a2ac4975463114c3a7650a9f7218"
NABRA_REV = "7fe12ea85baeb7a38c58d7c5370c87c95b16adb9"
PIPER = ["fa_IR-amir", "fa_IR-ganji", "fa_IR-ganji_adabi", "fa_IR-reza_ibrahim",
         "de_DE-thorsten", "es_ES-davefx", "pt_BR-cadu", "pt_BR-faber",
         "pt_BR-jeff", "ru_RU-denis", "ru_RU-dmitri"]
DATA = "f5547a79cc7c633be1b30c0ff86e4a8dbd52c2cdb2b76e1d3eb0fba8e699b6d4"

def get(url,name):
    dest=CACHE/name
    if not dest.exists():
        tmp=dest.with_suffix(dest.suffix+".tmp")
        urllib.request.urlretrieve(url,tmp)
        tmp.replace(dest)
    return dest

def conversion(key):
    url="https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/"+key+".tar.bz2"
    archive=get(url,key+".tar.bz2")
    files, fingerprints, extra = {}, {}, {}
    with tarfile.open(archive,"r|bz2") as tar:
        for entry in tar:
            if entry.isdir():
                continue
            path=entry.name.removeprefix(key+"/")
            if not entry.isfile() or path==entry.name or ".." in PurePosixPath(path).parts or path in files:
                raise ValueError(entry.name)
            if path.startswith("dict/") or path.endswith(".fst"):
                continue  # Kokoro 1.1 uses lexicons only, never extract bundled code.
            if not path.startswith("espeak-ng-data/") and not (
                    path.endswith((".onnx",".onnx.json",".txt",".md")) or path in {"MODEL_CARD","LICENSE","voices.bin"}):
                raise ValueError(path)
            data=tar.extractfile(entry).read()
            files[path]=len(data)
            fingerprints[path]=hashlib.sha256(data).digest()
            if path in ("MODEL_CARD","voices.bin") or path.endswith(".onnx.json"):
                extra[path]=data
    def aggregate(paths):
        return hashlib.sha256(b"".join(fingerprints[k] for k in sorted(paths))).hexdigest()
    if aggregate(k for k in files if k.startswith("espeak-ng-data/"))!=DATA:
        raise ValueError("Incompatible phonemizer")
    model,=[x for x in files if x.endswith(".onnx")]
    if "tokens.txt" not in files:
        raise ValueError(key)
    base=dict(id=key,url=url,size=archive.stat().st_size,sha=hashlib.sha256(archive.read_bytes()).hexdigest(),
              model=model,files=files,unpacked=sum(files.values()),fingerprint=aggregate(files),runtime="1.13.3")
    if key.startswith("vits-piper-"):
        region,alias,_=key.removeprefix("vits-piper-").split("-")
        lang=region[:2]
        card=get(f"https://huggingface.co/rhasspy/piper-voices/raw/{PIPER_REV}/{lang}/{region}/{alias}/medium/MODEL_CARD",
                 key+"."+PIPER_REV+".card").read_bytes()
        cfg=json.loads(extra[model+".json"])
        if b"License: CC0" not in card or b"License: CC0" not in extra["MODEL_CARD"] or cfg["num_speakers"]!=1:
            raise ValueError("Review Piper source "+key)
        label=alias.replace("_"," ").title()
        base.update(family="Piper",name=label,revision=PIPER_REV,version="medium",
                    language=region.replace("_","-"),speakers=[label],
                    license="Piper · "+label+" · CC0 dataset · MODEL_CARD")
    elif key.startswith("kokoro-"):
        voices=extra["voices.bin"]
        names=["af_maple","af_sol","bf_vale","zf_001","zm_009"]
        ids=[]
        for n in names:
            path=get(f"https://huggingface.co/hexgrad/Kokoro-82M-v1.1-zh/resolve/{KOKORO_REV}/voices/{n}.pt",n+".pt")
            with zipfile.ZipFile(path) as z:
                tensor, = [x for x in z.namelist() if x.endswith("/data/0")]
                raw=z.read(tensor)
                at=voices.find(raw)
                if len(raw)!=510*1024 or at<0 or at%len(raw):
                    raise ValueError(n)
                ids.append(at//len(raw))
        base.update(family="Kokoro",name="1.1 INT8",revision=KOKORO_REV,version="1.1",
                    language="en",speakers=["Maple","Sol","Vale","ZF 001","ZM 009"],
                    speakerIds=ids,locales=["en-US","en-US","en-GB","zh-CN","zh-CN"],
                    license="Apache-2.0 · hexgrad · LongMaoData")
    else:
        if len(extra["voices.bin"])!=510*1024:
            raise ValueError(key)
        base.update(family="Nabra",name="82M INT8",revision=NABRA_REV,version="0.1",
                    language="ar",speakers=["AF MSA"],license="Apache-2.0 · oddadmix · marwanelamami")
    base["license"]+=" · eSpeak NG (GPL-3.0-or-later)"
    return base

def additional():
    keys=["kokoro-int8-multi-lang-v1_1","nabra-82m-arabic-int8"]+["vits-piper-"+p+"-medium" for p in PIPER]
    with ThreadPoolExecutor(3) as pool:
        return list(pool.map(conversion,keys))
