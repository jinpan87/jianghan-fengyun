package com.jianghan.fengyun.core.map.terrain;

import com.badlogic.gdx.graphics.Pixmap;
import com.jianghan.fengyun.sim.world.TerrainData;
import java.nio.ByteBuffer;
import java.util.stream.IntStream;

/**
 * 把真实高程烘成一张地表贴图：山岭阴影、森林、农田、荒漠、雪线、海岸与深浅海色。
 * 北在上，纹理第 0 行是最北；贴图范围与高程栅格完全一致。
 * 颜色规则按纬度、经度（干湿）、海拔与坡度决定，没有真实的植被数据，属于风格化着色。
 */
final class TerrainAlbedo {

    /** 地图外底色，与清屏色一致，边缘渐隐到它。 */
    static final float[] BACKGROUND = {0.055f, 0.075f, 0.10f};

    private static final float[] FARM_WET = {0.58f, 0.75f, 0.30f};
    private static final float[] FARM_DRY = {0.82f, 0.76f, 0.42f};
    private static final float[] DESERT = {0.88f, 0.79f, 0.54f};
    private static final float[] FOREST_WET = {0.24f, 0.52f, 0.23f};
    private static final float[] FOREST_DRY = {0.44f, 0.56f, 0.27f};
    private static final float[] GRASS = {0.60f, 0.70f, 0.34f};
    private static final float[] SAND = {0.90f, 0.80f, 0.55f};
    private static final float[] ROCK = {0.64f, 0.53f, 0.40f};
    private static final float[] ALPINE = {0.66f, 0.62f, 0.42f};
    private static final float[] SNOW = {0.96f, 0.97f, 1.00f};
    private static final float[] SEA_SHALLOW = {0.42f, 0.80f, 0.79f};
    private static final float[] SEA_MID = {0.16f, 0.50f, 0.73f};
    private static final float[] SEA_DEEP = {0.07f, 0.25f, 0.47f};
    private static final float[] LAKE = {0.30f, 0.60f, 0.80f};
    private static final float[] FOAM = {0.90f, 0.95f, 0.92f};

    private TerrainAlbedo() {
    }

    static Pixmap build(TerrainWorld world, HexCover cover, int size) {
        TerrainData data = world.data();
        final int w = world.rasterWidth();
        final int h = world.rasterHeight();
        final float[] elev = world.elevation();

        // 坡度与山影：按高程栅格预先算好，量化成字节节省内存
        final byte[] shadeB = new byte[w * h];
        final byte[] slopeB = new byte[w * h];
        computeShading(world, shadeB, slopeB);

        final float lonMin = (float) data.lonMin();
        final float lonSpan = (float) (data.lonMax() - data.lonMin());
        final float latMax = (float) data.latMax();
        final float latSpan = (float) (data.latMax() - data.latMin());
        final float ww = world.worldWidth();
        final float wh = world.worldHeight();

        Pixmap pixmap = new Pixmap(size, size, Pixmap.Format.RGBA8888);
        ByteBuffer pixels = pixmap.getPixels();
        IntStream.range(0, size).parallel().forEach(j -> {
            float[] c = new float[3];
            float[] tmp = new float[3];
            float[] cov = new float[4];
            float v = (j + 0.5f) / size;
            float fy = v * h - 0.5f;
            int y0 = (int) Math.floor(fy);
            float ty = fy - y0;
            float lat = latMax - v * latSpan;
            for (int i = 0; i < size; i++) {
                float u = (i + 0.5f) / size;
                float fx = u * w - 0.5f;
                int x0 = (int) Math.floor(fx);
                float tx = fx - x0;

                float e = bilerp(elev, w, h, x0, y0, tx, ty);
                float shade = bilerpB(shadeB, w, h, x0, y0, tx, ty) / 127.5f;
                float slope = bilerpB(slopeB, w, h, x0, y0, tx, ty) / 255f;
                float landness = maskBilerp(data, x0, y0, tx, ty, false);
                float lakeness = maskBilerp(data, x0, y0, tx, ty, true);
                float lon = lonMin + u * lonSpan;

                float nx = u * ww;
                float ny = v * wh;
                float n1 = FastNoise.fbm(nx * 0.010f, ny * 0.010f, 7, 4);
                float n2 = FastNoise.fbm(nx * 0.11f, ny * 0.11f, 19, 2);
                float grain = FastNoise.hash(i, j, 3) - 0.5f;

                cover.sample(nx, ny, cov);
                land(c, tmp, e, slope, lon, lat, n1, n2, cov);
                float s = Math.max(0.72f, Math.min(1.22f, shade));
                float lit = s * (1f + grain * 0.04f);
                c[0] *= lit;
                c[1] *= lit;
                c[2] *= lit;

                // 海与湖
                float depth = Math.max(0f, -e);
                sea(tmp, depth, grain);
                float land01 = smoothstep(0.38f, 0.62f, landness);
                float foam = smoothstep(0.28f, 0.46f, landness) * (1f - smoothstep(0.46f, 0.62f, landness));
                float ripple = 0.55f + 0.45f * FastNoise.hash(i, j, 11);
                for (int k = 0; k < 3; k++) {
                    c[k] = tmp[k] + (c[k] - tmp[k]) * land01;
                    c[k] += (FOAM[k] - c[k]) * foam * 0.72f * ripple;
                }
                float lake01 = smoothstep(0.4f, 0.6f, lakeness) * land01;
                if (lake01 > 0f) {
                    float lk = 0.9f + grain * 0.08f;
                    for (int k = 0; k < 3; k++) {
                        c[k] += (LAKE[k] * lk - c[k]) * lake01;
                    }
                }

                // 边缘渐隐
                float edge = Math.min(Math.min(u, 1f - u), Math.min(v, 1f - v));
                float fade = smoothstep(0f, 0.012f, edge);
                for (int k = 0; k < 3; k++) {
                    c[k] = BACKGROUND[k] + (c[k] - BACKGROUND[k]) * fade;
                }

                float water = Math.max(1f - land01, lake01);
                int p = (j * size + i) * 4;
                pixels.put(p, (byte) toByte(c[0]));
                pixels.put(p + 1, (byte) toByte(c[1]));
                pixels.put(p + 2, (byte) toByte(c[2]));
                pixels.put(p + 3, (byte) toByte(water));
            }
        });
        return pixmap;
    }

    // ------------------------------------------------------------------ 着色

    private static void land(
        float[] out, float[] tmp, float elev, float slope, float lon, float lat, float n1, float n2, float[] cov
    ) {
        float wet = clamp01((40f - lat) / 14f) * 0.65f + clamp01((lon - 100f) / 14f) * 0.35f;
        float dry = 1f - smoothstep(0.10f, 0.30f, wet);
        float steep = smoothstep(0.04f, 0.22f, slope);
        float high = smoothstep(2600f, 3600f, elev);

        mix(out, FARM_DRY, FARM_WET, wet);
        float field = 0.90f + 0.20f * n1;
        float ridge = 0.92f + 0.10f * (float) Math.sin((lon * 38f + lat * 11f) + n2 * 4f);
        scale(out, field * ridge);
        mix(tmp, out, DESERT, dry * 0.85f * (1f - smoothstep(1800f, 3000f, elev)));
        copy(out, tmp);

        // 森林覆盖按格子类型：森林格满覆盖，平原格只有零星，山地丘陵保持高程决定的自然样子
        float natural = forestAmount(elev, slope, lon, lat, n1);
        float hexForest = cov[HexCover.FOREST];
        float free = cov[HexCover.FREE];
        float plain = Math.max(0f, 1f - hexForest - free - cov[HexCover.SAND] - cov[HexCover.GRASS]);
        float forest = free * natural + hexForest * (0.88f + 0.12f * n2) + plain * natural * 0.12f;
        mix(tmp, FOREST_DRY, FOREST_WET, wet);
        scale(tmp, 0.9f + 0.2f * n2);
        mix(out, out, tmp, forest);
        float edge = forest * (1f - forest) * 2.4f;
        if (edge > 0.02f) {
            scale(out, 1f - 0.10f * Math.min(1f, edge));
        }

        mix(tmp, out, GRASS, cov[HexCover.GRASS] * 0.9f);
        copy(out, tmp);
        float sand = cov[HexCover.SAND];
        if (sand > 0f) {
            copy(tmp, SAND);
            scale(tmp, 0.94f + 0.12f * n2);
            mix(out, out, tmp, sand * 0.95f);
        }

        float rock = smoothstep(0.30f, 0.55f, slope + (n2 - 0.5f) * 0.12f);
        copy(tmp, ROCK);
        scale(tmp, 0.9f + 0.2f * n2);
        mix(out, out, tmp, rock * 0.85f);

        float alp = smoothstep(2900f, 3900f, elev + (n1 - 0.5f) * 400f);
        mix(tmp, ALPINE, ROCK, steep);
        mix(out, out, tmp, alp);

        float snowLine = 4900f - (lat - 30f) * 60f;
        float snow = smoothstep(snowLine, snowLine + 500f, elev + (n1 - 0.5f) * 500f);
        mix(out, out, SNOW, snow * (0.65f + 0.35f * steep));
    }

    /** 森林覆盖度 0..1：湿润、坡陡、低于林线处更密；树木模型也按它撒点。 */
    static float forestAmount(float elev, float slope, float lon, float lat, float n1) {
        float wet = wetness(lon, lat);
        float dry = 1f - smoothstep(0.10f, 0.30f, wet);
        float steep = smoothstep(0.04f, 0.22f, slope);
        float high = smoothstep(2600f, 3600f, elev);
        float forest = 0.25f + wet * 0.9f - 0.35f + steep * 0.55f + (n1 - 0.5f) * 0.9f - dry * 0.6f;
        return smoothstep(0.30f, 0.60f, clamp01(forest) * (1f - high) * (0.55f + 0.45f * steep));
    }

    static float wetness(float lon, float lat) {
        return clamp01((40f - lat) / 14f) * 0.65f + clamp01((lon - 100f) / 14f) * 0.35f;
    }

    static float smoothstepOf(float a, float b, float x) {
        return smoothstep(a, b, x);
    }

    private static void sea(float[] out, float depth, float grain) {
        float[] a = SEA_SHALLOW;
        float t = smoothstep(0f, 150f, depth);
        float t2 = smoothstep(150f, 2500f, depth);
        for (int k = 0; k < 3; k++) {
            float shallowToMid = a[k] + (SEA_MID[k] - a[k]) * t;
            float c = (shallowToMid + (SEA_DEEP[k] - shallowToMid) * t2) * (1f + grain * 0.03f);
            // 近岸浅水泛白，像三国志里的海岸浪花
            float surf = (1f - smoothstep(0f, 28f, depth)) * 0.45f;
            out[k] = c + (FOAM[k] - c) * surf;
        }
    }

    // ------------------------------------------------------------------ 山影

    private static void computeShading(TerrainWorld world, byte[] shadeB, byte[] slopeB) {
        final int w = world.rasterWidth();
        final int h = world.rasterHeight();
        final float[] elev = world.elevation();
        TerrainData data = world.data();
        final double lonPerPx = (data.lonMax() - data.lonMin()) / w;
        final double latPerPx = (data.latMax() - data.latMin()) / h;
        // 每个像素对应的实际米数（东西向随纬度缩小）
        final float vertExaggeration = 2.2f;
        // 光源：西北方、高度角约 45 度
        final float lx = -0.55f;
        final float ly = 0.55f;
        final float lz = 0.63f;
        IntStream.range(0, h).parallel().forEach(y -> {
            double lat = data.latAt(y);
            float dx = (float) (lonPerPx * 111320.0 * Math.cos(Math.toRadians(lat)));
            float dy = (float) (latPerPx * 110540.0);
            for (int x = 0; x < w; x++) {
                float e1 = Math.max(0f, elev[y * w + Math.min(w - 1, x + 1)]);
                float e0 = Math.max(0f, elev[y * w + Math.max(0, x - 1)]);
                float s1 = Math.max(0f, elev[Math.min(h - 1, y + 1) * w + x]);
                float n1 = Math.max(0f, elev[Math.max(0, y - 1) * w + x]);
                float gx = (e1 - e0) / (2f * dx);
                float gn = (n1 - s1) / (2f * dy); // 向北为正
                float slope = (float) Math.hypot(gx, gn);
                float nx = -vertExaggeration * gx;
                float ny = -vertExaggeration * gn;
                float inv = (float) (1.0 / Math.sqrt(nx * nx + ny * ny + 1.0));
                float dot = (nx * lx + ny * ly + lz) * inv;
                float shade = 1f + 0.9f * (dot - lz);
                shade = Math.max(0.72f, Math.min(1.22f, shade));
                shadeB[y * w + x] = (byte) Math.round(shade * 127.5f);
                slopeB[y * w + x] = (byte) Math.round(Math.min(1f, slope) * 255f);
            }
        });
    }

    // ------------------------------------------------------------------ 采样与小工具

    private static float bilerp(float[] a, int w, int h, int x0, int y0, float tx, float ty) {
        int xa = clampI(x0, w);
        int xb = clampI(x0 + 1, w);
        int ya = clampI(y0, h);
        int yb = clampI(y0 + 1, h);
        float top = a[ya * w + xa] * (1 - tx) + a[ya * w + xb] * tx;
        float bottom = a[yb * w + xa] * (1 - tx) + a[yb * w + xb] * tx;
        return top * (1 - ty) + bottom * ty;
    }

    private static float bilerpB(byte[] a, int w, int h, int x0, int y0, float tx, float ty) {
        int xa = clampI(x0, w);
        int xb = clampI(x0 + 1, w);
        int ya = clampI(y0, h);
        int yb = clampI(y0 + 1, h);
        float top = (a[ya * w + xa] & 0xFF) * (1 - tx) + (a[ya * w + xb] & 0xFF) * tx;
        float bottom = (a[yb * w + xa] & 0xFF) * (1 - tx) + (a[yb * w + xb] & 0xFF) * tx;
        return top * (1 - ty) + bottom * ty;
    }

    /** 海陆掩码的双线性：lake=false 取「是陆地（含湖）」的比例，lake=true 取「是湖」的比例。 */
    private static float maskBilerp(TerrainData d, int x0, int y0, float tx, float ty, boolean lake) {
        float a = maskVal(d, x0, y0, lake);
        float b = maskVal(d, x0 + 1, y0, lake);
        float c = maskVal(d, x0, y0 + 1, lake);
        float e = maskVal(d, x0 + 1, y0 + 1, lake);
        return (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + e * tx) * ty;
    }

    private static float maskVal(TerrainData d, int x, int y, boolean lake) {
        byte m = d.maskPx(x, y);
        if (lake) {
            return m == TerrainData.LAKE ? 1f : 0f;
        }
        return m == TerrainData.SEA ? 0f : 1f;
    }

    private static int clampI(int v, int n) {
        return v < 0 ? 0 : Math.min(v, n - 1);
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : Math.min(v, 1f);
    }

    private static float smoothstep(float a, float b, float x) {
        float t = clamp01((x - a) / (b - a));
        return t * t * (3f - 2f * t);
    }

    private static void mix(float[] out, float[] a, float[] b, float t) {
        for (int k = 0; k < 3; k++) {
            out[k] = a[k] + (b[k] - a[k]) * t;
        }
    }

    private static void scale(float[] c, float s) {
        c[0] *= s;
        c[1] *= s;
        c[2] *= s;
    }

    private static void copy(float[] dst, float[] src) {
        dst[0] = src[0];
        dst[1] = src[1];
        dst[2] = src[2];
    }

    private static int toByte(float v) {
        int i = Math.round(v * 255f);
        return i < 0 ? 0 : Math.min(i, 255);
    }
}
