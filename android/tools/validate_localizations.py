"""Validate FlowMessage's bundled Android string and plural resources."""

import argparse
from collections import Counter
from pathlib import Path
import re
import xml.etree.ElementTree as ET


RES = Path(__file__).resolve().parents[1] / "app/src/main/res"
ANDROID = "{http://schemas.android.com/apk/res/android}"
PLURAL_QUANTITIES = {"zero", "one", "two", "few", "many", "other"}
PLACEHOLDER = re.compile(r"%%|%(?:(\d+)\$)?([a-zA-Z])")
LANGUAGE_TAG = re.compile(r"[a-z]{2,3}(?:-[A-Z][a-z]{3})?(?:-[A-Z]{2})?")


def format_arguments(text):
    arguments = Counter()
    implicit_index = 1
    for match in PLACEHOLDER.finditer(text):
        if match.group() == "%%":
            continue
        index, conversion = match.groups()
        arguments[(int(index) if index else implicit_index, conversion)] += 1
        if not index:
            implicit_index += 1
    return arguments


def read_catalog(directory, errors):
    catalog = {}
    for path in sorted(directory.glob("*.xml")):
        try:
            root = ET.parse(path).getroot()
        except ET.ParseError as error:
            errors.append(f"{path.name} in {directory.name}: {error}")
            continue
        for entry in root:
            if entry.tag not in {"string", "plurals", "string-array"}:
                continue
            key = entry.tag, entry.get("name")
            where = f"{directory.name}/{path.name}:{key[1]}"
            if key in catalog or not key[1]:
                errors.append(f"{where}: duplicate or missing resource name")
                continue
            if entry.tag == "plurals":
                quantities = [item.get("quantity") for item in entry]
                if ("other" not in quantities or set(quantities) - PLURAL_QUANTITIES
                        or len(quantities) != len(set(quantities))):
                    errors.append(f"{where}: invalid plural quantities")
                items = entry
            elif entry.tag == "string-array":
                items = entry
            else:
                items = [entry]

            values = ["".join(item.itertext()) for item in items]
            for value in values:
                if not value.strip():
                    errors.append(f"{where}: empty value")
                if "\ufffd" in value:
                    errors.append(f"{where}: Unicode replacement character")
            formats = [format_arguments(value) for value in values]
            catalog[key] = (entry.get("translatable") != "false", formats)
    return catalog


def validate(allow_missing):
    errors = []
    fallback = read_catalog(RES / "values", errors)
    required = {key for key, (translatable, _) in fallback.items() if translatable}
    config = ET.parse(RES / "xml/locales_config.xml").getroot()
    tags = [node.get(f"{ANDROID}name", "") for node in config]
    if "en-US" not in tags or len(tags) != len(set(tags)) or any(
        not LANGUAGE_TAG.fullmatch(tag) for tag in tags
    ):
        errors.append("Locale configuration must include en-US and use unique BCP 47 tags")
    if errors:
        print("\n".join(errors))
        return 1

    for tag in tags:
        if tag == "en-US":
            continue
        qualifier = f"b+{tag.replace('-', '+')}" if "-" in tag else tag
        path = RES / f"values-{qualifier}"
        if not path.is_dir():
            errors.append(f"{tag}: expected directory {path.name}")
            continue
        translated = read_catalog(path, errors)
        for key, (_, formats) in translated.items():
            if key not in required:
                errors.append(f"{tag}: unexpected resource {key[1]}")
                continue
            base_formats = fallback[key][1]
            same_arguments = (
                all(arguments in base_formats for arguments in formats)
                if key[0] == "plurals" else formats == base_formats
            )
            if not same_arguments:
                errors.append(f"{tag}: {key[1]} has inconsistent format arguments")
        missing = required - translated.keys()
        print(f"{tag}: {len(translated)}/{len(required)} translatable resources")
        if missing and tag != "en-GB":
            message = f"{tag} falls back to English for {len(missing)} resources: " + ", ".join(
                key[1] for key in sorted(missing)
            )
            if allow_missing:
                print(message)
            else:
                errors.append(message)
    print("\n".join(errors))
    return int(bool(errors))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--allow-missing", action="store_true", help="Report missing translations without failing")
    raise SystemExit(validate(parser.parse_args().allow_missing))
