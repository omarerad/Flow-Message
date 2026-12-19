"""Validate FlowMessage's bundled Android string and plural resources."""

import argparse
from collections import Counter
from pathlib import Path
import re
import unicodedata
import xml.etree.ElementTree as ET


RES = Path(__file__).resolve().parents[1] / "app/src/main/res"
MODELS = RES.parent / "java/com/flowmessage/data/model/Models.kt"
ANDROID = "{http://schemas.android.com/apk/res/android}"
REVIEWED_LOCALES = {"ms-MY", "id-ID", "fil-PH", "fa-IR", "ar"}
EXPANDED = set("tr ru de it pl vi uk th nl ro".split())
REVIEWED_LOCALES.update(EXPANDED)
# Conventional names, abbreviations and cognates checked against this catalogue.
SHARED = set("""about_copyright about_github_releases chat_sim_number home_otp_verification
widget_material_you retro_synthwave avatar_avataaars avatar_lorelei avatar_personas
avatar_notionists avatar_adventurer avatar_bottts avatar_pixel_art""".split())
COGNATES = {
    "tr": "style_retro collection_sakura_title collection_matcha_title",
    "de": "style_retro collection_matcha_title about_version about_community profile_name profile_website search_filter_videos search_filter_links message_status vibration mms_download_section collection_obsidian_title collection_amethyst_title collection_jade_title reminder_status_line launcher_name_chats chat layout widgets tr_original voice_ok widget_preview_online",
    "it": "collection_matcha_title about_community chat layout voice_ok widget_preview_online profile_email home privacy widget_relative_minutes",
    "pl": "style_retro collection_matcha_title voice_ok widget_preview_online widget_relative_minutes",
    "vi": "collection_matcha_title voice_ok profile_email",
    "nl": "style_retro collection_matcha_title about_community profile_website search_filter_links message_status mms_download_section collection_jade_title reminder_status_line launcher_name_chats chat widgets voice_ok widget_preview_online privacy widget_relative_minutes bubble_spacing_compact bubble_shape_capsule collection_ultraviolet_title avatar_abstract widget_relative_days",
    "ro": "style_retro collection_matcha_title collection_obsidian_title chat tr_original voice_ok widget_preview_online widget_relative_minutes bubble_spacing_compact collection_ultraviolet_title avatar_abstract info_total backup_record_manual collection_nordic_title reminders_active general_settings",
}
# Android's resource loader uses the historical Indonesian qualifier.
RESOURCE_QUALIFIERS = {"id-ID": "in-rID", "fa-IR": "fa"}
MIXED_TERMINOLOGY = {
    "ms-MY": re.compile(r"\b(perangkat|pengaturan|telepon|nomor|percakapan|unduh)\b", re.IGNORECASE),
    "id-ID": re.compile(r"\b(peranti|tetapan|telefon|nombor|perbualan|mesej|muat turun)\b", re.IGNORECASE),
}
# These strings previously lived in widget code as English fallbacks.
LEGACY_FALLBACK_FILES = {"widget_runtime_strings.xml", "message_runtime_strings.xml", "composer_runtime_strings.xml"}
RETAINED_ENGLISH = {
    # Names, identifiers, and conventional loanwords.
    "about_copyright", "about_github_releases", "home_otp_verification",
    "message_status", "backup_record_manual", "widget_material_you",
    "chat", "home", "layout", "privacy", "storage", "about_legal", "profile_email",
    "profile_address", "profile_website", "quick_message_shortcut", "guide_note_draft",
    "haptic_feedback", "settings_smart_messaging", "widget_profile_default_name",
    "widget_reminders_attachment", "catalog_widget_inbox", "widget_preview_online",
    "launcher_default_name", "widget_profile", "widget_relative_minutes",
    # Appearance names retained where familiar.
    "style_retro", "style_blur", "style_frosted", "style_mono", "theme_cream",
    "theme_midnight_blue", "theme_charcoal",
}
PLURAL_QUANTITIES = {"zero", "one", "two", "few", "many", "other"}
REQUIRED_QUANTITIES = {"values-ar": PLURAL_QUANTITIES, "values-fa": {"one", "other"}}
for tag in EXPANDED:
    forms = {"other"}
    if tag not in {"vi", "th"}:
        forms.add("one")
    if tag in {"ru", "uk", "pl", "ro"}:
        forms.add("few")
    if tag in {"ru", "uk", "pl", "it"}:
        forms.add("many")
    REQUIRED_QUANTITIES["values-" + tag] = forms
PLACEHOLDER = re.compile(r"%%|%(?:(\d+)\$)?[-#+ 0,(<]*\d*(?:\.\d+)?([a-zA-Z])")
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
                missing_quantities = REQUIRED_QUANTITIES.get(directory.name, set()) - set(quantities)
                if missing_quantities:
                    errors.append(f"{where}: missing plural quantities {', '.join(sorted(missing_quantities))}")
                items = entry
            elif entry.tag == "string-array":
                items = entry
            else:
                items = [entry]

            values = ["".join(item.itertext()) for item in items]
            for value in values:
                if directory.name.removeprefix("values-") in EXPANDED:
                    if re.search(r"""(?<!\\)['"]|\\(?![nrt'"\\@?u])""", value):
                        errors.append(f"{where}: invalid Android escaping")
                    if unicodedata.normalize("NFC", value) != value:
                        errors.append(f"{where}: use NFC")
                    if directory.name == "values-ro" and re.search("[ŞşŢţ]", value):
                        errors.append(f"{where}: use comma below")
                if not value.strip():
                    errors.append(f"{where}: empty value")
                if "\ufffd" in value:
                    errors.append(f"{where}: Unicode replacement character")
            formats = [format_arguments(value) for value in values]
            catalog[key] = (entry.get("translatable") != "false", formats, values, path.name)
    return catalog


def validate(allow_missing, expanded_only=False):
    errors = []
    fallback = read_catalog(RES / "values", errors)
    required = {key for key, (translatable, _, _, _) in fallback.items() if translatable}
    config = ET.parse(RES / "xml/locales_config.xml").getroot()
    tags = [node.get(f"{ANDROID}name", "") for node in config]
    if "en-US" not in tags or len(tags) != len(set(tags)) or any(
        not LANGUAGE_TAG.fullmatch(tag) for tag in tags
    ):
        errors.append("Locale configuration must include en-US and use unique BCP 47 tags")
    picker = MODELS.read_text(encoding="utf-8").split("enum class AppLanguageOption", 1)[1].split("}", 1)[0]
    picker_tags = set(re.findall(r'\b[A-Z_]+\("([^"]+)",', picker)) - {"system"}
    if set(tags) != picker_tags or not REVIEWED_LOCALES <= picker_tags:
        errors.append("Android locale configuration and the app language picker must list the same locales")
    if errors:
        print("\n".join(errors))
        return 1

    reviewed_catalogs = {}
    for tag in tags:
        if tag == "en-US" or (expanded_only and tag not in EXPANDED):
            continue
        qualifier = RESOURCE_QUALIFIERS.get(tag, f"b+{tag.replace('-', '+')}" if "-" in tag else tag)
        path = RES / f"values-{qualifier}"
        if not path.is_dir():
            errors.append(f"{tag}: expected directory {path.name}")
            continue
        translated = read_catalog(path, errors)
        if tag in REVIEWED_LOCALES:
            reviewed_catalogs[tag] = translated
        for key, (_, formats, values, _) in translated.items():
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
            if tag in EXPANDED:
                if fallback[key][3] != translated[key][3]:
                    errors.append(f"{tag}: {key[1]} belongs in {fallback[key][3]}")
                if key[0] != "plurals" and [s.count("\\n") for s in values] != [s.count("\\n") for s in fallback[key][2]]:
                    errors.append(f"{tag}: newline mismatch in {key[1]}")
                if (values == fallback[key][2] and key[1] not in SHARED
                        and key[1] not in COGNATES.get(tag, "").split()
                        and not all(v.startswith("@string/") for v in values)):
                    errors.append(f"{tag}: review English text retained in {key[1]}")
            elif tag in REVIEWED_LOCALES and values == fallback[key][2]:
                name = key[1]
                if (name not in RETAINED_ENGLISH
                        and not name.startswith(("retro_", "collection_"))
                        and not all(value.startswith("@string/") for value in values)):
                    errors.append(f"{tag}: review English text retained in {name}")
            mixups = MIXED_TERMINOLOGY.get(tag)
            if mixups and any(mixups.search(value) for value in values):
                print(f"{tag}: review possible mixed terminology in {key[1]}")
        missing = required - translated.keys()
        if tag not in REVIEWED_LOCALES:
            missing = {key for key in missing if fallback[key][3] not in LEGACY_FALLBACK_FILES}
        if tag not in EXPANDED | {"fa-IR", "ar"}:
            # These labels previously existed as English literals in Kotlin.
            missing = {key for key in missing if not fallback[key][3].endswith("_extracted_strings.xml")}
        print(f"{tag}: {len(translated)}/{len(required)} translatable resources")
        if missing and tag != "en-GB":
            message = f"{tag} falls back to English for {len(missing)} resources: " + ", ".join(
                key[1] for key in sorted(missing)
            )
            if allow_missing and tag not in REVIEWED_LOCALES:
                print(message)
            else:
                errors.append(message)
    malay = reviewed_catalogs.get("ms-MY", {})
    indonesian = reviewed_catalogs.get("id-ID", {})
    for key in sorted(malay.keys() & indonesian.keys() & fallback.keys()):
        values = malay[key][2]
        if (values == indonesian[key][2] and values != fallback[key][2]
                and sum(len(value) for value in values) >= 60):
            print(f"ms-MY/id-ID: review shared longer translation in {key[1]}")
    print("\n".join(errors))
    return int(bool(errors))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--allow-missing", action="store_true", help="Report missing translations without failing")
    parser.add_argument("--expanded-only", action="store_true", help="Validate all files for the ten expansion locales")
    args = parser.parse_args()
    raise SystemExit(validate(args.allow_missing, args.expanded_only))
