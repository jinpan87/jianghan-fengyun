package com.jianghan.fengyun.core.map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Vector3;
import com.jianghan.fengyun.core.map.terrain.TerrainWorld;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import com.jianghan.fengyun.sim.world.Terrain;
import com.jianghan.fengyun.sim.world.WorldMap;

/**
 * 近距离时给每个六边格正中标上地形单字（平、草、沙、林、丘、岭、峰、湿、水、河……），
 * 颜色随地形类型区分。只在拉近到看得清单个格子时显示，拉远自动隐去。
 */
public final class HexLabels {

    /** 相机距离不超过它才标注（再远一个格只有几个像素）。 */
    public static final float VISIBLE_DISTANCE = 330f;

    /** 以屏幕中心为圆心，标注范围的格数半径。 */
    private static final int RADIUS = 30;

    private final HexLayout layout;
    private final TerrainWorld world;
    private final GlyphLayout glyphs = new GlyphLayout();
    private final Vector3 tmp = new Vector3();
    private final Color color = new Color();

    public HexLabels(HexLayout layout, TerrainWorld world) {
        this.layout = layout;
        this.world = world;
    }

    public void draw(
        SpriteBatch batch, BitmapFont font, MapCamera mapCamera, WorldMap map
    ) {
        PerspectiveCamera camera = mapCamera.camera();
        float distance = mapCamera.distance();
        if (distance > VISIBLE_DISTANCE) {
            return;
        }
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        float[] center = new float[3];
        if (!mapCamera.pickGround(w / 2, h / 2, center)) {
            return;
        }
        Hex mid = layout.hexAt(center[0], center[1]);
        // 越远越淡，到上限处完全消失
        float alpha = Math.min(1f, (VISIBLE_DISTANCE - distance) / 70f);
        batch.begin();
        for (int dq = -RADIUS; dq <= RADIUS; dq++) {
            for (int dr = -RADIUS; dr <= RADIUS; dr++) {
                Hex hex = new Hex(mid.q() + dq, mid.r() + dr);
                if (HexMath.distance(mid, hex) > RADIUS || !map.contains(hex)) {
                    continue;
                }
                Terrain t = map.terrainAt(hex);
                if (t == Terrain.CITY) {
                    continue;
                }
                float x = layout.centerX(hex);
                float y = layout.centerY(hex);
                tmp.set(x, y, world.heightAt(x, y));
                camera.project(tmp);
                if (tmp.z < 0f || tmp.z > 1f || tmp.x < -20f || tmp.x > w + 20f || tmp.y < -20f || tmp.y > h + 20f) {
                    continue;
                }
                int rgb = t.rgb();
                color.set(((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f, 1f);
                color.lerp(Color.WHITE, 0.7f);
                color.a = alpha * (t == Terrain.PLAIN ? 0.75f : 1f);
                glyphs.setText(font, t.mark());
                float gx = tmp.x - glyphs.width / 2f;
                float gy = tmp.y + glyphs.height / 2f;
                font.setColor(0.03f, 0.04f, 0.03f, color.a);      // 一圈深色描边，浅色字在任何地表上都清楚
                font.draw(batch, t.mark(), gx + 1.2f, gy);
                font.draw(batch, t.mark(), gx - 1.2f, gy);
                font.draw(batch, t.mark(), gx, gy + 1.2f);
                font.draw(batch, t.mark(), gx, gy - 1.2f);
                font.setColor(color);
                font.draw(batch, t.mark(), gx, gy);
            }
        }
        batch.end();
    }
}