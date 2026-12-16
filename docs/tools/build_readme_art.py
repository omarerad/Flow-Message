"""Compose README artwork from the launcher icon and emulator captures.

Run from any directory with Python 3 and Pillow installed.
"""

from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "docs" / "assets"
ANDROID = ROOT / "android" / "app" / "src" / "main"
ICON = ANDROID / "res" / "mipmap-xxxhdpi" / "ic_launcher_round.webp"
FONTS = ANDROID / "assets" / "fonts"
INK = "#0B0B0C"
WHITE = "#F8F9FC"


def font(size, bold=False):
    name = "Roboto-Bold.ttf" if bold else "Roboto-Regular.ttf"
    return ImageFont.truetype(FONTS / name, size)


def background(size, base, glow, origin, radius):
    image = Image.new("RGBA", size, base)
    mask = Image.new("L", size)
    x, y = origin
    ImageDraw.Draw(mask).ellipse(
        (x - radius, y - radius, x + radius, y + radius), fill=225
    )
    light = Image.new("RGBA", size, glow)
    light.putalpha(mask.filter(ImageFilter.GaussianBlur(radius / 2)))
    image.alpha_composite(light)
    return image


def device_frame(canvas, name, x, y, width, rotation=0):
    folder = "screenshots" if name in ("inbox", "conversation", "foldable") else "artwork-inputs"
    with Image.open(ASSETS / folder / f"{name}.png") as raw:
        height = round(width * raw.height / raw.width)
        display = raw.convert("RGB").resize((width, height), Image.Resampling.LANCZOS)

    edge = max(5, round(width * (0.018 if name == "foldable" else 0.026)))
    corner = width // (24 if name == "foldable" else 11)
    screen = Image.new("L", display.size)
    ImageDraw.Draw(screen).rounded_rectangle(
        (0, 0, width - 1, height - 1), radius=corner, fill=255
    )
    device = Image.new("RGBA", (width + edge * 2, height + edge * 2))
    ImageDraw.Draw(device).rounded_rectangle(
        (0, 0, device.width - 1, device.height - 1),
        radius=corner + edge,
        fill="#131723",
        outline="#667087",
        width=2,
    )
    device.paste(display, (edge, edge), screen)
    if rotation:
        device = device.rotate(rotation, Image.Resampling.BICUBIC, expand=True)

    shadow = Image.new("RGBA", canvas.size)
    shadow.paste((5, 12, 28, 94), (x + 7, y + 21), device.getchannel("A"))
    canvas.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(27)))
    canvas.alpha_composite(device, (x, y))


def text(canvas, xy, copy, size, color, bold=False, spacing=12):
    ImageDraw.Draw(canvas).multiline_text(
        xy, copy, fill=color, font=font(size, bold), spacing=spacing, anchor="la"
    )


def save(canvas, folder, name):
    canvas.convert("RGB").save(ASSETS / folder / f"{name}.webp", quality=91, method=6)


def hero(logo, dark):
    base, glow = ("#0B101D", "#213D79") if dark else ("#F8F9FC", "#C4D7FF")
    ink, muted = (WHITE, "#B6C5E4") if dark else (INK, "#405474")
    canvas = background((1800, 850), base, glow, (1300, 400), 550)
    canvas.alpha_composite(logo.resize((116, 116), Image.Resampling.LANCZOS), (120, 120))
    text(canvas, (120, 278), "Flow Message", 104, ink, bold=True)
    text(canvas, (124, 416), "Make your inbox yours.", 51, ink, bold=True)
    text(canvas, (126, 519), "SMS and MMS for Android.\nCustom themes, saved replies, and local backups.", 33, muted)
    device_frame(canvas, "inbox-dark" if dark else "inbox", 988, 164, 284, 9)
    device_frame(canvas, "conversation", 1264, 46, 324, -5)
    save(canvas, "branding", f"hero-{'dark' if dark else 'light'}")


def screenshot_gallery():
    canvas = background((1700, 900), "#EAF0FC", "#C4D7FF", (1350, 635), 675)
    draw = ImageDraw.Draw(canvas)
    draw.rounded_rectangle((46, 44, 676, 856), radius=36, fill="#F9FBFF", outline="#D8E4FA", width=2)
    draw.rounded_rectangle((700, 44, 1654, 856), radius=36, fill="#DFE9FD", outline="#D3E1FA", width=2)

    text(canvas, (86, 80), "Android phone", 42, INK, bold=True)
    text(canvas, (746, 80), "Foldable inner display", 42, INK, bold=True)
    device_frame(canvas, "inbox", 103, 182, 225)
    device_frame(canvas, "conversation", 382, 182, 225)
    device_frame(canvas, "foldable", 769, 153, 788)
    draw.text((221, 755), "Home screen", font=font(29, True), fill="#405474", anchor="mt")
    draw.text((500, 755), "Chat", font=font(29, True), fill="#405474", anchor="mt")
    save(canvas, "screenshots", "gallery")


def showcase(name, title, description, shots, base, glow, text_side, dark=False):
    canvas = background(
        (1600, 760), base, glow, (960 if text_side == "left" else 580, 400), 460
    )
    ink, muted = (WHITE, "#BAC9E2") if dark else (INK, "#445875")
    x = 102 if text_side == "left" else 950
    text(canvas, (x, 229), title, 64, ink, bold=True)
    text(canvas, (x + 2, 429), description, 29, muted, spacing=12)
    for shot in shots:
        device_frame(canvas, *shot)
    save(canvas, "features", name)


def main():
    with Image.open(ICON) as source:
        logo = source.convert("RGBA")
    logo.save(ASSETS / "branding" / "flow-message-logo.png", optimize=True)
    hero(logo, False)
    hero(logo, True)
    screenshot_gallery()

    showcase(
        "messaging", "The everyday\ninbox", "Keep important conversations close.",
        [("inbox", 720, 126, 241, 7), ("conversation", 1028, 59, 276, -6)],
        WHITE, "#CFDEFC", "left",
    )
    showcase(
        "appearance", "A style of\nyour own", "Choose a theme, a palette,\nand the way your chat looks.",
        [("appearance", 125, 90, 250, 0), ("inbox-dark", 400, 48, 275, 0)],
        "#101626", "#2A3E69", "right", True,
    )
    showcase(
        "productivity", "Less time\ntyping", "Keep your favorite replies within reach.",
        [("composer", 1035, 138, 224, -11), ("quick-messages", 742, 50, 273, 5)],
        "#F4F8FF", "#BCD5FD", "left",
    )
    showcase(
        "privacy-and-backup", "Privacy and\nbackups", "Lock private areas and keep\na copy of your texts.",
        [("storage", 375, 159, 227, -8), ("privacy", 136, 56, 267, 6)],
        "#F5F7FC", "#C9D8F4", "right",
    )
    showcase(
        "notes", "Notes", "Save a plan or a detail from a chat.",
        [("notes-list", 730, 100, 255, 7), ("note-editor", 1060, 50, 280, -5)],
        "#F5F7FC", "#CBD9F8", "left",
    )
    showcase(
        "scheduled-messages", "Scheduled\nmessages", "Pick when your SMS should go out.",
        [("schedule-options", 95, 108, 247, 6), ("schedule-date", 398, 49, 278, -5)],
        "#101626", "#2A3E69", "right", True,
    )
    showcase(
        "message-reminders", "Message\nreminders", "Set an alert to follow up on a message.",
        [("conversation", 738, 115, 252, 7), ("reminder-options", 1069, 53, 278, -6)],
        "#F4F8FF", "#BCD5FD", "left",
    )
    showcase(
        "widgets", "Home screen\nwidgets", "Put your inbox and shortcuts\non the home screen.",
        [("widgets-gallery", 100, 110, 250, 6), ("widget-inbox-preview", 399, 48, 279, -5)],
        "#101626", "#2A3E69", "right", True,
    )
    showcase(
        "backup-and-restore", "Backup\n& restore", "Save your SMS and restore them\nwhen you need them.",
        [("backup-options", 124, 72, 266, 0), ("restore-preview", 410, 109, 250, 0)],
        "#F5F7FC", "#C9D8F4", "right",
    )


if __name__ == "__main__":
    main()
