package com.jianghan.fengyun.core.map.terrain;

import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.jianghan.fengyun.sim.world.TerrainData;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 地表上的低多边形模型：山峰与树木，让地图有「游戏地图」的立体感。
 * 位置由真实高程、坡度和与贴图一致的森林覆盖度决定，同样的数据永远撒出同样的结果。
 * 用平面着色（每个三角形一个颜色，光照在生成时算好），不需要法线与光照着色器。
 */
final class TerrainProps implements AutoCloseable {

    private static final VertexAttributes ATTRIBUTES = new VertexAttributes(
        new VertexAttribute(VertexAttributes.Usage.Position, 3, "a_position"),
        new VertexAttribute(VertexAttributes.Usage.Generic, 3, "a_color"));

    private static final float TREE_SPACING = 3.4f;
    private static final float PEAK_SPACING = 6.0f;
    private static final float TREE_CHUNK = 120f;
    private static final float PEAK_CHUNK = 260f;
    /** 相机距离超过它就不画树（太小看不清，省性能）。 */
    private static final float TREE_VISIBLE_DISTANCE = 2400f;

    private static final float LX = -0.50f;
    private static final float LY = 0.50f;
    private static final float LZ = 0.70f;

    private record Chunk(Mesh mesh, BoundingBox box) {
    }

    private final List<Chunk> trees = new ArrayList<>();
    private final List<Chunk> peaks = new ArrayList<>();
    private final ShaderProgram shader;

    TerrainProps(TerrainWorld world, HexCover cover, List<float[]> keepClear) {
        float scale = 1f; // 世界总尺寸固定，树和山的大小与格子大小无关
        buildPeaks(world, keepClear, scale);
        buildTrees(world, cover, keepClear, scale);
        ShaderProgram.pedantic = false;
        shader = new ShaderProgram(VERT, FRAG);
        if (!shader.isCompiled()) {
            throw new IllegalStateException("模型着色器编译失败:\n" + shader.getLog());
        }
    }

    void render(Camera camera, float distance, float fogNear, float fogFar, float[] fogColor) {
        shader.bind();
        shader.setUniformMatrix("u_proj", camera.combined);
        shader.setUniformf("u_cam", camera.position);
        shader.setUniformf("u_fogNear", fogNear);
        shader.setUniformf("u_fogFar", fogFar);
        shader.setUniformf("u_fogColor", fogColor[0], fogColor[1], fogColor[2]);
        for (Chunk c : peaks) {
            if (camera.frustum.boundsInFrustum(c.box)) {
                c.mesh.render(shader, GL20.GL_TRIANGLES);
            }
        }
        if (distance < TREE_VISIBLE_DISTANCE) {
            for (Chunk c : trees) {
                if (camera.frustum.boundsInFrustum(c.box)) {
                    c.mesh.render(shader, GL20.GL_TRIANGLES);
                }
            }
        }
    }

    // ------------------------------------------------------------------ 山峰

    private void buildPeaks(TerrainWorld world, List<float[]> keepClear, float scale) {
        TerrainData data = world.data();
        Map<Long, Buf> bufs = new HashMap<>();
        for (float gy = 0f; gy < world.worldHeight(); gy += PEAK_SPACING) {
            for (float gx = 0f; gx < world.worldWidth(); gx += PEAK_SPACING) {
                int ix = (int) gx;
                int iy = (int) gy;
                float x = gx + (FastNoise.hash(ix, iy, 11) - 0.5f) * PEAK_SPACING * 0.9f;
                float y = -(gy + (FastNoise.hash(ix, iy, 12) - 0.5f) * PEAK_SPACING * 0.9f);
                if (!usable(world, x, y, keepClear, 16f)) {
                    continue;
                }
                float e = elevationAt(world, x, y);
                float slope = slopeAt(world, x, y);
                float p = TerrainAlbedo.smoothstepOf(0.09f, 0.28f, slope)
                    * TerrainAlbedo.smoothstepOf(400f, 1300f, e);
                if (FastNoise.hash(ix, iy, 13) > p * 0.9f) {
                    continue;
                }
                float h = (2.5f + 7.5f * TerrainAlbedo.smoothstepOf(0.10f, 0.55f, slope)
                    + 4f * TerrainAlbedo.smoothstepOf(1500f, 4000f, e)) * scale
                    * (0.8f + 0.4f * FastNoise.hash(ix, iy, 14));
                float lon = (float) (data.lonMin() + x / world.worldWidth() * (data.lonMax() - data.lonMin()));
                float lat = (float) (data.latMax() + y / world.worldHeight() * (data.latMax() - data.latMin()));
                float wet = TerrainAlbedo.wetness(lon, lat);
                bufs.computeIfAbsent(key(x, y, PEAK_CHUNK), k -> new Buf()).peak(
                    x, y, world.heightAt(x, y) - 0.3f, h, h * 0.85f, e, wet, ix * 31 + iy);
            }
        }
        finish(bufs, peaks);
    }

    // ------------------------------------------------------------------ 树木

    private void buildTrees(TerrainWorld world, HexCover cover, List<float[]> keepClear, float scale) {
        float[] cov = new float[4];
        TerrainData data = world.data();
        Map<Long, Buf> bufs = new HashMap<>();
        for (float gy = 0f; gy < world.worldHeight(); gy += TREE_SPACING) {
            for (float gx = 0f; gx < world.worldWidth(); gx += TREE_SPACING) {
                int ix = (int) (gx * 3);
                int iy = (int) (gy * 3);
                float x = gx + (FastNoise.hash(ix, iy, 21) - 0.5f) * TREE_SPACING;
                float y = -(gy + (FastNoise.hash(ix, iy, 22) - 0.5f) * TREE_SPACING);
                if (!usable(world, x, y, keepClear, 14f)) {
                    continue;
                }
                float e = elevationAt(world, x, y);
                if (e < 15f || e > 3200f) {
                    continue;
                }
                float slope = slopeAt(world, x, y);
                if (slope > 0.45f) {
                    continue;
                }
                float lon = (float) (data.lonMin() + x / world.worldWidth() * (data.lonMax() - data.lonMin()));
                float lat = (float) (data.latMax() + y / world.worldHeight() * (data.latMax() - data.latMin()));
                float n1 = FastNoise.fbm(x * 0.010f, -y * 0.010f, 7, 4);
                float fa = TerrainAlbedo.forestAmount(e, slope, lon, lat, n1);
                // 树的密度跟着格子类型走：森林格密，平原格稀疏，沙地与草原没有
                cover.sample(x, -y, cov);
                float plain = Math.max(0f, 1f - cov[HexCover.FOREST] - cov[HexCover.FREE]
                    - cov[HexCover.SAND] - cov[HexCover.GRASS]);
                float p = cov[HexCover.FREE] * fa * 0.8f + cov[HexCover.FOREST] * 0.85f + plain * fa * 0.10f;
                if (FastNoise.hash(ix, iy, 23) > p) {
                    continue;
                }
                float h = (2.6f + 1.4f * FastNoise.hash(ix, iy, 24)) * scale;
                float wet = TerrainAlbedo.wetness(lon, lat);
                bufs.computeIfAbsent(key(x, y, TREE_CHUNK), k -> new Buf()).tree(
                    x, y, world.heightAt(x, y) - 0.15f, h, h * 0.36f, wet, FastNoise.hash(ix, iy, 25));
            }
        }
        finish(bufs, trees);
    }

    // ------------------------------------------------------------------ 公共

    private static boolean usable(TerrainWorld world, float x, float y, List<float[]> keepClear, float clear) {
        if (x < 4f || y > -4f || x > world.worldWidth() - 4f || y < -world.worldHeight() + 4f) {
            return false;
        }
        if (world.data().maskPx(Math.round(world.rasterX(x)), Math.round(world.rasterY(y))) != TerrainData.LAND) {
            return false;
        }
        if (world.nearRiver(x, y)) {
            return false;
        }
        for (float[] c : keepClear) {
            float dx = x - c[0];
            float dy = y - c[1];
            if (dx * dx + dy * dy < clear * clear) {
                return false;
            }
        }
        return true;
    }

    private static float elevationAt(TerrainWorld world, float x, float y) {
        int px = Math.max(0, Math.min(world.rasterWidth() - 1, Math.round(world.rasterX(x))));
        int py = Math.max(0, Math.min(world.rasterHeight() - 1, Math.round(world.rasterY(y))));
        return world.elevation()[py * world.rasterWidth() + px];
    }

    /** 与贴图烘焙一致的坡度（升高/水平距离）。 */
    private static float slopeAt(TerrainWorld world, float x, float y) {
        int w = world.rasterWidth();
        int h = world.rasterHeight();
        int px = Math.max(1, Math.min(w - 2, Math.round(world.rasterX(x))));
        int py = Math.max(1, Math.min(h - 2, Math.round(world.rasterY(y))));
        float[] el = world.elevation();
        TerrainData d = world.data();
        double lat = d.latAt(py);
        double dx = (d.lonMax() - d.lonMin()) / w * 111320.0 * Math.cos(Math.toRadians(lat));
        double dy = (d.latMax() - d.latMin()) / h * 110540.0;
        float e1 = Math.max(0f, el[py * w + px + 1]);
        float e0 = Math.max(0f, el[py * w + px - 1]);
        float s1 = Math.max(0f, el[(py + 1) * w + px]);
        float n1 = Math.max(0f, el[(py - 1) * w + px]);
        double gx = (e1 - e0) / (2.0 * dx);
        double gn = (n1 - s1) / (2.0 * dy);
        return (float) Math.hypot(gx, gn);
    }

    private static long key(float x, float y, float size) {
        long cx = (long) Math.floor(x / size);
        long cy = (long) Math.floor(-y / size);
        return cx * 100000L + cy;
    }

    private static void finish(Map<Long, Buf> bufs, List<Chunk> out) {
        for (Buf b : bufs.values()) {
            if (b.n == 0) {
                continue;
            }
            Mesh mesh = new Mesh(true, b.n / 6, 0, ATTRIBUTES);
            mesh.setVertices(b.a, 0, b.n);
            out.add(new Chunk(mesh, b.box));
        }
    }

    @Override
    public void close() {
        for (Chunk c : peaks) {
            c.mesh.dispose();
        }
        for (Chunk c : trees) {
            c.mesh.dispose();
        }
        shader.dispose();
    }

    // ------------------------------------------------------------------ 几何缓冲

    private static final class Buf {
        float[] a = new float[6 * 3000];
        int n;
        final BoundingBox box = new BoundingBox().inf();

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
            box.ext(x, y, z);
        }

        /** 一个平面着色的三角形：按法线与光方向算亮度。 */
        void tri(float[] p, float[] q, float[] r, float cr, float cg, float cb) {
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
            if (len < 1e-6f) {
                return;
            }
            if (nz < 0f) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
            }
            float lit = (nx * LX + ny * LY + nz * LZ) / len;
            float k = Math.max(0.55f, Math.min(1.25f, 0.82f + 0.55f * lit));
            vertex(p[0], p[1], p[2], cr * k, cg * k, cb * k);
            vertex(q[0], q[1], q[2], cr * k, cg * k, cb * k);
            vertex(r[0], r[1], r[2], cr * k, cg * k, cb * k);
        }

        /** 四面锥形的树。 */
        void tree(float x, float y, float z, float h, float r, float wet, float rnd) {
            float g = 0.46f + 0.12f * rnd + 0.06f * wet;
            float cr = 0.17f + 0.10f * rnd + 0.08f * (1f - wet);
            float cb = 0.14f + 0.04f * rnd;
            float rot = rnd * 6.2832f;
            float[] apex = {x, y, z + h};
            float[][] ring = new float[4][];
            for (int i = 0; i < 4; i++) {
                double a = rot + i * Math.PI / 2.0;
                ring[i] = new float[] {x + (float) Math.cos(a) * r, y + (float) Math.sin(a) * r, z};
            }
            for (int i = 0; i < 4; i++) {
                tri(ring[i], ring[(i + 1) % 4], apex, cr, g, cb);
            }
        }

        /** 六棱山峰：下半截山腰、上半截山顶，高山顶带雪。 */
        void peak(float x, float y, float z, float h, float r, float elevM, float wet, int seed) {
            int sides = 6;
            float rot = FastNoise.hash(seed, 3, 31) * 6.2832f;
            float[][] base = new float[sides][];
            float[][] mid = new float[sides][];
            for (int i = 0; i < sides; i++) {
                double a = rot + i * 2.0 * Math.PI / sides;
                float rr = r * (0.75f + 0.5f * FastNoise.hash(seed, i, 32));
                base[i] = new float[] {x + (float) Math.cos(a) * rr, y + (float) Math.sin(a) * rr, z};
                float mr = rr * (0.42f + 0.1f * FastNoise.hash(seed, i, 33));
                mid[i] = new float[] {
                    x + (float) Math.cos(a) * mr, y + (float) Math.sin(a) * mr,
                    z + h * (0.52f + 0.1f * FastNoise.hash(seed, i, 34))};
            }
            float[] apex = {
                x + (FastNoise.hash(seed, 5, 35) - 0.5f) * r * 0.25f,
                y + (FastNoise.hash(seed, 6, 35) - 0.5f) * r * 0.25f,
                z + h};
            float green = (1f - TerrainAlbedo.smoothstepOf(900f, 2200f, elevM)) * wet;
            float snow = TerrainAlbedo.smoothstepOf(3900f, 4800f, elevM);
            float lr = 0.60f + (0.40f - 0.60f) * green;
            float lg = 0.48f + (0.55f - 0.48f) * green;
            float lb = 0.34f + (0.26f - 0.34f) * green;
            float ur = 0.72f + (0.97f - 0.72f) * snow;
            float ug = 0.64f + (0.98f - 0.64f) * snow;
            float ub = 0.52f + (1.00f - 0.52f) * snow;
            for (int i = 0; i < sides; i++) {
                int j = (i + 1) % sides;
                tri(base[i], base[j], mid[j], lr, lg, lb);
                tri(base[i], mid[j], mid[i], lr, lg, lb);
                tri(mid[i], mid[j], apex, ur, ug, ub);
            }
        }
    }

    // ------------------------------------------------------------------ 着色器

    private static final String VERT = """
        attribute vec3 a_position;
        attribute vec3 a_color;
        uniform mat4 u_proj;
        uniform vec3 u_cam;
        varying vec3 v_color;
        varying float v_dist;
        void main() {
            v_color = a_color;
            v_dist = length(a_position - u_cam);
            gl_Position = u_proj * vec4(a_position, 1.0);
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
            gl_FragColor = vec4(mix(v_color, u_fogColor, fog * 0.85), 1.0);
        }
        """;
}
