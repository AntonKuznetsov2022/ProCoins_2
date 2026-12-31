from PIL import Image, ImageDraw, ImageFont, ImageFilter, ImageOps
from pathlib import Path
import argparse

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "assets"
APP = Path(__file__).resolve().parents[4]
FONT_DIR = APP / "app/src/main/res/font"
W, H = 1600, 1000

C = {
    "bg": (241, 244, 249),
    "white": (255, 255, 255),
    "ink": (17, 24, 39),
    "muted": (91, 103, 119),
    "faint": (139, 149, 164),
    "border": (219, 226, 236),
    "line": (230, 235, 243),
    "soft": (248, 250, 252),
    "teal": (0, 106, 98),
    "teal_dark": (0, 79, 73),
    "teal_soft": (230, 246, 243),
    "amber": (180, 83, 9),
    "amber_soft": (255, 247, 231),
    "amber_border": (243, 200, 126),
    "green": (24, 109, 64),
    "green_soft": (235, 250, 243),
    "blue": (46, 90, 172),
    "blue_soft": (235, 241, 255),
    "indigo": (79, 70, 229),
    "purple": (107, 70, 193),
    "purple_soft": (244, 239, 255),
    "red": (185, 28, 28),
    "navy": (15, 23, 42),
    "orange": (194, 98, 16),
    "orange_soft": (255, 244, 232),
}

def font(name, size):
    files = {"regular": "roboto_regular.ttf", "medium": "roboto_medium.ttf",
             "bold": "roboto_bold.ttf", "black": "roboto_black.ttf"}
    return ImageFont.truetype(str(FONT_DIR / files[name]), size)

def new_canvas():
    base = Image.new("RGBA", (W, H), C["bg"] + (255,))
    # subtle vertical gradient in the content area
    grad = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    gd = ImageDraw.Draw(grad)
    for y in range(128, H):
        t = (y - 128) / max(1, H - 128)
        gd.line((0, y, W, y), fill=(226, 232, 242, int(60 * (1 - t))))
    base.alpha_composite(grad)
    return base

def text_width(d, s, f):
    return d.textlength(s, font=f)

def wrap(d, text, f, max_width):
    words = text.split()
    lines, cur = [], ""
    for w in words:
        trial = w if not cur else cur + " " + w
        if text_width(d, trial, f) <= max_width:
            cur = trial
        else:
            if cur:
                lines.append(cur)
            cur = w
    if cur:
        lines.append(cur)
    return lines

def paragraph(d, xy, text, f, fill, max_width, lh=None):
    lh = lh or round(f.size * 1.35)
    x, y = xy
    for line in wrap(d, text, f, max_width):
        d.text((x, y), line, font=f, fill=fill)
        y += lh
    return y

def shadow(base, box, radius=20, blur=18, dy=8, alpha=30):
    x0, y0, x1, y1 = box
    pad = blur * 2
    sw, sh = x1 - x0 + 2 * pad, y1 - y0 + 2 * pad
    small = Image.new("RGBA", (sw, sh), (0, 0, 0, 0))
    sd = ImageDraw.Draw(small)
    sd.rounded_rectangle((pad, pad + dy, pad + x1 - x0, pad + y1 - y0 + dy), radius, fill=(15, 23, 42, alpha))
    small = small.filter(ImageFilter.GaussianBlur(blur))
    base.alpha_composite(small, (x0 - pad, y0 - pad))

def card(base, box, radius=20, fill=None, outline=None, width=2, shading=True, shadow_alpha=30):
    if shading:
        shadow(base, box, radius, alpha=shadow_alpha)
    d = ImageDraw.Draw(base)
    d.rounded_rectangle(box, radius, fill=fill or C["white"], outline=outline or C["border"], width=width)

def pill(base, xy, text, f, fg, bg, pad_x=14, pad_y=7, radius=None, outline=None, width=1):
    d = ImageDraw.Draw(base)
    tw = text_width(d, text, f)
    x, y = xy
    w = tw + 2 * pad_x
    h = f.size + 2 * pad_y
    radius = radius if radius is not None else h // 2
    d.rounded_rectangle((x, y, x + w, y + h), radius, fill=bg, outline=outline, width=width if outline else 0)
    d.text((x + w / 2, y + h / 2 - 1), text, font=f, fill=fg, anchor="mm")
    return (x, y, x + w, y + h)

def dot(d, cx, cy, r, fill, outline=None, width=1):
    d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=fill, outline=outline, width=width)

def check(d, cx, cy, r=10, fill=None, color=None, width=3):
    fill = fill or C["green"]
    color = color or C["white"]
    dot(d, cx, cy, r, fill)
    d.line((cx - r*0.45, cy, cx - r*0.1, cy + r*0.36), fill=color, width=width)
    d.line((cx - r*0.1, cy + r*0.36, cx + r*0.55, cy - r*0.4), fill=color, width=width)

def arrow_right(d, x, y, length=26, color=None, width=3, head=9):
    color = color or C["muted"]
    d.line((x, y, x + length, y), fill=color, width=width)
    d.line((x + length - head, y - head, x + length, y), fill=color, width=width)
    d.line((x + length - head, y + head, x + length, y), fill=color, width=width)

def rounded_image(base, path, xy, size=None, height=None, radius=14, outline=None):
    im = Image.open(path).convert("RGB")
    if height is not None:
        w = round(im.width * height / im.height)
        size = (w, height)
    if size is not None:
        im = im.resize(size, Image.LANCZOS)
    x, y = xy
    w, h = im.size
    mask = Image.new("L", (w, h), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, w - 1, h - 1), radius, fill=255)
    base.paste(im, (x, y), mask)
    if outline:
        d = ImageDraw.Draw(base)
        d.rounded_rectangle((x, y, x + w - 1, y + h - 1), radius, outline=outline, width=2)
    return (x, y, x + w, y + h)

def circle_avatar(base, center, r, label, fg, bg, f):
    d = ImageDraw.Draw(base)
    cx, cy = center
    d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=bg)
    d.text((cx, cy - 1), label, font=f, fill=fg, anchor="mm")

def ellipsis(d, max_width, s, f):
    if text_width(d, s, f) <= max_width:
        return s
    out = s
    while out and text_width(d, out + "…", f) > max_width:
        out = out[:-1]
    return out.rstrip() + "…"

def header(base, step, title, subtitle):
    d = ImageDraw.Draw(base)
    d.rectangle((0, 0, W, 128), fill=C["white"])
    d.line((0, 128, W, 128), fill=C["border"], width=2)
    # step badge
    d.rounded_rectangle((40, 32, 104, 96), 18, fill=C["teal"])
    d.text((72, 63), str(step), font=font("bold", 34), fill=C["white"], anchor="mm")
    d.text((128, 25), title, font=font("bold", 31), fill=C["ink"])
    d.text((129, 74), subtitle, font=font("regular", 18), fill=C["muted"])
    # step tracker
    centers = [1280, 1360, 1440, 1520]
    cy = 63
    for i in range(3):
        d.line((centers[i] + 20, cy, centers[i + 1] - 20, cy), fill=C["border"], width=3)
    sf = font("bold", 18)
    for i, cx in enumerate(centers):
        active = i + 1 == step
        done = i + 1 < step
        fill = C["teal"] if (active or done) else C["white"]
        outline = None if (active or done) else C["border"]
        d.ellipse((cx - 19, cy - 19, cx + 19, cy + 19), fill=fill, outline=outline, width=2)
        d.text((cx, cy - 1), str(i + 1), font=sf, fill=C["white"] if (active or done) else C["faint"], anchor="mm")
    # watermark
    d.text((W - 40, H - 22), "эскиз интерфейса · не фактический скриншот", font=font("regular", 14), fill=(155, 164, 177), anchor="rm")

def panel1():
    base = new_canvas()
    header(base, 1, "Задача через Vikunja: дизайн готов",
           "DSH уже сделал дизайн и ждёт тебя в Question. Код приложения не тронут, ссылка на редактор — в комментарии.")
    d = ImageDraw.Draw(base)
    # ---------- board column ----------
    card(base, (40, 150, 340, 940), 22)
    d = ImageDraw.Draw(base)
    d.rounded_rectangle((60, 172, 92, 204), 9, fill=C["purple"])
    d.text((76, 187), "V", font=font("bold", 20), fill=C["white"], anchor="mm")
    d.text((104, 174), "Vikunja", font=font("medium", 17), fill=C["muted"])
    d.text((60, 216), "GoPinkMoney (Task Agent)", font=font("bold", 20), fill=C["ink"])
    d.line((60, 252, 320, 252), fill=C["line"], width=2)

    statuses = [
        ("Backlog", C["faint"], "4"),
        ("TO-DO", C["blue"], "2"),
        ("Progress", C["indigo"], "1"),
        ("Question", C["amber"], "1"),
        ("Testing", C["purple"], "1"),
        ("Done", C["green"], "14"),
    ]
    y = 266
    for name, color, count in statuses:
        active = name == "Question"
        h = 180 if active else 44
        bg = C["amber_soft"] if active else C["soft"]
        outline = C["amber_border"] if active else None
        d.rounded_rectangle((56, y, 324, y + h), 12, fill=bg, outline=outline, width=2 if active else 0)
        dot(d, 74, y + 22, 6, color)
        d.text((88, y + 9), name, font=font("medium" if active else "regular", 18), fill=C["ink"] if active else C["muted"])
        d.text((310, y + 22), count, font=font("medium", 16), fill=C["muted"], anchor="rm")
        if active:
            # task mini card
            d.rounded_rectangle((68, y + 46, 312, y + 160), 12, fill=C["white"], outline=C["border"], width=1)
            d.text((82, y + 58), "#142", font=font("medium", 15), fill=C["amber"])
            paragraph(d, (82, y + 82), "Аналитика: сравнение периодов", font("medium", 18), C["ink"], 214, 23)
            pill(base, (82, y + 132), "UI", font("medium", 13), C["teal"], C["teal_soft"], pad_x=9, pad_y=4)
            d.text((132, y + 137), "ждёт тебя", font=font("medium", 14), fill=C["amber"])
        y += h + 8

    # info box
    info_y = max(y + 8, 716)
    d.rounded_rectangle((56, info_y, 324, info_y + 92), 14, fill=C["teal_soft"], outline=(191, 226, 219), width=1)
    d.text((72, info_y + 14), "Пока карточка в Question —", font=font("medium", 15), fill=C["teal_dark"])
    paragraph(d, (72, info_y + 36), "сессия ждёт, код не меняется, другие задачи идут.", font("regular", 15), C["teal_dark"], 236, 21)
    # session mini card
    sy = 826
    d.rounded_rectangle((56, sy, 324, 920), 14, fill=C["navy"])
    dot(d, 76, sy + 24, 5, (74, 222, 128))
    d.text((90, sy + 14), "DSH-сессия", font=font("medium", 14), fill=(148, 163, 184))
    d.text((72, sy + 42), "Аналитика: сравнение периодов", font=font("medium", 16), fill=C["white"])
    d.text((72, sy + 68), "Question · ждёт ответа", font=font("regular", 14), fill=(253, 186, 116))

    # ---------- task detail ----------
    card(base, (360, 150, 1560, 940), 22)
    d = ImageDraw.Draw(base)
    pill(base, (386, 174), "UI", font("medium", 15), C["teal"], C["teal_soft"], pad_x=12, pad_y=5)
    pill(base, (444, 174), "design", font("medium", 15), C["muted"], (241, 244, 249), pad_x=12, pad_y=5)
    pill(base, (1408, 172), "Question", font("medium", 16), C["amber"], C["amber_soft"], pad_x=14, pad_y=6, outline=C["amber_border"])
    d.text((390, 216), "Аналитика: сравнение периодов", font=font("bold", 30), fill=C["ink"])
    d.text((391, 258), "#142 · GoPinkMoney (Task Agent) · исполнитель: DSH", font=font("regular", 16), fill=C["muted"])
    paragraph(d, (390, 292), "Переработать иерархию и добавить сравнение периодов. Сначала согласуем дизайн, потом код.", font("regular", 18), C["muted"], 1120, 24)
    d.line((386, 334, 1534, 334), fill=C["line"], width=2)

    # ---------- comments column ----------
    lx, lw = 386, 680
    d.text((lx, 350), "Комментарии", font=font("bold", 18), fill=C["ink"])
    # agent comment 1
    circle_avatar(base, (lx + 18, 402), 18, "D", C["white"], C["teal"], font("bold", 18))
    d.text((lx + 46, 382), "DSH · Task Agent", font=font("bold", 17), fill=C["ink"])
    d.text((lx + 46, 404), "16:38", font=font("regular", 14), fill=C["faint"])
    y = paragraph(d, (lx + 46, 430), "Дизайн готов: экран аналитики и 2 состояния. Код приложения не менял.", font("regular", 17), C["ink"], lw - 46, 24)
    # link button
    d.rounded_rectangle((lx + 46, y + 4, lx + 46 + 360, y + 42), 10, fill=C["teal"])
    d.text((lx + 46 + 180, y + 22), "Открыть визуальный редактор", font=font("medium", 16), fill=C["white"], anchor="mm")
    y = y + 54
    # attachments: 3 small phones
    thumb_h = 140
    tx = lx + 46
    for name in ("analytics", "transactions", "planning"):
        p = ASSETS / f"screen_{name}.png"
        rounded_image(base, p, (tx, y + 4), height=thumb_h, radius=12, outline=C["border"])
        tx = tx + round(720 * thumb_h / 1603) + 14
    d = ImageDraw.Draw(base)
    d.text((lx + 46, y + thumb_h + 14), "2 состояния · соседние экраны, которых касается правка", font=font("regular", 14), fill=C["faint"])
    y = y + thumb_h + 44
    # owner comment
    circle_avatar(base, (lx + 18, y + 14), 18, "А", C["white"], (234, 179, 8), font("bold", 18))
    d.text((lx + 46, y - 4), "Владелец", font=font("bold", 17), fill=C["ink"])
    d.text((lx + 46, y + 18), "16:43", font=font("regular", 14), fill=C["faint"])
    y = paragraph(d, (lx + 46, y + 44), "Сегмент периодов слишком бледный: активный чип должен читаться сразу. И тёмную тему проверь.", font("regular", 17), C["ink"], lw - 46, 24)
    # agent reply
    circle_avatar(base, (lx + 14, y + 20), 14, "D", C["white"], C["teal"], font("bold", 14))
    d.text((lx + 36, y + 11), "DSH", font=font("bold", 15), fill=C["teal_dark"])
    d.text((lx + 78, y + 11), "Поправил: rev 9, сравнение — в редакторе.", font=font("regular", 16), fill=C["ink"])
    y += 34
    # approval hint
    hint_y = 878 if y < 878 else y
    d.rounded_rectangle((lx, hint_y, lx + lw, hint_y + 46), 12, fill=C["amber_soft"], outline=C["amber_border"], width=1)
    d.text((lx + 16, hint_y + 22), "Утвердил? Перетащи карточку в Progress — это сигнал DSH начинать реализацию.", font=font("medium", 15), fill=C["amber"], anchor="lm")

    # ---------- preview column ----------
    px, py, pw, ph = 1100, 350, 434, 558
    d.rounded_rectangle((px, py, px + pw, py + ph), 16, fill=C["soft"], outline=C["border"], width=2)
    d.text((px + 18, py + 16), "Аналитика · rev 9", font=font("bold", 19), fill=C["ink"])
    pill(base, (px + pw - 96, py + 14), "эскиз", font("regular", 13), C["muted"], C["white"], pad_x=10, pad_y=4, outline=C["border"])
    image_h = 384
    image_w = round(720 * image_h / 1603)
    ix = px + (pw - image_w) // 2
    iy = py + 58
    rounded_image(base, ASSETS / "screen_analytics.png", (ix, iy), height=image_h, radius=16, outline=C["border"])
    # selection marks on the screen for the period chips group: scaled from source 720x1603
    d = ImageDraw.Draw(base)
    sx0, sy0 = 24, 205
    sx1, sy1 = 530, 258
    scale = image_h / 1603
    bx0, by0 = ix + sx0 * scale, iy + sy0 * scale
    bx1, by1 = ix + sx1 * scale, iy + sy1 * scale
    # draw a rounded selection around the chip row
    d.rounded_rectangle((bx0, by0, bx1, by1), 6, outline=(59, 130, 246), width=3)
    for cx, cy in ((bx0, by0), (bx1, by0), (bx0, by1), (bx1, by1)):
        d.rectangle((cx - 4, cy - 4, cx + 4, cy + 4), fill=C["white"], outline=(59, 130, 246), width=2)
    # active chip outline
    ax0, ax1 = ix + 170 * scale, ix + 270 * scale
    ay0, ay1 = iy + 203 * scale, iy + 258 * scale
    d.rounded_rectangle((ax0, ay0, ax1, ay1), 7, outline=(59, 130, 246), width=4)
    # tiny cursor near the chip
    cx, cy = ax1 + 14, ay1 - 4
    d.polygon([(cx, cy), (cx + 4, cy + 24), (cx + 10, cy + 16), (cx + 18, cy + 28), (cx + 23, cy + 25), (cx + 15, cy + 13), (cx + 24, cy + 12)], fill=C["white"], outline=C["ink"])
    d.text((px + 18, py + 458), "2 состояния · правки в rev 9", font=font("regular", 15), fill=C["muted"])
    # approval banner below preview
    d.rounded_rectangle((px + 18, py + 488, px + pw - 18, py + ph - 14), 12, fill=C["white"], outline=C["border"], width=1)
    d.text((px + 34, py + 500), "Пока дизайн не утверждён —", font=font("medium", 15), fill=C["ink"])
    d.text((px + 34, py + 522), "app/ не меняется", font=font("medium", 15), fill=C["teal"])
    # small approval pill aligned right
    pill(base, (px + pw - 168, py + 506), "ждёт approve", font("medium", 14), C["amber"], C["amber_soft"], pad_x=12, pad_y=6, outline=C["amber_border"])

    out = ROOT / "01-vikunja.png"
    base.convert("RGB").save(out)
    print(out)

def panel2():
    base = new_canvas()
    header(base, 2, "Модель экранов: все 9 перед глазами",
           "Один дизайн-слой на все экраны и состояния. Меняешь токен или экран — видно сразу, ещё до попадания в app/.")
    d = ImageDraw.Draw(base)
    # toolbar
    x = 40
    pill(base, (x, 148), "Все экраны · 9", font("medium", 15), C["white"], C["teal"], pad_x=14, pad_y=7)
    x += 158
    pill(base, (x, 148), "На согласовании · 3", font("medium", 15), C["muted"], C["white"], pad_x=14, pad_y=7, outline=C["border"])
    x += 208
    pill(base, (x, 148), "Нужно обновить · 1", font("medium", 15), C["muted"], C["white"], pad_x=14, pad_y=7, outline=C["border"])
    # theme summary right
    tx = 1210
    d.text((tx, 158), "seed", font=font("regular", 14), fill=C["faint"])
    d.rounded_rectangle((tx + 38, 154, tx + 54, 170), 5, fill=C["teal"])
    d.text((tx + 62, 154), "#006A62", font=font("medium", 15), fill=C["muted"])
    d.rounded_rectangle((tx + 150, 154, tx + 166, 170), 5, fill=(255, 255, 255), outline=C["border"], width=1)
    d.text((tx + 174, 154), "Roboto", font=font("medium", 15), fill=C["muted"])
    pill(base, (tx + 254, 148), "M3 Expressive", font("medium", 14), C["teal_dark"], C["teal_soft"], pad_x=10, pad_y=7)

    screens = [
        ("quickadd", "Быстрый ввод", "/quickadd", "утверждён", C["green"], C["green_soft"], "rev 12 · 2 состояния"),
        ("transactions", "Операции", "/transactions", "на согласовании", C["amber"], C["amber_soft"], "rev 5 · ждёт правок"),
        ("analytics", "Аналитика", "/analytics", "открыт в редакторе", C["teal"], C["teal_soft"], "rev 9 · 2 состояния"),
        ("planning", "Планы", "/planning", "утверждён", C["green"], C["green_soft"], "rev 4"),
        ("settings", "Настройки", "/settings", "нужно обновить", C["orange"], C["orange_soft"], "новые токены"),
        ("form", "Новая операция", "/form", "утверждён", C["green"], C["green_soft"], "rev 6 · 3 вида"),
        ("login", "Вход", "/login", "утверждён", C["green"], C["green_soft"], "rev 2"),
        ("lock", "Блокировка", "/lock", "утверждён", C["green"], C["green_soft"], "rev 2"),
        ("pinsetup", "Создание кода", "/pin_setup", "черновик", C["muted"], (241, 244, 249), "нужен approve · rev 1"),
    ]
    card_w, card_h = 493, 234
    positions = []
    for i, item in enumerate(screens):
        col, row = i % 3, i // 3
        x = 40 + col * (card_w + 20)
        y = 202 + row * (card_h + 14)
        positions.append((x, y, item))
    for x, y, (name, title, route, status, col, bg, meta) in positions:
        highlight = name == "analytics"
        if highlight:
            shadow(base, (x, y, x + card_w, y + card_h), 18, alpha=36)
            d = ImageDraw.Draw(base)
            d.rounded_rectangle((x, y, x + card_w, y + card_h), 18, fill=C["white"], outline=C["teal"], width=3)
        else:
            card(base, (x, y, x + card_w, y + card_h), 18, width=1, shadow_alpha=24)
        d = ImageDraw.Draw(base)
        ph = 196
        pw = round(720 * ph / 1603)
        rounded_image(base, ASSETS / f"screen_{name}.png", (x + 18, y + 19), height=ph, radius=12, outline=C["border"])
        d = ImageDraw.Draw(base)
        tx = x + 18 + pw + 18
        d.text((tx, y + 20), title, font=font("bold", 22), fill=C["ink"])
        d.text((tx, y + 50), route, font=font("regular", 14), fill=C["faint"])
        pill(base, (tx, y + 75), status, font("medium", 14), col, bg, pad_x=12, pad_y=6)
        d = ImageDraw.Draw(base)
        d.text((tx, y + 122), meta, font=font("regular", 15), fill=C["muted"])
        # link line at the bottom
        if highlight:
            text, lcol = "открыт в окне правок", C["teal"]
        elif status == "утверждён":
            text, lcol = "можно портировать в app/", C["muted"]
        elif status in ("на согласовании", "нужно обновить"):
            text, lcol = "ждёт решения владельца", C["amber"]
        else:
            text, lcol = "нужен дизайн", C["faint"]
        # draw the arrow as a shape (Roboto in this build has no arrow glyph)
        arrow_right(d, tx, y + 170, length=16, color=lcol, width=2, head=5)
        d.text((tx + 22, y + 160), text, font=font("medium", 15), fill=lcol)
        if highlight:
            # small corner marker with "DSH видит те же ревизии"
            dot(d, x + card_w - 22, y + 24, 5, C["teal"])
            d.text((x + card_w - 34, y + 16), "live", font=font("medium", 13), fill=C["teal"], anchor="ra")
    # footer notes
    d = ImageDraw.Draw(base)
    d.text((40, 958), "Утверждён = есть зафиксированная ревизия; «нужно обновить» = дизайн отстал от токенов или кода.", font=font("regular", 15), fill=C["faint"])
    out = ROOT / "02-screen-model.png"
    base.convert("RGB").save(out)
    print(out)

# End of panels so far

from PIL import ImageChops

def panel3():
    base = new_canvas()
    header(base, 3, "Прямые правки с DSH в одном документе",
           "Compose UI Builder в браузере: ты правишь мышью, агент — тот же документ через MCP. Каждая правка становится новой ревизией.")
    outer = (40, 150, 1560, 940)
    shadow(base, outer, 18, alpha=40)
    win = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(win)
    # window base
    d.rectangle((40, 150, 1560, 940), fill=C["white"])
    # browser chrome
    d.rectangle((40, 150, 1560, 198), fill=(232, 237, 246))
    d.line((40, 198, 1560, 198), fill=C["border"], width=2)
    for i, col in enumerate(((255, 95, 87), (255, 189, 46), (40, 200, 64))):
        dot(d, 64 + i * 19, 174, 6, col)
    d.text((128, 164), "Compose UI Builder", font=font("medium", 15), fill=C["muted"])
    # address bar
    d.rounded_rectangle((280, 158, 1180, 190), 12, fill=C["white"], outline=C["border"], width=1)
    # lock icon
    d.rounded_rectangle((296, 170, 310, 181), 3, outline=C["muted"], width=2)
    d.arc((298, 162, 308, 176), 180, 360, fill=C["muted"], width=2)
    d.text((322, 164), "127.0.0.1:8723/ui-builder/m3-catalog/analytics-periods", font=font("regular", 15), fill=C["muted"])
    pill(win, (1200, 158), "local · MCP", font("medium", 13), C["teal_dark"], C["teal_soft"], pad_x=10, pad_y=5)
    # app top bar
    d.rectangle((40, 198, 1560, 254), fill=C["white"])
    d.line((40, 254, 1560, 254), fill=C["border"], width=2)
    d.rounded_rectangle((58, 212, 88, 242), 8, fill=C["teal"])
    d.text((73, 227), "UI", font=font("bold", 14), fill=C["white"], anchor="mm")
    d.text((100, 212), "Compose UI Builder", font=font("bold", 17), fill=C["ink"])
    d.text((286, 214), "Аналитика: сравнение периодов", font=font("medium", 16), fill=C["muted"])
    pill(win, (556, 212), "rev 9", font("medium", 14), C["teal"], C["teal_soft"], pad_x=10, pad_y=5)
    # top right buttons
    pill(win, (1316, 211), "Preview", font("medium", 14), C["muted"], C["white"], pad_x=14, pad_y=6, outline=C["border"])
    pill(win, (1420, 211), "Export Compose", font("medium", 14), C["white"], C["teal"], pad_x=14, pad_y=6)
    # body panels
    d.rectangle((40, 254, 290, 938), fill=(247, 249, 252))
    d.rectangle((1220, 254, 1560, 938), fill=(247, 249, 252))
    d.rectangle((290, 254, 1220, 938), fill=(233, 238, 246))
    d.line((290, 254, 290, 938), fill=C["border"], width=2)
    d.line((1220, 254, 1220, 938), fill=C["border"], width=2)
    # dotted canvas grid
    for yy in range(274, 935, 28):
        for xx in range(306, 1210, 28):
            d.ellipse((xx - 1, yy - 1, xx + 1, yy + 1), fill=(208, 217, 231))
    # left palette
    d.text((58, 268), "Insert", font=font("bold", 19), fill=C["ink"])
    d.rounded_rectangle((56, 302, 274, 338), 10, fill=C["white"], outline=C["border"], width=1)
    d.ellipse((68, 314, 78, 324), outline=C["faint"], width=2)
    d.line((77, 323, 83, 329), fill=C["faint"], width=2)
    d.text((92, 310), "Search components", font=font("regular", 14), fill=C["faint"])
    d.text((58, 356), "LAYOUT", font=font("bold", 12), fill=C["faint"])

    def palette_item(y, label, glyph, selected=False):
        if selected:
            d.rounded_rectangle((54, y - 5, 276, y + 29), 8, fill=C["teal_soft"])
        d.rounded_rectangle((58, y, 82, y + 24), 6, fill=C["white"] if not selected else (206, 239, 233), outline=(195, 219, 216) if selected else C["border"], width=1)
        d.text((70, y + 12), glyph, font=font("medium", 11), fill=C["teal"] if selected else C["muted"], anchor="mm")
        d.text((94, y + 3), label, font=font("medium" if selected else "regular", 15), fill=C["ink"] if selected else C["muted"])

    for i, (label, glyph) in enumerate((("Column", "C"), ("Row", "R"), ("Box", "B"))):
        palette_item(378 + i * 34, label, glyph)
    d.text((58, 500), "MATERIAL 3", font=font("bold", 12), fill=C["faint"])
    for i, (label, glyph) in enumerate((("Text", "T"), ("Button", "Bt"), ("Card", "Cd"), ("Chip", "Ch"), ("Button group", "BG"),
                                         ("Navigation bar", "Nv"), ("Top app bar", "Ab"), ("Date picker", "Dp"), ("Bottom sheet", "Bs"))):
        palette_item(522 + i * 34, label, glyph, selected=(label == "Button group"))
    d.text((58, 908), "M3 catalog · packaged", font=font("regular", 13), fill=C["faint"])

    # artboard label
    pill(win, (310, 270), "Analytics · Pixel 8", font("medium", 14), C["muted"], C["white"], pad_x=12, pad_y=6, outline=C["border"])
    pill(win, (470, 270), "Light", font("medium", 14), C["teal_dark"], C["teal_soft"], pad_x=12, pad_y=6)
    # phone window
    screen_h = 560
    screen_w = round(720 * screen_h / 1603)
    frame_pad = 9
    frame_w, frame_h = screen_w + frame_pad * 2, screen_h + frame_pad * 2
    cx = (290 + 1220) // 2
    fx = cx - frame_w // 2
    fy = 300
    shadow(win, (fx, fy, fx + frame_w, fy + frame_h), 38, blur=18, dy=10, alpha=80)
    d = ImageDraw.Draw(win)
    d.rounded_rectangle((fx, fy, fx + frame_w, fy + frame_h), 38, fill=(17, 24, 39))
    rounded_image(win, ASSETS / "screen_analytics.png", (fx + frame_pad, fy + frame_pad), height=screen_h, radius=28)
    d = ImageDraw.Draw(win)
    # selection: segmented button group and active chip, mapped from the 720x1603 asset
    scale = screen_h / 1603
    ix, iy = fx + frame_pad, fy + frame_pad
    def sel_rect(src_box, color=(37, 99, 235), width=3, radius=6, handles=True):
        x0, y0, x1, y1 = src_box
        box = (ix + x0 * scale, iy + y0 * scale, ix + x1 * scale, iy + y1 * scale)
        d.rounded_rectangle(box, radius, outline=color, width=width)
        if handles:
            for hx, hy in ((box[0], box[1]), (box[2], box[1]), (box[0], box[3]), (box[2], box[3])):
                d.rectangle((hx - 4, hy - 4, hx + 4, hy + 4), fill=C["white"], outline=color, width=2)
    sel_rect((22, 201, 530, 260), width=2, radius=8)
    sel_rect((169, 203, 272, 260), width=4, radius=8)
    # cursor over the active chip
    ax = ix + 272 * scale + 16
    ay = iy + 256 * scale - 4
    d.polygon([(ax, ay), (ax + 3, ay + 24), (ax + 9, ay + 17), (ax + 17, ay + 28), (ax + 22, ay + 25), (ax + 14, ay + 14), (ax + 23, ay + 12)], fill=C["white"], outline=C["ink"], width=2)
    # comment pin "1"
    pin_x, pin_y = ix + 500 * scale, iy + 132 * scale
    dot(d, pin_x, pin_y, 16, C["amber"], outline=C["white"], width=3)
    d.text((pin_x, pin_y - 1), "1", font=font("bold", 15), fill=C["white"], anchor="mm")
    # small floating revision note inside canvas
    d.rounded_rectangle((886, 658, 1146, 760), 14, fill=C["white"], outline=C["border"], width=1)
    d.text((902, 670), "Твоя правка", font=font("bold", 16), fill=C["ink"])
    d.text((902, 696), "Активный чип — primary,", font=font("regular", 14), fill=C["muted"])
    d.text((902, 718), "он читается сразу. rev 9", font=font("regular", 14), fill=C["muted"])
    d.text((902, 742), "DSH видит эту же ревизию", font=font("medium", 13), fill=C["teal"])
    # left small note
    d.text((310, 892), "Картинка обновляется после каждой правки", font=font("regular", 14), fill=C["faint"])
    # right panel
    d = ImageDraw.Draw(win)
    d.text((1240, 268), "Properties", font=font("bold", 19), fill=C["ink"])
    d.text((1542, 272), "rev 9", font=font("medium", 14), fill=C["faint"], anchor="ra")
    pill(win, (1240, 302), "Button group · period", font("medium", 14), C["teal_dark"], C["teal_soft"], pad_x=12, pad_y=6)
    rows = [
        ("Fill", "primary", C["teal"], "primary"),
        ("Content", "onPrimary", C["white"], "onPrimary"),
        ("Shape", "Full", None, "Full · 20 dp"),
        ("Height", "40", None, "40 dp"),
        ("State", "Selected", None, "Selected"),
    ]
    ry = 352
    for label, value, swatch, shown in rows:
        d.text((1240, ry + 8), label, font=font("regular", 15), fill=C["muted"])
        d.rounded_rectangle((1360, ry, 1542, ry + 34), 8, fill=C["white"], outline=C["border"], width=1)
        vx = 1372
        if swatch is not None:
            dot(d, vx + 8, ry + 17, 8, swatch, outline=C["border"] if swatch == C["white"] else None, width=1)
            vx += 26
        d.text((vx, ry + 7), shown, font=font("medium", 14), fill=C["ink"])
        ry += 42
    d.line((1240, 574, 1542, 574), fill=C["line"], width=2)
    d.text((1240, 588), "Комментарии", font=font("bold", 17), fill=C["ink"])
    # owner comment 1: pin 1
    circle_avatar(win, (1256, 630), 14, "А", C["white"], (234, 179, 8), font("bold", 14))
    d.text((1278, 614), "Владелец · 16:43", font=font("medium", 14), fill=C["ink"])
    y = paragraph(d, (1278, 636), "Сегмент периодов слишком бледный: активный чип должен читаться сразу. И тёмную тему проверь.", font("regular", 15), C["ink"], 264, 21)
    circle_avatar(win, (1256, y + 20), 14, "D", C["white"], C["teal"], font("bold", 14))
    d.text((1278, y + 4), "DSH · 16:45", font=font("medium", 14), fill=C["ink"])
    y = paragraph(d, (1278, y + 26), "Поправил: rev 9. Сравнение — в этом же документе.", font("regular", 15), C["muted"], 264, 21)
    # approval note
    d.rounded_rectangle((1240, 886, 1542, 922), 10, fill=C["amber_soft"], outline=C["amber_border"], width=1)
    d.text((1391, 903), "approve — в карточке Vikunja", font=font("medium", 14), fill=C["amber"], anchor="mm")
    # mask window to rounded outer and composite
    mask = Image.new("L", (W, H), 0)
    ImageDraw.Draw(mask).rounded_rectangle(outer, 18, fill=255)
    win.putalpha(ImageChops.multiply(win.getchannel("A"), mask))
    base.alpha_composite(win)
    d = ImageDraw.Draw(base)
    d.rounded_rectangle(outer, 18, outline=C["border"], width=2)
    out = ROOT / "03-builder.png"
    base.convert("RGB").save(out)
    print(out)

def panel4():
    base = new_canvas()
    header(base, 4, "Approve, реализация и проверка",
           "Возврат карточки в Progress — это approve. DSH читает свежую ревизию, переносит дизайн в app/, проверяет тесты и обновляет реальные экраны.")
    # ---------- left: task history ----------
    lx0, ly0, lx1, ly1 = 40, 150, 740, 940
    card(base, (lx0, ly0, lx1, ly1), 22)
    d = ImageDraw.Draw(base)
    pill(base, (lx0 + 24, ly0 + 20), "UI", font("medium", 14), C["teal"], C["teal_soft"], pad_x=11, pad_y=5)
    pill(base, (lx0 + 76, ly0 + 20), "design", font("medium", 14), C["muted"], (241, 244, 249), pad_x=11, pad_y=5)
    pill(base, (lx1 - 144, ly0 + 18), "Done", font("medium", 15), C["green"], C["green_soft"], pad_x=14, pad_y=6)
    d.text((lx0 + 26, ly0 + 56), "Аналитика: сравнение периодов", font=font("bold", 26), fill=C["ink"])
    d.text((lx0 + 27, ly0 + 94), "#142 · GoPinkMoney (Task Agent) · исполнитель: DSH", font=font("regular", 15), fill=C["muted"])
    # status stepper
    steps = [("Question", "done"), ("Progress", "done"), ("Testing", "done"), ("Done", "active")]
    sy = ly0 + 146
    sx = lx0 + 142
    for i, (name, state) in enumerate(steps):
        cx = sx + i * 138
        if state == "active":
            fill, textc, outline = C["green"], C["white"], None
        else:
            fill, textc, outline = C["green_soft"], C["green"], (190, 230, 207)
        d.rounded_rectangle((cx - 60, sy - 17, cx + 60, sy + 17), 17, fill=fill, outline=outline, width=1)
        d.text((cx, sy - 1), name, font=font("medium", 14), fill=textc, anchor="mm")
        if i < 3:
            # line to the next pill with a small check dot
            d.line((cx + 62, sy, cx + 138 - 62, sy), fill=(190, 230, 207), width=3)
            check(d, cx + 69 + 0, sy, 9, fill=C["green"], width=2)
    d.line((lx0 + 24, ly0 + 184, lx1 - 24, ly0 + 184), fill=C["line"], width=2)
    # comments
    y = ly0 + 202
    circle_avatar(base, (lx0 + 42, y + 16), 18, "А", C["white"], (234, 179, 8), font("bold", 18))
    d.text((lx0 + 70, y - 4), "Владелец", font=font("bold", 17), fill=C["ink"])
    d.text((lx0 + 70, y + 18), "16:44", font=font("regular", 14), fill=C["faint"])
    y = paragraph(d, (lx0 + 70, y + 44), "Утверждаю вариант B, ревизия 9. Переноси в код.", font("regular", 17), C["ink"], 590, 24)
    # system event
    d.rounded_rectangle((lx0 + 70, y + 2, lx0 + 420, y + 30), 8, fill=C["soft"], outline=C["line"], width=1)
    d.text((lx0 + 84, y + 16), "Карточка возвращена в Progress владельцем", font=font("regular", 14), fill=C["muted"], anchor="lm")
    y += 48
    circle_avatar(base, (lx0 + 42, y + 16), 18, "D", C["white"], C["teal"], font("bold", 18))
    d.text((lx0 + 70, y - 4), "DSH · Task Agent", font=font("bold", 17), fill=C["ink"])
    d.text((lx0 + 70, y + 18), "16:45", font=font("regular", 14), fill=C["faint"])
    y = paragraph(d, (lx0 + 70, y + 44), "Approve получен. Ревизия 9 зафиксирована в design/approvals.md. Экспортирую Kotlin и переношу в app/.", font("regular", 17), C["ink"], 590, 24)
    # file chips
    y += 8
    d.text((lx0 + 70, y), "app/.../analytics/", font=font("medium", 14), fill=C["muted"])
    y += 24
    for i, name in enumerate(("AnalyticsPeriod.kt", "AnalyticsScreen.kt", "AnalyticsScreenTest.kt")):
        pf = font("regular", 13)
        w = round(text_width(d, name, pf)) + 24
        d.rounded_rectangle((lx0 + 70, y, lx0 + 70 + w, y + 28), 7, fill=C["soft"], outline=C["line"], width=1)
        d.text((lx0 + 82, y + 14), name, font=pf, fill=C["muted"], anchor="lm")
        lx0_tmp = lx0 + 70 + w + 8
    # chips were drawn at fixed x (overlap if cursor) - redraw one per line for clarity
    # (the loop above drew them overlapping; cover with a clean vertical list)
    d.rectangle((lx0 + 60, y - 2, lx1 - 20, y + 108), fill=C["white"])
    yy = y
    for name in ("AnalyticsPeriod.kt", "AnalyticsScreen.kt", "AnalyticsScreenTest.kt"):
        pf = font("regular", 14)
        w = round(text_width(d, name, pf)) + 28
        d.rounded_rectangle((lx0 + 70, yy, lx0 + 70 + w, yy + 28), 7, fill=C["soft"], outline=C["line"], width=1)
        d.text((lx0 + 84, yy + 14), name, font=pf, fill=C["muted"], anchor="lm")
        yy += 34
    y = yy + 4
    circle_avatar(base, (lx0 + 42, y + 16), 18, "D", C["white"], C["teal"], font("bold", 18))
    d.text((lx0 + 70, y - 4), "DSH · Task Agent", font=font("bold", 17), fill=C["ink"])
    d.text((lx0 + 70, y + 18), "17:02", font=font("regular", 14), fill=C["faint"])
    y = paragraph(d, (lx0 + 70, y + 44), "Готово: 2 экрана, 6 UI-тестов. Все проверки зелёные, контактный лист приложен. Перевёл карточку в Done.", font("regular", 17), C["ink"], 590, 24)
    # bottom hint
    d.rounded_rectangle((lx0 + 24, ly1 - 58, lx1 - 24, ly1 - 20), 10, fill=C["green_soft"], outline=(190, 230, 207), width=1)
    d.text((lx0 + 42, ly1 - 39), "Владелец видит результат в задаче и в галерее реальных экранов", font=font("medium", 14), fill=C["green"], anchor="lm")

    # ---------- right top: checks ----------
    rx0, ry0, rx1, ry1 = 760, 150, 1560, 470
    card(base, (rx0, ry0, rx1, ry1), 22)
    d = ImageDraw.Draw(base)
    d.text((rx0 + 24, ry0 + 18), "Проверки после переноса", font=font("bold", 20), fill=C["ink"])
    pill(base, (rx1 - 230, ry0 + 16), "design/approvals.md", font("medium", 13), C["muted"], C["soft"], pad_x=10, pad_y=5, outline=C["border"])
    checks = [
        "Ревизия 9 прочитана, комментарии проверены",
        "app/: AnalyticsPeriod.kt, AnalyticsScreen.kt",
        "6 новых UI-тестов и 2 состояния превью",
        "./gradlew :app:testDebugUnitTest — passed",
        "./gradlew :app:checkCoverage — passed",
        "Контактный лист и скриншоты приложены",
    ]
    yy = ry0 + 66
    for i, line in enumerate(checks):
        check(d, rx0 + 34, yy + 10, 9, fill=C["green"], width=2)
        d.text((rx0 + 54, yy), line, font=font("regular", 16), fill=C["ink"])
        yy += 36
    # terminal-like snippet right column
    d.rounded_rectangle((rx0 + 520, ry0 + 74, rx1 - 24, ry1 - 24), 14, fill=C["navy"])
    d.text((rx0 + 540, ry0 + 90), "$ ./gradlew :app:testDebugUnitTest", font=font("regular", 14), fill=(203, 213, 225))
    d.text((rx0 + 540, ry0 + 114), "BUILD SUCCESSFUL", font=font("medium", 14), fill=(134, 239, 172))
    d.text((rx0 + 540, ry0 + 146), "$ ./gradlew :app:checkCoverage", font=font("regular", 14), fill=(203, 213, 225))
    d.text((rx0 + 540, ry0 + 170), "domain 92.4%  ui 81.8%  data 93.6%", font=font("regular", 13), fill=(134, 239, 172))
    d.text((rx0 + 540, ry0 + 202), "PASSED", font=font("medium", 14), fill=(134, 239, 172))
    d.text((rx0 + 540, ry0 + 240), "approve записан в design/approvals.md", font=font("regular", 13), fill=(148, 163, 184))
    # maybe cover redundant checks list width? fine

    # ---------- right bottom: real screens gallery ----------
    gx0, gy0, gx1, gy1 = 760, 486, 1560, 940
    card(base, (gx0, gy0, gx1, gy1), 22)
    d = ImageDraw.Draw(base)
    d.text((gx0 + 24, gy0 + 18), "Реальные экраны после изменений", font=font("bold", 20), fill=C["ink"])
    pill(base, (gx1 - 210, gy0 + 16), "обновлено из @Preview", font("medium", 13), C["teal_dark"], C["teal_soft"], pad_x=10, pad_y=5)
    thumbs = [("quickadd", "Быстрый ввод"), ("transactions", "Операции"), ("analytics", "Аналитика"), ("planning", "Планы"), ("settings", "Настройки")]
    h = 286
    w = round(720 * h / 1603)
    gap = 20
    total = w * len(thumbs) + gap * (len(thumbs) - 1)
    x = gx0 + (gx1 - gx0 - total) // 2
    y = gy0 + 68
    for name, label in thumbs:
        rounded_image(base, ASSETS / f"screen_{name}.png", (x, y), height=h, radius=14, outline=C["border"])
        d = ImageDraw.Draw(base)
        d.text((x + w / 2, y + h + 16), label, font=font("medium", 15), fill=C["ink"], anchor="mm")
        x += w + gap
    d.text((gx0 + 24, gy1 - 28), "DSH обновляет галерею после каждого изменения кода; в карточке — тот же контактный лист", font=font("regular", 14), fill=C["faint"])

    out = ROOT / "04-approval.png"
    base.convert("RGB").save(out)
    print(out)

if __name__ == "__main__":
    argparse.ArgumentParser(
        description="Рисует панели 01–04 процесса в папку скила. Без аргументов — все четыре.",
    ).parse_args()
    for fn in (panel1, panel2, panel3, panel4):
        fn()
