package com.jianghan.fengyun.core.map.terrain;

import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.jianghan.fengyun.core.map.HexLayout;
import com.jianghan.fengyun.sim.army.WorkSite;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Hex;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 建成的军营与城寨的 2.5D 模型。渡口不画成立体驻地。 */
public final class WorksModels implements AutoCloseable {

    private static final VertexAttributes ATTRIBUTES = new VertexAttributes(
        new VertexAttribute(VertexAttributes.Usage.Position, 3, "a_position"),
        new VertexAttribute(VertexAttributes.Usage.Generic, 3, "a_color"));

    private static final float LX = -0.30f;
    private static final float LY = -0.50f;
    private static final float LZ = 0.80f;
    private static final float[] WOOD = {0.46f, 0.32f, 0.18f};
    private static final float[] CLOTH = {0.78f, 0.70f, 0.52f};
    private static final float[] EARTH = {0.50f, 0.40f, 0.28f};
    private static final float[] STONE = {0.62f, 0.56f, 0.46f};
    private static final float[] ROOF = {1f, 1f, 1f};

    private record Model(Mesh body, Mesh roof, float x, float y, float z, int rgb) {
    }

    private final TerrainWorld world;
    private final HexLayout layout;
    private final ShaderProgram shader;
    private final List<Model> models = new ArrayList<>();
    private String signature = "";

    public WorksModels(TerrainWorld world, HexLayout layout) {
        this.world = world;
        this.layout = layout;
        ShaderProgram.pedantic = false;
        shader = new ShaderProgram(VERT, FRAG);
        if (!shader.isCompiled()) {
            throw new IllegalStateException("工事着色器编译失败:\n" + shader.getLog());
        }
    }

    public void render(Camera camera, float distance, float fogNear, float fogFar, float[] fogColor, Campaign campaign) {
        sync(campaign);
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
            float r = ((m.rgb >> 16) & 0xFF) / 255f;
            float g = ((m.rgb >> 8) & 0xFF) / 255f;
            float b = (m.rgb & 0xFF) / 255f;
            shader.setUniformf("u_tint", r, g, b);
            m.roof.render(shader, GL20.GL_TRIANGLES);
        }
    }

    private void sync(Campaign campaign) {
        StringBuilder key = new StringBuilder();
        for (WorkSite site : campaign.sites()) {
            if (site.done() && site.kind().garrison() && site.durability() > 0) {
                key.append(site.kind()).append(site.hex()).append(site.factionId()).append(site.durability()).append(';');
            }
        }
        if (key.toString().equals(signature)) {
            return;
        }
        signature = key.toString();
        for (Model m : models) {
            m.body.dispose();
            m.roof.dispose();
        }
        models.clear();
        for (WorkSite site : campaign.sites()) {
            if (!site.done() || !site.kind().garrison() || site.durability() <= 0) {
                continue;
            }
            models.add(build(campaign, site));
        }
    }

    private Model build(Campaign campaign, WorkSite site) {
        Hex hex = site.hex();
        float x = layout.centerX(hex);
        float y = layout.centerY(hex);
        float z = world.heightAt(x, y) + 0.2f;
        float half = site.kind() == WorkSite.Kind.CAMP ? 12f : 14f;
        Builder b = new Builder(half);
        if (site.kind() == WorkSite.Kind.CAMP) {
            camp(b);
        } else {
            hold(b, 0.42f);
        }
        int rgb = campaign.faction(site.factionId()).colorRgb();
        return new Model(b.body.toMesh(), b.roof.toMesh(), x, y, z, rgb);
    }

    private static void camp(Builder b) {
        b.box(b.body, 0f, 0f, 0f, 1.7f, 1.5f, 0.06f, EARTH);
        for (int i = -3; i <= 3; i++) {
            b.box(b.body, i * 0.24f, -0.78f, 0.06f, 0.07f, 0.07f, 0.28f, WOOD);
            b.box(b.body, i * 0.24f, 0.78f, 0.06f, 0.07f, 0.07f, 0.28f, WOOD);
            b.box(b.body, -0.78f, i * 0.20f, 0.06f, 0.07f, 0.07f, 0.28f, WOOD);
            b.box(b.body, 0.78f, i * 0.20f, 0.06f, 0.07f, 0.07f, 0.28f, WOOD);
        }
        tent(b, -0.28f, 0.05f);
        tent(b, 0.30f, -0.08f);
        b.box(b.body, 0.55f, 0.42f, 0.06f, 0.04f, 0.04f, 0.55f, WOOD);
        b.flag(0.57f, 0.42f, 0.62f, 0.28f, 0.14f);
    }

    private static void tent(Builder b, float cx, float cy) {
        float[] a = {cx - 0.28f, cy - 0.20f, 0.06f};
        float[] c = {cx + 0.28f, cy - 0.20f, 0.06f};
        float[] d = {cx + 0.28f, cy + 0.20f, 0.06f};
        float[] e = {cx - 0.28f, cy + 0.20f, 0.06f};
        float[] top = {cx, cy, 0.38f};
        b.tri(b.body, a, c, top, CLOTH, cx, cy, 0.2f);
        b.tri(b.body, c, d, top, CLOTH, cx, cy, 0.2f);
        b.tri(b.body, d, e, top, CLOTH, cx, cy, 0.2f);
        b.tri(b.body, e, a, top, CLOTH, cx, cy, 0.2f);
    }

    private static void hold(Builder b, float wallH) {
        b.box(b.body, 0f, 0f, 0f, 1.85f, 1.65f, 0.08f, EARTH);
        float t = 0.12f;
        b.box(b.body, 0f, -0.78f, 0.08f, 1.7f, t, wallH, STONE);
        b.box(b.body, 0f, 0.78f, 0.08f, 1.7f, t, wallH, STONE);
        b.box(b.body, -0.78f, 0f, 0.08f, t, 1.5f, wallH, STONE);
        b.box(b.body, 0.78f, 0f, 0.08f, t, 1.5f, wallH, STONE);
        for (float x = -0.70f; x <= 0.70f; x += 0.28f) {
            b.box(b.body, x, -0.78f, 0.08f + wallH, 0.10f, t, 0.08f, STONE);
            b.box(b.body, x, 0.78f, 0.08f + wallH, 0.10f, t, 0.08f, STONE);
        }
        b.box(b.body, 0f, 0f, 0.08f, 0.55f, 0.42f, wallH + 0.16f, STONE);
        b.box(b.body, 0f, -0.78f, 0.08f, 0.22f, 0.16f, wallH * 0.7f, new float[] {0.10f, 0.08f, 0.06f});
        b.box(b.body, 0.62f, 0.55f, 0.08f, 0.04f, 0.04f, wallH + 0.42f, WOOD);
        b.flag(0.64f, 0.55f, wallH + 0.52f, 0.30f, 0.15f);
    }

    @Override
    public void close() {
        for (Model m : models) {
            m.body.dispose();
            m.roof.dispose();
        }
        shader.dispose();
    }

    private static final class Buf {
        float[] a = new float[6 * 800];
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

        void box(Buf buf, float cx, float cy, float z0, float sx, float sy, float h, float[] color) {
            float x0 = cx - sx / 2f;
            float x1 = cx + sx / 2f;
            float y0 = cy - sy / 2f;
            float y1 = cy + sy / 2f;
            float z1 = z0 + h;
            float[] a = {x0, y0, z0};
            float[] b = {x1, y0, z0};
            float[] c = {x1, y1, z0};
            float[] d = {x0, y1, z0};
            float[] e = {x0, y0, z1};
            float[] f = {x1, y0, z1};
            float[] g = {x1, y1, z1};
            float[] i = {x0, y1, z1};
            quad(buf, a, b, f, e, color, cx, cy, z0 + h / 2f);
            quad(buf, b, c, g, f, color, cx, cy, z0 + h / 2f);
            quad(buf, c, d, i, g, color, cx, cy, z0 + h / 2f);
            quad(buf, d, a, e, i, color, cx, cy, z0 + h / 2f);
            quad(buf, e, f, g, i, color, cx, cy, z0 + h / 2f);
        }

        void quad(Buf buf, float[] a, float[] b, float[] c, float[] d, float[] color, float rx, float ry, float rz) {
            tri(buf, a, b, c, color, rx, ry, rz);
            tri(buf, a, c, d, color, rx, ry, rz);
        }

        void flag(float x, float y, float zTop, float length, float height) {
            float[] p = {x, y, zTop};
            float[] q = {x, y, zTop - height};
            float[] r = {x + length, y, zTop - height * 0.45f};
            tri(roof, p, q, r, ROOF, x, y - 1f, zTop);
            tri(roof, p, r, q, ROOF, x, y + 1f, zTop);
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
