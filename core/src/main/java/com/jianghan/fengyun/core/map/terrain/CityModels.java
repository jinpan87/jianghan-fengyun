package com.jianghan.fengyun.core.map.terrain;

import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.jianghan.fengyun.core.map.HexLayout;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.CityTier;
import com.jianghan.fengyun.sim.campaign.Campaign;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * 古代城池的 2.5D 低多边形模型（近景；远景换成图标点，见 CityMarkers）：夯土台基、带垛口的方形城墙、南门城楼、四角角楼、
 * 城中大殿与成片民居，屋顶是上翘飞檐的庑殿顶。屋顶着势力色，所以易主后会变色。
 * 相机从南向北看，所以城门开在南墙，正对玩家。
 * <p>
 * 城池在世界里的尺寸固定，约占 3 格宽；拉远到一定距离后模型缩小消失，
 * 由 CityMarkers 的图标点接替。
 */
public final class CityModels implements AutoCloseable {

    private static final VertexAttributes ATTRIBUTES = new VertexAttributes(
        new VertexAttribute(VertexAttributes.Usage.Position, 3, "a_position"),
        new VertexAttribute(VertexAttributes.Usage.Generic, 3, "a_color"));

    /** 州城、郡城（以及小城）的半宽，单位：世界单位 / (六边格大小 22)。 */
    private static final float PROVINCE_HALF = 15f;
    private static final float PREFECTURE_HALF = 11f;
    private static final float SMALL_HALF = 8f;

    // 光从南偏西上方来：南面（朝向玩家）的墙和屋面都被照亮
    private static final float HEIGHT_BOOST = 1.5f;
    private static final float LX = -0.30f;
    private static final float LY = -0.50f;
    private static final float LZ = 0.80f;

    private static final float[] STONE = {0.78f, 0.73f, 0.64f};
    private static final float[] EARTH = {0.52f, 0.43f, 0.31f};
    private static final float[] RED = {0.70f, 0.27f, 0.19f};
    private static final float[] WALL_WHITE = {0.90f, 0.87f, 0.80f};
    private static final float[] DARK = {0.10f, 0.08f, 0.06f};
    private static final float[] TILE_GRAY = {0.36f, 0.37f, 0.41f};
    private static final float[] ROOF = {1f, 1f, 1f};
    private static final float[] WOOD = {0.40f, 0.28f, 0.18f};

    private record Model(Mesh body, Mesh roof, float x, float y, float z) {
    }

    private final Map<String, Model> models = new HashMap<>();
    private final ShaderProgram shader;

    public CityModels(TerrainWorld world, Campaign campaign, HexLayout layout) {
        for (City city : campaign.cities()) {
            float x = layout.centerX(city.hex());
            float y = layout.centerY(city.hex());
            float half = halfWidth(city.tier(), world.hexSize());

            // 台基取城址范围内最高点，四周再往下垫到最低点，避免悬空
            float top = -Float.MAX_VALUE;
            float bottom = Float.MAX_VALUE;
            for (int i = -2; i <= 2; i++) {
                for (int j = -2; j <= 2; j++) {
                    float h = world.heightAt(x + i * half * 0.6f, y + j * half * 0.5f);
                    top = Math.max(top, h);
                    bottom = Math.min(bottom, h);
                }
            }
            float depth = (top - bottom) / half + 0.5f;
            Builder b = new Builder(half);
            build(b, city, depth);
            models.put(city.id(), new Model(b.body.toMesh(), b.roof.toMesh(), x, y, top + 0.3f));
        }
        ShaderProgram.pedantic = false;
        shader = new ShaderProgram(VERT, FRAG);
        if (!shader.isCompiled()) {
            throw new IllegalStateException("城池着色器编译失败:\n" + shader.getLog());
        }
    }

    /** 城池的半宽（世界单位，未放大）。 */
    public static float halfWidth(CityTier tier, float hexSize) {
        float k = 1f; // 城池按世界尺寸定，约占 3 格宽
        return switch (tier) {
            case PROVINCE -> PROVINCE_HALF * k;
            case PREFECTURE -> PREFECTURE_HALF * k;
            default -> SMALL_HALF * k;
        };
    }

    /** 相机距离小于它，只显示 2.5D 城池模型；超过 MODEL_FADE_END 就只显示图标点。 */
    public static final float MODEL_FADE_START = 1000f;
    public static final float MODEL_FADE_END = 1250f;

    /** 城池模型的缩放：近处原大，拉远过程中缩小到 0（换成图标点）。 */
    public static float scaleFor(float distance) {
        return 1f - smooth(MODEL_FADE_START, MODEL_FADE_END, distance);
    }

    /** 图标点的不透明度：与模型反向，过渡段里一个淡入、一个缩小。 */
    public static float iconAlphaFor(float distance) {
        return smooth(MODEL_FADE_START - 350f, MODEL_FADE_START + 120f, distance);
    }

    private static float smooth(float a, float b, float x) {
        float t = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
        return t * t * (3f - 2f * t);
    }

    public void render(
        Camera camera, float distance, float fogNear, float fogFar, float[] fogColor, Campaign campaign
    ) {
        float scale = scaleFor(distance);
        if (scale < 0.03f) {
            return; // 太远了，只显示图标点
        }
        shader.bind();
        shader.setUniformMatrix("u_proj", camera.combined);
        shader.setUniformf("u_cam", camera.position);
        shader.setUniformf("u_fogNear", fogNear);
        shader.setUniformf("u_fogFar", fogFar);
        shader.setUniformf("u_fogColor", fogColor[0], fogColor[1], fogColor[2]);
        shader.setUniformf("u_scale", scale);
        for (City city : campaign.cities()) {
            Model m = models.get(city.id());
            if (m == null) {
                continue;
            }
            shader.setUniformf("u_origin", m.x, m.y, m.z);
            int rgb = campaign.factionColor(city.factionId());
            float r = ((rgb >> 16) & 0xFF) / 255f;
            float g = ((rgb >> 8) & 0xFF) / 255f;
            float b = (rgb & 0xFF) / 255f;
            shader.setUniformf("u_tint", 1f, 1f, 1f);
            m.body.render(shader, GL20.GL_TRIANGLES);
            shader.setUniformf("u_tint", r, g, b);
            m.roof.render(shader, GL20.GL_TRIANGLES);
        }
    }

    @Override
    public void close() {
        for (Model m : models.values()) {
            m.body.dispose();
            m.roof.dispose();
        }
        shader.dispose();
    }

    // ------------------------------------------------------------------ 城池布局
    // 以下坐标以「半宽 = 1」为单位：x 向东、y 向北、z 向上；地面在 z = 0。

    private static void build(Builder b, City city, float depth) {
        boolean province = city.tier() == CityTier.PROVINCE;
        int seed = city.id().hashCode();
        final float hx = 1.0f;
        final float hy = 0.86f;
        final float wallH = 0.30f;
        final float t = 0.12f;

        // 台基（夯土）
        b.box(b.body, 0f, 0f, -depth, 2f * (hx + 0.14f), 2f * (hy + 0.14f), depth, EARTH);

        // 城墙：四面墙 + 垛口
        b.box(b.body, 0f, -hy, 0f, 2f * hx + t, t, wallH, STONE);
        b.box(b.body, 0f, hy, 0f, 2f * hx + t, t, wallH, STONE);
        b.box(b.body, -hx, 0f, 0f, t, 2f * hy, wallH, STONE);
        b.box(b.body, hx, 0f, 0f, t, 2f * hy, wallH, STONE);
        for (float x = -hx + 0.08f; x <= hx - 0.05f; x += 0.17f) {
            if (Math.abs(x) < 0.28f) {
                continue; // 城门楼所在处不设垛口
            }
            b.box(b.body, x, -hy, wallH, 0.09f, t, 0.075f, STONE);
            b.box(b.body, x, hy, wallH, 0.09f, t, 0.075f, STONE);
            b.box(b.body, x, -hy, wallH + 0.075f, 0.05f, t * 0.7f, 0.035f, WALL_WHITE);
            b.box(b.body, x, hy, wallH + 0.075f, 0.05f, t * 0.7f, 0.035f, WALL_WHITE);
        }
        for (float y = -hy + 0.17f; y <= hy - 0.12f; y += 0.17f) {
            b.box(b.body, -hx, y, wallH, t, 0.09f, 0.075f, STONE);
            b.box(b.body, hx, y, wallH, t, 0.09f, 0.075f, STONE);
            b.box(b.body, -hx, y, wallH + 0.075f, t * 0.7f, 0.05f, 0.035f, WALL_WHITE);
            b.box(b.body, hx, y, wallH + 0.075f, t * 0.7f, 0.05f, 0.035f, WALL_WHITE);
        }

        // 四角角楼
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                pavilion(b, sx * hx, sy * hy, wallH + 0.075f, 0.17f, 1, 0.17f);
            }
        }

        // 南门：门墩 + 黑色门洞 + 城楼
        b.box(b.body, 0f, -hy, 0f, 0.50f, 0.26f, wallH + 0.07f, STONE);
        b.box(b.body, 0f, -hy - 0.02f, 0f, 0.22f, 0.28f, 0.22f, DARK);
        b.box(b.body, 0f, -hy - 0.145f, 0f, 0.16f, 0.04f, 0.21f, DARK);
        b.box(b.body, 0f, -hy - 0.145f, 0.21f, 0.20f, 0.04f, 0.035f, WOOD);
        pavilion(b, 0f, -hy, wallH + 0.07f, 0.44f, province ? 2 : 1, 0.24f);

        // 旗杆与旗帜（城门旁，州城更高）
        float poleH = province ? 0.62f : 0.46f;
        float px = 0.62f;
        float py = -hy + 0.05f;
        b.box(b.body, px, py, wallH, 0.02f, 0.02f, poleH, WOOD);
        b.flag(px, py, wallH + poleH, province ? 0.30f : 0.22f, 0.15f);

        // 城中大殿
        b.box(b.body, 0f, 0.12f, 0f, province ? 0.80f : 0.62f, province ? 0.56f : 0.46f, 0.05f, STONE);
        pavilion(b, 0f, 0.12f, 0.05f, province ? 0.58f : 0.44f, province ? 2 : 1, province ? 0.34f : 0.26f);

        // 民居：在不挡路的格子里随机放置，灰瓦白墙
        float chance = province ? 0.80f : 0.55f;
        for (float x = -0.86f; x <= 0.87f; x += 0.28f) {
            for (float y = -0.62f; y <= 0.66f; y += 0.26f) {
                if (Math.abs(x) < 0.52f && y > -0.18f && y < 0.50f) {
                    continue; // 大殿
                }
                if (Math.abs(x) < 0.16f && y < 0.12f) {
                    continue; // 城门到大殿的主路
                }
                int ix = Math.round(x * 100f);
                int iy = Math.round(y * 100f);
                if (FastNoise.hash(ix, iy, seed) > chance) {
                    continue;
                }
                float w = 0.17f + 0.07f * FastNoise.hash(ix, iy, seed + 1);
                float d = 0.12f + 0.04f * FastNoise.hash(ix, iy, seed + 2);
                float jx = (FastNoise.hash(ix, iy, seed + 3) - 0.5f) * 0.05f;
                float jy = (FastNoise.hash(ix, iy, seed + 4) - 0.5f) * 0.05f;
                float wall = 0.055f + 0.025f * FastNoise.hash(ix, iy, seed + 5);
                float roof = 0.055f + 0.03f * FastNoise.hash(ix, iy, seed + 6);
                b.box(b.body, x + jx, y + jy, 0f, w, d, wall, WALL_WHITE);
                b.hipRoof(b.body, x + jx, y + jy, wall, w, d, roof, 0.025f, 0.01f, TILE_GRAY);
            }
        }
    }

    /**
     * 一座楼阁：朱红的柱身 + 飞檐屋顶。storeys=2 时上面再叠一层，更窄更高。
     * size 为底层边长，roofH 为底层屋顶高度。
     */
    private static void pavilion(Builder b, float cx, float cy, float z0, float size, int storeys, float roofH) {
        float h1 = size * 0.36f;
        float w = size * 0.82f;
        b.box(b.body, cx, cy, z0, w, w * 0.62f, h1, RED);
        float eave = size * 0.20f;
        b.hipRoof(b.roof, cx, cy, z0 + h1, w, w * 0.62f, roofH * 0.55f, eave, size * 0.07f, ROOF);
        if (storeys >= 2) {
            float z1 = z0 + h1 + roofH * 0.55f * 0.55f;
            float w2 = w * 0.68f;
            float h2 = size * 0.30f;
            b.box(b.body, cx, cy, z1, w2, w2 * 0.62f, h2, RED);
            b.hipRoof(b.roof, cx, cy, z1 + h2, w2, w2 * 0.62f, roofH * 0.62f, eave * 0.85f, size * 0.07f, ROOF);
        }
    }

    // ------------------------------------------------------------------ 几何构建

    /** 一堆顶点（位置 + 已算好光照的颜色），最后变成一个 Mesh。 */
    private static final class Buf {
        float[] a = new float[6 * 2000];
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

        /** 一个三角形，法线按参考点（模型内部一点）翻成朝外，再按光照着色。 */
        void tri(
            Buf buf, float[] p, float[] q, float[] r, float[] color,
            float rx, float ry, float rz
        ) {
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
            // 竖向放大 1.5 倍：从斜上方看，楼阁才不会被压扁
            float z = p[2] > 0f ? p[2] * HEIGHT_BOOST : p[2];
            buf.vertex(p[0] * s, p[1] * s, z * s, c[0] * k, c[1] * k, c[2] * k);
        }

        void quad(Buf buf, float[] a, float[] b, float[] c, float[] d, float[] color, float rx, float ry, float rz) {
            tri(buf, a, b, c, color, rx, ry, rz);
            tri(buf, a, c, d, color, rx, ry, rz);
        }

        /** 长方体（不画底面）。sx、sy 为边长，h 为高，(cx,cy) 是底面中心。 */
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
            quad(buf, a, b, f, e, color, cx, cy, rz); // 南
            quad(buf, b, c, g, f, color, cx, cy, rz); // 东
            quad(buf, c, d, i, g, color, cx, cy, rz); // 北
            quad(buf, d, a, e, i, color, cx, cy, rz); // 西
            quad(buf, e, f, g, i, color, cx, cy, rz); // 顶
        }

        /**
         * 四坡屋顶（庑殿顶），四角微微上翘成飞檐。(cx,cy,z0) 是檐口中心，
         * sx≥sy 为柱身尺寸，over 为出檐，h 为屋脊高，lift 为檐角上翘量。
         */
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
            // 屋面下的檐底（深色），从下面看时不透空
            float[] under = {0.28f, 0.20f, 0.14f};
            float uz = z0 - 0.002f;
            float[] usw = {sw[0], sw[1], uz};
            float[] use = {se[0], se[1], uz};
            float[] une = {ne[0], ne[1], uz};
            float[] unw = {nw[0], nw[1], uz};
            quad(body, usw, use, une, unw, under, cx, cy, uz + 1f);
        }

        /** 垂直的小旗：三角形，染势力色。 */
        void flag(float x, float y, float zTop, float length, float height) {
            float[] p = {x, y, zTop};
            float[] q = {x, y, zTop - height};
            float[] r = {x + length, y, zTop - height * 0.45f};
            tri(roof, p, q, r, ROOF, x, y - 1f, zTop);
            tri(roof, p, r, q, ROOF, x, y + 1f, zTop);
        }
    }

    // ------------------------------------------------------------------ 着色器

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
