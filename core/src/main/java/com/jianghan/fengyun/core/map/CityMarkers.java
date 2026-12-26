package com.jianghan.fengyun.core.map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector3;
import com.jianghan.fengyun.core.map.terrain.CityModels;
import com.jianghan.fengyun.core.map.terrain.TerrainWorld;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.CityTier;
import com.jianghan.fengyun.sim.campaign.Campaign;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 城池标记与名字，随缩放分两档：
 * <ul>
 *   <li>拉近：显示 2.5D 的城池模型（由 {@link CityModels} 画在地表上），这里负责名字、城内兵力、城防耐久与选中圈；</li>
 *   <li>拉远：城池模型缩小淡出，换成固定大小的图标点——州城大且带金环，郡城小；</li>
 *   <li>两档之间有一段过渡，图标淡入、模型缩小，不会突然跳变。</li>
 * </ul>
 * 位置都是城池在地表上的 3D 点投影到屏幕，所以无论地形多高、相机多远，图标大小与文字都稳定清晰。
 */
public final class CityMarkers implements AutoCloseable {

    /** 相机距离达到它时隐藏郡城名字（选中的除外），同时开始标州名。 */
    public static final float SMALL_LABEL_DISTANCE = 1400f;
    /** 拉近到这一档时，城名下标出城内兵力和城防耐久。 */
    private static final float DETAIL_DISTANCE = 1100f;
    private static final float BAR_W = 46f;
    private static final float BAR_H = 4.5f;

    private static final float PROVINCE_ICON = 13f;
    private static final float PREFECTURE_ICON = 9.5f;
    private static final float SMALL_ICON = 7f;

    private static final Color SELECT = new Color(0.91f, 0.77f, 0.42f, 1f);
    private static final Color GOLD = new Color(0.93f, 0.78f, 0.36f, 1f);
    private static final Color CAPITAL_LABEL = new Color(1f, 0.93f, 0.62f, 1f);
    private static final Color DARK = new Color(0.08f, 0.07f, 0.05f, 1f);
    private static final Color LIGHT = new Color(0.97f, 0.94f, 0.82f, 1f);
    private static final Color SHADOW = new Color(0f, 0f, 0f, 0.35f);

    private final HexLayout layout;
    private final TerrainWorld world;
    private final GlyphLayout glyphs = new GlyphLayout();
    private final Color factionColor = new Color();
    private final Color scratch = new Color();
    private final Vector3 tmp = new Vector3();
    private final Vector3 tmp2 = new Vector3();

    /**
     * 一座可见城在屏幕上的位置。x、y 是城址（地面点）；radius 是当前这一档的「半宽」像素；
     * iconAlpha 为 0 表示纯模型、1 表示纯图标；iconRadius 是图标半径。
     */
    private record Placed(City city, float x, float y, float radius, float iconAlpha, float iconRadius) {
        boolean iconMode() {
            return iconAlpha >= 0.5f;
        }
    }

    public CityMarkers(HexLayout layout, TerrainWorld world) {
        this.layout = layout;
        this.world = world;
    }

    /** 某城在世界中的位置（地表高度）。 */
    public Vector3 worldPosition(City city, Vector3 out) {
        float x = layout.centerX(city.hex());
        float y = layout.centerY(city.hex());
        return out.set(x, y, world.heightAt(x, y));
    }

    /**
     * 城池当前在屏幕上的位置（UI 坐标，y 向上），用于把弹框贴在城池旁；城在视野外时仍给出投影位置，
     * 但位于相机背后时返回 null。
     */
    public float[] screenPosition(PerspectiveCamera camera, City city) {
        worldPosition(city, tmp);
        camera.project(tmp);
        if (tmp.z < 0f || tmp.z > 1f) {
            return null;
        }
        return new float[] {tmp.x, tmp.y};
    }

    /**
     * 绘制图标、选中圈和名字。shapes、batch 的投影矩阵必须已设为屏幕正交（y 向上）。
     */
    public void draw(
        ShapeRenderer shapes, SpriteBatch batch, BitmapFont font,
        PerspectiveCamera camera, float distance, Campaign campaign, City selected
    ) {
        List<Placed> placed = place(camera, distance, campaign);

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (Placed p : placed) {
            if (p.iconAlpha > 0.02f) {
                drawIcon(shapes, campaign, p);
            }
        }
        if (distance < DETAIL_DISTANCE) {
            for (Placed p : placed) {
                drawWallBar(shapes, p);
            }
        }
        shapes.end();

        if (selected != null) {
            Gdx.gl.glLineWidth(2.5f);
            shapes.begin(ShapeRenderer.ShapeType.Line);
            shapes.setColor(SELECT);
            for (Placed p : placed) {
                if (p.city != selected) {
                    continue;
                }
                if (p.iconMode()) {
                    float r = p.iconRadius + 5f;
                    shapes.circle(p.x, p.y + p.iconRadius * 1.1f, r, 32);
                } else {
                    shapes.ellipse(p.x - p.radius * 1.55f, p.y - p.radius * 0.5f, p.radius * 3.1f, p.radius * 1.0f, 40);
                }
            }
            shapes.end();
        }

        batch.begin();
        for (Placed p : placed) {
            boolean capital = p.city.tier() == CityTier.PROVINCE;
            if (!capital && distance >= SMALL_LABEL_DISTANCE && p.city != selected) {
                continue;
            }
            glyphs.setText(font, p.city.name());
            font.setColor(capital ? CAPITAL_LABEL : Color.WHITE);
            float labelY = labelY(p);
            font.draw(batch, glyphs, p.x - glyphs.width / 2f, labelY);
            if (distance < DETAIL_DISTANCE) {
                String troops = Integer.toString(p.city.pool().total());
                glyphs.setText(font, troops);
                float troopsW = glyphs.width;
                String wall = p.city.wall() + "/" + p.city.wallMax();
                glyphs.setText(font, wall);
                float wallW = glyphs.width;
                float gap = 10f;
                float x0 = p.x - (troopsW + gap + wallW) / 2f;
                float detailY = labelY - 15f;
                font.setColor(0.96f, 0.93f, 0.80f, 1f);
                font.draw(batch, troops, x0, detailY);
                font.setColor(0.62f, 0.82f, 0.96f, 1f);
                font.draw(batch, wall, x0 + troopsW + gap, detailY);
            }
        }
        batch.end();

        drawProvinces(batch, font, camera, distance, campaign);
    }

    /** 拉远时在各州最北城池上方标出州名。 */
    private void drawProvinces(
        SpriteBatch batch, BitmapFont font, PerspectiveCamera camera, float distance, Campaign campaign
    ) {
        if (distance < SMALL_LABEL_DISTANCE) {
            return;
        }
        java.util.Map<String, float[]> mark = new java.util.LinkedHashMap<>();
        for (City city : campaign.cities()) {
            if (city.province().isEmpty()) {
                continue;
            }
            worldPosition(city, tmp);
            camera.project(tmp);
            if (tmp.z < 0f || tmp.z > 1f) {
                continue;
            }
            float[] acc = mark.computeIfAbsent(city.province(), k -> new float[] {0f, 0f, -1f});
            acc[0] += tmp.x;
            acc[1] += 1f;
            acc[2] = Math.max(acc[2], tmp.y);
        }
        float alpha = Math.min(1f, (distance - SMALL_LABEL_DISTANCE) / 400f);
        float scaleX = font.getScaleX();
        float scaleY = font.getScaleY();
        font.getData().setScale(1.2f);
        batch.begin();
        for (var e : mark.entrySet()) {
            float[] acc = e.getValue();
            if (acc[1] < 1f) {
                continue;
            }
            glyphs.setText(font, e.getKey());
            font.setColor(1f, 0.94f, 0.62f, Math.max(0.85f, alpha));
            float x = acc[0] / acc[1] - glyphs.width / 2f;
            float y = Math.min(Gdx.graphics.getHeight() - 8f, acc[2] + 34f);
            font.draw(batch, glyphs, x, y);
        }
        batch.end();
        font.getData().setScale(scaleX, scaleY);
    }

    /** 屏幕上哪座城被点中（screenY 向下）；没有则返回 null。 */
    public City cityAt(
        PerspectiveCamera camera, float distance, Campaign campaign, float screenX, float screenY
    ) {
        float sy = Gdx.graphics.getHeight() - screenY;
        List<Placed> placed = place(camera, distance, campaign);
        for (int i = placed.size() - 1; i >= 0; i--) {
            Placed p = placed.get(i);
            boolean hit;
            if (p.iconMode()) {
                float cy = p.y + p.iconRadius * 1.1f;
                float dx = screenX - p.x;
                float dy = sy - cy;
                float r = p.iconRadius + 6f;
                hit = dx * dx + dy * dy <= r * r;
            } else {
                hit = Math.abs(screenX - p.x) <= p.radius * 1.5f
                    && sy >= p.y - p.radius * 0.5f && sy <= p.y + p.radius * 2.1f;
            }
            if (hit) {
                return p.city;
            }
        }
        return null;
    }

    /** 计算每座可见城的屏幕位置；按从远（屏幕上方）到近排序。 */
    private List<Placed> place(PerspectiveCamera camera, float distance, Campaign campaign) {
        float modelScale = CityModels.scaleFor(distance);
        float iconAlpha = CityModels.iconAlphaFor(distance);
        List<Placed> placed = new ArrayList<>();
        for (City city : campaign.cities()) {
            worldPosition(city, tmp);
            // 模型半宽投影到屏幕的像素数（模型缩到很小时用来摆名字）
            tmp2.set(tmp.x + CityModels.halfWidth(city.tier(), world.hexSize()) * Math.max(modelScale, 0.05f),
                tmp.y, tmp.z);
            camera.project(tmp);
            camera.project(tmp2);
            if (tmp.z < 0f || tmp.z > 1f
                || tmp.x < -40f || tmp.x > Gdx.graphics.getWidth() + 40f
                || tmp.y < -40f || tmp.y > Gdx.graphics.getHeight() + 40f) {
                continue;
            }
            float r = Math.max(6f, Math.abs(tmp2.x - tmp.x));
            placed.add(new Placed(city, tmp.x, tmp.y, r, iconAlpha, iconRadius(city.tier())));
        }
        placed.sort(Comparator.comparingDouble((Placed p) -> -p.y));
        return placed;
    }

    private static float iconRadius(CityTier tier) {
        return switch (tier) {
            case PROVINCE -> PROVINCE_ICON;
            case PREFECTURE -> PREFECTURE_ICON;
            default -> SMALL_ICON;
        };
    }

    private static float labelY(Placed p) {
        return p.iconMode() ? p.y - 3f : p.y - Math.max(42f, p.radius * 1.85f) - 8f;
    }

    /** 城名下面的细条，长度表示当前耐久占上限的比例。 */
    private void drawWallBar(ShapeRenderer shapes, Placed p) {
        float frac = p.city.wallMax() <= 0
            ? 0f
            : Math.max(0f, Math.min(1f, p.city.wall() / (float) p.city.wallMax()));
        float x = p.x - BAR_W / 2f;
        float y = labelY(p) - 24f;
        shapes.setColor(0.08f, 0.10f, 0.14f, 0.82f);
        shapes.rect(x - 1f, y - 1f, BAR_W + 2f, BAR_H + 2f);
        shapes.setColor(0.18f, 0.22f, 0.28f, 0.90f);
        shapes.rect(x, y, BAR_W, BAR_H);
        shapes.setColor(0.32f, 0.62f, 0.92f, 0.95f);
        shapes.rect(x, y, BAR_W * frac, BAR_H);
    }

    // ------------------------------------------------------------------ 图标点
    //
    // 原创图标：深色描边的圆盘，里面是势力色底和一座小城楼剪影（三个垛口 + 城门）。
    // 州城更大并多一圈金环，郡城是单圈，小城去掉城楼细节。

    private Color c(Color base, float alpha) {
        return scratch.set(base.r, base.g, base.b, base.a * alpha);
    }

    private void drawIcon(ShapeRenderer shapes, Campaign campaign, Placed p) {
        float a = p.iconAlpha;
        float r = p.iconRadius;
        float cx = p.x;
        float cy = p.y + r * 1.1f;
        boolean province = p.city.tier() == CityTier.PROVINCE;

        // 落地阴影
        shapes.setColor(c(SHADOW, a));
        shapes.ellipse(cx - r * 0.8f, p.y - r * 0.18f, r * 1.6f, r * 0.45f, 20);
        // 小尖角指向城址，让图标像「图钉」
        shapes.setColor(c(DARK, a));
        shapes.triangle(cx - r * 0.45f, cy - r * 0.55f, cx + r * 0.45f, cy - r * 0.55f, cx, p.y + r * 0.02f);

        if (province) {
            shapes.setColor(c(DARK, a));
            shapes.circle(cx, cy, r + 4.2f, 28);
            shapes.setColor(c(GOLD, a));
            shapes.circle(cx, cy, r + 2.6f, 28);
        }
        shapes.setColor(c(DARK, a));
        shapes.circle(cx, cy, r + 1.6f, 28);
        shapes.setColor(c(LIGHT, a));
        shapes.circle(cx, cy, r, 28);

        int rgb = campaign.factionColor(p.city.factionId());
        factionColor.set((rgb << 8) | 0xFF);
        shapes.setColor(c(factionColor, a));
        shapes.circle(cx, cy, r * 0.8f, 28);

        // 城墙轮廓：州城大方、郡城中方、小城只留矮墙
        shapes.setColor(c(LIGHT, a));
        float bw = p.city.tier() == CityTier.SMALL ? r * 0.70f : r * 0.88f;
        float bh = p.city.tier() == CityTier.PROVINCE ? r * 0.58f : r * 0.48f;
        float bx = cx - bw / 2f;
        float by = cy - r * 0.36f;
        shapes.rect(bx, by, bw, bh);
        shapes.setColor(c(DARK, a));
        shapes.rect(bx + 1.2f, by + 1.2f, bw - 2.4f, bh - 2.4f);
        shapes.setColor(c(LIGHT, a));
        shapes.rect(bx + 2.2f, by + 2.2f, bw - 4.4f, bh - 4.4f);
        if (p.city.tier() != CityTier.SMALL) {
            float mw = bw * 0.22f;
            float mh = r * (p.city.tier() == CityTier.PROVINCE ? 0.24f : 0.18f);
            shapes.rect(bx, by + bh, mw, mh);
            shapes.rect(cx - mw / 2f, by + bh, mw, mh);
            shapes.rect(bx + bw - mw, by + bh, mw, mh);
        }
        shapes.setColor(c(factionColor, a));
        shapes.rect(cx - bw * 0.12f, by + 2.2f, bw * 0.24f, bh * 0.55f);
    }

    @Override
    public void close() {
        // 不持有需要释放的资源
    }
}
