#!/usr/bin/env python3
# Panels 05 (tooling) and 06 (pipeline) for the mockup workflow sketch.
# Same palette and visual language as make_panels.py.
from PIL import Image, ImageDraw, ImageFont
from pathlib import Path
import argparse

argparse.ArgumentParser(
    description="Рисует панели 05 (инструменты) и 06 (конвейер) в папку скила. "
                "Без аргументов — обе панели.",
).parse_args()

ROOT = Path(__file__).resolve().parent.parent
APP = Path(__file__).resolve().parents[4]
FONT_DIR = APP / "app/src/main/res/font"
W, H = 1600, 1000

C = {
    "bg": (241, 244, 249), "white": (255, 255, 255), "ink": (17, 24, 39),
    "muted": (91, 103, 119), "faint": (139, 149, 164), "border": (219, 226, 236),
    "teal": (0, 106, 98), "teal_dark": (0, 79, 73), "teal_soft": (230, 246, 243),
    "amber": (180, 83, 9), "amber_soft": (255, 247, 231), "amber_border": (243, 200, 126),
    "soft": (248, 250, 252),
}

def font(name, size):
    files = {"regular": "roboto_regular.ttf", "medium": "roboto_medium.ttf",
             "bold": "roboto_bold.ttf", "black": "roboto_black.ttf"}
    try:
        return ImageFont.truetype(str(FONT_DIR / files[name]), size)
    except OSError:
        return ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", size)

def tw(d, s, f):
    return d.textlength(s, font=f)

def wrap(d, text, f, max_width):
    words = text.split()
    lines, cur = [], ""
    for w in words:
        trial = w if not cur else cur + " " + w
        if tw(d, trial, f) <= max_width:
            cur = trial
        else:
            if cur: lines.append(cur)
            cur = w
    if cur: lines.append(cur)
    return lines

def shadow(base, box, radius=20, blur=16, dy=6, alpha=26):
    x0, y0, x1, y1 = box
    pad = blur * 2
    sw, sh = x1 - x0 + 2 * pad, y1 - y0 + 2 * pad
    small = Image.new("RGBA", (sw, sh), (0, 0, 0, 0))
    sd = ImageDraw.Draw(small)
    sd.rounded_rectangle((pad, pad + dy, pad + x1 - x0, pad + y1 - y0 + dy), radius, fill=(15, 23, 42, alpha))
    from PIL import ImageFilter
    small = small.filter(ImageFilter.GaussianBlur(blur))
    base.alpha_composite(small, (x0 - pad, y0 - pad))

def card(base, box, radius=18, fill=None, outline=None, shadow_alpha=26, width=2):
    shadow(base, box, radius, alpha=shadow_alpha)
    d = ImageDraw.Draw(base)
    d.rounded_rectangle(box, radius, fill=fill or C["white"], outline=outline or C["border"], width=width)

def pill(base, xy, text, f, fg, bg, pad_x=12, pad_y=6, outline=None):
    d = ImageDraw.Draw(base)
    w = tw(d, text, f) + 2 * pad_x
    h = f.size + 2 * pad_y
    x, y = xy
    d.rounded_rectangle((x, y, x + w, y + h), radius=h // 2, fill=bg, outline=outline, width=1 if outline else 0)
    d.text((x + w / 2, y + h / 2 - 1), text, font=f, fill=fg, anchor="mm")
    return (x, y, x + w, y + h)

def header(img, title, subtitle, tag):
    d = ImageDraw.Draw(img)
    d.text((60, 56), title, font=font("bold", 40), fill=C["ink"])
    d.text((60, 116), subtitle, font=font("regular", 21), fill=C["muted"])
    f = font("medium", 18)
    wtag = tw(d, tag, f) + 2 * 12
    d.rounded_rectangle((W - 60 - wtag, 64, W - 60, 64 + f.size + 12), radius=(f.size + 12) // 2, fill=C["teal_soft"])
    d.text((W - 60 - wtag / 2, 64 + (f.size + 12) / 2 - 1), tag, font=f, fill=C["teal_dark"], anchor="mm")

def arrow_right(base, x0, y, x1, color=C["teal"], w=4, head=12):
    d = ImageDraw.Draw(base)
    d.line((x0, y, x1 - head, y), fill=color, width=w)
    d.line((x1 - head, y - head, x1, y), fill=color, width=w)
    d.line((x1 - head, y + head, x1, y), fill=color, width=w)

def arrow_down(base, x, y0, y1, color=C["teal"], w=4, head=12):
    d = ImageDraw.Draw(base)
    d.line((x, y0, x, y1 - head), fill=color, width=w)
    d.line((x - head, y1 - head, x, y1), fill=color, width=w)
    d.line((x + head, y1 - head, x, y1), fill=color, width=w)

# ---------------------------------------------------------------- panel 05
img = Image.new("RGBA", (W, H), C["bg"] + (255,))
d = ImageDraw.Draw(img)
header(img, "Скилы и инструменты для макетов 1:1", "Что найдено: Anthropic / OpenAI / GitHub + экосистема Compose", "панель 05")

cols = [
    ("Скилы агентов", "Anthropic · OpenAI · GitHub", [
        ("Anthropic Agent Skills", "Стандарт: SKILL.md + ресурсы, progressive disclosure", ["agentskills.io"]),
        ("anthropics/skills", "Образцы: brand-guidelines, theme-factory, canvas-design, skill-creator", ["Apache-2.0", "Claude Code plugin"]),
        ("OpenAI Skills", "API / ChatGPT / Agents SDK - openai-agents-skills", ["переносимы"]),
        ("GitHub Copilot skills", "VS Code / Visual Studio + GitHub MCP для задач и PR", ["IDE-агент"]),
    ]),
    ("Снимок стиля", "токены и компоненты берём из приложения", [
        ("Снимок дизайн-системы", "Скрипт-скил переносит тему, токены, иконки и компоненты из GoPinkMoney в прототип", ["0 ручных правок"]),
        ("UI Builder", "compose-preview-server: .uid-документ, live-правки, экспорт в Kotlin", ["не трогает приложение"]),
        ("compose-catalog", "Рендеры M3/Wear-компонентов без сборки проекта", ["справочник M3"]),
        ("device-shots", "Скриншоты реального приложения как эталон 1:1", ["эталон"]),
    ]),
    ("Рендер и контроль", "пиксельная точность", [
        ("@Preview + compose-render", "Рендер экрана в PNG без Android Studio", ["в конвейере"]),
        ("compose-design-review", "M3-гайдлайны и a11y: контраст, тач-таргеты, font scale", ["чек-лист"]),
        ("Roborazzi / Paparazzi", "Golden-скриншоты в CI: любая правка UI даёт diff", ["регресс"]),
        ("Showkase / PreviewScanner", "Каталог компонентов + скриншот-тесты из @Preview", ["каталог"]),
    ]),
    ("Кликабельный прототип", "макет можно трогать", [
        ("Приложение-прототип", "Отдельный репозиторий: те же переходы, мок-данные", ["GoPinkMoney не трогаем"]),
        ("android-simulator", "Эмулятор: сценарии, видео", ["compose-ai-tools"]),
        ("Appetize / Firebase AD", "APK по ссылке и в браузере для заказчика", ["поделиться"]),
        ("CMP Web (beta)", "Те же composables в браузере - кликабельная витрина", ["web"]),
        ("Maestro", "Сценарные прогоны кликов по прототипу", ["e2e"]),
    ]),
]

M, GAP, TOP = 60, 28, 196
col_w = (W - 2 * M - 3 * GAP) // 4
for ci, (title, sub, items) in enumerate(cols):
    x = M + ci * (col_w + GAP)
    card(img, (x, TOP, x + col_w, TOP + 92), radius=16, fill=C["white"])
    d.text((x + 22, TOP + 16), title, font=font("bold", 24), fill=C["ink"])
    d.text((x + 22, TOP + 52), sub, font=font("regular", 18), fill=C["muted"])
    y = TOP + 112
    for ititle, body, badges in items:
        f_body = font("regular", 17)
        lines = wrap(d, body, f_body, col_w - 44)
        bh = 26 + len(lines) * 23 + (34 if badges else 0) + 22
        card(img, (x, y, x + col_w, y + bh), radius=14)
        d.text((x + 22, y + 16), ititle, font=font("medium", 21), fill=C["ink"])
        ty = y + 48
        for ln in lines:
            d.text((x + 22, ty), ln, font=f_body, fill=C["muted"])
            ty += 23
        bx = x + 22
        for b in badges:
            p = pill(img, (bx, ty + 6), b, font("medium", 16), C["teal_dark"], C["teal_soft"])
            bx = p[2] + 8
        y += bh + 14

# footer strip
fy = 948
card(img, (M, fy, W - M, fy + 36 + 34), radius=16, fill=C["teal_soft"], outline=C["teal"], shadow_alpha=10)
d.text((M + 24, fy + 14), "Параллель в IDE: Gemini Code Assist (агент-режим) · Live Edit · интерактивные @Preview · кейс Entri: −40% времени на UI · Figma не используется", font=font("medium", 17), fill=C["teal_dark"])

img.convert("RGB").save(ROOT / "05-tooling.png", optimize=True)
print("saved 05-tooling.png", img.size)

# ---------------------------------------------------------------- panel 06
img2 = Image.new("RGBA", (W, H), C["bg"] + (255,))
d2 = ImageDraw.Draw(img2)
header(img2, "Конвейер: от задачи до реализации 1:1", "Прототип - отдельное приложение; GoPinkMoney не трогаем до аппрува", "панель 06")

steps = [
    ("0", "Задача в Vikunja", ["dsh-vikunja-watch открывает сессию DSH по задаче"], "чек-лист экрана"),
    ("1", "Снимок дизайн-системы", ["скрипт переносит тему, иконки,", "компоненты и переходы в прототип"], "1:1 без Figma"),
    ("2", "Эскиз блока", ["UI Builder (.uid) или готовые", "M3-компоненты из compose-catalog"], "черновик"),
    ("3", "Код в прототипе", ["отдельный репозиторий: экран + моки;", "GoPinkMoney не трогаем"], "свой репозиторий"),
    ("4", "Рендер и ревью", ["compose-preview → PNG, diff с device-shots,", "design-review (M3 + a11y)"], "скрины"),
    ("5", "Кликабельный демо", ["запуск прототипа: те же переходы;", "Maestro-сценарии, видео"], "видео + APK"),
    ("6", "Аппрув", ["скрины, видео и сборка", "в задаче Vikunja"], "approve"),
    ("7", "Реализация в GoPinkMoney", ["UI переносится начисто по скилу", "архитектуры; моки не попадают"], "merge"),
    ("8", "Сверка 1:1", ["рендер приложения против одобренного", "макета - pixel-diff; golden в CI"], "diff = 0"),
]

GAP2, TOP2, ROWH = 40, 190, 226
card_w = (W - 2 * M - 2 * GAP2) // 3
card_h = 200
for i, (num, title, lines, badge) in enumerate(steps):
    row, col = divmod(i, 3)
    x = M + col * (card_w + GAP2)
    y = TOP2 + row * (ROWH)
    card(img2, (x, y, x + card_w, y + card_h), radius=18)
    cx, cy = x + 44, y + 42
    d2.ellipse((cx - 22, cy - 22, cx + 22, cy + 22), fill=C["teal"])
    d2.text((cx, cy - 1), num, font=font("bold", 24), fill=C["white"], anchor="mm")
    d2.text((cx + 40, y + 24), title, font=font("bold", 24), fill=C["ink"], anchor="lm")
    ty = y + 78
    for ln in lines:
        d2.text((x + 26, ty), ln, font=font("regular", 18), fill=C["muted"])
        ty += 24
    pill(img2, (x + 26, y + card_h - 46), badge, font("medium", 17), C["teal_dark"], C["teal_soft"])
    if col < 2:
        arrow_right(img2, x + card_w + 6, y + card_h // 2, x + card_w + GAP2 - 6)

# row transitions: elbow arrows on the right margin
for row in range(2):
    x_e = M + 3 * card_w + 2 * GAP2 + 24
    y0 = TOP2 + row * ROWH + card_h - 20
    y1 = TOP2 + (row + 1) * ROWH + 20
    d2.line((x_e, y0, x_e, y1), fill=C["teal"], width=4)
    d2.line((x_e, y1, x_e + 26, y1), fill=C["teal"], width=4)
    d2.line((x_e + 26, y1, x_e + 16, y1 - 9), fill=C["teal"], width=4)
    d2.line((x_e + 26, y1, x_e + 16, y1 + 9), fill=C["teal"], width=4)

# bottom principle bar
by = 916
card(img2, (M, by, W - M, by + 66), radius=16, fill=C["amber_soft"], outline=C["amber_border"], shadow_alpha=10)
d2.text((M + 26, by + 20), "Петля: ревью не прошло → шаг 3.", font=font("bold", 20), fill=C["amber"])
d2.text((M + 26, by + 44), "До шага 6 GoPinkMoney не трогаем. После шага 7 сверяем реализацию с одобренным макетом: расхождений нет.", font=font("regular", 19), fill=C["amber"])

img2.convert("RGB").save(ROOT / "06-process.png", optimize=True)
print("saved 06-process.png", img2.size)
