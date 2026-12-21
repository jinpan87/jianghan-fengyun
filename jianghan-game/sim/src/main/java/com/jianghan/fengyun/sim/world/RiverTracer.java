package com.jianghan.fengyun.sim.world;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 把一条折线描成沿「六边格格边」连续走的河道。
 * <p>
 * 做法：在单位六边格像素空间（格边长 = 1）里，折线每隔一小段取最近的格顶点，
 * 相邻两个顶点之间用广度优先搜索沿格边补齐，保证河道连续不断；
 * 每条走过的格边对应两个相邻格，输出为这两个格。
 */
final class RiverTracer {

    private static final double SQRT3 = Math.sqrt(3.0);
    private static final double STEP = 0.6;
    private static final double[] ANGLES = {30, 90, 150, 210, 270, 330};

    private RiverTracer() {
    }

    /** @param line 折线，单位格像素坐标 {x, y}（y 向下）。 */
    static List<Hex[]> trace(double[][] line) {
        List<double[]> path = new ArrayList<>();
        double[] last = null;
        for (int i = 0; i + 1 < line.length; i++) {
            double[] a = line[i];
            double[] b = line[i + 1];
            double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
            int n = Math.max(1, (int) Math.ceil(len / STEP));
            for (int k = 0; k <= n; k++) {
                double t = (double) k / n;
                double[] v = nearestVertex(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t);
                if (last == null) {
                    path.add(v);
                } else if (key(v) != key(last)) {
                    path.addAll(connect(last, v));
                }
                last = v;
            }
        }
        List<Hex[]> pairs = new ArrayList<>();
        for (int i = 0; i + 1 < path.size(); i++) {
            Hex[] pair = hexesAlongEdge(path.get(i), path.get(i + 1));
            if (pair != null) {
                pairs.add(pair);
            }
        }
        return pairs;
    }

    // ---------------------------------------------------------------- 顶点

    private static long key(double[] p) {
        long x = Math.round(p[0] * 1000.0);
        long y = Math.round(p[1] * 1000.0);
        return (x << 32) ^ (y & 0xffffffffL);
    }

    private static double[][] verticesOf(Hex h) {
        double[] c = HexMath.toPixel(h, 1.0);
        double[][] out = new double[6][2];
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(60.0 * i - 30.0);
            out[i][0] = c[0] + Math.cos(a);
            out[i][1] = c[1] + Math.sin(a);
        }
        return out;
    }

    private static double[] nearestVertex(double x, double y) {
        Hex h = HexMath.fromPixel(x, y, 1.0);
        double best = Double.MAX_VALUE;
        double[] pick = null;
        for (double[] v : verticesOf(h)) {
            double d = Math.hypot(v[0] - x, v[1] - y);
            if (d < best) {
                best = d;
                pick = v;
            }
        }
        return pick;
    }

    private static boolean isVertex(double x, double y) {
        Hex h = HexMath.fromPixel(x, y, 1.0);
        if (hasVertex(h, x, y)) {
            return true;
        }
        for (Hex n : HexMath.neighbors(h)) {
            if (hasVertex(n, x, y)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasVertex(Hex h, double x, double y) {
        for (double[] v : verticesOf(h)) {
            if (Math.abs(v[0] - x) < 1e-3 && Math.abs(v[1] - y) < 1e-3) {
                return true;
            }
        }
        return false;
    }

    private static List<double[]> vertexNeighbors(double[] p) {
        List<double[]> out = new ArrayList<>(3);
        for (double deg : ANGLES) {
            double a = Math.toRadians(deg);
            double x = p[0] + Math.cos(a);
            double y = p[1] + Math.sin(a);
            if (isVertex(x, y)) {
                out.add(new double[] {x, y});
            }
        }
        return out;
    }

    /** 沿格边从 from 走到 to，返回不含 from 的顶点序列。 */
    private static List<double[]> connect(double[] from, double[] to) {
        Map<Long, double[]> parent = new HashMap<>();
        Map<Long, double[]> nodes = new HashMap<>();
        Deque<double[]> queue = new ArrayDeque<>();
        parent.put(key(from), null);
        nodes.put(key(from), from);
        queue.add(from);
        long target = key(to);
        int guard = 0;
        while (!queue.isEmpty() && guard++ < 600) {
            double[] cur = queue.poll();
            if (key(cur) == target) {
                break;
            }
            for (double[] nb : vertexNeighbors(cur)) {
                long k = key(nb);
                if (!parent.containsKey(k)) {
                    parent.put(k, cur);
                    nodes.put(k, nb);
                    queue.add(nb);
                }
            }
        }
        List<double[]> rev = new ArrayList<>();
        double[] cur = nodes.get(target);
        while (cur != null && key(cur) != key(from)) {
            rev.add(cur);
            cur = parent.get(key(cur));
        }
        List<double[]> out = new ArrayList<>(rev.size());
        for (int i = rev.size() - 1; i >= 0; i--) {
            out.add(rev.get(i));
        }
        return out;
    }

    /** 一条格边两侧的格。 */
    private static Hex[] hexesAlongEdge(double[] u, double[] w) {
        double mx = (u[0] + w[0]) / 2.0;
        double my = (u[1] + w[1]) / 2.0;
        double dx = w[0] - u[0];
        double dy = w[1] - u[1];
        double len = Math.hypot(dx, dy);
        if (len < 1e-6) {
            return null;
        }
        double nx = -dy / len;
        double ny = dx / len;
        double off = SQRT3 / 2.0;
        Hex h1 = HexMath.fromPixel(mx + nx * off, my + ny * off, 1.0);
        Hex h2 = HexMath.fromPixel(mx - nx * off, my - ny * off, 1.0);
        if (HexMath.distance(h1, h2) != 1) {
            return null;
        }
        return new Hex[] {h1, h2};
    }
}
