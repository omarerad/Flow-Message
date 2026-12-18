"""Compare compact text classifiers and export warning-only model weights.

Usage: python train.py <uci-archive.zip> <model.bin> <evaluation.json>
Requires only the Python standard library. Never use personal inbox exports.
"""

import argparse
from collections import Counter, defaultdict
import hashlib
import json
import math
from pathlib import Path
import random
import re
import struct
import time
import zipfile
import zlib

FEATURES = 8192
SEED = 417


def normalize(message):
    text = re.sub(r"[^\x00-\x7f]", " ", message[:8192]).lower()
    text = re.sub(r"(?:https?://|www\.)\S+|\S+@\S+", " ", text)
    return " ".join(re.findall(r"[a-z]+", text))


def hash_feature(value):
    result = 2166136261
    for character in value:
        result = ((result ^ ord(character)) * 16777619) & 0xffffffff
    return result & (FEATURES - 1)


def features(text):
    padded = " " + text + " "
    return sorted({hash_feature("w" + word) for word in text.split()} | {
        hash_feature("c" + padded[i:i + n])
        for n in (3, 4, 5) for i in range(len(padded) - n + 1)
    })


def partitions(archive):
    with zipfile.ZipFile(archive) as source:
        # No raw message content is extracted to disk or exported.
        records = set()
        for row in source.read("SMSSpamCollection").decode("utf-8").splitlines():
            if not row.strip():
                continue
            label, message = row.split("\t", 1)
            if label not in {"ham", "spam"}:
                raise ValueError("Unexpected SMS label")
            text = normalize(message)
            if text:
                records.add((text, int(label == "spam")))
    by_template = defaultdict(set)
    for text, label in records:
        by_template[text].add(label)
    retained = [(text, next(iter(labels))) for text, labels in sorted(by_template.items()) if len(labels) == 1]
    parents = list(range(len(retained)))

    def root(index):
        while index != parents[index]:
            parents[index] = parents[parents[index]]
            index = parents[index]
        return index

    shingles = []
    postings = defaultdict(list)
    for index, (text, _) in enumerate(retained):
        tokens = text.split()
        signature = set(zip(tokens, tokens[1:], tokens[2:]))
        shared = Counter(past for part in signature for past in postings[part])
        for past, overlap in shared.items():
            size = len(signature) + len(shingles[past]) - overlap
            if overlap * 5 >= size * 4:
                parents[root(index)] = root(past)
        for part in signature:
            postings[part].append(index)
        shingles.append(signature)

    groups = defaultdict(list)
    for index, (text, label) in enumerate(retained):
        groups[root(index)].append((features(text), label))
    ordered = sorted(groups.values(), key=len)
    random.Random(SEED).shuffle(ordered)
    first, second = int(len(ordered) * .65), int(len(ordered) * .82)
    return [
        [item for group in split for item in group]
        for split in (ordered[:first], ordered[first:second], ordered[second:])
    ], len(groups), len(records)


def score(weights, bias, active):
    return bias + sum(weights[index] for index in active) / math.sqrt(max(1, len(active)))


def logistic(train):
    weights = [0.] * FEATURES
    bias = 0.
    ordered = list(train)
    rng = random.Random(SEED)
    for epoch in range(16):
        rng.shuffle(ordered)
        rate = .24 / math.sqrt(1 + epoch)
        weights = [value * .997 for value in weights]
        for active, label in ordered:
            logit = max(-50, min(50, score(weights, bias, active)))
            error = rate * (label - 1 / (1 + math.exp(-logit)))
            bias += error
            step = error / math.sqrt(max(1, len(active)))
            for index in active:
                weights[index] += step
    return weights, bias


def multinomial_nb(train):
    counts = [Counter(), Counter()]
    totals = Counter()
    for active, label in train:
        counts[label].update(active)
        totals[label] += 1
    sizes = [counts[label].total() + FEATURES for label in (0, 1)]
    weights = [
        math.log((counts[1][index] + 1) / sizes[1]) - math.log((counts[0][index] + 1) / sizes[0])
        for index in range(FEATURES)
    ]
    # Length-normalized likelihood ratio, calibrated by the observed warning threshold.
    return weights, math.log(totals[1] / totals[0])


def metrics(scored, threshold):
    tp = sum(value >= threshold and label == 1 for value, label in scored)
    fp = sum(value >= threshold and label == 0 for value, label in scored)
    fn = sum(label == 1 for _, label in scored) - tp
    tn = len(scored) - tp - fp - fn
    def ratio(n, d):
        return n / d if d else 0.
    return dict(tp=tp, fp=fp, fn=fn, tn=tn, precision=ratio(tp, tp + fp), recall=ratio(tp, tp + fn),
                f1=ratio(2 * tp, 2 * tp + fp + fn), false_positive_rate=ratio(fp, fp + tn),
                false_negative_rate=ratio(fn, fn + tp))


def warning_threshold(scored):
    tp, fp = 0, 0
    threshold = None
    for value, label in sorted(scored, reverse=True):
        tp += label
        fp += 1 - label
        if tp + fp >= 20 and tp / (tp + fp) >= .98:
            threshold = value
    if threshold is None or metrics(scored, threshold)["precision"] < .98:
        return 1e9
    return threshold


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("artifact", type=Path)
    parser.add_argument("report", type=Path)
    args = parser.parse_args()
    (train, calibration, test), groups, normalized_records = partitions(args.archive)
    candidates = {}
    for name, fit in (("logistic", logistic), ("multinomial_nb", multinomial_nb)):
        weights, bias = fit(train)
        packed = struct.pack("<" + "f" * (FEATURES + 1), bias, *weights)
        bias, *weights = struct.unpack("<" + "f" * (FEATURES + 1), packed)
        calibration_scored = [(score(weights, bias, active), label) for active, label in calibration]
        threshold = warning_threshold(calibration_scored)
        threshold = struct.unpack("<f", struct.pack("<f", threshold + max(1e-6, abs(threshold) * 1e-6)))[0]
        started = time.perf_counter_ns()
        test_scored = [(score(weights, bias, active), label) for active, label in test]
        micros = (time.perf_counter_ns() - started) / len(test) / 1000
        candidates[name] = (packed, dict(threshold=threshold, calibration=metrics(calibration_scored, threshold),
                                        test=metrics(test_scored, threshold), host_score_us=micros))
    # Pick using calibration only. Test metrics are a held-out description.
    selected = max(candidates, key=lambda name: candidates[name][1]["calibration"]["recall"])
    packed, result = candidates[selected]
    payload = b"FSP1" + struct.pack("<f", result["threshold"]) + packed
    artifact = payload + struct.pack("<I", zlib.crc32(payload))
    args.artifact.parent.mkdir(parents=True, exist_ok=True)
    args.artifact.write_bytes(artifact)
    args.report.write_text(json.dumps(dict(
        source="UCI SMS Spam Collection, DOI 10.24432/C5CC84, CC BY 4.0",
        source_sha256=hashlib.sha256(args.archive.read_bytes()).hexdigest(),
        normalized_distinct_records=normalized_records, template_groups=groups,
        splits=dict(train=len(train), calibration=len(calibration), test=len(test)), seed=SEED,
        model_version="uci-fsp1", selected=selected, artifact_bytes=len(artifact),
        candidates={name: candidate[1] for name, candidate in candidates.items()}
    ), indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
