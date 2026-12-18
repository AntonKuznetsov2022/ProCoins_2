from PIL import Image, ImageDraw, ImageFont, ImageFilter
from pathlib import Path
import argparse

argparse.ArgumentParser(
    description="Рисует PNG экранов и контактный лист в design-workflow/assets. "
                "Без аргументов — все картинки. Нужны скриншоты из dev/device-shots/.",
).parse_args()

OUT = Path(__file__).resolve().parent.parent / "assets"
OUT.mkdir(parents=True, exist_ok=True)
APP = Path(__file__).resolve().parents[4]
SHOTS = APP / "dev/device-shots/review-2026-12-12"
FONT_DIR = APP / "app/src/main/res/font"

# dev/device-shots/ не хранится в git (.gitignore): в чистой копии скриншотов нет.
for required in (SHOTS, APP / "dev/device-shots/start.png"):
    if not required.exists():
        raise SystemExit(f"Нет {required.relative_to(APP)}: dev/device-shots/ не в git — "
                         "снимите скриншоты с устройства или скопируйте с машины, где они есть.")

def font(name, size):
    files = {"regular": "roboto_regular.ttf", "medium": "roboto_medium.ttf",
             "bold": "roboto_bold.ttf", "black": "roboto_black.ttf"}
    return ImageFont.truetype(str(FONT_DIR / files[name]), size)

# ---------- actual app screens ----------
screens = {
    "quickadd": SHOTS / "01-quickadd-light.png",
    "transactions": SHOTS / "02-transactions.png",
    "analytics": SHOTS / "03-analytics-half.png",
    "planning": SHOTS / "06-plans-top.png",
    "settings": SHOTS / "08-settings-light.png",
    "form": SHOTS / "09-form-expense.png",
    "login": APP / "dev/device-shots/start.png",
}
for name, path in screens.items():
    im = Image.open(path).convert("RGB")
    if name == "settings":
        # Redact the account email value. Coordinates measured on the 1344x2992 shot.
        d = ImageDraw.Draw(im)
        box = (600, 456, 1280, 520)
        bg = im.getpixel((900, 410))
        d.rounded_rectangle(box, radius=14, fill=bg)
        f = font("medium", 42)
        d.text((640, 488), "••••••••@••••••••", font=f, fill=(93, 99, 104), anchor="lm")
    w, h = im.size
    # Normalize to 720 wide, keeping the exact screenshot aspect.
    im = im.resize((720, round(h * 720 / w)), Image.LANCZOS)
    im.save(OUT / f"screen_{name}.png")

# ---------- lock and PIN setup screens (drawn approximations) ----------
PRIMARY = (0, 106, 98)
ON = (24, 28, 32)
VAR = (65, 71, 77)
SURF = (247, 249, 255)
HIGH = (224, 227, 232)
ERR = (186, 26, 26)
BORDER = (193, 199, 206)

def lock_icon(d, cx, cy, color=PRIMARY, scale=1.0):
    s = 1.0 * scale
    d.rounded_rectangle((cx - 36*s, cy - 6*s, cx + 36*s, cy + 52*s), radius=12*s, fill=color)
    d.arc((cx - 26*s, cy - 38*s, cx + 26*s, cy + 18*s), 180, 360, fill=color, width=int(11*s))
    d.ellipse((cx - 8*s, cy + 14*s, cx + 8*s, cy + 30*s), fill=SURF)
    d.rectangle((cx - 3*s, cy + 26*s, cx + 3*s, cy + 39*s), fill=SURF)

def fingerprint_icon(d, cx, cy, color=VAR, scale=1.0):
    s = scale
    for i, (x0, y0, x1, y1) in enumerate([
        (-26, -22, 26, 30), (-18, -30, 18, 8), (-10, -12, 10, 30), (-28, -6, -10, 24),
        (10, 6, 28, 30), (-18, 8, -4, 32), (4, 16, 18, 32), (-34, -18, -20, 6), (20, -18, 34, 6)]):
        d.arc((cx + x0*s, cy + y0*s, cx + x1*s, cy + y1*s), 190, 350, fill=color, width=max(3, int(4*s)))
    d.line((cx - 2*s, cy - 4*s, cx - 2*s, cy + 30*s), fill=color, width=max(3, int(4*s)))
    d.line((cx + 8*s, cy + 6*s, cx + 8*s, cy + 26*s), fill=color, width=max(3, int(4*s)))

def backspace_icon(d, cx, cy, color=VAR, scale=1.0):
    s = scale
    pts = [(cx-36*s, cy), (cx-18*s, cy-28*s), (cx+38*s, cy-28*s), (cx+44*s, cy), (cx+38*s, cy+28*s), (cx-18*s, cy+28*s)]
    d.polygon(pts, outline=color, width=max(4, int(5*s)))
    d.line((cx - 2*s, cy - 11*s, cx + 20*s, cy + 11*s), fill=color, width=max(4, int(5*s)))
    d.line((cx + 20*s, cy - 11*s, cx - 2*s, cy + 11*s), fill=color, width=max(4, int(5*s)))

def back_arrow(d, cx, cy, color=ON, scale=1.0):
    s = scale
    d.line((cx - 34*s, cy, cx + 34*s, cy), fill=color, width=int(5*s))
    d.line((cx - 34*s, cy, cx - 10*s, cy - 24*s), fill=color, width=int(5*s))
    d.line((cx - 34*s, cy, cx - 10*s, cy + 24*s), fill=color, width=int(5*s))

def status_bar(d, W):
    d.text((34, 54), "7:15", font=font("medium", 28), fill=(20, 24, 28))
    # simple signal / wifi / battery glyphs
    x = W - 150
    for i, h in enumerate([10, 16, 22, 28]):
        d.rounded_rectangle((x + i*12, 66 - h, x + i*12 + 7, 66), radius=2, fill=(20, 24, 28))
    d.arc((x + 64, 42, x + 92, 70), 220, 320, fill=(20,24,28), width=5)
    d.arc((x + 70, 48, x + 86, 68), 220, 320, fill=(20,24,28), width=4)
    d.ellipse((x + 75, 60, x + 81, 66), fill=(20,24,28))
    d.rounded_rectangle((x + 104, 44, x + 134, 66), radius=5, outline=(20,24,28), width=3)
    d.rectangle((x + 108, 48, x + 126, 62), fill=(20,24,28))

def draw_pin_screen(setup=False):
    W, H = 720, 1602
    im = Image.new("RGB", (W, H), SURF)
    d = ImageDraw.Draw(im)
    status_bar(d, W)
    if setup:
        back_arrow(d, 80, 150, ON, 1.0)
        top = 420
    else:
        top = 470
    cx = W // 2
    lock_icon(d, cx, top, PRIMARY, 1.2)
    d.text((cx, top + 150), "Создайте код" if setup else "Введите код", font=font("bold", 36), fill=ON, anchor="mm")
    sub = "4 цифры. Код хранится только на этом устройстве —" if setup else "Данные на этом устройстве защищены"
    d.text((cx, top + 204), sub, font=font("regular", 25), fill=VAR, anchor="mm")
    if setup:
        d.text((cx, top + 240), "на сервере его нет.", font=font("regular", 25), fill=VAR, anchor="mm")
    dots_y = top + 320
    filled = 0 if setup else 2
    for i in range(4):
        x = cx - 66 + i * 44
        d.ellipse((x, dots_y - 13, x + 26, dots_y + 13), fill=PRIMARY if i < filled else HIGH)
    if not setup:
        d.text((cx, dots_y + 62), "Неверный код. Осталось попыток: 3", font=font("regular", 23), fill=ERR, anchor="mm")
    kp_top = top + 500 if setup else top + 480
    rows = [["1", "2", "3"], ["4", "5", "6"], ["7", "8", "9"]]
    col_x = [cx - 150, cx, cx + 150]
    row_y = [kp_top + 50, kp_top + 170, kp_top + 290]
    fnum = font("medium", 46)
    for r, row in enumerate(rows):
        for c, ch in enumerate(row):
            d.text((col_x[c], row_y[r]), ch, font=fnum, fill=ON, anchor="mm")
    # bottom keypad row
    by = kp_top + 410
    if setup:
        d.ellipse((col_x[1]-17, by-17, col_x[1]+17, by+17), fill=(226, 228, 232))
        d.text((col_x[1], by), "0", font=fnum, fill=ON, anchor="mm")
        backspace_icon(d, col_x[2], by, VAR, 1.0)
    else:
        fingerprint_icon(d, col_x[0], by, VAR, 1.0)
        d.text((col_x[1], by), "0", font=fnum, fill=ON, anchor="mm")
        backspace_icon(d, col_x[2], by, VAR, 1.0)
    if setup:
        # small "saving" caption with spinner
        sy = by + 150
        d.arc((cx - 138, sy - 16, cx - 106, sy + 16), 30, 300, fill=PRIMARY, width=5)
        d.text((cx - 90, sy), "Сохраняем код…", font=font("regular", 24), fill=VAR, anchor="lm")
    else:
        d.text((cx, H - 130), "Забыли код?", font=font("medium", 26), fill=PRIMARY, anchor="mm")
    im.save(OUT / ("screen_pinsetup.png" if setup else "screen_lock.png"))

draw_pin_screen(False)
draw_pin_screen(True)

# ---------- contact sheet for task comments ----------
names = ["quickadd", "transactions", "analytics", "planning", "settings", "form", "login", "lock", "pinsetup"]
labels = {
    "quickadd": "Быстрый ввод", "transactions": "Операции", "analytics": "Аналитика",
    "planning": "Планы", "settings": "Настройки", "form": "Форма операции",
    "login": "Вход", "lock": "Блокировка", "pinsetup": "Создание кода",
}
# 3x3 contact sheet with small captions
cell_w, cell_h = 300, 690
sheet = Image.new("RGB", (cell_w*3 + 60, cell_h*3 + 100), (244, 246, 250))
ds = ImageDraw.Draw(sheet)
for i, name in enumerate(names):
    im = Image.open(OUT / f"screen_{name}.png").convert("RGB")
    target_h = cell_h - 64
    target_w = round(im.width * target_h / im.height)
    im = im.resize((target_w, target_h), Image.LANCZOS)
    col, row = i % 3, i // 3
    x = 30 + col * cell_w + (cell_w - target_w) // 2
    y = 50 + row * cell_h
    # rounded card behind
    ds.rounded_rectangle((x - 10, y - 10, x + target_w + 10, y + target_h + 40), radius=16, fill=(255,255,255), outline=(218,224,234))
    mask = Image.new("L", im.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, im.width-1, im.height-1), radius=14, fill=255)
    sheet.paste(im, (x, y), mask)
    ds.text((x + target_w/2, y + target_h + 22), labels[name], font=font("medium", 22), fill=(30, 36, 46), anchor="mm")
sheet.save(OUT / "contact_sheet.png")
print("assets:", sorted(p.name for p in OUT.glob('*.png')))
