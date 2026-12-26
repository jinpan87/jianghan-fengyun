package com.jianghan.fengyun.core.map.terrain;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.jianghan.fengyun.core.map.HexLayout;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.Territory;
import com.jianghan.fengyun.sim.world.Terrain;
import com.jianghan.fengyun.sim.world.WorldMap;
import java.util.ArrayList;
import java.util.List;

/**
 * 2.5D 地形渲染：分块的高程网格 + 烘焙地表贴图 + 河流条带。
 * 六边格线、悬停/选中高亮都在地表着色器里按世界坐标直接算出来，
 * 所以格线永远贴着起伏的地面，并且在任何缩放下都保持清晰。
 */
public final class TerrainRenderer implements AutoCloseable {

    /** 地表贴图边长（像素）。 */
    private static final int ALBEDO_SIZE = 4096;
    private static final int CHUNK_QUADS = 60;

    private static final VertexAttributes TERRAIN_ATTRIBUTES = new VertexAttributes(
        new VertexAttribute(VertexAttributes.Usage.Position, 3, "a_position"),
        new VertexAttribute(VertexAttributes.Usage.Normal, 3, "a_normal"),
        new VertexAttribute(VertexAttributes.Usage.TextureCoordinates, 2, "a_texCoord0"));

    private record Chunk(Mesh mesh, BoundingBox bounds) {
    }

    private final TerrainWorld world;
    private Texture albedo;
    private Texture hexTint;
    private final Texture ownerTex;
    private final TerrainProps props;
    private final CityModels cityModels;
    private final WorksModels worksModels;
    private final PassModels passModels;
    private Campaign campaign;
    private final ShaderProgram terrainShader;
    private final ShaderProgram riverShader;
    private final List<Chunk> chunks = new ArrayList<>();
    private final List<Mesh> rivers;
    private final int hexCols;
    private final int hexRows;

    private float time;
    private boolean debugTerrain;
    private boolean showGrid;

    public TerrainRenderer(TerrainWorld world, Campaign campaign, HexLayout layout) {
        WorldMap map = campaign.map();
        this.campaign = campaign;
        this.world = world;
        this.hexCols = map.width();
        this.hexRows = map.height();

        HexCover cover = new HexCover(map, world.hexSize());
        Pixmap pix = TerrainAlbedo.build(world, cover, ALBEDO_SIZE);
        albedo = new Texture(pix, Pixmap.Format.RGBA8888, true);
        pix.dispose();
        albedo.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        albedo.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge);
        albedo.setAnisotropicFilter(Math.min(8f, Texture.getMaxAnisotropicFilterLevel()));

        hexTint = buildHexTint(map);
        hexTint.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        hexTint.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge);

        Pixmap ownerPix = buildOwnerPixmap(campaign);
        ownerTex = new Texture(ownerPix);
        ownerPix.dispose();
        ownerTex.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        ownerTex.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge);

        buildChunks();
        List<float[]> cityPoints = new ArrayList<>();
        for (City c : campaign.cities()) {
            cityPoints.add(new float[] {layout.centerX(c.hex()), layout.centerY(c.hex())});
        }
        props = new TerrainProps(world, cover, cityPoints);
        cityModels = new CityModels(world, campaign, layout);
        worksModels = new WorksModels(world, layout);
        passModels = new PassModels(world, campaign, layout);
        rivers = RiverRibbons.build(world);

        terrainShader = compile(TERRAIN_VERT, TERRAIN_FRAG);
        riverShader = compile(RIVER_VERT, RIVER_FRAG);
    }

    public void setDebugTerrain(boolean on) {
        this.debugTerrain = on;
    }

    public void setShowGrid(boolean on) {
        this.showGrid = on;
    }

    public boolean showGrid() {
        return showGrid;
    }

    public boolean debugTerrain() {
        return debugTerrain;
    }

    /** 地表贴图（北在上，覆盖整张地图），小地图直接拿来缩小显示。alpha 通道是水面标记，绘制时需关闭混合。 */
    public Texture albedo() {
        return albedo;
    }

    public TerrainWorld world() {
        return world;
    }

    // ------------------------------------------------------------------ 绘制

    /**
     * @param camera    透视相机（已 update）
     * @param distance  相机到视点的距离，用于淡出格线、放大河宽
     * @param hovered   悬停的格中心（世界坐标），无则 null
     * @param selected  选中的格中心（世界坐标），无则 null
     */
    public void render(Camera camera, float distance, float delta, float[] hovered, float[] selected) {
        time += delta;
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDepthFunc(GL20.GL_LEQUAL);
        Gdx.gl.glDepthMask(true);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        Gdx.gl.glDisable(GL20.GL_BLEND);

        float gridAlpha = showGrid ? 0.5f * (1f - smoothstep(900f, 2200f, distance)) : 0f;
        float fogNear = distance * 1.4f;
        float fogFar = distance * 3.2f + 600f;

        ShaderProgram s = terrainShader;
        s.bind();
        s.setUniformMatrix("u_proj", camera.combined);
        s.setUniformf("u_cam", camera.position);
        s.setUniformf("u_time", time);
        s.setUniformf("u_hexSize", world.hexSize());
        s.setUniformf("u_gridAlpha", gridAlpha);
        s.setUniformf("u_debug", debugTerrain ? 1f : 0f);
        s.setUniformf("u_fogNear", fogNear);
        s.setUniformf("u_fogFar", fogFar);
        s.setUniformf("u_fogColor", TerrainAlbedo.BACKGROUND[0], TerrainAlbedo.BACKGROUND[1],
            TerrainAlbedo.BACKGROUND[2]);
        s.setUniformf("u_hexGrid", hexCols, hexRows);
        s.setUniformf("u_hov", hovered == null ? 0f : hovered[0], hovered == null ? 0f : hovered[1],
            hovered == null ? 0f : 1f);
        s.setUniformf("u_sel", selected == null ? 0f : selected[0], selected == null ? 0f : selected[1],
            selected == null ? 0f : 1f);
        hexTint.bind(1);
        s.setUniformi("u_hexTint", 1);
        ownerTex.bind(2);
        s.setUniformi("u_owner", 2);
        albedo.bind(0);
        s.setUniformi("u_albedo", 0);
        for (Chunk c : chunks) {
            if (camera.frustum.boundsInFrustum(c.bounds)) {
                c.mesh.render(s, GL20.GL_TRIANGLES);
            }
        }

        props.render(camera, distance, fogNear, fogFar, TerrainAlbedo.BACKGROUND);

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        Gdx.gl.glDepthMask(false);
        Gdx.gl.glEnable(GL20.GL_POLYGON_OFFSET_FILL);
        Gdx.gl.glPolygonOffset(-2f, -2f);
        ShaderProgram r = riverShader;
        r.bind();
        r.setUniformMatrix("u_proj", camera.combined);
        r.setUniformf("u_time", time);
        r.setUniformf("u_widthScale", Math.max(1f, Math.min(4.2f, distance / 900f)));
        r.setUniformf("u_fogNear", fogNear);
        r.setUniformf("u_fogFar", fogFar);
        r.setUniformf("u_cam", camera.position);
        r.setUniformf("u_fogColor", TerrainAlbedo.BACKGROUND[0], TerrainAlbedo.BACKGROUND[1],
            TerrainAlbedo.BACKGROUND[2]);
        for (Mesh m : rivers) {
            m.render(r, GL20.GL_TRIANGLES);
        }
        Gdx.gl.glDisable(GL20.GL_POLYGON_OFFSET_FILL);
        Gdx.gl.glDepthMask(true);
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
    }

    /** 城池与屯兵工事画在道路之上，避免路面盖住城墙和城标。 */
    public void renderStructures(Camera camera, float distance) {
        float fogNear = distance * 1.4f;
        float fogFar = distance * 3.2f + 600f;
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDepthFunc(GL20.GL_LEQUAL);
        Gdx.gl.glDepthMask(true);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        Gdx.gl.glDisable(GL20.GL_BLEND);
        cityModels.render(camera, distance, fogNear, fogFar, TerrainAlbedo.BACKGROUND, campaign);
        worksModels.render(camera, distance, fogNear, fogFar, TerrainAlbedo.BACKGROUND, campaign);
        passModels.render(camera, distance, fogNear, fogFar, TerrainAlbedo.BACKGROUND);
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    }

    // ------------------------------------------------------------------ 构建

    private void buildChunks() {
        int cols = world.meshCols();
        int rows = world.meshRows();
        for (int j0 = 0; j0 < rows; j0 += CHUNK_QUADS) {
            for (int i0 = 0; i0 < cols; i0 += CHUNK_QUADS) {
                int i1 = Math.min(cols, i0 + CHUNK_QUADS);
                int j1 = Math.min(rows, j0 + CHUNK_QUADS);
                chunks.add(buildChunk(i0, j0, i1, j1));
            }
        }
    }

    private Chunk buildChunk(int i0, int j0, int i1, int j1) {
        int nx = i1 - i0 + 1;
        int ny = j1 - j0 + 1;
        float[] v = new float[nx * ny * 8];
        float dx = world.worldWidth() / world.meshCols();
        float dy = world.worldHeight() / world.meshRows();
        BoundingBox box = new BoundingBox();
        box.inf();
        int k = 0;
        for (int j = j0; j <= j1; j++) {
            for (int i = i0; i <= i1; i++) {
                float x = i * dx;
                float y = -j * dy;
                float z = world.meshHeight(i, j);
                float hl = world.meshHeight(Math.max(0, i - 1), j);
                float hr = world.meshHeight(Math.min(world.meshCols(), i + 1), j);
                float hn = world.meshHeight(i, Math.max(0, j - 1));
                float hs = world.meshHeight(i, Math.min(world.meshRows(), j + 1));
                float gx = (hr - hl) / (2f * dx);
                float gy = (hn - hs) / (2f * dy);
                float inv = (float) (1.0 / Math.sqrt(gx * gx + gy * gy + 1.0));
                v[k++] = x;
                v[k++] = y;
                v[k++] = z;
                v[k++] = -gx * inv;
                v[k++] = -gy * inv;
                v[k++] = inv;
                v[k++] = (float) i / world.meshCols();
                v[k++] = (float) j / world.meshRows();
                box.ext(x, y, z);
            }
        }
        short[] idx = new short[(nx - 1) * (ny - 1) * 6];
        int n = 0;
        for (int j = 0; j < ny - 1; j++) {
            for (int i = 0; i < nx - 1; i++) {
                int a = j * nx + i;
                int b = a + 1;
                int c = a + nx;
                int d = c + 1;
                idx[n++] = (short) a;
                idx[n++] = (short) c;
                idx[n++] = (short) b;
                idx[n++] = (short) b;
                idx[n++] = (short) c;
                idx[n++] = (short) d;
            }
        }
        Mesh mesh = new Mesh(true, nx * ny, idx.length, TERRAIN_ATTRIBUTES);
        mesh.setVertices(v);
        mesh.setIndices(idx);
        box.ext(box.min.x, box.min.y, box.min.z - 1f);
        return new Chunk(mesh, box);
    }

    private Texture buildHexTint(WorldMap map) {
        Pixmap p = new Pixmap(hexCols, hexRows, Pixmap.Format.RGBA8888);
        for (int row = 0; row < hexRows; row++) {
            for (int col = 0; col < hexCols; col++) {
                Hex h = WorldMap.hexAt(col, row);
                Terrain t = map.terrainAt(h);
                int rgb = t.rgb();
                p.drawPixel(col, row, (rgb << 8) | 0xFF);
            }
        }
        Texture t = new Texture(p);
        p.dispose();
        return t;
    }

    /** 势力辖区贴图：每格一个像素。alpha 255 = 有主（rgb 为势力色），128 = 水域，0 = 无主陆地。 */
    private Pixmap buildOwnerPixmap(Campaign campaign) {
        Territory territory = Territory.compute(campaign.map(), campaign.cities());
        Pixmap p = new Pixmap(hexCols, hexRows, Pixmap.Format.RGBA8888);
        for (int row = 0; row < hexRows; row++) {
            for (int col = 0; col < hexCols; col++) {
                Hex h = WorldMap.hexAt(col, row);
                int rgba;
                if (campaign.map().terrainAt(h) == Terrain.WATER) {
                    rgba = 0x00000080;
                } else {
                    String id = territory.factionAt(col, row).orElse(null);
                    rgba = id == null ? 0x00000000 : (campaign.faction(id).colorRgb() << 8) | 0xFF;
                }
                p.drawPixel(col, row, rgba);
            }
        }
        return p;
    }

    /** 城池易主后重算势力辖区贴图。 */
    public void refreshOwnership() {
        Pixmap p = buildOwnerPixmap(campaign);
        ownerTex.draw(p, 0, 0);
        p.dispose();
    }

    /** 读档或开新局后换上新的世界，并重算地形色与辖区。 */
    public void bind(Campaign next) {
        this.campaign = next;
        hexTint.dispose();
        hexTint = buildHexTint(next.map());
        hexTint.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        hexTint.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge);
        HexCover cover = new HexCover(next.map(), world.hexSize());
        Pixmap pix = TerrainAlbedo.build(world, cover, ALBEDO_SIZE);
        albedo.dispose();
        albedo = new Texture(pix, Pixmap.Format.RGBA8888, true);
        pix.dispose();
        albedo.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        albedo.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge);
        albedo.setAnisotropicFilter(Math.min(8f, Texture.getMaxAnisotropicFilterLevel()));
        refreshOwnership();
    }

    private static ShaderProgram compile(String vert, String frag) {
        ShaderProgram.pedantic = false;
        ShaderProgram p = new ShaderProgram(vert, frag);
        if (!p.isCompiled()) {
            throw new IllegalStateException("着色器编译失败:\n" + p.getLog());
        }
        return p;
    }

    private static float smoothstep(float a, float b, float x) {
        float t = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
        return t * t * (3f - 2f * t);
    }

    @Override
    public void close() {
        for (Chunk c : chunks) {
            c.mesh.dispose();
        }
        for (Mesh m : rivers) {
            m.dispose();
        }
        albedo.dispose();
        hexTint.dispose();
        ownerTex.dispose();
        props.close();
        cityModels.close();
        worksModels.close();
        passModels.close();
        terrainShader.dispose();
        riverShader.dispose();
    }

    // ------------------------------------------------------------------ 着色器

    private static final String TERRAIN_VERT = """
        attribute vec3 a_position;
        attribute vec3 a_normal;
        attribute vec2 a_texCoord0;
        uniform mat4 u_proj;
        uniform vec3 u_cam;
        varying vec2 v_uv;
        varying vec3 v_normal;
        varying vec3 v_world;
        varying float v_dist;
        void main() {
            v_uv = a_texCoord0;
            v_normal = a_normal;
            v_world = a_position;
            v_dist = length(a_position - u_cam);
            gl_Position = u_proj * vec4(a_position, 1.0);
        }
        """;

    private static final String TERRAIN_FRAG = """
        #ifdef GL_ES
        precision highp float;
        #endif
        varying vec2 v_uv;
        varying vec3 v_normal;
        varying vec3 v_world;
        varying float v_dist;
        uniform sampler2D u_albedo;
        uniform sampler2D u_hexTint;
        uniform sampler2D u_owner;
        uniform float u_time;
        uniform float u_hexSize;
        uniform float u_gridAlpha;
        uniform float u_debug;
        uniform float u_fogNear;
        uniform float u_fogFar;
        uniform vec3 u_fogColor;
        uniform vec2 u_hexGrid;
        uniform vec3 u_hov;
        uniform vec3 u_sel;

        const float SQRT3 = 1.7320508;

        // 世界坐标 -> 所在六边格（轴坐标 q,r）与格心
        vec2 hexOf(vec2 p, out vec2 center) {
            float r = -p.y / (1.5 * u_hexSize);
            float q = p.x / (SQRT3 * u_hexSize) - r * 0.5;
            float x = q;
            float z = r;
            float y = -x - z;
            float rx = floor(x + 0.5);
            float ry = floor(y + 0.5);
            float rz = floor(z + 0.5);
            float dx = abs(rx - x);
            float dy = abs(ry - y);
            float dz = abs(rz - z);
            if (dx > dy && dx > dz) {
                rx = -ry - rz;
            } else if (dy > dz) {
                ry = -rx - rz;
            } else {
                rz = -rx - ry;
            }
            center = vec2(SQRT3 * u_hexSize * (rx + rz * 0.5), -1.5 * u_hexSize * rz);
            return vec2(rx, rz);
        }

        float h21(vec2 p) {
            p = fract(p * vec2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float vnoise(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            f = f * f * (3.0 - 2.0 * f);
            return mix(mix(h21(i), h21(i + vec2(1.0, 0.0)), f.x),
                       mix(h21(i + vec2(0.0, 1.0)), h21(i + vec2(1.0, 1.0)), f.x), f.y);
        }

        void main() {
            vec4 tex = texture2D(u_albedo, v_uv);
            vec3 color = tex.rgb;
            float water = tex.a;

            // 网格法线的轻微明暗：山体更立体，贴图里已有细节山影，这里只占一部分
            vec3 n = normalize(v_normal);
            vec3 L = normalize(vec3(-0.55, 0.55, 0.63));
            float shade = 1.0 + 0.4 * (dot(n, L) - 0.63);
            color *= mix(1.0, clamp(shade, 0.7, 1.2), 1.0 - water);

            // 近处补一层细节噪声，避免放大后贴图发糊
            float detail = vnoise(v_world.xy * 0.55) * 0.6 + vnoise(v_world.xy * 1.9) * 0.4;
            color *= 1.0 + (detail - 0.5) * 0.24 * (1.0 - water) * (1.0 - smoothstep(500.0, 1700.0, v_dist));

            // 海面微光
            float wave = vnoise(v_world.xy * 0.16 + vec2(u_time * 0.35, u_time * 0.22))
                       + vnoise(v_world.xy * 0.43 - vec2(u_time * 0.2, u_time * 0.3)) - 1.0;
            color += water * wave * 0.05 * (1.0 - smoothstep(900.0, 2500.0, v_dist));

            // 六边格
            vec2 center;
            vec2 qr = hexOf(v_world.xy, center);
            vec2 d = v_world.xy - center;
            float m = max(abs(d.x), max(abs(dot(d, vec2(0.5, 0.8660254))), abs(dot(d, vec2(-0.5, 0.8660254)))));
            float edge = 0.8660254 * u_hexSize - m;
            float fw = max(fwidth(edge), 1e-4);
            float line = 1.0 - smoothstep(0.0, fw * 0.75, edge);

            float col = qr.x + floor(qr.y * 0.5);
            vec2 cell = vec2(col, qr.y);
            bool inMap = cell.x >= 0.0 && cell.y >= 0.0 && cell.x < u_hexGrid.x && cell.y < u_hexGrid.y;

            if (u_debug > 0.5 && inMap) {
                vec3 tint = texture2D(u_hexTint, (cell + 0.5) / u_hexGrid).rgb;
                color = mix(color, tint, 0.55);
            }
            color = mix(color, vec3(0.04, 0.06, 0.05), line * u_gridAlpha);

            // 势力辖区：淡淡的势力色，边界处加一道色带
            vec4 own = inMap ? texture2D(u_owner, (cell + 0.5) / u_hexGrid) : vec4(0.0, 0.0, 0.0, 0.5);
            if (own.a > 0.9 && water < 0.5) {
                color = mix(color, own.rgb, 0.20);
                float a0 = d.x;
                float a1 = dot(d, vec2(0.5, 0.8660254));
                float a2 = dot(d, vec2(-0.5, 0.8660254));
                vec2 dir;
                if (abs(a0) >= abs(a1) && abs(a0) >= abs(a2)) {
                    dir = vec2(sign(a0), 0.0);
                } else if (abs(a1) >= abs(a2)) {
                    dir = sign(a1) * vec2(0.5, 0.8660254);
                } else {
                    dir = sign(a2) * vec2(-0.5, 0.8660254);
                }
                vec2 nCenter;
                vec2 nqr = hexOf(center + dir * (SQRT3 * u_hexSize), nCenter);
                vec2 nCell = vec2(nqr.x + floor(nqr.y * 0.5), nqr.y);
                bool nIn = nCell.x >= 0.0 && nCell.y >= 0.0 && nCell.x < u_hexGrid.x && nCell.y < u_hexGrid.y;
                vec4 nb = nIn ? texture2D(u_owner, (nCell + 0.5) / u_hexGrid) : vec4(0.0, 0.0, 0.0, 0.5);
                bool border = (nb.a < 0.3) || (nb.a > 0.9 && distance(nb.rgb, own.rgb) > 0.02);
                if (border) {
                    float bw = max(u_hexSize * 0.22, fw * 1.6);
                    float band = 1.0 - smoothstep(bw * 0.45, bw, edge);
                    color = mix(color, own.rgb * 0.85 + 0.12, band * 0.9);
                }
            }

            if (u_sel.z > 0.5 && distance(center, u_sel.xy) < 1.0) {
                color = mix(color, vec3(1.0, 0.86, 0.42), 0.22);
                color = mix(color, vec3(1.0, 0.9, 0.5), line * 0.95);
            } else if (u_hov.z > 0.5 && distance(center, u_hov.xy) < 1.0) {
                color = mix(color, vec3(1.0, 1.0, 1.0), 0.14);
                color = mix(color, vec3(0.95, 0.95, 0.85), line * 0.8);
            }

            // 远处雾化
            float fog = smoothstep(u_fogNear, u_fogFar, v_dist);
            color = mix(color, u_fogColor, fog * 0.85);
            gl_FragColor = vec4(color, 1.0);
        }
        """;

    private static final String RIVER_VERT = """
        attribute vec3 a_position;
        attribute vec4 a_river;
        attribute vec2 a_flow;
        uniform mat4 u_proj;
        uniform vec3 u_cam;
        uniform float u_widthScale;
        varying float v_side;
        varying float v_along;
        varying float v_taper;
        varying float v_dist;
        void main() {
            vec3 p = a_position;
            // 细河拉远时加粗以免消失；大河本来就宽，只轻微放大
            float big = smoothstep(2.5, 6.0, a_river.w);
            float scale = mix(u_widthScale, 1.0 + (u_widthScale - 1.0) * 0.25, big);
            p.xy += a_river.xy * a_river.z * a_river.w * scale;
            v_side = a_river.z;
            v_along = a_flow.x;
            v_taper = a_flow.y;
            v_dist = length(p - u_cam);
            gl_Position = u_proj * vec4(p, 1.0);
        }
        """;

    private static final String RIVER_FRAG = """
        #ifdef GL_ES
        precision highp float;
        #endif
        varying float v_side;
        varying float v_along;
        varying float v_taper;
        varying float v_dist;
        uniform float u_time;
        uniform float u_fogNear;
        uniform float u_fogFar;
        uniform vec3 u_fogColor;
        void main() {
            float a = abs(v_side);
            float alpha = (1.0 - smoothstep(0.55, 1.0, a)) * v_taper;
            vec3 deep = vec3(0.17, 0.40, 0.62);
            vec3 edge = vec3(0.62, 0.82, 0.92);
            vec3 color = mix(deep, edge, smoothstep(0.45, 1.0, a));
            color += 0.012 * sin(v_along * 0.12 - u_time * 1.2);
            float fog = smoothstep(u_fogNear, u_fogFar, v_dist);
            color = mix(color, u_fogColor, fog * 0.85);
            gl_FragColor = vec4(color, alpha * 0.92);
        }
        """;
}
