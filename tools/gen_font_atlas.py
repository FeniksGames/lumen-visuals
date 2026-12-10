#!/usr/bin/env python3
"""
Генератор SDF-атласов шрифтов для Lumen.

Ванильный TTF-провайдер Minecraft 1.21.11 растеризует глифы с фиксированным
oversample и семплит их NEAREST-фильтром, поэтому при масштабе GUI != oversample
текст «мылится» или рвётся. Здесь глифы заранее превращаются в поле расстояний
(signed distance field): в игре шейдер восстанавливает из него чёткий контур
при любом масштабе, в анимациях и с градиентом.

Запуск (нужны Pillow, numpy, scipy):
    python3 tools/gen_font_atlas.py

Результат:
    src/main/resources/assets/lumen/textures/sdf/<name>.png  — атлас (поле в RGB)
    src/main/resources/assets/lumen/sdf/<name>.json          — метрики, кернинг
"""
import json
import sys
import math
import time
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont
from scipy.ndimage import distance_transform_edt

ROOT = Path(__file__).resolve().parent.parent
TEX_DIR = ROOT / "src/main/resources/assets/lumen/textures/sdf"
META_DIR = ROOT / "src/main/resources/assets/lumen/sdf"

INTER = "/usr/share/fonts/inter/InterVariable.ttf"
SYMBOLS = "/usr/share/fonts/TTF/SymbolsNerdFont-Regular.ttf"

SIZE = 40      # кегль (em) в пикселях атласа
SPREAD = 5     # на сколько пикселей атласа поле «видит» от контура
SS = 4         # суперсэмплинг растеризации перед расчётом поля
PAD = SPREAD + 1
ATLAS_W = 1024

# Возможности Inter, которые меняют форму строки, а не пары букв: для
# измерения кернинга их надо выключить, иначе «->» станет стрелкой.
NO_LIGATURES = ["-liga", "-calt", "-dlig", "-ss01", "-ss02"]


def text_charset():
    cps = set(range(0x20, 0x7F)) | set(range(0xA0, 0x100))
    cps |= set(range(0x400, 0x460)) | {0x490, 0x491}
    cps |= {ord(c) for c in "–—‘’“”„•…‹›№←↑→↓⇧✓▲▼●◆★♥∞≈≠≤≥−⌘⏎"}
    return sorted(cps)


def kerning_charset():
    cps = set(range(0x21, 0x7F)) | set(range(0x410, 0x450))
    cps |= {ord(c) for c in "ЁёІіЇїЄєҐґ«»–—…№"}
    return sorted(cps)


# Font Awesome 4 (OFL 1.1) из Symbols Nerd Font: имя → кодпоинт.
# Имена дублируются в dev.lumen.render.ui.Icons.
ICONS = {
    "crosshairs": 0xF05B, "globe": 0xF0AC, "desktop": 0xF108, "eye": 0xF06E,
    "cog": 0xF013, "search": 0xF002, "chevron_down": 0xF078, "chevron_right": 0xF054,
    "chevron_up": 0xF077, "check": 0xF00C, "times": 0xF00D, "keyboard": 0xF11C,
    "arrows": 0xF047, "paint_brush": 0xF1FC, "tachometer": 0xF0E4, "signal": 0xF012,
    "clock": 0xF017, "user": 0xF007, "bell": 0xF0F3, "sliders": 0xF1DE,
    "undo": 0xF0E2, "heart": 0xF004, "star": 0xF005, "shield": 0xF132,
    "flask": 0xF0C3, "compass": 0xF14E, "circle": 0xF111, "info_circle": 0xF05A,
    "check_circle": 0xF058, "times_circle": 0xF057, "power_off": 0xF011,
    "bolt": 0xF0E7, "magic": 0xF0D0, "map_marker": 0xF041, "th_large": 0xF009,
    "wrench": 0xF0AD, "terminal": 0xF120, "mouse_pointer": 0xF245, "cloud": 0xF0C2,
    "plus": 0xF067, "trash": 0xF1F8, "pencil": 0xF040, "flag": 0xF024,
    "location_arrow": 0xF124, "id_card": 0xF2C2, "refresh": 0xF021,
    # главное меню и аккаунты
    "gamepad": 0xF11B, "server": 0xF233, "users": 0xF0C0, "language": 0xF1AB,
    "random": 0xF074, "copy": 0xF0C5, "chevron_left": 0xF053, "sign_in": 0xF090,
    "history": 0xF1DA, "cube": 0xF1B2, "user_plus": 0xF234, "newspaper": 0xF1EA,
}


def glyph_sdf(font_hi, ch):
    """Поле расстояний одного глифа: (uint8-картинка, x, y левого верхнего угла от пера на базовой линии)."""
    x0, y0, x1, y1 = font_hi.getbbox(ch, anchor="ls")
    if x1 <= x0 or y1 <= y0:
        return None
    gx0, gy0 = math.floor(x0 / SS) - PAD, math.floor(y0 / SS) - PAD
    gx1, gy1 = math.ceil(x1 / SS) + PAD, math.ceil(y1 / SS) + PAD
    w, h = gx1 - gx0, gy1 - gy0
    img = Image.new("L", (w * SS, h * SS), 0)
    ImageDraw.Draw(img).text((-gx0 * SS, -gy0 * SS), ch, font=font_hi, fill=255, anchor="ls")
    inside = np.asarray(img) >= 128
    d_in = distance_transform_edt(inside)
    d_out = distance_transform_edt(~inside)
    # контур проходит между пикселями — поправка на полпикселя
    dist = np.where(inside, d_in - 0.5, -(d_out - 0.5)) / SS
    dist = dist.reshape(h, SS, w, SS).mean(axis=(1, 3))
    field = np.clip(0.5 + dist / (2 * SPREAD), 0.0, 1.0)
    return (field * 255 + 0.5).astype(np.uint8), gx0, gy0


def pack(images):
    """Полочная упаковка: высокие глифы первыми. Возвращает {key: (x, y)} и высоту атласа."""
    order = sorted(images, key=lambda k: -images[k].shape[0])
    pos, x, y, shelf = {}, 1, 1, 0
    for k in order:
        h, w = images[k].shape
        if x + w + 1 > ATLAS_W:
            x, y, shelf = 1, y + shelf + 1, 0
        pos[k] = (x, y)
        x += w + 1
        shelf = max(shelf, h)
    height = 1 << math.ceil(math.log2(y + shelf + 1))
    return pos, height


def build(name, path, axes, charset, kerning, icon_mode=False):
    t = time.time()
    lo = ImageFont.truetype(path, SIZE, layout_engine=ImageFont.Layout.RAQM)
    hi = ImageFont.truetype(path, SIZE * SS, layout_engine=ImageFont.Layout.RAQM)
    if axes:
        lo.set_variation_by_axes(axes)
        hi.set_variation_by_axes(axes)

    images, glyphs = {}, {}
    for cp in charset:
        ch = chr(cp)
        adv = SIZE if icon_mode else lo.getlength(ch, features=NO_LIGATURES)
        res = glyph_sdf(hi, ch)
        if res is None:
            glyphs[cp] = [0, 0, 0, 0, 0, 0, round(adv, 3)]
            continue
        img, xo, yo = res
        images[cp] = img
        glyphs[cp] = [0, 0, img.shape[1], img.shape[0], xo, yo, round(adv, 3)]

    pos, height = pack(images)
    atlas = np.zeros((height, ATLAS_W), np.uint8)
    for cp, img in images.items():
        x, y = pos[cp]
        atlas[y:y + img.shape[0], x:x + img.shape[1]] = img
        glyphs[cp][0], glyphs[cp][1] = x, y

    kern = []
    if kerning:
        kc = [cp for cp in kerning_charset() if cp in glyphs]
        adv = {cp: lo.getlength(chr(cp), features=NO_LIGATURES) for cp in kc}
        for a in kc:
            for b in kc:
                k = lo.getlength(chr(a) + chr(b), features=NO_LIGATURES) - adv[a] - adv[b]
                if abs(k) >= 0.4:
                    kern.append([a, b, round(k, 2)])

    meta = {
        "size": SIZE, "spread": SPREAD, "width": ATLAS_W, "height": height,
        "ascent": -lo.getbbox("Ŕ", anchor="ls")[1] if not icon_mode else SIZE,
        "capHeight": -lo.getbbox("H", anchor="ls")[1] if not icon_mode else SIZE,
        "xHeight": -lo.getbbox("x", anchor="ls")[1] if not icon_mode else SIZE,
        "glyphs": {str(cp): g for cp, g in glyphs.items()},
        "kerning": kern,
    }
    TEX_DIR.mkdir(parents=True, exist_ok=True)
    META_DIR.mkdir(parents=True, exist_ok=True)
    rgba = np.dstack([atlas, atlas, atlas, np.full_like(atlas, 255)])
    Image.fromarray(rgba, "RGBA").save(TEX_DIR / f"{name}.png", optimize=True)
    (META_DIR / f"{name}.json").write_text(json.dumps(meta, separators=(",", ":")), encoding="utf-8")
    print(f"{name}: {len(images)} глифов, атлас {ATLAS_W}x{height}, кернинг {len(kern)} пар, {time.time() - t:.1f} с")


if __name__ == "__main__":
    # без аргументов — всё; «icons» — только атлас иконок (быстро, шрифты не трогает)
    only_icons = "icons" in sys.argv[1:]
    if not only_icons:
        # оси Inter: [оптический размер, насыщенность]; 14 — вариант для мелкого текста
        build("inter_medium", INTER, [14, 500], text_charset(), kerning=True)
        build("inter_bold", INTER, [14, 650], text_charset(), kerning=True)
    build("icons", SYMBOLS, None, sorted(ICONS.values()), kerning=False, icon_mode=True)
