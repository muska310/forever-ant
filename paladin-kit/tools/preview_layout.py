#!/usr/bin/env python3
"""Render a layout page to PNG on the desktop, to iterate on positions without a phone.

Usage: python preview_layout.py layouts/paladin.layout.json --page ret --out preview.png
       [--width 1968 --height 1080] [--font path/to/font.ttf]

Approximates PaladinControllerView (same geometry and theme colours; text rendering differs).
Also reports overlapping elements. Needs Pillow (pip install pillow).
"""
import argparse
import json
import sys

import os

from PIL import Image, ImageDraw, ImageFont

THEMES = {
    "classic-red-gold": dict(background="#241E1B", abilityFill="#453B56", abilityBorder="#E4BF75",
                             utilityFill="#74281F", utilityBorder="#E4BF75", tabFill="#2E2622",
                             tabActiveFill="#3C332B", padFill="#3C332B", padBorder="#E4BF75",
                             knob="#3986C4", text="#F4E6BC", accent="#E4BF75"),
    "amoled-black": dict(background="#000000", abilityFill="#111111", abilityBorder="#5A5A5A",
                         utilityFill="#111111", utilityBorder="#5A5A5A", tabFill="#000000",
                         tabActiveFill="#222222", padFill="#0A0A0A", padBorder="#5A5A5A",
                         knob="#B0B0B0", text="#E6E6E6", accent="#E6E6E6"),
}
FONT_CANDIDATES = ["/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", "DejaVuSans-Bold.ttf", "arialbd.ttf", "Arial Bold.ttf"]


def color(c):
    c = c.lstrip("#")
    if len(c) == 8:
        c = c[2:]  # drop alpha for the preview
    return "#" + c


def font(path, size):
    for p in ([path] if path else []) + FONT_CANDIDATES:
        try:
            return ImageFont.truetype(p, max(6, int(size)))
        except OSError:
            continue
    return ImageFont.load_default()


def fit_text(d, s, cx, cy, size, max_w, fill, fpath):
    if not s:
        return
    f = font(fpath, size)
    w = d.textlength(s, font=f)
    if w > max_w > 0:
        f = font(fpath, size * max_w / w)
    d.text((cx, cy), s, font=f, fill=fill, anchor="mm")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("layout")
    ap.add_argument("--page")
    ap.add_argument("--out", default="preview.png")
    ap.add_argument("--width", type=int, default=1968)
    ap.add_argument("--height", type=int, default=1080)
    ap.add_argument("--font")
    ap.add_argument("--icons", help="folder with the icon files the layout names")
    a = ap.parse_args()

    L = json.load(open(a.layout, encoding="utf-8"))
    theme = L.get("theme", "classic-red-gold")
    t = dict(THEMES["classic-red-gold"])
    if isinstance(theme, str):
        t.update(THEMES.get(theme, {}))
    else:
        t.update(THEMES.get(theme.get("preset", "classic-red-gold"), {}))
        t.update(theme.get("colors", {}))
    page_id = a.page or L["pages"][0]["id"]
    page = next((p for p in L["pages"] if p["id"] == page_id), None)
    if page is None:
        sys.exit(f"no page '{page_id}'")
    elements = page["elements"] + L.get("sharedElements", [])

    W, H, aspect = a.width, a.height, L.get("aspect", 1.6)
    if W / H > aspect:
        ch, cw = H, H * aspect
    else:
        cw, ch = W, W / aspect
    ox, oy = (W - cw) / 2, (H - ch) / 2
    stroke = max(2, int(ch * 0.005))

    img = Image.new("RGB", (W, H), color(t["background"]))
    d = ImageDraw.Draw(img)
    rects = {}
    for e in reversed(elements):
        x0, y0 = ox + e["x"] * cw, oy + e["y"] * ch
        x1, y1 = ox + (e["x"] + e["w"]) * cw, oy + (e["y"] + e["h"]) * ch
        rects[e["id"]] = (x0, y0, x1, y1)
        w, h = x1 - x0, y1 - y0
        style = e.get("style", {"button": "utility", "page_switch": "tab"}.get(e["type"], "pad"))
        if e["type"] == "joystick":
            cx, cy, r = (x0 + x1) / 2, (y0 + y1) / 2, min(w, h) / 2 - stroke
            d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=color(t["padFill"]), outline=color(t["padBorder"]), width=int(stroke * 1.4))
            for s, dx, dy in (("▲", 0, -1), ("▼", 0, 1), ("◀", -1, 0), ("▶", 1, 0)):
                fit_text(d, s, cx + dx * r * 0.72, cy + dy * r * 0.72, r * 0.16, r, color(t["padBorder"]), a.font)
            k = r * 0.36
            d.ellipse((cx - k, cy - k, cx + k, cy + k), fill=color(t["knob"]), outline=color(t["padBorder"]), width=stroke)
            continue
        if e["type"] == "trackpad":
            d.rounded_rectangle((x0 + stroke, y0 + stroke, x1 - stroke, y1 - stroke), radius=min(w, h) * 0.08,
                                fill=color(t["padFill"]), outline=color(t["padBorder"]), width=int(stroke * 1.4))
            fit_text(d, e.get("symbol", "◉"), (x0 + x1) / 2, y0 + h * 0.42, h * 0.26, w * 0.8, color(t["padBorder"]), a.font)
            fit_text(d, e.get("label", ""), (x0 + x1) / 2, y0 + h * 0.72, h * 0.11, w * 0.8, color(t["accent"]), a.font)
            continue
        fill, border, txt = {
            "ability": (t["abilityFill"], t["abilityBorder"], t["text"]),
            "tab": (t["tabFill"], t["utilityBorder"], t["accent"]),
            "pad": (t["padFill"], t["padBorder"], t["accent"]),
        }.get(style, (t["utilityFill"], t["utilityBorder"], t["accent"]))
        if e["type"] == "page_switch" and e.get("target") == page_id:
            fill = t["tabActiveFill"]
        fill, border, txt = e.get("fill", fill), e.get("border", border), e.get("textColor", txt)
        d.rounded_rectangle((x0 + stroke / 2, y0 + stroke / 2, x1 - stroke / 2, y1 - stroke / 2),
                            radius=min(w, h) * 0.14, fill=color(fill), outline=color(border), width=stroke)
        cx = (x0 + x1) / 2
        icon_path = os.path.join(a.icons, e["icon"]) if (a.icons and e.get("icon")) else None
        if icon_path and os.path.isfile(icon_path):
            src = Image.open(icon_path).convert("RGB")
            bw, bh = (x1 - x0) - 2 * stroke, (y1 - y0) - 2 * stroke
            sc = min(bw / src.width, bh / src.height)
            dw, dh = src.width * sc, src.height * sc
            x0, y0, x1, y1 = cx - dw / 2 - stroke, (y0 + y1) / 2 - dh / 2 - stroke, cx + dw / 2 + stroke, (y0 + y1) / 2 + dh / 2 + stroke
            w, h = x1 - x0, y1 - y0
            box = (int(x0 + stroke), int(y0 + stroke), int(x1 - stroke), int(y1 - stroke))
            size = (box[2] - box[0], box[3] - box[1])
            ic = src.resize(size, Image.LANCZOS)
            mask = Image.new("L", size, 0)
            ImageDraw.Draw(mask).rounded_rectangle((0, 0, size[0] - 1, size[1] - 1), radius=min(w, h) * 0.14, fill=255)
            img.paste(ic, box[:2], mask)
            if e.get("label"):
                band = h * 0.26
                overlay = Image.new("RGBA", size, (0, 0, 0, 0))
                ImageDraw.Draw(overlay).rectangle((0, size[1] - band, size[0], size[1]), fill=(0, 0, 0, 170))
                img.paste(overlay, box[:2], Image.composite(overlay, Image.new("RGBA", size), mask))
                d = ImageDraw.Draw(img)
                fit_text(d, e["label"], cx, y1 - stroke - band / 2, band * 0.68, w * 0.85, color(txt), a.font)
            d.rounded_rectangle((x0 + stroke / 2, y0 + stroke / 2, x1 - stroke / 2, y1 - stroke / 2),
                                radius=min(w, h) * 0.14, outline=color(border), width=stroke)
            continue
        if e.get("symbol"):
            fit_text(d, e["symbol"], cx, y0 + h * 0.40, h * 0.36, w * 0.88, color(border), a.font)
            fit_text(d, e.get("label", ""), cx, y0 + h * 0.78, h * 0.20, w * 0.88, color(txt), a.font)
        else:
            fit_text(d, e.get("label", ""), cx, (y0 + y1) / 2, h * 0.42, w * 0.88, color(txt), a.font)
    img.save(a.out)

    ids = list(rects)
    overlaps = []
    for i in range(len(ids)):
        for j in range(i + 1, len(ids)):
            p, q = rects[ids[i]], rects[ids[j]]
            if p[0] < q[2] - 0.5 and q[0] < p[2] - 0.5 and p[1] < q[3] - 0.5 and q[1] < p[3] - 0.5:
                overlaps.append((ids[i], ids[j]))
    print(f"wrote {a.out} ({W}x{H}, page '{page_id}')")
    print("overlaps:", overlaps if overlaps else "none")


if __name__ == "__main__":
    main()
