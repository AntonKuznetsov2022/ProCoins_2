#!/usr/bin/env python3
"""Собирает prototype/preview.png (28 состояний) из снимков capture-preview.js."""
import argparse
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

NAMES = ["01-quickadd", "02-transactions", "03-calendar", "04-analytics",
         "05-planning", "06-settings", "07-form", "08-login", "09-lock",
         "10-pinsetup", "11-account", "11-account-edit", "12-tx-sheet", "13-budget",
         "14-budget-empty", "15-notifications", "16-accounts", "17-invest-securities",
         "18-invest-stock", "19-invest-bond", "20-invest-rates", "21-invest-ops", "22-invest-form", "23-invest-error",
         "24-invest-ops-empty", "25-register", "26-register-error", "27-pinsetup-after-login"]

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--shots", default="/tmp/procoins-shots")
    ap.add_argument("--out", default=str(Path(__file__).resolve().parent.parent / "prototype" / "preview.png"))
    a = ap.parse_args()
    proto = Path(__file__).resolve().parent.parent / "prototype"
    imgs = [Image.open(Path(a.shots) / (n + ".png")).convert("RGB") for n in NAMES]
    w, h = imgs[0].size
    m, gap, head, foot, cols = 40, 28, 100, 44, 4
    rows = (len(imgs) + cols - 1) // cols
    canvas = Image.new("RGB", (m * 2 + cols * w + (cols - 1) * gap, head + rows * h + (rows - 1) * gap + foot), (14, 21, 27))
    d = ImageDraw.Draw(canvas)
    def font(name, size):
        return ImageFont.truetype(str(proto / "fonts" / name), size)
    d.text((m, 28), "GoPinkMoney · HTML-макет 1:1 (%d состояний, светлая тема)" % len(imgs), font=font("roboto_bold.ttf", 34), fill=(242, 246, 250))
    d.text((m, 66), "шапка 56 dp / titleLarge 22-28 · бюджет · пустые уведомления · состояния с подсказками · синхронизация с @Preview", font=font("roboto_regular.ttf", 16), fill=(149, 167, 183))
    for i, im in enumerate(imgs):
        r, c = divmod(i, cols)
        canvas.paste(im, (m + c * (w + gap), head + r * (h + gap)))
    Path(a.out).parent.mkdir(parents=True, exist_ok=True)
    canvas.save(a.out, optimize=True)
    print("montage ->", a.out, canvas.size)

if __name__ == "__main__":
    main()
