package com.jianghan.fengyun.core.map.terrain;

import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.jianghan.fengyun.core.map.HexLayout;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Landmark;
import com.jianghan.fengyun.sim.world.WorldMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 关隘的 2.5D 城门：石墙横在路口，正中是朝南的门洞和城楼，两侧有望楼。
 * 尺寸接近一座郡城，近景与城池模型同一套缩放，拉远后交给地标图标。
 */
public final class PassModels implements AutoCloseable {

    private static final VertexAttributes ATTRIBUTES = new VertexAttributes(
        new VertexAttribute(VertexAttributes.Usage.Position, 3, "a_position"),
        new VertexAttribute(VertexAttributes.Usage.Generic, 3, "a_color"));

    /** 关城比州城略宽，拉近时横在路口，能看清门洞、城楼和两侧望楼。 */
    private static final float HALF = 18f;

    private static final float LX = -0.30f;
    private static final float LY = -0.50f;
    private static final float LZ = 0.80f;
    private static final float[] STONE = {0.76f, 0.71f, 0.60f};
    private static final float[] EARTH = {0.50f, 0.41f, 0.30f};
    private static final float[] RED = {0.70f, 0.26f, 0.18f};
    private static final float[] DARK = {0.08f, 0.06f, 0.05f};
    private static final float[] WOOD = {0.38f, 0.26f, 0.16f};
    private static final float[] TILE = {0.32f, 0.33f, 0.38f};
    private static final float[] WHITE = {0.91f, 0.87f, 0.76f};

    private record Model(Mesh body, Mesh roof, float x, float y, float z) {
    }

    private final List<Model> models = new ArrayList<>();
    private final ShaderProgram shader;

    public PassModels(TerrainWorld world, Campaign campaign, HexLayout layout) {
        WorldMap map = campaign.map();
        for (Landmark mark : map.landmarks()) {
            if (mark.kind() != Landmark.Kind.PASS) {
                continue;
            }
            float x = layout.centerX(mark.hex());
            float y = layout.centerY(mark.hex());
            float top = -Float.MAX_VALUE;
            float bottom = Float.MAX_VALUE;
            for (int i = -2; i <= 2; i++) {
                for (int j = -2; j <= 2; j++) {
                    float h = world.heightAt(x + i * HALF * 0.45f, y + j * HALF * 0.32f);
                    top = Math.max(top, h);
                    bottom = Math.min(bottom, h);
                }
            }
            float depth = (top - bottom) / HALF + 0.40f;
            Builder b = new Builder(HALF);
            build(b, depth);
            models.add(new Model(b.body.toMesh(), b.roof.toMesh(), x, y, top + 0.28f));
        }
        ShaderProgram.pedantic = false;
        shader = new ShaderProgram(VERT, FRAG);
        if (!shader.isCompiled()) {
            throw new IllegalStateException("关隘着色器编译失败:\n" + shader.getLog());
        }
    }

    public void render(Camera camera, float distance, float fogNear, float fogFar, float[] fogColor) {
        float scale = CityModels.scaleFor(distance);
        if (scale < 0.03f || models.isEmpty()) {
            return;
        }
        shader.bind();
        shader.setUniformMatrix("u_proj", camera.combined);
        shader.setUniformf("u_cam", camera.position);
        shader.setUniformf("u_fogNear", fogNear);
        shader.setUniformf("u_fogFar", fogFar);
        shader.setUniformf("u_fogColor", fogColor[0], fogColor[1], fogColor[2]);
        shader.setUniformf("u_scale", scale);
        for (Model m : models) {
            shader.setUniformf("u_origin", m.x, m.y, m.z);
            shader.setUniformf("u_tint", 1f, 1f, 1f);
            m.body.render(shader, GL20.GL_TRIANGLES);
            m.roof.render(shader, GL20.GL_TRIANGLES);
        }
    }

    @Override
    public void close() {
        for (Model m : models) {
            m.body.dispose();
            m.roof.dispose();
        }
        shader.dispose();
    }

    private static void build(Builder b, float depth) {
        b.box(b.body, 0f, 0f, -depth, 2.70f, 1.28f, depth, EARTH);

        float wallH = 0.62f;
        float wallY = -0.04f;
        float thick = 0.26f;
        b.box(b.body, -0.86f, wallY, 0f, 1.02f, thick, wallH, STONE);
        b.box(b.body, 0.86f, wallY, 0f, 1.02f, thick, wallH, STONE);
        for (float x = -1.28f; x <= 1.29f; x += 0.14f) {
            if (Math.abs(x) < 0.36f) {
                continue;
            }
            b.box(b.body, x, wallY, wallH, 0.08f, thick, 0.11f, STONE);
            b.box(b.body, x, wallY, wallH + 0.11f, 0.046f, thick * 0.72f, 0.045f, WHITE);
        }

        // 两侧望楼：比城墙更高，带灰瓦歇山顶，远看也像城关。
        b.box(b.body, -1.32f, wallY, 0f, 0.40f, 0.40f, wallH + 0.28f, STONE);
        b.box(b.body, 1.32f, wallY, 0f, 0.40f, 0.40f, wallH + 0.28f, STONE);
        b.hipRoof(b.roof, -1.32f, wallY, wallH + 0.28f, 0.42f, 0.42f, 0.18f, 0.09f, 0.04f, TILE);
        b.hipRoof(b.roof, 1.32f, wallY, wallH + 0.28f, 0.42f, 0.42f, 0.18f, 0.09f, 0.04f, TILE);

        // 中央城台、券门和两层关楼。
        b.box(b.body, 0f, wallY, 0f, 0.78f, 0.46f, wallH + 0.18f, STONE);
        b.box(b.body, 0f, wallY - 0.12f, 0f, 0.34f, 0.26f, 0.36f, DARK);
        b.box(b.body, 0f, wallY - 0.24f, 0f, 0.28f, 0.07f, 0.34f, DARK);
        b.box(b.body, 0f, wallY - 0.24f, 0.34f, 0.32f, 0.07f, 0.05f, WOOD);

        float z0 = wallH + 0.18f;
        b.box(b.body, 0f, wallY, z0, 0.64f, 0.46f, 0.20f, RED);
        float z1 = z0 + 0.20f;
        b.box(b.body, 0f, wallY, z1, 0.70f, 0.18f, 0.035f, TILE);
        b.box(b.body, 0f, wallY, z1 + 0.035f, 0.46f, 0.34f, 0.18f, RED);
        b.hipRoof(b.roof, 0f, wallY, z1 + 0.215f, 0.54f, 0.40f, 0.22f, 0.12f, 0.05f, TILE);
        b.box(b.body, 0.42f, wallY - 0.08f, wallH, 0.03f, 0.03f, 0.78f, WOOD);
        b.flag(0.43f, wallY - 0.08f, wallH + 0.78f, 0.38f, 0.17f);
    }

    private static final class Buf {
        float[] a = new float[6 * 1200];
        int n;

        void vertex(float x, float y, float z, float r, float g, float b) {
            if (n + 6 > a.length) {
                a = Arrays.copyOf(a, a.length * 2);
            }
            a[n++] = x;
            a[n++] = y;
            a[n++] = z;
            a[n++] = r;
            a[n++] = g;
            a[n++] = b;
        }

        Mesh toMesh() {
            Mesh mesh = new Mesh(true, Math.max(3, n / 6), 0, ATTRIBUTES);
            mesh.setVertices(a, 0, n);
            return mesh;
        }
    }

    private static final class Builder {
        final Buf body = new Buf();
        final Buf roof = new Buf();
        final float s;

        Builder(float s) {
            this.s = s;
        }

        void tri(Buf buf, float[] p, float[] q, float[] r, float[] color, float rx, float ry, float rz) {
            float ux = q[0] - p[0];
            float uy = q[1] - p[1];
            float uz = q[2] - p[2];
            float vx = r[0] - p[0];
            float vy = r[1] - p[1];
            float vz = r[2] - p[2];
            float nx = uy * vz - uz * vy;
            float ny = uz * vx - ux * vz;
            float nz = ux * vy - uy * vx;
            float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (len < 1e-9f) {
                return;
            }
            float cx = (p[0] + q[0] + r[0]) / 3f - rx;
            float cy = (p[1] + q[1] + r[1]) / 3f - ry;
            float cz = (p[2] + q[2] + r[2]) / 3f - rz;
            if (nx * cx + ny * cy + nz * cz < 0f) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
            }
            float lit = (nx * LX + ny * LY + nz * LZ) / len;
            float k = Math.max(0.52f, Math.min(1.2f, 0.66f + 0.52f * lit));
            emit(buf, p, color, k);
            emit(buf, q, color, k);
            emit(buf, r, color, k);
        }

        private void emit(Buf buf, float[] p, float[] c, float k) {
            float z = p[2] > 0f ? p[2] * 1.5f : p[2];
            buf.vertex(p[0] * s, p[1] * s, z * s, c[0] * k, c[1] * k, c[2] * k);
        }

        void quad(Buf buf, float[] a, float[] b, float[] c, float[] d, float[] color, float rx, float ry, float rz) {
            tri(buf, a, b, c, color, rx, ry, rz);
            tri(buf, a, c, d, color, rx, ry, rz);
        }

        void box(Buf buf, float cx, float cy, float z0, float sx, float sy, float h, float[] color) {
            float x0 = cx - sx / 2f;
            float x1 = cx + sx / 2f;
            float y0 = cy - sy / 2f;
            float y1 = cy + sy / 2f;
            float z1 = z0 + h;
            float rz = z0 + h / 2f;
            float[] a = {x0, y0, z0};
            float[] b = {x1, y0, z0};
            float[] c = {x1, y1, z0};
            float[] d = {x0, y1, z0};
            float[] e = {x0, y0, z1};
            float[] f = {x1, y0, z1};
            float[] g = {x1, y1, z1};
            float[] i = {x0, y1, z1};
            quad(buf, a, b, f, e, color, cx, cy, rz);
            quad(buf, b, c, g, f, color, cx, cy, rz);
            quad(buf, c, d, i, g, color, cx, cy, rz);
            quad(buf, d, a, e, i, color, cx, cy, rz);
            quad(buf, e, f, g, i, color, cx, cy, rz);
        }

        void hipRoof(
            Buf buf, float cx, float cy, float z0, float sx, float sy,
            float h, float over, float lift, float[] color
        ) {
            float ex = sx / 2f + over;
            float ey = sy / 2f + over;
            float[] sw = {cx - ex, cy - ey, z0 + lift};
            float[] se = {cx + ex, cy - ey, z0 + lift};
            float[] ne = {cx + ex, cy + ey, z0 + lift};
            float[] nw = {cx - ex, cy + ey, z0 + lift};
            float[] ms = {cx, cy - ey, z0};
            float[] me = {cx + ex, cy, z0};
            float[] mn = {cx, cy + ey, z0};
            float[] mw = {cx - ex, cy, z0};
            float rl = Math.max(0f, (ex - ey) * 0.85f);
            float[] r1 = {cx - rl, cy, z0 + h};
            float[] r2 = {cx + rl, cy, z0 + h};
            float rz = z0 - 0.3f;
            tri(buf, sw, ms, r1, color, cx, cy, rz);
            tri(buf, ms, r2, r1, color, cx, cy, rz);
            tri(buf, ms, se, r2, color, cx, cy, rz);
            tri(buf, ne, mn, r2, color, cx, cy, rz);
            tri(buf, mn, r1, r2, color, cx, cy, rz);
            tri(buf, mn, nw, r1, color, cx, cy, rz);
            tri(buf, nw, mw, r1, color, cx, cy, rz);
            tri(buf, mw, sw, r1, color, cx, cy, rz);
            tri(buf, se, me, r2, color, cx, cy, rz);
            tri(buf, me, ne, r2, color, cx, cy, rz);
            float[] under = {0.28f, 0.20f, 0.14f};
            float uz = z0 - 0.002f;
            float[] usw = {sw[0], sw[1], uz};
            float[] use = {se[0], se[1], uz};
            float[] une = {ne[0], ne[1], uz};
            float[] unw = {nw[0], nw[1], uz};
            quad(body, usw, use, une, unw, under, cx, cy, uz + 1f);
        }

        void flag(float x, float y, float zTop, float length, float height) {
            float[] p = {x, y, zTop};
            float[] q = {x, y, zTop - height};
            float[] r = {x + length, y, zTop - height * 0.45f};
            tri(roof, p, q, r, new float[] {0.78f, 0.22f, 0.16f}, x, y - 1f, zTop);
            tri(roof, p, r, q, new float[] {0.78f, 0.22f, 0.16f}, x, y + 1f, zTop);
        }
    }

    private static final String VERT = """
        attribute vec3 a_position;
        attribute vec3 a_color;
        uniform mat4 u_proj;
        uniform vec3 u_cam;
        uniform vec3 u_origin;
        uniform float u_scale;
        uniform vec3 u_tint;
        varying vec3 v_color;
        varying float v_dist;
        void main() {
            vec3 p = u_origin + a_position * u_scale;
            v_color = a_color * u_tint;
            v_dist = length(p - u_cam);
            gl_Position = u_proj * vec4(p, 1.0);
        }
        """;

    private static final String FRAG = """
        #ifdef GL_ES
        precision highp float;
        #endif
        varying vec3 v_color;
        varying float v_dist;
        uniform float u_fogNear;
        uniform float u_fogFar;
        uniform vec3 u_fogColor;
        void main() {
            float fog = smoothstep(u_fogNear, u_fogFar, v_dist);
            gl_FragColor = vec4(mix(min(v_color, vec3(1.0)), u_fogColor, fog * 0.7), 1.0);
        }
        """;
}
