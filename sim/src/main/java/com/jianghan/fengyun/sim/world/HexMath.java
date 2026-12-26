package com.jianghan.fengyun.sim.world;

import java.util.ArrayList;
import java.util.List;

/**
 * 六边格纯数学：距离、邻格、像素与格坐标互转（pointy-top 平顶朝上）。
 * 公式与原 TypeScript 原型 hex.ts 保持一致。
 * 这里的像素坐标 y 向下为正；屏幕投影由渲染层负责翻转。
 */
public final class HexMath {

    private static final double SQRT3 = Math.sqrt(3.0);

    /** 六个方向，顺序与原型一致。 */
    private static final int[][] DIRS = {
        {1, 0}, {1, -1}, {0, -1}, {-1, 0}, {-1, 1}, {0, 1}
    };

    private HexMath() {
    }

    /** 轴坐标距离。 */
    public static int distance(Hex a, Hex b) {
        int dq = a.q() - b.q();
        int dr = a.r() - b.r();
        return Math.max(Math.max(Math.abs(dq), Math.abs(dr)), Math.abs(dq + dr));
    }

    public static List<Hex> neighbors(Hex h) {
        List<Hex> out = new ArrayList<>(6);
        for (int[] d : DIRS) {
            out.add(new Hex(h.q() + d[0], h.r() + d[1]));
        }
        return out;
    }

    /**
     * 从 from 看向 to 的朝向，取值 0–5，对应六个邻向。
     * 同格返回 0；不相邻时取夹角最近的邻向。
     */
    public static int direction(Hex from, Hex to) {
        int dq = to.q() - from.q();
        int dr = to.r() - from.r();
        if (dq == 0 && dr == 0) {
            return 0;
        }
        for (int i = 0; i < DIRS.length; i++) {
            if (DIRS[i][0] == dq && DIRS[i][1] == dr) {
                return i;
            }
        }
        double[] a = toPixel(from, 1.0);
        double[] b = toPixel(to, 1.0);
        double ang = Math.atan2(b[1] - a[1], b[0] - a[0]);
        int best = 0;
        double bestDiff = Double.MAX_VALUE;
        for (int i = 0; i < DIRS.length; i++) {
            Hex n = new Hex(from.q() + DIRS[i][0], from.r() + DIRS[i][1]);
            double[] p = toPixel(n, 1.0);
            double nang = Math.atan2(p[1] - a[1], p[0] - a[0]);
            double diff = Math.abs(ang - nang);
            diff = Math.min(diff, Math.PI * 2 - diff);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = i;
            }
        }
        return best;
    }

    /** 相对朝向：0 正面，1/2 右侧，3 背面，4/5 左侧。 */
    public static int relative(int facing, int toward) {
        return Math.floorMod(toward - facing, 6);
    }

    /** 格坐标转像素中心，返回 {x, y}，y 向下。 */
    public static double[] toPixel(Hex h, double size) {
        double x = size * (SQRT3 * h.q() + (SQRT3 / 2.0) * h.r());
        double y = size * (1.5 * h.r());
        return new double[] {x, y};
    }

    /** 像素转所在格坐标，y 向下。 */
    public static Hex fromPixel(double x, double y, double size) {
        double q = ((SQRT3 / 3.0) * x - (1.0 / 3.0) * y) / size;
        double r = ((2.0 / 3.0) * y) / size;
        return round(q, r);
    }

    private static Hex round(double q, double r) {
        double s = -q - r;
        long rq = Math.round(q);
        long rr = Math.round(r);
        long rs = Math.round(s);
        double qDiff = Math.abs(rq - q);
        double rDiff = Math.abs(rr - r);
        double sDiff = Math.abs(rs - s);
        if (qDiff > rDiff && qDiff > sDiff) {
            rq = -rr - rs;
        } else if (rDiff > sDiff) {
            rr = -rq - rs;
        }
        return new Hex((int) rq, (int) rr);
    }
}
