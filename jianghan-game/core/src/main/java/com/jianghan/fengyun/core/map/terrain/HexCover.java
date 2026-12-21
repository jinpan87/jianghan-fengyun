package com.jianghan.fengyun.core.map.terrain;

import com.jianghan.fengyun.sim.world.Terrain;
import com.jianghan.fengyun.sim.world.WorldMap;

/**
 * 把六边格的逻辑地形翻译成地表的「植被覆盖」，让画面和格子类型一致：
 * 森林格满是树木，沙地格是黄沙，草原格是草甸，平原格只有零星树木；山地、丘陵、山道等保持由高程决定的自然样子。
 * 采样时在光标点周围取 7 个点平均，格与格之间的颜色是柔和过渡而不是硬边。
 */
final class HexCover {

    private static final double SQRT3 = Math.sqrt(3.0);

    /** out 的下标。 */
    static final int FOREST = 0;
    static final int SAND = 1;
    static final int GRASS = 2;
    /** 保持自然地貌的比例（山地、丘陵、水域边缘等）。 */
    static final int FREE = 3;

    private static final double[][] RING = ringOffsets();

    private final float size;
    private final int cols;
    private final int rows;
    private final byte[] kind;

    HexCover(WorldMap map, float hexSize) {
        this.size = hexSize;
        this.cols = map.width();
        this.rows = map.height();
        this.kind = new byte[cols * rows];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                kind[r * cols + c] = (byte) classify(map.terrainAt(WorldMap.hexAt(c, r)));
            }
        }
    }

    private static int classify(Terrain t) {
        return switch (t) {
            case FOREST -> FOREST;
            case SAND -> SAND;
            case GRASS -> GRASS;
            case PLAIN, CITY -> 4;
            default -> FREE;
        };
    }

    /**
     * 世界位置（x 向东、y 向南为正，即贴图像素方向）处的覆盖比例，写入 out[0..3]。
     * 平原所占比例 = 1 - 四项之和。
     */
    void sample(float x, float y, float[] out) {
        out[0] = 0f;
        out[1] = 0f;
        out[2] = 0f;
        out[3] = 0f;
        float w = 1f / (RING.length + 1);
        add(x, y, w, out);
        for (double[] o : RING) {
            add((float) (x + o[0] * size), (float) (y + o[1] * size), w, out);
        }
    }

    private void add(float x, float y, float w, float[] out) {
        int k = kindAt(x, y);
        if (k < 4) {
            out[k] += w;
        }
    }

    private int kindAt(float x, float y) {
        // 与 HexMath.fromPixel 相同的立方坐标取整，但不分配对象
        double q = ((SQRT3 / 3.0) * x - (1.0 / 3.0) * y) / size;
        double r = ((2.0 / 3.0) * y) / size;
        double s = -q - r;
        long rq = Math.round(q);
        long rr = Math.round(r);
        long rs = Math.round(s);
        double dq = Math.abs(rq - q);
        double dr = Math.abs(rr - r);
        double ds = Math.abs(rs - s);
        if (dq > dr && dq > ds) {
            rq = -rr - rs;
        } else if (dr > ds) {
            rr = -rq - rs;
        }
        int row = (int) rr;
        int col = (int) (rq + Math.floorDiv(row, 2));
        if (row < 0 || row >= rows || col < 0 || col >= cols) {
            return FREE;
        }
        return kind[row * cols + col];
    }

    private static double[][] ringOffsets() {
        double[][] out = new double[6][];
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(60.0 * i + 30.0);
            out[i] = new double[] {0.5 * Math.cos(a), 0.5 * Math.sin(a)};
        }
        return out;
    }
}