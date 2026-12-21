package com.jianghan.fengyun.core.map.terrain;

import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.jianghan.fengyun.sim.world.NavigableRivers;
import com.jianghan.fengyun.sim.world.RiverData;
import com.jianghan.fengyun.sim.world.TerrainData;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 河流带状网格：沿真实河道生成平滑的条带，贴着地表走。
 * 条带宽度在顶点着色器里按相机距离放大，所以拉远时河仍然看得见、拉近时又不显粗。
 * 顶点：位置(3) 侧向(2) 左右标记(1) 半宽(1) 沿河距离(1) 渐入(1)，共 9 个 float。
 */
final class RiverRibbons {

    static final VertexAttributes ATTRIBUTES = new VertexAttributes(
        new VertexAttribute(VertexAttributes.Usage.Position, 3, "a_position"),
        new VertexAttribute(VertexAttributes.Usage.Generic, 4, "a_river"),
        new VertexAttribute(VertexAttributes.Usage.Generic, 2, "a_flow"));

    private static final int FLOATS = 9;
    private static final int MAX_VERTICES = 30000;
    private static final float SPACING = 3f;
    private static final float LIFT = 0.45f;

    private RiverRibbons() {
    }

    static List<Mesh> build(TerrainWorld world) {
        TerrainData data = world.data();
        List<Mesh> meshes = new ArrayList<>();
        Builder b = new Builder();
        for (RiverData.River river : RiverData.china()) {
            List<float[]> pts = toWorld(world, river);
            // 入海的部分不画：按「是否在海里」切成若干段
            List<float[]> run = new ArrayList<>();
            for (float[] p : pts) {
                if (data.maskAt(lonOf(world, p[0]), latOf(world, p[1])) == TerrainData.SEA) {
                    flush(world, river, run, b, meshes);
                    run = new ArrayList<>();
                } else {
                    run.add(p);
                }
            }
            flush(world, river, run, b, meshes);
        }
        b.finish(meshes);
        return meshes;
    }

    private static void flush(
        TerrainWorld world, RiverData.River river, List<float[]> run, Builder b, List<Mesh> meshes
    ) {
        if (run.size() < 2) {
            return;
        }
        List<float[]> smooth = resample(chaikin(run), SPACING);
        if (smooth.size() < 2) {
            return;
        }
        if (b.vertexCount() + smooth.size() * 2 > MAX_VERTICES) {
            b.finish(meshes);
        }
        float hw0 = halfWidth(river, world.hexSize());
        boolean navigable = NavigableRivers.channelWidth(river) > 0;
        float widen = navigable ? 0f : widening(river);
        float along = 0f;
        int n = smooth.size();
        for (int i = 0; i < n; i++) {
            float[] p = smooth.get(i);
            float[] a = smooth.get(Math.max(0, i - 1));
            float[] c = smooth.get(Math.min(n - 1, i + 1));
            float tx = c[0] - a[0];
            float ty = c[1] - a[1];
            float len = (float) Math.hypot(tx, ty);
            if (len < 1e-5f) {
                tx = 1f;
                ty = 0f;
                len = 1f;
            }
            float px = -ty / len;
            float py = tx / len;
            if (i > 0) {
                float[] q = smooth.get(i - 1);
                along += (float) Math.hypot(p[0] - q[0], p[1] - q[1]);
            }
            // 大河各段首尾相接，不做渐入；小河的源头才渐入
            float taper = navigable ? 1f : Math.min(1f, along / 60f);
            // 大河越往下游越宽（取在这段折线上的相对位置）
            float hw = hw0 * (1f - widen * 0.5f + widen * i / (float) (n - 1));
            float z = world.heightAt(p[0], p[1]) + LIFT;
            b.vertex(p[0], p[1], z, px, py, -1f, hw, along, taper);
            b.vertex(p[0], p[1], z, px, py, 1f, hw, along, taper);
        }
        b.strip(n);
    }

    /** 主要河流：汉末就是大河、行船与渡江的依据，画成宽阔的河道。 */
    private static final Set<String> MEDIUM_RIVERS = Set.of(
        "汉水", "淮河", "湘江", "赣江", "渭河", "沅水", "嘉陵江", "岷江", "乌江", "大渡河", "雅砻江", "沁河");

    /** 一个六边格的宽度（世界单位）：河道格宽 = 水面宽，画面与格子严丝合缝。 */
    private static final float HEX_WIDTH = (float) (Math.sqrt(3.0) * 5.5);

    /** 半宽（世界单位）。大河与它占的河道格同宽，其余小河按等级。 */
    private static float halfWidth(RiverData.River river, float hexSize) {
        int channel = NavigableRivers.channelWidth(river);
        if (channel > 0) {
            return HEX_WIDTH * channel * 0.5f * 0.96f;
        }
        float base;
        if (river.rank() <= 4) {
            base = 2.8f;
        } else if (river.rank() <= 7) {
            base = 1.6f;
        } else {
            base = 1.0f;
        }
        return base;
    }

    /** 下游比上游宽多少（0 = 等宽；1 = 末端是起点的 3 倍）。 */
    private static float widening(RiverData.River river) {
        if (river.rank() <= 2) {
            return 1.0f;
        }
        return MEDIUM_RIVERS.contains(river.name()) ? 0.6f : 0.3f;
    }

    // ------------------------------------------------------------------ 折线处理

    private static List<float[]> toWorld(TerrainWorld world, RiverData.River river) {
        List<float[]> out = new ArrayList<>();
        for (double[] ll : river.points()) {
            out.add(new float[] {world.worldX(ll[0]), world.worldY(ll[1])});
        }
        return out;
    }

    private static double lonOf(TerrainWorld world, float wx) {
        TerrainData d = world.data();
        return d.lonMin() + wx / world.worldWidth() * (d.lonMax() - d.lonMin());
    }

    private static double latOf(TerrainWorld world, float wy) {
        TerrainData d = world.data();
        return d.latMax() + wy / world.worldHeight() * (d.latMax() - d.latMin());
    }

    private static List<float[]> chaikin(List<float[]> in) {
        List<float[]> cur = in;
        for (int iter = 0; iter < 2; iter++) {
            if (cur.size() < 3) {
                return cur;
            }
            List<float[]> next = new ArrayList<>(cur.size() * 2);
            next.add(cur.get(0));
            for (int i = 0; i + 1 < cur.size(); i++) {
                float[] a = cur.get(i);
                float[] b = cur.get(i + 1);
                next.add(new float[] {0.75f * a[0] + 0.25f * b[0], 0.75f * a[1] + 0.25f * b[1]});
                next.add(new float[] {0.25f * a[0] + 0.75f * b[0], 0.25f * a[1] + 0.75f * b[1]});
            }
            next.add(cur.get(cur.size() - 1));
            cur = next;
        }
        return cur;
    }

    private static List<float[]> resample(List<float[]> in, float spacing) {
        List<float[]> out = new ArrayList<>();
        float[] prev = in.get(0);
        out.add(prev);
        float carry = 0f;
        for (int i = 1; i < in.size(); i++) {
            float[] cur = in.get(i);
            float seg = (float) Math.hypot(cur[0] - prev[0], cur[1] - prev[1]);
            float pos = spacing - carry;
            while (pos <= seg) {
                float t = pos / seg;
                out.add(new float[] {prev[0] + (cur[0] - prev[0]) * t, prev[1] + (cur[1] - prev[1]) * t});
                pos += spacing;
            }
            carry = seg - (pos - spacing);
            prev = cur;
        }
        float[] last = in.get(in.size() - 1);
        float[] tail = out.get(out.size() - 1);
        if (Math.hypot(last[0] - tail[0], last[1] - tail[1]) > 0.5f) {
            out.add(last);
        }
        return out;
    }

    // ------------------------------------------------------------------ 网格累积

    private static final class Builder {
        private float[] vertices = new float[MAX_VERTICES * FLOATS];
        private short[] indices = new short[MAX_VERTICES * 3];
        private int vcount;
        private int icount;

        int vertexCount() {
            return vcount;
        }

        void vertex(float x, float y, float z, float px, float py, float side, float hw, float along, float taper) {
            int o = vcount * FLOATS;
            vertices[o] = x;
            vertices[o + 1] = y;
            vertices[o + 2] = z;
            vertices[o + 3] = px;
            vertices[o + 4] = py;
            vertices[o + 5] = side;
            vertices[o + 6] = hw;
            vertices[o + 7] = along;
            vertices[o + 8] = taper;
            vcount++;
        }

        /** 刚写入的 n 对顶点连成条带。 */
        void strip(int n) {
            int first = vcount - n * 2;
            for (int i = 0; i + 1 < n; i++) {
                int a = first + i * 2;
                indices[icount++] = (short) a;
                indices[icount++] = (short) (a + 1);
                indices[icount++] = (short) (a + 2);
                indices[icount++] = (short) (a + 1);
                indices[icount++] = (short) (a + 3);
                indices[icount++] = (short) (a + 2);
            }
        }

        void finish(List<Mesh> out) {
            if (vcount == 0) {
                return;
            }
            Mesh mesh = new Mesh(true, vcount, icount, ATTRIBUTES);
            mesh.setVertices(vertices, 0, vcount * FLOATS);
            mesh.setIndices(indices, 0, icount);
            out.add(mesh);
            vcount = 0;
            icount = 0;
        }
    }
}
