#!/usr/bin/env python3
"""Bake original officer portraits and troop sprites for 江汉风云.

Painted busts: three-quarter view, directional light, layered costume.
Original drawings generated here — not photos, screenshots, or copies of
commercial game art or television stills.
"""

from __future__ import annotations

import hashlib
import math
import re
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageEnhance

ROOT = Path(__file__).resolve().parents[1]
SCENARIO = ROOT / "sim/src/main/java/com/jianghan/fengyun/sim/campaign/JianghanScenario.java"
PORTRAIT_DIR = ROOT / "core/src/main/resources/portraits"
SPRITE_DIR = ROOT / "core/src/main/resources/sprites"

SIZE = 256
SS = 2
W = SIZE * SS
SPRITE_SS = 3

INK = (22, 16, 14)
BLACK = (28, 22, 18)
GREY = (198, 198, 194)
METAL = (168, 174, 180)
SILVER = (222, 226, 232)
DARK_METAL = (78, 82, 88)
RED = (176, 42, 34)
FAIR = (232, 196, 162)
MID = (210, 160, 118)
TAN = (176, 126, 90)
WHITE = (244, 240, 232)


def rgb(hex_color: int) -> tuple[int, int, int]:
    return ((hex_color >> 16) & 255, (hex_color >> 8) & 255, hex_color & 255)


SPECIAL = {
    "p_guanyu": dict(skin=rgb(0xC4533F), beard="long", beard_c=BLACK, head="band",
                     head_c=rgb(0x2E7D4F), robe=rgb(0x2E7D4F), face=1.02, brow=1.55, narrow=True),
    "p_zhangfei": dict(skin=rgb(0x4A372E), beard="bushy", beard_c=BLACK, head="band",
                       head_c=rgb(0x20201F), robe=rgb(0x35384A), face=1.14, brow=2.2, round_eyes=True),
    "p_zhugeliang": dict(skin=FAIR, beard="goatee", beard_c=BLACK, head="scarf",
                         head_c=rgb(0xE8ECEF), robe=rgb(0x9FB2BE), face=0.88, brow=0.8, fan=True),
    "p_zhaoyun": dict(skin=FAIR, beard="none", beard_c=BLACK, head="helm",
                      head_c=SILVER, robe=rgb(0xEDEEEF), face=0.94, brow=1.0, plume=True, armor=True),
    "p_machao": dict(skin=FAIR, beard="none", beard_c=BLACK, head="helm",
                     head_c=SILVER, robe=rgb(0xE6E6E0), face=0.96, brow=1.15, plume=True, armor=True),
    "p_xiahoudun": dict(skin=MID, beard="short", beard_c=BLACK, head="helm",
                        head_c=DARK_METAL, robe=rgb(0x5A5348), face=1.05, brow=1.75, patch=True, armor=True),
    "p_xuchu": dict(skin=TAN, beard="bushy", beard_c=BLACK, head="cap",
                    head_c=rgb(0x3A3A3A), robe=rgb(0x55402F), face=1.14, brow=1.95),
    "p_zhangliao": dict(skin=MID, beard="short", beard_c=BLACK, head="helm",
                        head_c=METAL, robe=rgb(0x4A5560), face=1.0, brow=1.35, plume=True, armor=True),
    "p_xunyu": dict(skin=FAIR, beard="goatee", beard_c=BLACK, head="guan",
                    head_c=rgb(0x1E2338), robe=rgb(0x4B6BA8), face=0.90, brow=0.8, narrow=True),
    "p_zhouyu": dict(skin=FAIR, beard="mustache", beard_c=BLACK, head="guan",
                     head_c=rgb(0x3A1D1D), robe=rgb(0xB5482F), face=0.92, brow=0.9),
    "p_lusu": dict(skin=MID, beard="short", beard_c=BLACK, head="guan",
                   head_c=rgb(0x22302A), robe=rgb(0x7A4B2E), face=1.08, brow=1.0),
    "p_huanggai": dict(skin=TAN, beard="long", beard_c=GREY, head="helm",
                       head_c=DARK_METAL, robe=rgb(0x4A3A2A), face=1.04, brow=1.5, armor=True, aged=True),
    "p_ganning": dict(skin=TAN, beard="mustache", beard_c=BLACK, head="band",
                      head_c=rgb(0xC0392B), robe=rgb(0x2D4F63), face=1.0, brow=1.5),
    "p_taishici": dict(skin=MID, beard="mustache", beard_c=BLACK, head="helm",
                       head_c=METAL, robe=rgb(0x4A4036), face=0.98, brow=1.3, plume=True, armor=True),
    "p_lvmeng": dict(skin=MID, beard="mustache", beard_c=BLACK, head="helm",
                     head_c=DARK_METAL, robe=rgb(0x3E4A58), face=0.98, brow=1.2, armor=True),
    "p_luxun": dict(skin=FAIR, beard="none", beard_c=BLACK, head="scarf",
                    head_c=rgb(0x3E5C76), robe=rgb(0x5B7C99), face=0.90, brow=0.8),
    "p_mizhu": dict(skin=FAIR, beard="short", beard_c=BLACK, head="guan",
                    head_c=rgb(0x6E3B1F), robe=rgb(0xA9772F), face=1.10, brow=0.9),
    "p_caoren": dict(skin=MID, beard="mustache", beard_c=BLACK, head="helm",
                     head_c=METAL, robe=rgb(0x4A4038), face=1.02, brow=1.4, plume=True, armor=True),
    "p_yujin": dict(skin=MID, beard="short", beard_c=BLACK, head="helm",
                    head_c=DARK_METAL, robe=rgb(0x3E4450), face=1.0, brow=1.3, armor=True),
    "p_manchong": dict(skin=FAIR, beard="goatee", beard_c=BLACK, head="guan",
                       head_c=rgb(0x24283B), robe=rgb(0x4A5568), face=0.92, brow=0.9),
    "p_caocao": dict(skin=MID, beard="short", beard_c=BLACK, head="guan",
                     head_c=rgb(0x1A2030), robe=rgb(0x3A4A78), face=0.98, brow=1.25, narrow=True),
    "p_liubei": dict(skin=FAIR, beard="mustache", beard_c=BLACK, head="guan",
                     head_c=rgb(0x2A3320), robe=rgb(0x6A7A48), face=1.02, brow=0.9),
    "p_sunce": dict(skin=FAIR, beard="none", beard_c=BLACK, head="helm",
                    head_c=SILVER, robe=rgb(0xB44A32), face=0.96, brow=1.1, plume=True, armor=True),
    "p_lvbu": dict(skin=MID, beard="none", beard_c=BLACK, head="helm",
                   head_c=rgb(0xC0A050), robe=rgb(0x6A3030), face=1.04, brow=1.35, plume=True, armor=True),
    "p_huangyueying": dict(skin=FAIR, beard="none", beard_c=BLACK, head="hair",
                           head_c=rgb(0x2A2218), robe=rgb(0xC4B07A), face=0.90, brow=0.7, female=True),
    "p_yuanshao": dict(skin=FAIR, beard="short", beard_c=BLACK, head="guan",
                       head_c=rgb(0x3A2A18), robe=rgb(0x8A6A32), face=1.00, brow=1.0),
    "p_gongsunzan": dict(skin=MID, beard="mustache", beard_c=BLACK, head="helm",
                         head_c=SILVER, robe=rgb(0xD8D4C8), face=1.00, brow=1.2, armor=True, plume=True),
    "p_yuanshu": dict(skin=FAIR, beard="mustache", beard_c=BLACK, head="guan",
                      head_c=rgb(0x4A3018), robe=rgb(0xA87830), face=1.04, brow=0.95),
    "p_lijue": dict(skin=TAN, beard="bushy", beard_c=BLACK, head="helm",
                    head_c=DARK_METAL, robe=rgb(0x4A3830), face=1.08, brow=1.6, armor=True),
    "p_mateng": dict(skin=TAN, beard="short", beard_c=BLACK, head="helm",
                     head_c=METAL, robe=rgb(0x6A4A32), face=1.04, brow=1.3, armor=True),
    "p_zhangyang": dict(skin=MID, beard="mustache", beard_c=BLACK, head="helm",
                        head_c=METAL, robe=rgb(0x4A5048), face=1.00, brow=1.2, armor=True),
    "p_liubiao": dict(skin=FAIR, beard="short", beard_c=GREY, head="guan",
                      head_c=rgb(0x2A3038), robe=rgb(0x5A6A58), face=1.02, brow=0.85, aged=True),
    "p_liuyao": dict(skin=MID, beard="mustache", beard_c=BLACK, head="guan",
                     head_c=rgb(0x2A2830), robe=rgb(0x4A5870), face=0.98, brow=1.0),
    "p_kongrong": dict(skin=FAIR, beard="goatee", beard_c=GREY, head="guan",
                       head_c=rgb(0x243040), robe=rgb(0x6A7A90), face=0.94, brow=0.75, aged=True),
    "p_gongsundu": dict(skin=MID, beard="short", beard_c=BLACK, head="helm",
                        head_c=DARK_METAL, robe=rgb(0x3E4450), face=1.02, brow=1.25, armor=True),
    "p_liuzhang": dict(skin=FAIR, beard="none", beard_c=BLACK, head="guan",
                       head_c=rgb(0x303848), robe=rgb(0x6A7890), face=1.06, brow=0.7),
    "p_taoqian": dict(skin=FAIR, beard="long", beard_c=GREY, head="guan",
                      head_c=rgb(0x3A3428), robe=rgb(0x6A5A40), face=1.00, brow=0.85, aged=True),
    "p_yanbaihu": dict(skin=TAN, beard="bushy", beard_c=BLACK, head="band",
                       head_c=rgb(0x5A3020), robe=rgb(0x4A3A28), face=1.10, brow=1.6),
    "p_wanglang": dict(skin=FAIR, beard="goatee", beard_c=BLACK, head="guan",
                       head_c=rgb(0x2A3040), robe=rgb(0x5A6880), face=0.94, brow=0.8),
    "p_zhanglu": dict(skin=FAIR, beard="short", beard_c=BLACK, head="scarf",
                      head_c=rgb(0xD8C878), robe=rgb(0x8A7840), face=0.96, brow=0.85),
    "p_cao_0": dict(skin=MID, beard="mustache", beard_c=BLACK, head="helm",
                    head_c=METAL, robe=rgb(0x4A5560), face=0.98, brow=1.15, armor=True),
    "p_cao_1": dict(skin=TAN, beard="short", beard_c=BLACK, head="helm",
                    head_c=DARK_METAL, robe=rgb(0x4A4038), face=1.02, brow=1.3, armor=True),
    "p_cao_2": dict(skin=MID, beard="mustache", beard_c=BLACK, head="helm",
                    head_c=METAL, robe=rgb(0x3E4854), face=1.00, brow=1.35, armor=True, plume=True),
    "p_cao_3": dict(skin=TAN, beard="bushy", beard_c=BLACK, head="cap",
                    head_c=rgb(0x2A2A2A), robe=rgb(0x4A3828), face=1.12, brow=1.9),
    "p_cao_4": dict(skin=MID, beard="short", beard_c=BLACK, head="helm",
                    head_c=METAL, robe=rgb(0x4A4038), face=1.04, brow=1.25, armor=True),
    "p_cao_5": dict(skin=FAIR, beard="none", beard_c=BLACK, head="scarf",
                    head_c=rgb(0xD0D8E0), robe=rgb(0x6A7A98), face=0.90, brow=0.75),
    "p_cao_6": dict(skin=MID, beard="mustache", beard_c=BLACK, head="helm",
                    head_c=METAL, robe=rgb(0x44505C), face=0.98, brow=1.3, armor=True),
    "p_cao_7": dict(skin=TAN, beard="short", beard_c=BLACK, head="helm",
                    head_c=DARK_METAL, robe=rgb(0x4A4030), face=1.02, brow=1.4, armor=True, plume=True),
    "p_liu_3": dict(skin=MID, beard="mustache", beard_c=BLACK, head="helm",
                    head_c=DARK_METAL, robe=rgb(0x4A4038), face=1.02, brow=1.45, armor=True),
    "p_liu_4": dict(skin=TAN, beard="long", beard_c=GREY, head="helm",
                    head_c=METAL, robe=rgb(0x5A4A38), face=1.02, brow=1.4, armor=True, aged=True),
    "p_liu_5": dict(skin=TAN, beard="short", beard_c=BLACK, head="scarf",
                    head_c=rgb(0xC8B898), robe=rgb(0x6A5A48), face=1.12, brow=1.1),
    "p_liu_6": dict(skin=FAIR, beard="goatee", beard_c=BLACK, head="guan",
                    head_c=rgb(0x2A2838), robe=rgb(0x5A4A68), face=0.94, brow=0.9, narrow=True),
    "p_zhouyu": dict(skin=FAIR, beard="mustache", beard_c=BLACK, head="guan",
                     head_c=rgb(0x3A1D1D), robe=rgb(0xB5482F), face=0.92, brow=0.9),
    "p_sun_5": dict(skin=FAIR, beard="short", beard_c=GREY, head="guan",
                    head_c=rgb(0x2A2830), robe=rgb(0x5A5048), face=1.00, brow=0.8, aged=True),
    "p_simayi": dict(skin=FAIR, beard="short", beard_c=BLACK, head="guan",
                     head_c=rgb(0x1A2030), robe=rgb(0x3A4458), face=0.96, brow=1.05, narrow=True),
    "p_jiaxu": dict(skin=MID, beard="goatee", beard_c=BLACK, head="guan",
                    head_c=rgb(0x242830), robe=rgb(0x4A4858), face=0.94, brow=0.95, narrow=True),
    "p_xushu": dict(skin=MID, beard="short", beard_c=BLACK, head="scarf",
                    head_c=rgb(0xC8D0D4), robe=rgb(0x5A6870), face=0.98, brow=1.0),
}


def look_of(pid: str, war: int, intel: int, pol: int) -> dict:
    if pid in SPECIAL:
        look = dict(SPECIAL[pid])
        look.setdefault("armor", look.get("head") == "helm")
        return look
    h = int(hashlib.md5(pid.encode("utf-8")).hexdigest()[:8], 16)
    skins = [FAIR, MID, TAN]
    warrior = war + 70 >= intel + pol
    heads = ["helm", "cap", "helm"] if warrior else ["guan", "scarf"]
    beards = ["none", "mustache", "short", "goatee", "long", "bushy" if warrior else "short"]
    head = heads[(h // 3) % len(heads)]
    if head == "helm":
        head_c = METAL if (h // 9) % 2 == 0 else DARK_METAL
    elif head == "scarf":
        head_c = rgb(0xDCE3E8)
    elif head == "guan":
        head_c = rgb(0x252A3A)
    else:
        head_c = rgb(0x3A3A3A)
    robe = rgb(0x4A5560) if warrior else rgb(0x6A5A40)
    return dict(
        skin=skins[h % 3], beard=beards[(h // 5) % 6], beard_c=BLACK, head=head, head_c=head_c,
        robe=robe, face=0.92 + (h % 7) * 0.03, brow=1.0 + (0.4 if warrior else 0),
        armor=head == "helm", plume=head == "helm" and h % 4 == 0,
    )


def shade(color, k):
    return tuple(max(0, min(255, int(c * k))) for c in color[:3])


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def blank():
    return np.zeros((W, W, 4), dtype=np.float32)


def to_image(arr: np.ndarray) -> Image.Image:
    return Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGBA")


def paint_background(arr, robe):
    yy, xx = np.mgrid[0:W, 0:W]
    cx, cy = W * 0.50, W * 0.46
    r = np.sqrt(((xx - cx) / (W * 0.62)) ** 2 + ((yy - cy) / (W * 0.70)) ** 2)
    base = np.array(shade(robe, 0.22), dtype=np.float32)
    glow = np.array(mix(robe, (210, 190, 150), 0.18), dtype=np.float32)
    t = np.clip(1.15 - r, 0, 1)[..., None]
    rgb_bg = base * (1 - t) + glow * t
    arr[..., :3] = rgb_bg
    arr[..., 3] = 255
    vig = np.clip((r - 0.55) / 0.7, 0, 1)[..., None]
    arr[..., :3] *= 1 - 0.38 * vig


def stamp_ellipse(arr, cx, cy, rx, ry, color, alpha=1.0, light=True, flatten=0.0):
    yy, xx = np.mgrid[0:W, 0:W]
    nx = (xx - cx) / max(rx, 1)
    ny = (yy - cy) / max(ry, 1)
    d = nx * nx + ny * ny
    mask = d <= 1.05
    nz = np.sqrt(np.clip(1.0 - np.minimum(d, 1.0), 0, 1))
    # three-quarter: light from upper left, far side darker
    ndot = np.clip(-0.42 * nx - 0.58 * ny + 0.70 * nz, 0, 1)
    lit = 0.46 + 0.54 * ndot if light else np.ones_like(ndot)
    if flatten:
        lit = lit * (1 - flatten * np.clip(nx, 0, 1))
    edge = np.clip((1.05 - d) / 0.08, 0, 1)
    col = np.array(color[:3], dtype=np.float32)
    src = col * lit[..., None]
    a = (alpha * edge * mask)[..., None]
    arr[..., :3] = arr[..., :3] * (1 - a) + src * a
    arr[..., 3] = np.maximum(arr[..., 3], (a[..., 0] * 255))


def overlay_draw(base: Image.Image) -> tuple[Image.Image, ImageDraw.ImageDraw]:
    layer = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    return layer, ImageDraw.Draw(layer, "RGBA")


def paste(base: Image.Image, layer: Image.Image) -> Image.Image:
    return Image.alpha_composite(base, layer)


def xy(x, y):
    return x * W / 100.0, (100.0 - y) * W / 100.0


def draw_eye(draw, cx, cy, look, side):
    if look.get("patch") and side < 0:
        draw.ellipse([cx - 16, cy - 11, cx + 16, cy + 11], fill=(18, 14, 12, 255))
        draw.polygon([(cx - 18, cy + 2), (cx + 4, cy - 46), (cx + 16, cy + 2)], fill=(18, 14, 12, 230))
        return
    ew, eh = (16, 5.5) if look.get("narrow") else ((12, 10) if look.get("round_eyes") else (15, 7))
    if side > 0:
        ew *= 0.90
    tilt = -2 if look.get("narrow") else 0
    sclera = (236, 230, 220, 255) if look["skin"][0] > 90 else (210, 200, 188, 255)
    draw.ellipse([cx - ew, cy - eh + tilt, cx + ew, cy + eh], fill=sclera)
    iris = (78, 52, 30) if look["skin"][0] > 180 else (52, 34, 22)
    draw.ellipse([cx - 5.6, cy - 5.2, cx + 5.6, cy + 5.4], fill=iris + (255,))
    draw.ellipse([cx - 2.5, cy - 2.5, cx + 2.5, cy + 2.5], fill=(16, 12, 10, 255))
    draw.ellipse([cx + 1.0, cy - 2.8, cx + 3.1, cy - 0.7], fill=(250, 248, 242, 230))
    draw.arc([cx - ew, cy - eh - 1, cx + ew, cy + eh], 200, 340, fill=(32, 22, 18, 230), width=2)
    draw.arc([cx - ew, cy - eh, cx + ew, cy + eh + 1], 20, 160, fill=(32, 22, 18, 160), width=1)


def draw_beard(draw, look, cx, mouth_y, rx):
    beard = look["beard"]
    col = look["beard_c"] + (255,)
    hair = look["beard_c"]
    if beard == "none":
        return
    if beard == "mustache":
        draw.polygon([(cx, mouth_y - 6), (cx - 22, mouth_y + 2), (cx - 10, mouth_y - 8)], fill=col)
        draw.polygon([(cx, mouth_y - 6), (cx + 22, mouth_y + 2), (cx + 10, mouth_y - 8)], fill=col)
    elif beard == "goatee":
        draw.polygon([(cx - 12, mouth_y + 4), (cx + 12, mouth_y + 4), (cx, mouth_y + 28)], fill=col)
        draw.polygon([(cx, mouth_y - 6), (cx - 20, mouth_y + 1), (cx - 9, mouth_y - 8)], fill=col)
        draw.polygon([(cx, mouth_y - 6), (cx + 20, mouth_y + 1), (cx + 9, mouth_y - 8)], fill=col)
    elif beard == "short":
        draw.pieslice([cx - rx * 0.72, mouth_y - 18, cx + rx * 0.72, mouth_y + 40], 8, 172, fill=col)
    elif beard == "long":
        draw.polygon([
            (cx - rx * 0.86, mouth_y - 36), (cx + rx * 0.86, mouth_y - 36),
            (cx + 18, mouth_y + 124), (cx, mouth_y + 156), (cx - 18, mouth_y + 124),
        ], fill=col)
        for i in range(9):
            x0 = cx - 16 + i * 4
            draw.line([(x0, mouth_y + 8), (x0 + (i - 4) * 0.8, mouth_y + 132)], fill=shade(hair, 1.18) + (80,), width=2)
        draw.polygon([(cx, mouth_y - 8), (cx - 22, mouth_y), (cx - 10, mouth_y - 10)], fill=col)
        draw.polygon([(cx, mouth_y - 8), (cx + 22, mouth_y), (cx + 10, mouth_y - 10)], fill=col)
    elif beard == "bushy":
        draw.ellipse([cx - rx * 0.92, mouth_y - 22, cx + rx * 0.92, mouth_y + 52], fill=col)
        draw.polygon([(cx, mouth_y - 8), (cx - 24, mouth_y + 1), (cx - 10, mouth_y - 10)], fill=col)
        draw.polygon([(cx, mouth_y - 8), (cx + 24, mouth_y + 1), (cx + 10, mouth_y - 10)], fill=col)


def draw_headgear(draw, look, cx, top, rx):
    head = look["head"]
    hc = look["head_c"]
    hair = BLACK
    if look.get("female") or head == "hair":
        draw.ellipse([cx - rx - 10, top - 18, cx + rx + 12, top + 58], fill=hair + (255,))
        draw.polygon([(cx - rx - 6, top + 36), (cx - rx - 22, top + 128), (cx - rx + 12, top + 96)], fill=hair + (255,))
        draw.polygon([(cx + rx + 2, top + 36), (cx + rx + 24, top + 132), (cx + rx - 10, top + 96)], fill=hair + (255,))
        draw.ellipse([cx - 22, top - 22, cx + 24, top + 18], fill=hair + (255,))
        return
    if head == "guan":
        draw.ellipse([cx - rx - 4, top - 8, cx + rx + 6, top + 36], fill=BLACK + (255,))
        draw.rounded_rectangle([cx - 34, top - 18, cx + 34, top + 22], radius=6, fill=hc + (255,))
        draw.rectangle([cx - 24, top - 34, cx + 24, top - 8], fill=shade(hc, 1.18) + (255,))
        draw.rectangle([cx - 48, top + 4, cx + 48, top + 12], fill=(214, 176, 64, 255))
        draw.rectangle([cx - rx - 4, top + 28, cx - rx + 8, top + 78], fill=hc + (255,))
        draw.rectangle([cx + rx - 8, top + 28, cx + rx + 4, top + 78], fill=hc + (255,))
    elif head == "helm":
        draw.pieslice([cx - rx - 20, top - 42, cx + rx + 20, top + 78], 180, 360, fill=hc + (255,))
        draw.rectangle([cx - rx - 18, top + 18, cx + rx + 18, top + 36], fill=hc + (255,))
        draw.rectangle([cx - rx - 16, top + 10, cx + rx + 16, top + 24], fill=shade(hc, 0.72) + (255,))
        draw.ellipse([cx - 22, top - 38, cx + 14, top - 16], fill=tuple(min(255, c + 40) for c in hc) + (180,))
        if look.get("plume"):
            draw.polygon([(cx - 8, top - 36), (cx + 8, top - 36), (cx, top - 74)], fill=RED + (255,))
        draw.rectangle([cx - rx - 16, top + 22, cx - rx + 4, top + 78], fill=shade(hc, 0.82) + (255,))
        draw.rectangle([cx + rx - 4, top + 22, cx + rx + 16, top + 78], fill=shade(hc, 0.82) + (255,))
    elif head == "scarf":
        draw.ellipse([cx - rx - 8, top - 22, cx + rx + 8, top + 36], fill=hc + (255,))
        draw.ellipse([cx - 28, top - 30, cx + 22, top + 6], fill=shade(hc, 0.88) + (255,))
        draw.polygon([(cx + rx, top + 12), (cx + rx + 22, top + 72), (cx + rx - 8, top + 52)], fill=shade(hc, 0.9) + (255,))
        draw.polygon([(cx - rx, top + 12), (cx - rx - 20, top + 70), (cx - rx + 8, top + 52)], fill=shade(hc, 0.9) + (255,))
    elif head == "band":
        draw.ellipse([cx - rx - 6, top - 16, cx + rx + 8, top + 36], fill=hair + (255,))
        draw.rectangle([cx - rx - 4, top + 14, cx + rx + 6, top + 28], fill=look["head_c"] + (255,))
        draw.polygon([(cx + rx, top + 16), (cx + rx + 26, top + 30), (cx + rx + 10, top + 50)], fill=look["head_c"] + (255,))
        draw.ellipse([cx - 18, top - 26, cx + 20, top + 4], fill=hair + (255,))
    else:
        draw.ellipse([cx - rx - 6, top - 16, cx + rx + 8, top + 36], fill=hair + (255,))
        draw.rectangle([cx - 30, top - 4, cx + 30, top + 8], fill=look["head_c"] + (255,))
        draw.rectangle([cx - 22, top - 16, cx + 22, top - 2], fill=look["head_c"] + (255,))


def paint_portrait(look: dict) -> Image.Image:
    arr = blank()
    paint_background(arr, look["robe"])
    img = to_image(arr)

    # three-quarter bust: face slightly right of center, smaller than the old icon heads
    cx = W * 0.53
    face_cy = W * 0.42
    rx = 78 * look["face"]
    ry = 98
    skin = look["skin"]
    robe = look["robe"]

    body, draw = overlay_draw(img)
    # shoulders / robe
    draw.polygon([
        (W * 0.06, W), (W * 0.16, W * 0.64), (W * 0.36, W * 0.58),
        (W * 0.70, W * 0.58), (W * 0.90, W * 0.66), (W * 0.96, W),
    ], fill=robe + (255,))
    draw.polygon([(W * 0.06, W), (W * 0.18, W * 0.70), (W * 0.30, W * 0.74), (W * 0.22, W)], fill=shade(robe, 0.72) + (255,))
    draw.polygon([(W * 0.96, W), (W * 0.88, W * 0.72), (W * 0.76, W * 0.74), (W * 0.84, W)], fill=shade(robe, 0.78) + (255,))
    if look.get("armor"):
        metal = SILVER if look["head_c"][0] > 180 else METAL
        draw.ellipse([W * 0.08, W * 0.68, W * 0.34, W * 0.86], fill=metal + (255,))
        draw.ellipse([W * 0.68, W * 0.68, W * 0.94, W * 0.86], fill=shade(metal, 0.88) + (255,))
        draw.pieslice([W * 0.34, W * 0.70, W * 0.70, W * 0.92], 200, 340, fill=shade(metal, 0.8) + (255,))
        for i in range(4):
            y = W * 0.78 + i * 8
            draw.arc([W * 0.38, y, W * 0.66, y + 16], 200, 340, fill=shade(metal, 0.6) + (180,), width=2)
    else:
        inner = tuple(min(255, c + 80) for c in robe)
        draw.polygon([(W * 0.40, W * 0.68), (W * 0.62, W * 0.68), (W * 0.51, W * 0.86)], fill=inner + (255,))
    img = paste(img, body)

    # neck
    neck = blank()
    stamp_ellipse(neck, cx - 2, face_cy + ry * 0.72, 26, 28, shade(skin, 0.86), light=True)
    img = paste(img, to_image(neck))

    hair = blank()
    if not look.get("female") and look["head"] != "hair":
        stamp_ellipse(hair, cx, face_cy - 18, rx + 8, ry * 0.72, BLACK, light=True)
        img = paste(img, to_image(hair))

    # ears
    ears = blank()
    stamp_ellipse(ears, cx - rx * 0.92, face_cy + 6, 16, 26, shade(skin, 0.92))
    stamp_ellipse(ears, cx + rx * 0.78, face_cy + 8, 12, 20, shade(skin, 0.84))
    img = paste(img, to_image(ears))

    face = blank()
    stamp_ellipse(face, cx, face_cy, rx, ry, skin, flatten=0.18)
    img = paste(img, to_image(face))

    feat, d = overlay_draw(img)
    eye_y = face_cy - 4
    eye_dx = 30 * look["face"]
    brow_col = look["beard_c"] + (255,)
    for side in (-1, 1):
        ex = cx + side * eye_dx - (3 if side > 0 else 0)
        by = eye_y - 16
        thick = 3.2 * look["brow"]
        lift = 6 if look.get("narrow") else 2
        d.polygon([
            (ex - 16, by + 2), (ex + 16, by - lift),
            (ex + 16, by - lift + thick), (ex - 16, by + 2 + thick),
        ], fill=brow_col)
        draw_eye(d, ex, eye_y, look, side)

    nx = cx + 3
    d.polygon([(nx - 5, eye_y + 8), (nx + 6, eye_y + 8), (nx + 2, eye_y + 28)], fill=shade(skin, 0.86) + (200,))
    d.ellipse([nx - 8, eye_y + 24, nx + 1, eye_y + 31], fill=shade(skin, 0.72) + (180,))
    d.ellipse([nx + 1, eye_y + 24, nx + 10, eye_y + 31], fill=shade(skin, 0.70) + (180,))
    blush = mix(skin, (180, 70, 60), 0.28) + (70,)
    d.ellipse([cx - rx * 0.70, face_cy + 18, cx - rx * 0.28, face_cy + 34], fill=blush)
    d.ellipse([cx + rx * 0.22, face_cy + 20, cx + rx * 0.58, face_cy + 34], fill=blush)
    if look.get("aged"):
        wr = shade(skin, 0.72) + (140,)
        d.arc([cx - 28, face_cy - 46, cx + 28, face_cy - 22], 200, 340, fill=wr, width=2)
        d.line([(cx - 34, eye_y + 12), (cx - 40, eye_y + 24)], fill=wr, width=2)
        d.line([(cx + 30, eye_y + 12), (cx + 36, eye_y + 24)], fill=wr, width=2)

    mouth_y = face_cy + 42
    if look["beard"] in ("none", "mustache", "goatee"):
        d.arc([cx - 12, mouth_y - 4, cx + 14, mouth_y + 8], 20, 160, fill=shade(skin, 0.55) + (230,), width=2)
    draw_beard(d, look, cx, mouth_y, rx)
    img = paste(img, feat)

    gear, g = overlay_draw(img)
    draw_headgear(g, look, cx, face_cy - ry + 8, rx)
    img = paste(img, gear)

    if look.get("fan"):
        fan, f = overlay_draw(img)
        for i in range(6):
            a = math.radians(-38 + i * 14)
            ox = W * 0.78 + 16 * math.sin(a)
            oy = W * 0.78 - 28 * math.cos(a)
            f.ellipse([ox - 7, oy - 22, ox + 7, oy + 10], fill=(242, 240, 232, 255))
        f.rectangle([W * 0.78, W * 0.80, W * 0.80, W * 0.96], fill=INK + (255,))
        img = paste(img, fan)

    img = img.filter(ImageFilter.SMOOTH)
    img = ImageEnhance.Color(img).enhance(1.08)
    img = ImageEnhance.Contrast(img).enhance(1.06)
    # subtle canvas grain
    grain = np.array(img).astype(np.int16)
    rng = np.random.default_rng(abs(hash(look.get("head_c"))) % (2**32))
    noise = rng.integers(-6, 7, size=grain.shape[:2], dtype=np.int16)
    grain[..., 0] = np.clip(grain[..., 0] + noise, 0, 255)
    grain[..., 1] = np.clip(grain[..., 1] + noise, 0, 255)
    grain[..., 2] = np.clip(grain[..., 2] + noise, 0, 255)
    img = Image.fromarray(grain.astype(np.uint8), "RGBA")
    return img.resize((SIZE, SIZE), Image.Resampling.LANCZOS)


def troop_sprite(kind: str) -> Image.Image:
    s = 64 * SPRITE_SS
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")
    k = SPRITE_SS

    def e(box, fill):
        d.ellipse([v * k for v in box], fill=fill)

    def r(box, fill):
        d.rectangle([v * k for v in box], fill=fill)

    def poly(pts, fill):
        d.polygon([(x * k, y * k) for x, y in pts], fill=fill)

    skin = (230, 188, 148, 255)
    cloth = (78, 86, 72, 255)
    metal = (176, 180, 186, 255)
    wood = (102, 70, 40, 255)
    dark = (32, 26, 20, 255)
    outline = (18, 14, 12, 255)

    def soldier(x, y, helm=True):
        r((x + 6, y + 18, x + 18, y + 36), outline)
        r((x + 7, y + 19, x + 17, y + 35), cloth)
        e((x + 6, y + 8, x + 18, y + 20), outline)
        e((x + 7, y + 9, x + 17, y + 19), skin)
        if helm:
            e((x + 6, y + 6, x + 18, y + 14), metal)
        r((x + 8, y + 35, x + 12, y + 48), outline)
        r((x + 13, y + 35, x + 17, y + 48), outline)

    if kind == "cavalry":
        e((4, 30, 50, 52), outline)
        e((6, 32, 48, 50), (110, 74, 42, 255))
        poly([(44, 34), (60, 26), (52, 40), (44, 40)], (110, 74, 42, 255))
        r((12, 48, 16, 62), wood)
        r((34, 48, 38, 62), wood)
        soldier(18, 2)
        r((42, 6, 45, 40), wood)
        poly([(41, 6), (46, 6), (43.5, 1)], metal)
    elif kind == "spear":
        soldier(18, 8)
        r((40, 2, 44, 60), wood)
        poly([(38, 8), (46, 8), (42, 0)], metal)
        e((8, 24, 22, 42), (128, 112, 70, 255))
    elif kind == "archer":
        soldier(16, 8, helm=False)
        r((18, 14, 30, 18), (70, 54, 36, 255))
        d.arc([34 * k, 12 * k, 58 * k, 50 * k], 250, 110, fill=wood, width=3 * k)
        r((44, 14, 47, 48), (214, 204, 176, 255))
    elif kind == "siege":
        r((6, 30, 58, 46), outline)
        r((8, 32, 56, 44), wood)
        e((10, 42, 24, 56), dark)
        e((40, 42, 54, 56), dark)
        r((16, 16, 48, 34), (122, 86, 48, 255))
        r((28, 6, 36, 20), metal)
        r((12, 22, 52, 26), shade(wood[:3], 0.7) + (255,))
        soldier(22, 0)
    else:
        soldier(20, 8)
        e((8, 22, 24, 42), outline)
        e((9, 23, 23, 41), (128, 112, 70, 255))
        r((40, 14, 44, 44), wood)

    return img.resize((64, 64), Image.Resampling.LANCZOS)


def parse_named() -> list[tuple[str, int, int, int]]:
    text = SCENARIO.read_text(encoding="utf-8")
    rows = []
    for m in re.finditer(
        r'named\("([^"]+)",\s*"[^"]+",\s*(\d+),\s*(\d+),\s*(\d+),\s*(\d+)',
        text,
    ):
        rows.append((m.group(1), int(m.group(3)), int(m.group(4)), int(m.group(5))))
    return rows


def main() -> None:
    PORTRAIT_DIR.mkdir(parents=True, exist_ok=True)
    SPRITE_DIR.mkdir(parents=True, exist_ok=True)
    named = parse_named()
    if not named:
        raise SystemExit("no named officers found")
    for pid, war, intel, pol in named:
        paint_portrait(look_of(pid, war, intel, pol)).save(PORTRAIT_DIR / f"{pid}.png")
    for kind in ("cavalry", "infantry", "spear", "archer", "siege"):
        troop_sprite(kind).save(SPRITE_DIR / f"troop-{kind}.png")
    print(f"portraits {len(named)} -> {PORTRAIT_DIR}")
    print(f"sprites 5 -> {SPRITE_DIR}")


if __name__ == "__main__":
    main()
