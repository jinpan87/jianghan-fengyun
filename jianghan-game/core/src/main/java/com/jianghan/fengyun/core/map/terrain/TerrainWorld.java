package com.jianghan.fengyun.core.map.terrain;

import com.badlogic.gdx.math.collision.Ray;
import com.jianghan.fengyun.sim.world.GeoProjection;
import com.jianghan.fengyun.sim.world.NavigableRivers;
import com.jianghan.fengyun.sim.world.RiverData;
import com.jianghan.fengyun.sim.world.TerrainData;
import java.util.ArrayList;
import java.util.List;

/**
 * 渲染用的世界地形：真实高程（已沿真实河道刻出河谷）、世界坐标换算、网格高度查询与射线拾取。
 * <p>
 * 世界坐标：x 向东、y 向北、z 向上，单位与六边格像素一致（格边长 = hexSize）。
 * 地图西北角在 (0, 0)，东南角在 (worldWidth, -worldHeight)，与 {@code HexLayout} 完全对齐。
 * 高度 z 为夸张后的视觉高度，真实 1 米 ≈ zPerMeter 个世界单位。
 */
public final class TerrainWorld {

    /** 渲染网格每个顶点对应的高程栅格像素数。 */
    public static final int MESH_STEP = 4;

    private static final double SQRT3 = Math.sqrt(3.0);
    /** 距图边多少个高程像素内把地势压平，让地图边缘自然收到海平面。 */
    private static final float EDGE_RAMP_PX = 36f;

    private final TerrainData data;
    private final int w;
    private final int h;
    private final float hexSize;
    private final float worldWidth;
    private final float worldHeight;
    private final float zPerMeter;
    /** 刻出河谷之后的高程（米，海为负）。 */
    private final float[] elev;
    /** 河道及两侧各 2 像素内为 true，撒树木、山石时避开。 */
    private final boolean[] riverNear;
    private final int meshCols;
    private final int meshRows;
    private final float[] meshZ;

    public TerrainWorld(float hexSize) {
        this.data = TerrainData.china();
        this.w = data.width();
        this.h = data.height();
        this.hexSize = hexSize;
        double lonSpan = data.lonMax() - data.lonMin();
        double latSpan = data.latMax() - data.latMin();
        this.worldWidth = (float) (lonSpan * SQRT3 / GeoProjection.D_LON * hexSize);
        this.worldHeight = (float) (latSpan * 1.5 / GeoProjection.D_LAT * hexSize);
        this.zPerMeter = hexSize * 0.0005f;

        this.elev = new float[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                elev[y * w + x] = data.elevationPx(x, y);
            }
        }
        this.riverNear = new boolean[w * h];
        carveRivers();

        this.meshCols = w / MESH_STEP;
        this.meshRows = h / MESH_STEP;
        this.meshZ = new float[(meshCols + 1) * (meshRows + 1)];
        buildMeshHeights();
    }

    // ------------------------------------------------------------------ 基本属性

    public TerrainData data() {
        return data;
    }

    public float hexSize() {
        return hexSize;
    }

    public float worldWidth() {
        return worldWidth;
    }

    public float worldHeight() {
        return worldHeight;
    }

    public int rasterWidth() {
        return w;
    }

    public int rasterHeight() {
        return h;
    }

    public int meshCols() {
        return meshCols;
    }

    public int meshRows() {
        return meshRows;
    }

    public float zPerMeter() {
        return zPerMeter;
    }

    /** 高程栅格（已刻河谷），行 0 为最北。 */
    float[] elevation() {
        return elev;
    }

    /** 网格顶点高度（世界 z），索引 j*(meshCols+1)+i。 */
    float meshHeight(int i, int j) {
        return meshZ[j * (meshCols + 1) + i];
    }

    // ------------------------------------------------------------------ 坐标

    public float worldX(double lon) {
        return (float) ((lon - data.lonMin()) * SQRT3 / GeoProjection.D_LON * hexSize);
    }

    public float worldY(double lat) {
        return (float) ((lat - data.latMax()) * 1.5 / GeoProjection.D_LAT * hexSize);
    }

    /** 世界坐标 → 高程栅格坐标（可为小数）。 */
    public float rasterX(float worldX) {
        return worldX / worldWidth * w - 0.5f;
    }

    public float rasterY(float worldY) {
        return -worldY / worldHeight * h - 0.5f;
    }

    /** 真实海拔（米）换算成视觉高度：3000 米以下线性，以上压缩，避免青藏高原把画面顶穿。 */
    public float zOf(float meters) {
        if (meters <= 0f) {
            return 0f;
        }
        float m = Math.min(meters, 3000f) + 0.4f * Math.max(0f, meters - 3000f);
        return m * zPerMeter;
    }

    // ------------------------------------------------------------------ 高度查询

    /** 世界坐标处的地表高度（与渲染网格一致，双线性插值）。 */
    public float heightAt(float wx, float wy) {
        float gx = wx / worldWidth * meshCols;
        float gy = -wy / worldHeight * meshRows;
        int i = (int) Math.floor(gx);
        int j = (int) Math.floor(gy);
        float tx = gx - i;
        float ty = gy - j;
        i = Math.max(0, Math.min(meshCols - 1, i));
        j = Math.max(0, Math.min(meshRows - 1, j));
        tx = Math.max(0f, Math.min(1f, gx - i));
        ty = Math.max(0f, Math.min(1f, gy - j));
        float a = meshHeight(i, j);
        float b = meshHeight(i + 1, j);
        float c = meshHeight(i, j + 1);
        float d = meshHeight(i + 1, j + 1);
        return (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty;
    }

    /** 世界坐标处是否紧挨河道。 */
    public boolean nearRiver(float wx, float wy) {
        int x = Math.max(0, Math.min(w - 1, Math.round(rasterX(wx))));
        int y = Math.max(0, Math.min(h - 1, Math.round(rasterY(wy))));
        return riverNear[y * w + x];
    }

    /** 世界坐标处是不是海。 */
    public boolean isSea(float wx, float wy) {
        int x = Math.round(rasterX(wx));
        int y = Math.round(rasterY(wy));
        return data.maskPx(x, y) == TerrainData.SEA;
    }

    /**
     * 射线与地表求交：沿射线步进找到第一个落到地表以下的点，再二分细化。
     * 没有交点时与 z=0 平面求交；射线朝上则返回 false。
     */
    public boolean pick(Ray ray, float[] out) {
        float dz = ray.direction.z;
        if (dz >= -1e-5f) {
            return false;
        }
        float maxZ = zOf(8000f);
        float tStart = Math.max(0f, (maxZ - ray.origin.z) / dz);
        float tEnd = -ray.origin.z / dz;
        if (tEnd <= tStart) {
            tStart = 0f;
        }
        int steps = 160;
        float prev = tStart;
        for (int s = 1; s <= steps; s++) {
            float t = tStart + (tEnd - tStart) * s / steps;
            float x = ray.origin.x + ray.direction.x * t;
            float y = ray.origin.y + ray.direction.y * t;
            float z = ray.origin.z + ray.direction.z * t;
            if (z <= heightAt(x, y)) {
                float lo = prev;
                float hi = t;
                for (int k = 0; k < 14; k++) {
                    float mid = (lo + hi) * 0.5f;
                    float mx = ray.origin.x + ray.direction.x * mid;
                    float my = ray.origin.y + ray.direction.y * mid;
                    float mz = ray.origin.z + ray.direction.z * mid;
                    if (mz <= heightAt(mx, my)) {
                        hi = mid;
                    } else {
                        lo = mid;
                    }
                }
                out[0] = ray.origin.x + ray.direction.x * hi;
                out[1] = ray.origin.y + ray.direction.y * hi;
                out[2] = ray.origin.z + ray.direction.z * hi;
                return true;
            }
            prev = t;
        }
        out[0] = ray.origin.x + ray.direction.x * tEnd;
        out[1] = ray.origin.y + ray.direction.y * tEnd;
        out[2] = 0f;
        return true;
    }

    // ------------------------------------------------------------------ 网格高度

    private void buildMeshHeights() {
        for (int j = 0; j <= meshRows; j++) {
            for (int i = 0; i <= meshCols; i++) {
                int cx = i * MESH_STEP;
                int cy = j * MESH_STEP;
                float sum = 0f;
                int n = 0;
                for (int dy = -2; dy < 2; dy++) {
                    for (int dx = -2; dx < 2; dx++) {
                        int x = Math.max(0, Math.min(w - 1, cx + dx));
                        int y = Math.max(0, Math.min(h - 1, cy + dy));
                        sum += Math.max(0f, elev[y * w + x]);
                        n++;
                    }
                }
                float meters = sum / n;
                float edge = Math.min(Math.min(cx, w - cx), Math.min(cy, h - cy));
                float fade = smooth01(edge / EDGE_RAMP_PX);
                meshZ[j * (meshCols + 1) + i] = zOf(meters) * fade;
            }
        }
    }

    private static float smooth01(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    // ------------------------------------------------------------------ 刻河谷

    /**
     * 让地表沿真实河道形成河谷：河道高度取附近最低点并沿水流方向单调不升，
     * 两岸以固定坡度抬起。这样河流画在谷底，不会爬坡，山区能看出峡谷。
     */
    private void carveRivers() {
        final float bankSlope = 45f;
        float[] raw = elev.clone();
        for (RiverData.River river : RiverData.china()) {
            final int channel = NavigableRivers.channelWidth(river);
            final int radius = channel >= 2 ? 14 : channel == 1 ? 10 : 8;
            List<float[]> pts = resample(river);
            if (pts.size() < 4) {
                continue;
            }
            float[] local = new float[pts.size()];
            for (int i = 0; i < local.length; i++) {
                local[i] = minAround(raw, Math.round(pts.get(i)[0]), Math.round(pts.get(i)[1]), 2);
            }
            // 判定水流方向：上游一端海拔更高
            int k = Math.max(1, local.length / 10);
            float head = 0f;
            float tail = 0f;
            for (int i = 0; i < k; i++) {
                head += local[i];
                tail += local[local.length - 1 - i];
            }
            boolean reverse = head < tail;
            float run = Float.MAX_VALUE;
            for (int n = 0; n < local.length; n++) {
                int i = reverse ? local.length - 1 - n : n;
                run = Math.min(run, local[i]);
                int cx = Math.round(pts.get(i)[0]);
                int cy = Math.round(pts.get(i)[1]);
                for (int dy = -2; dy <= 2; dy++) {
                    for (int dx = -2; dx <= 2; dx++) {
                        int x = cx + dx;
                        int y = cy + dy;
                        if (x >= 0 && y >= 0 && x < w && y < h) {
                            riverNear[y * w + x] = true;
                        }
                    }
                }
                for (int dy = -radius; dy <= radius; dy++) {
                    for (int dx = -radius; dx <= radius; dx++) {
                        int x = cx + dx;
                        int y = cy + dy;
                        if (x < 0 || y < 0 || x >= w || y >= h) {
                            continue;
                        }
                        float d = (float) Math.hypot(dx, dy);
                        if (d > radius) {
                            continue;
                        }
                        byte m = data.maskPx(x, y);
                        if (m != TerrainData.LAND) {
                            continue;
                        }
                        float bank = Math.max(0f, run + bankSlope * d);
                        int idx = y * w + x;
                        if (bank < elev[idx]) {
                            elev[idx] = bank;
                        }
                    }
                }
            }
        }
    }

    private List<float[]> resample(RiverData.River river) {
        List<float[]> out = new ArrayList<>();
        double[][] p = river.points();
        float px = (float) data.pixelX(p[0][0]);
        float py = (float) data.pixelY(p[0][1]);
        out.add(new float[] {px, py});
        for (int i = 1; i < p.length; i++) {
            float x = (float) data.pixelX(p[i][0]);
            float y = (float) data.pixelY(p[i][1]);
            float len = (float) Math.hypot(x - px, y - py);
            int n = Math.max(1, (int) Math.ceil(len / 0.8f));
            for (int s = 1; s <= n; s++) {
                float t = (float) s / n;
                out.add(new float[] {px + (x - px) * t, py + (y - py) * t});
            }
            px = x;
            py = y;
        }
        return out;
    }

    private float minAround(float[] src, int cx, int cy, int r) {
        float m = Float.MAX_VALUE;
        for (int dy = -r; dy <= r; dy++) {
            for (int dx = -r; dx <= r; dx++) {
                int x = Math.max(0, Math.min(w - 1, cx + dx));
                int y = Math.max(0, Math.min(h - 1, cy + dy));
                m = Math.min(m, src[y * w + x]);
            }
        }
        return Math.max(0f, m);
    }
}
