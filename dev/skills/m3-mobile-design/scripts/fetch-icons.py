#!/usr/bin/env python3
# fetch-icons.py — скачивает Material Icons (Filled/Outlined/...) из
# @material-design-icons/svg@0.14.13 и собирает window.MATERIAL_ICONS = {...}
# для HTML-прототипов. Иконки — те же, что в Compose Icons.
#
# Пример: python3 scripts/fetch-icons.py --set filled --set outlined \
#             home settings add close search calendar_month
import argparse, json, re, urllib.request

BASE = "https://cdn.jsdelivr.net/npm/@material-design-icons/svg@0.14.13"

def fetch(style, name):
    url = BASE + "/" + style + "/" + name + ".svg"
    with urllib.request.urlopen(url, timeout=20) as r:
        txt = r.read().decode()
    m = re.search(r'<path[^>]*\bd="([^"]+)"', txt)
    if not m:
        raise ValueError("no path in " + url)
    return m.group(1)

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--set", action="append", required=True,
                    help="вариант: filled, outlined, round, sharp, two-tone")
    ap.add_argument("--out", default="icons-data.js")
    ap.add_argument("icons", nargs="+")
    args = ap.parse_args()
    data = {}
    for style in args.set:
        data[style] = {}
        for name in args.icons:
            try:
                data[style][name] = fetch(style, name)
            except Exception as e:
                print("MISS", style, name, str(e)[:80])
    header = ("// Material Icons (Apache-2.0), пути из @material-design-icons/svg@0.14.13 —\n"
              "// те же иконки, что в androidx.compose.material.icons.\n")
    with open(args.out, "w", encoding="utf-8") as f:
        f.write(header)
        f.write("window.MATERIAL_ICONS = ")
        f.write(json.dumps(data, ensure_ascii=False, indent=1))
        f.write(";\n")
    print("wrote", args.out)

if __name__ == "__main__":
    main()
