package com.jianghan.fengyun.sim.world;

/** 两个相邻格之间的边。a 与 b 按 (q, r) 排序后保存，无向边唯一。 */
public record MapEdge(Hex a, Hex b, EdgeKind kind) {

    public MapEdge {
        if (HexMath.distance(a, b) != 1) {
            throw new IllegalArgumentException("边的两端必须相邻: " + a + " / " + b);
        }
        if (compare(a, b) > 0) {
            Hex t = a;
            a = b;
            b = t;
        }
    }

    static int compare(Hex a, Hex b) {
        int c = Integer.compare(a.q(), b.q());
        return c != 0 ? c : Integer.compare(a.r(), b.r());
    }
}
