package com.jianghan.fengyun.core.map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.jianghan.fengyun.core.map.terrain.TerrainWorld;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.CityTier;
import com.jianghan.fengyun.sim.campaign.Campaign;

/**
 * 右下角的雷达小地图：缩小的全国地形、各城势力色圆点、当前主屏幕看到的范围（梯形框）。
 * 点击或拖动小地图可以把主屏幕视点直接移到对应位置。
 * 必须放在输入链的最前面，点中小地图时不再让大地图响应。
 */
public final class Minimap extends InputAdapter {

    private static final float WIDTH = 236f;
    private static final float MARGIN = 14f;
    private static final float FRAME = 4f;

    private static final Color FRAME_COLOR = new Color(0.07f, 0.08f, 0.07f, 0.96f);
    private static final Color BORDER = new Color(0.78f, 0.64f, 0.34f, 1f);
    private static final Color VIEW = new Color(1f, 0.97f, 0.82f, 1f);
    private static final Color DOT_RING = new Color(0.08f, 0.07f, 0.05f, 1f);
    private static final Color SELECT = new Color(0.98f, 0.82f, 0.38f, 1f);

    private final TerrainWorld world;
    private final HexLayout layout;
    private final MapCamera mapCamera;
    private Texture texture;
    private final float height;
    private final Color factionColor = new Color();
    private final float[] hit = new float[3];

    /** 小地图图像区域（屏幕坐标，y 向上）。 */
    private float x;
    private float y;
    private boolean dragging;
    private boolean visible = true;

    public Minimap(TerrainWorld world, HexLayout layout, MapCamera mapCamera, Texture texture) {
        this.world = world;
        this.layout = layout;
        this.mapCamera = mapCamera;
        this.texture = texture;
        this.height = WIDTH * world.worldHeight() / world.worldWidth();
    }

    public void setTexture(Texture texture) {
        this.texture = texture;
    }

    /** 按当前窗口定位：贴右下角；右侧有信息面板时让到面板左边。 */
    public void layout(float rightEdge) {
        this.x = rightEdge - MARGIN - WIDTH;
        this.y = MARGIN + FRAME;
    }

    public boolean visible() {
        return visible;
    }

    public void setVisible(boolean on) {
        this.visible = on;
        this.dragging = false;
    }

    /** 含边框的左边缘（UI 坐标）。 */
    public float left() {
        return x - FRAME - 2f;
    }

    /** 含边框的上边缘（UI 坐标，y 向上）。 */
    public float top() {
        return y + height + FRAME + 2f;
    }

    public float outerWidth() {
        return WIDTH + (FRAME + 2f) * 2f;
    }

    public boolean containsScreen(float screenX, float screenYDown) {
        if (!visible) {
            return false;
        }
        float sy = Gdx.graphics.getHeight() - screenYDown;
        return screenX >= x - FRAME && screenX <= x + WIDTH + FRAME
            && sy >= y - FRAME && sy <= y + height + FRAME;
    }

    // ------------------------------------------------------------------ 绘制

    public void draw(
        ShapeRenderer shapes, SpriteBatch batch, Campaign campaign, City selected
    ) {
        if (!visible) {
            return;
        }
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(FRAME_COLOR);
        shapes.rect(x - FRAME - 2f, y - FRAME - 2f, WIDTH + (FRAME + 2f) * 2f, height + (FRAME + 2f) * 2f);
        shapes.end();

        batch.begin();
        batch.disableBlending();
        batch.setColor(Color.WHITE);
        // 贴图第 0 行是最北；屏幕 y 向上，所以上下翻转取图
        batch.draw(texture, x, y, WIDTH, height, 0f, 1f, 1f, 0f);
        batch.enableBlending();
        batch.end();

        // 城池圆点
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (City city : campaign.cities()) {
            float[] p = cityPoint(city);
            boolean capital = city.tier() == CityTier.PROVINCE;
            float r = capital ? 4.2f : 2.6f;
            int rgb = campaign.factionColor(city.factionId());
            factionColor.set((rgb << 8) | 0xFF);
            shapes.setColor(DOT_RING);
            shapes.circle(p[0], p[1], r + 1.3f, 14);
            shapes.setColor(factionColor);
            shapes.circle(p[0], p[1], r, 14);
        }
        // 野外军队：势力色小方块，黑边
        for (com.jianghan.fengyun.sim.army.Army a : campaign.armies()) {
            float[] p = toMinimap(layout.centerX(a.hex()), layout.centerY(a.hex()));
            int rgb = campaign.faction(a.factionId()).colorRgb();
            factionColor.set((rgb << 8) | 0xFF);
            shapes.setColor(DOT_RING);
            shapes.rect(p[0] - 3.6f, p[1] - 3.6f, 7.2f, 7.2f);
            shapes.setColor(factionColor);
            shapes.rect(p[0] - 2.4f, p[1] - 2.4f, 4.8f, 4.8f);
        }
        shapes.end();

        Gdx.gl.glLineWidth(1.5f);
        shapes.begin(ShapeRenderer.ShapeType.Line);
        shapes.setColor(BORDER);
        shapes.rect(x - 1f, y - 1f, WIDTH + 2f, height + 2f);
        if (selected != null) {
            float[] p = cityPoint(selected);
            shapes.setColor(SELECT);
            shapes.circle(p[0], p[1], 7f, 20);
        }
        drawViewFootprint(shapes);
        shapes.end();
    }

    /** 主屏幕四角落在地面上的位置，连成梯形画在小地图上。 */
    private void drawViewFootprint(ShapeRenderer shapes) {
        float w = Gdx.graphics.getWidth();
        float h = Gdx.graphics.getHeight();
        float[][] screen = {{0f, 0f}, {w, 0f}, {w, h}, {0f, h}};
        float[][] pts = new float[4][];
        for (int i = 0; i < 4; i++) {
            if (!mapCamera.pickGround((int) screen[i][0], (int) screen[i][1], hit)) {
                return;
            }
            pts[i] = toMinimap(hit[0], hit[1]);
        }
        shapes.setColor(VIEW);
        for (int i = 0; i < 4; i++) {
            float[] a = pts[i];
            float[] b = pts[(i + 1) % 4];
            shapes.line(a[0], a[1], b[0], b[1]);
        }
    }

    // ------------------------------------------------------------------ 坐标

    /** 世界坐标 -> 小地图屏幕坐标（限制在图内）。 */
    private float[] toMinimap(float wx, float wy) {
        float u = MathUtils.clamp(wx / world.worldWidth(), 0f, 1f);
        float v = MathUtils.clamp(-wy / world.worldHeight(), 0f, 1f);
        return new float[] {x + u * WIDTH, y + (1f - v) * height};
    }

    private float[] cityPoint(City city) {
        return toMinimap(layout.centerX(city.hex()), layout.centerY(city.hex()));
    }

    // ------------------------------------------------------------------ 输入

    @Override
    public boolean touchDown(int screenX, int screenY, int pointer, int button) {
        if (button != Input.Buttons.LEFT || !containsScreen(screenX, screenY)) {
            return false;
        }
        dragging = true;
        jumpTo(screenX, screenY);
        return true;
    }

    @Override
    public boolean touchDragged(int screenX, int screenY, int pointer) {
        if (!dragging) {
            return false;
        }
        jumpTo(screenX, screenY);
        return true;
    }

    @Override
    public boolean touchUp(int screenX, int screenY, int pointer, int button) {
        if (!dragging) {
            return false;
        }
        dragging = false;
        return true;
    }

    private void jumpTo(int screenX, int screenYDown) {
        float sy = Gdx.graphics.getHeight() - screenYDown;
        float u = MathUtils.clamp((screenX - x) / WIDTH, 0f, 1f);
        float v = MathUtils.clamp(1f - (sy - y) / height, 0f, 1f);
        mapCamera.centerOn(u * world.worldWidth(), -v * world.worldHeight());
    }
}
