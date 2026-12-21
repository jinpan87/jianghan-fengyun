#!/usr/bin/env python3
"""
把真实的地形数据烘焙成游戏用的紧凑文件（只在更新数据时运行，游戏运行时不需要联网）。

数据来源（均可自由使用，发行时需在致谢里注明）：
  - 高程：AWS Terrain Tiles（Mapzen terrarium 格式，来源 SRTM / GMTED / ETOPO1 等）
  - 海陆、湖泊、河流：Natural Earth（公共领域）

输出到 sim/src/main/resources/map/ ：
  china_terrain.bin.gz  头 + int16 高程(米，海为负) + uint8 掩码(0 陆 1 海 2 湖)
  china_rivers.txt      每行：等级<TAB>名称<TAB>经度,纬度;经度,纬度;...

范围：东经 97–126°、北纬 18–43°。
用法：python tools/bake_china_terrain.py
"""
import concurrent.futures
import gzip
import io
import json
import math
import os
import struct
import urllib.request

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

LON0, LON1 = 97.0, 126.0
LAT0, LAT1 = 18.0, 43.0
ZOOM = 7
STEP = 360.0 / (256 * 2 ** ZOOM)          # 约 0.011°，和 z7 瓦片分辨率一致
W = int(round((LON1 - LON0) / STEP))
H = int(round((LAT1 - LAT0) / STEP))

ROOT = os.path.dirname(os.path.abspath(__file__))
CACHE = os.path.join(ROOT, "cache")
OUT = os.path.normpath(os.path.join(ROOT, "..", "sim", "src", "main", "resources", "map"))
TILE_URL = "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png"


def lon_to_tx(lon):
    return (lon + 180.0) / 360.0 * 2 ** ZOOM


def lat_to_ty(lat):
    r = math.radians(lat)
    return (1.0 - math.log(math.tan(r) + 1.0 / math.cos(r)) / math.pi) / 2.0 * 2 ** ZOOM


def fetch_tile(x, y):
    path = os.path.join(CACHE, "tiles", f"{ZOOM}_{x}_{y}.png")
    if not os.path.exists(path):
        os.makedirs(os.path.dirname(path), exist_ok=True)
        for attempt in range(4):
            try:
                with urllib.request.urlopen(TILE_URL.format(z=ZOOM, x=x, y=y), timeout=60) as r:
                    data = r.read()
                with open(path, "wb") as f:
                    f.write(data)
                break
            except Exception:
                if attempt == 3:
                    raise
    img = np.asarray(Image.open(path).convert("RGB"), dtype=np.float32)
    return img[..., 0] * 256.0 + img[..., 1] + img[..., 2] / 256.0 - 32768.0


def build_dem():
    x0, x1 = int(lon_to_tx(LON0)) - 1, int(lon_to_tx(LON1)) + 1
    y0, y1 = int(lat_to_ty(LAT1)) - 1, int(lat_to_ty(LAT0)) + 1
    print(f"tiles x {x0}..{x1}  y {y0}..{y1}")
    coords = [(x, y) for y in range(y0, y1 + 1) for x in range(x0, x1 + 1)]
    mosaic = np.zeros(((y1 - y0 + 1) * 256, (x1 - x0 + 1) * 256), dtype=np.float32)
    with concurrent.futures.ThreadPoolExecutor(8) as ex:
        for (x, y), tile in zip(coords, ex.map(lambda c: fetch_tile(*c), coords)):
            mosaic[(y - y0) * 256:(y - y0 + 1) * 256, (x - x0) * 256:(x - x0 + 1) * 256] = tile
    # 重投影：等经纬度网格 <- Web Mercator 马赛克（双线性）
    lons = LON0 + (np.arange(W) + 0.5) * STEP
    lats = LAT1 - (np.arange(H) + 0.5) * STEP
    px = (lon_to_tx(lons) - x0) * 256.0 - 0.5
    lat_r = np.radians(lats)
    py = ((1.0 - np.log(np.tan(lat_r) + 1.0 / np.cos(lat_r)) / math.pi) / 2.0 * 2 ** ZOOM - y0) * 256.0 - 0.5
    ix = np.clip(np.floor(px).astype(int), 0, mosaic.shape[1] - 2)
    iy = np.clip(np.floor(py).astype(int), 0, mosaic.shape[0] - 2)
    fx = (px - ix)[None, :]
    fy = (py - iy)[:, None]
    a = mosaic[iy][:, ix]
    b = mosaic[iy][:, ix + 1]
    c = mosaic[iy + 1][:, ix]
    d = mosaic[iy + 1][:, ix + 1]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


# ---------------------------------------------------------------------------
# 汉末（约公元 200 年）与现代的地理差异。
# 现代数据是底图，这里只改「那时候明显不一样」的几处大地貌，坐标为 (经度, 纬度)。
# 依据历史地理学界的通行结论（谭其骧《中国历史地图集》等），属于近似复原，不是精确测绘。
# ---------------------------------------------------------------------------

# 现在是陆地、汉末还是海的地方：渤海湾西岸与黄河三角洲、苏北海岸、长江口喇叭口、上海、珠江三角洲
HAN_SEA = [
    # 渤海湾西岸（天津、唐山一带的海岸比现在靠内约 30~60 公里）
    [(117.5, 37.9), (117.5, 39.05), (117.9, 39.35), (118.3, 39.6), (119.5, 39.6), (119.5, 37.9)],
    # 黄河三角洲：今东营一带当时还没有形成，海岸在利津附近
    [(118.35, 38.3), (118.35, 37.55), (118.7, 37.25), (119.4, 37.25), (119.4, 38.3)],
    # 苏北海岸（范公堤一线）、长江口喇叭口（扬州、泰州以东皆是江海）、上海当时还是海
    [(119.7, 34.45), (120.05, 33.45), (120.2, 32.9), (120.0, 32.55), (119.75, 32.4), (119.9, 32.2),
     (120.2, 31.95), (120.5, 31.75), (120.75, 31.65), (121.0, 31.35), (121.0, 30.8),
     (122.6, 30.8), (122.6, 34.45)],
    # 珠江三角洲：番禺（今广州）当时就在海边
    [(113.0, 22.8), (113.55, 22.95), (113.75, 22.8), (114.2, 22.7), (114.2, 21.5), (112.9, 21.5)],
]

# 汉末有、今天已经消失或缩小的大泽（按湖处理）
HAN_LAKES = [
    [(114.6, 37.65), (115.05, 37.65), (115.1, 37.3), (114.65, 37.25)],                  # 大陆泽（巨鹿泽）
    [(115.85, 35.85), (116.25, 35.85), (116.35, 35.45), (115.95, 35.25), (115.8, 35.5)],  # 大野泽（巨野泽）
    [(113.85, 34.78), (114.1, 34.78), (114.1, 34.62), (113.85, 34.62)],                  # 圃田泽（官渡之北）
    [(112.55, 30.45), (113.3, 30.45), (113.5, 30.2), (113.15, 29.95), (112.7, 30.0)],    # 云梦泽残部（江汉平原）
    [(116.1, 29.1), (116.6, 29.1), (116.8, 29.5), (116.5, 29.8), (116.15, 29.55)],       # 彭蠡泽（鄱阳湖前身，偏北）
]

# 东汉黄河（王景治河后的河道）：由荥阳向东北，经濮阳、聊城、禹城，在千乘（今利津附近）入海。
# 今天的黄河走的是后来（1855 年）才形成的河道，所以现代数据里 114°E 以东的那一段要去掉。
HAN_YELLOW_RIVER = [
    (113.55, 34.93), (113.9, 35.02), (114.3, 35.28), (114.65, 35.52), (115.05, 35.72),
    (115.5, 35.92), (115.9, 36.15), (116.2, 36.5), (116.6, 36.95), (117.3, 37.25),
    (118.0, 37.5), (118.35, 37.62), (118.6, 37.85),
]
YELLOW_KEEP_WEST_OF = 113.55

# 汉末淮河自己入海（今天淮河下游改道入长江、入洪泽湖）。现代数据只到安徽中部，下游由此补上。
HAN_HUAI_LOWER = [
    (116.52, 32.50), (116.9, 32.62), (117.2, 32.96), (117.38, 32.93), (117.88, 33.15),
    (118.4, 33.12), (118.65, 33.2), (119.0, 33.5), (119.25, 33.78), (119.6, 34.1), (119.95, 34.25),
]


def draw_han_polys(draw_target_image, polys, scale):
    d = ImageDraw.Draw(draw_target_image)
    for poly in polys:
        pts = [((lon - LON0) / STEP * scale, (LAT1 - lat) / STEP * scale) for lon, lat in poly]
        d.polygon(pts, fill=255)


def to_px(lon, lat):
    return ((lon - LON0) / STEP, (LAT1 - lat) / STEP)


def draw_polygons(draw, geometry, value):
    polys = [geometry["coordinates"]] if geometry["type"] == "Polygon" else geometry["coordinates"]
    for poly in polys:
        for i, ring in enumerate(poly):
            pts = [to_px(p[0], p[1]) for p in ring]
            if len(pts) >= 3:
                draw.polygon(pts, fill=value if i == 0 else 0)


def in_box(lon, lat, pad=0.5):
    return LON0 - pad <= lon <= LON1 + pad and LAT0 - pad <= lat <= LAT1 + pad


def load_geojson(name):
    with open(os.path.join(CACHE, name + ".geojson"), encoding="utf-8") as f:
        return json.load(f)["features"]


def build_masks():
    scale = 3  # 超采样，让海岸线更平滑
    land = Image.new("L", (W * scale, H * scale), 0)
    d = ImageDraw.Draw(land)
    for feat in load_geojson("ne_10m_land"):
        g = feat["geometry"]
        polys = [g["coordinates"]] if g["type"] == "Polygon" else g["coordinates"]
        for poly in polys:
            ring = poly[0]
            if not any(in_box(p[0], p[1], 2) for p in ring[::20]):
                continue
            for i, r in enumerate(poly):
                pts = [((p[0] - LON0) / STEP * scale, (LAT1 - p[1]) / STEP * scale) for p in r]
                d.polygon(pts, fill=255 if i == 0 else 0)
    # 汉末的海岸线：把今天已是陆地、当时还是海的地方挖掉
    d = ImageDraw.Draw(land)
    for poly in HAN_SEA:
        d.polygon([((lon - LON0) / STEP * scale, (LAT1 - lat) / STEP * scale) for lon, lat in poly], fill=0)
    land = np.asarray(land.resize((W, H), Image.BOX), dtype=np.float32) / 255.0

    lake = Image.new("L", (W * scale, H * scale), 0)
    d = ImageDraw.Draw(lake)
    for feat in load_geojson("ne_10m_lakes"):
        g = feat["geometry"]
        if g is None or feat["properties"].get("featurecla") == "Reservoir":
            continue  # 水库是现代才有的，三国时代没有
        polys = [g["coordinates"]] if g["type"] == "Polygon" else g["coordinates"]
        for poly in polys:
            if not any(in_box(p[0], p[1], 1) for p in poly[0][::10]):
                continue
            for i, r in enumerate(poly):
                pts = [((p[0] - LON0) / STEP * scale, (LAT1 - p[1]) / STEP * scale) for p in r]
                d.polygon(pts, fill=255 if i == 0 else 0)
    lake = np.asarray(lake.resize((W, H), Image.BOX), dtype=np.float32) / 255.0
    # 汉末大泽：先模糊再取阈值，把多边形的棱角磨圆，看起来像天然湖泊
    han = Image.new("L", (W, H), 0)
    draw_han_polys(han, HAN_LAKES, 1)
    han = np.asarray(han.filter(ImageFilter.GaussianBlur(5)), dtype=np.float32) / 255.0
    lake = np.maximum(lake, (han >= 0.35).astype(np.float32))
    return land, lake


def build_rivers():
    lines = []
    ranks = {}
    for feat in load_geojson("ne_10m_rivers_lake_centerlines_scale_rank"):
        p = feat["properties"]
        g = feat["geometry"]
        if g is None:
            continue
        rank = int(p.get("scalerank", 10))
        name = p.get("name_zh") or p.get("name") or ""
        parts = [g["coordinates"]] if g["type"] == "LineString" else g["coordinates"]
        for part in parts:
            # 只保留盒内的连续片段
            seg = []
            for lon, lat in part:
                if in_box(lon, lat, 0.0):
                    seg.append((lon, lat))
                else:
                    if len(seg) >= 2:
                        lines.append((rank, name, seg))
                    seg = []
            if len(seg) >= 2:
                lines.append((rank, name, seg))
    lines = apply_han_rivers(lines)
    for r, _, _ in lines:
        ranks[r] = ranks.get(r, 0) + 1
    print("river scalerank counts:", dict(sorted(ranks.items())))
    return lines


def apply_han_rivers(lines):
    """黄河改走东汉河道；淮河下游改为自己入海。其余河流沿用现代河道。"""
    out = []
    joint = None  # 现代黄河被截断处：东汉河道要从这里接出去
    for rank, name, seg in lines:
        if name == "黄河":
            # 黄河是天下的大河，等级提到 2，与长江同为「大河」
            kept = []
            for lon, lat in seg:
                if lon <= YELLOW_KEEP_WEST_OF:
                    kept.append((lon, lat))
                    if lon > 112.0 and (joint is None or lon > joint[0]):
                        joint = (lon, lat)
                else:
                    if len(kept) >= 2:
                        out.append((2, name, kept))
                    kept = []
            if len(kept) >= 2:
                out.append((2, name, kept))
            continue
        out.append((rank, name, seg))
    # 接上东汉黄河：起点取现代河道在 113.55°E 附近的终点
    start = joint if joint is not None else (YELLOW_KEEP_WEST_OF - 0.2, 34.93)
    out.append((2, "黄河", [start] + HAN_YELLOW_RIVER))
    out.append((7, "淮河", list(HAN_HUAI_LOWER)))
    # 汉末长江口是个大喇叭口，江水一直流到扬州以东才入海；现代数据在扬州就断了，这里接到海里
    out.append((1, "长江", [(119.6063, 32.1969), (119.85, 32.25), (120.1, 32.15)]))
    return out


def main():
    os.makedirs(OUT, exist_ok=True)
    print(f"grid {W}x{H}, step {STEP:.5f}")
    dem = build_dem()
    land, lake = build_masks()
    is_land = land >= 0.5
    is_lake = (lake >= 0.5) & is_land
    elev = dem.copy()
    # 陆地不低于 0；海洋至少 -1（DEM 与海岸线略有出入处）
    elev[is_land] = np.maximum(elev[is_land], 0.0)
    elev[~is_land] = np.minimum(elev[~is_land], -1.0)
    mask = np.zeros((H, W), dtype=np.uint8)
    mask[~is_land] = 1
    mask[is_lake] = 2
    elev16 = np.clip(np.round(elev), -32000, 32000).astype("<i2")

    buf = io.BytesIO()
    buf.write(b"JHT1")
    buf.write(struct.pack("<ii4f", W, H, LON0, LAT0, LON1, LAT1))
    buf.write(elev16.tobytes())
    buf.write(mask.tobytes())
    with gzip.open(os.path.join(OUT, "china_terrain.bin.gz"), "wb", compresslevel=9) as f:
        f.write(buf.getvalue())

    rivers = build_rivers()
    with open(os.path.join(OUT, "china_rivers.txt"), "w", encoding="utf-8", newline="\n") as f:
        for rank, name, seg in rivers:
            f.write(f"{rank}\t{name}\t" + ";".join(f"{x:.4f},{y:.4f}" for x, y in seg) + "\n")
    print("land %.1f%%, lake px %d, min %d max %d" % (is_land.mean() * 100, is_lake.sum(), elev16.min(), elev16.max()))
    print("river lines:", len(rivers))
    print("size:", os.path.getsize(os.path.join(OUT, "china_terrain.bin.gz")) // 1024, "KB")


if __name__ == "__main__":
    main()
