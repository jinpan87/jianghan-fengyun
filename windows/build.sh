#!/usr/bin/env bash
# 在 Linux 上组装 Windows x64 离线安装包（Electron + NSIS）
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WIN="$ROOT/windows"
OUT="${1:-/opt/cursor/artifacts/Jianghan-Setup-x64.exe}"
ELECTRON_VERSION="${ELECTRON_VERSION:-v45.8.2}"
CACHE="$WIN/.cache"
STAGE="$WIN/.stage"
PAYLOAD="$STAGE/payload"
ZIP_NAME="electron-${ELECTRON_VERSION}-win32-x64.zip"
ZIP_PATH="$CACHE/$ZIP_NAME"
URL="https://github.com/electron/electron/releases/download/${ELECTRON_VERSION}/${ZIP_NAME}"

mkdir -p "$CACHE"
rm -rf "$STAGE"
mkdir -p "$PAYLOAD"

echo "==> 构建网页资源（Electron 需相对路径）"
cd "$ROOT"
VITE_BASE=./ npm run build

echo "==> 下载 Electron ${ELECTRON_VERSION} (win32-x64)"
if [[ ! -f "$ZIP_PATH" ]]; then
  curl -L --fail --retry 4 --retry-delay 4 -o "$ZIP_PATH.partial" "$URL"
  mv "$ZIP_PATH.partial" "$ZIP_PATH"
fi

echo "==> 解压 Electron"
unzip -q -o "$ZIP_PATH" -d "$PAYLOAD"
mv "$PAYLOAD/electron.exe" "$PAYLOAD/Jianghan.exe"

echo "==> 写入游戏应用"
rm -rf "$PAYLOAD/resources/default_app.asar"
mkdir -p "$PAYLOAD/resources/app/www"
cp "$WIN/app/package.json" "$PAYLOAD/resources/app/"
cp "$WIN/app/main.js" "$PAYLOAD/resources/app/"
cp -a "$ROOT/dist/." "$PAYLOAD/resources/app/www/"

echo "==> 精简运行时（Canvas 游戏不需要的组件）"
rm -rf "$PAYLOAD/locales"
mkdir -p "$PAYLOAD/locales"
unzip -q -o -j "$ZIP_PATH" "locales/en-US.pak" "locales/zh-CN.pak" -d "$PAYLOAD/locales" || true
# 若 unzip 路径带前缀失败则从已解压目录拷贝
if [[ ! -f "$PAYLOAD/locales/zh-CN.pak" ]]; then
  # re-extract locales from zip into temp
  TMPL="$STAGE/locales-tmp"
  mkdir -p "$TMPL"
  unzip -q -o "$ZIP_PATH" "locales/*" -d "$STAGE/eloc"
  cp "$STAGE/eloc/locales/en-US.pak" "$STAGE/eloc/locales/zh-CN.pak" "$PAYLOAD/locales/" 2>/dev/null || true
fi
rm -f \
  "$PAYLOAD/dxcompiler.dll" \
  "$PAYLOAD/dxil.dll" \
  "$PAYLOAD/vk_swiftshader.dll" \
  "$PAYLOAD/vk_swiftshader_icd.json" \
  "$PAYLOAD/vulkan-1.dll" \
  "$PAYLOAD/ffmpeg.dll" \
  "$PAYLOAD/LICENSES.chromium.html"

echo "==> 生成图标"
python3 - <<'PY'
import struct
from pathlib import Path
w = h = 32
rows = []
for y in range(h):
    row = bytearray()
    for x in range(w):
        # BGRA deep green + gold corner
        if x < 3 or y < 3 or x >= w - 3 or y >= h - 3:
            row += bytes((0x5b, 0xa1, 0xc6, 255))
        else:
            row += bytes((0x2c, 0x3a, 0x1b, 255))
    rows.append(row)
pixels = b"".join(reversed(rows))
bih = struct.pack("<IiiHHIIiiII", 40, w, h * 2, 1, 32, 0, len(pixels), 0, 0, 0, 0)
andmask = bytes(((w + 31) // 32 * 4) * h)
image = bih + pixels + andmask
header = struct.pack("<HHH", 0, 1, 1)
entry = struct.pack("<BBBBHHII", w, h, 0, 0, 1, 32, len(image), 22)
Path("windows/icon.ico").write_bytes(header + entry + image)
PY

echo "==> 准备 NSIS 载荷目录"
rm -rf "$WIN/payload"
mv "$PAYLOAD" "$WIN/payload"

echo "==> 编译 NSIS 安装包"
cd "$WIN"
makensis -V2 installer.nsi
mkdir -p "$(dirname "$OUT")"
mv -f "$WIN/Jianghan-Setup-x64.exe" "$OUT"
ls -lh "$OUT"
echo "OK: $OUT"
