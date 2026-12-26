package com.jianghan.fengyun.core.war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector3;
import com.jianghan.fengyun.core.map.HexLayout;
import com.jianghan.fengyun.core.map.terrain.TerrainWorld;
import com.jianghan.fengyun.core.ui.UiFonts;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.ArmyStatus;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Hex;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 野外军队的表现层：每支军队一面军旗（旗上写主将的姓，建国后写国名）加几名行军的小兵，
 * 位置、兵力数都是「视觉状态」，由战事演出按事件逐步推进；不在演出时每帧与模拟状态对齐。
 */
public final class ArmyLayer {

    /** 一支军队的视觉状态（世界坐标）。 */
    public static final class Visual {
        public final String id;
        public float x;
        public float y;
        public int men;
        public float alpha = 1f;
        public float scale = 1f;
        public float offX;
        public float offY;
        public float flash;
        public float pop = 1f;

        Visual(String id) {
            this.id = id;
        }
    }

    private static final Color SHADOW = new Color(0f, 0f, 0f, 0.32f);
    private static final Color POLE = new Color(0.34f, 0.24f, 0.14f, 1f);
    private static final Color SKIN = new Color(0.90f, 0.74f, 0.58f, 1f);
    private static final Color GOLD = new Color(0.97f, 0.82f, 0.38f, 1f);
    private static final Color GREY = new Color(0.55f, 0.55f, 0.55f, 1f);

    private final HexLayout layout;
    private final TerrainWorld world;
    private final Map<String, Visual> visuals = new LinkedHashMap<>();
    private final Vector3 tmp = new Vector3();
    private final Vector3 tmp2 = new Vector3();
    private final GlyphLayout glyphs = new GlyphLayout();
    private final Color base = new Color();
    private final Color dark = new Color();
    private final Color paint = new Color();

    private com.jianghan.fengyun.core.Settings.ArmyInfo infoMode = com.jianghan.fengyun.core.Settings.ArmyInfo.FULL;
    private boolean suppressed;

    /** 部队情报档位（设计书 15.3）：详细、简略、隐藏。 */
    public void setInfoMode(com.jianghan.fengyun.core.Settings.ArmyInfo mode) {
        this.infoMode = mode;
    }

    /** 暂时隐藏全部部队标识（按住 Ctrl），方便点被遮住的格子。 */
    public void setSuppressed(boolean on) {
        this.suppressed = on;
    }

    public ArmyLayer(HexLayout layout, TerrainWorld world) {
        this.layout = layout;
        this.world = world;
    }

    public Visual visual(String armyId) {
        return visuals.get(armyId);
    }

    public Visual ensure(Army a) {
        return visuals.computeIfAbsent(a.id(), id -> {
            Visual v = new Visual(id);
            v.x = layout.centerX(a.hex());
            v.y = layout.centerY(a.hex());
            v.men = a.men();
            v.pop = 0f;
            return v;
        });
    }

    public void remove(String armyId) {
        visuals.remove(armyId);
    }

    /** 与模拟状态完全对齐：新出征的军队出现，已注销的消失，位置与兵力同步。 */
    public void syncAll(Campaign campaign, float delta) {
        List<String> alive = new ArrayList<>();
        for (Army a : campaign.armies()) {
            Visual v = ensure(a);
            alive.add(a.id());
            v.x = layout.centerX(a.hex());
            v.y = layout.centerY(a.hex());
            v.men = a.men();
            v.alpha = 1f;
            v.scale = 1f;
            v.offX = 0f;
            v.offY = 0f;
            v.flash = 0f;
        }
        visuals.keySet().retainAll(alive);
    }

    /** 新出征的军队从小到大「冒」出来。 */
    public void tick(float delta) {
        for (Visual v : visuals.values()) {
            v.pop = Math.min(1f, v.pop + delta * 2.5f);
        }
    }

    public float worldX(Hex h) {
        return layout.centerX(h);
    }

    public float worldY(Hex h) {
        return layout.centerY(h);
    }

    private boolean project(PerspectiveCamera camera, float wx, float wy, Vector3 out) {
        out.set(wx, wy, world.heightAt(wx, wy));
        camera.project(out);
        return out.z >= 0f && out.z <= 1f;
    }

    /** 屏幕尺度：远了略小、近了略大，上下限夹住以保证旗上字清晰。 */
    private static float scaleFor(float distance) {
        return Math.max(0.8f, Math.min(2.1f, (float) Math.sqrt(1700f / Math.max(distance, 1f))));
    }

    private static void colorOf(int rgb, Color out) {
        out.set((rgb << 8) | 0xFF);
    }

    // ------------------------------------------------------------------ 绘制

    public void draw(
        ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, PerspectiveCamera camera, float distance,
        Campaign campaign, String selectedId, float time
    ) {
        float k = scaleFor(distance);
        if (suppressed) {
            return;
        }
        List<Visual> order = new ArrayList<>(visuals.values());
        order.sort(Comparator.comparingDouble(v -> -(v.y + v.offY)));
        float w = Gdx.graphics.getWidth();
        float h = Gdx.graphics.getHeight();

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        List<Object[]> labels = new ArrayList<>();
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (Visual v : order) {
            Army a = armyOrNull(campaign, v.id);
            if (a == null || !project(camera, v.x + v.offX, v.y + v.offY, tmp)) {
                continue;
            }
            if (tmp.x < -60f || tmp.x > w + 60f || tmp.y < -60f || tmp.y > h + 80f) {
                continue;
            }
            float s = k * v.scale * (0.4f + 0.6f * v.pop);
            colorOf(campaign.faction(a.factionId()).colorRgb(), base);
            if (a.status() == ArmyStatus.RETREATING) {
                base.lerp(GREY, 0.5f);
            }
            dark.set(base).mul(0.55f, 0.55f, 0.55f, 1f);
            String text = campaign.bannerText(a);
            glyphs.setText(fonts.label(), text);
            var troop = mainTroop(a);
            labels.add(new Object[] {tmp.x, tmp.y, s, v, text, glyphs.width, a, troop});
            drawBody(shapes, tmp.x, tmp.y, s, v, a, a.id().equals(selectedId), time, glyphs.width, troop,
                TroopSprites.get(troop) == null);
        }
        shapes.end();

        batch.begin();
        for (Object[] l : labels) {
            TextureRegion sprite = TroopSprites.get((com.jianghan.fengyun.sim.army.TroopType) l[7]);
            if (sprite == null) {
                continue;
            }
            float sx = (Float) l[0];
            float sy = (Float) l[1];
            float s = (Float) l[2];
            Visual v = (Visual) l[3];
            int n = Math.max(2, Math.min(9, v.men / 1000 + 2));
            batch.setColor(1f, 1f, 1f, v.alpha);
            for (int i = 0; i < n; i++) {
                int col = i % 3;
                int row = i / 3;
                float px = sx + (col - 1) * 9f * s + (row % 2) * 3f * s;
                float py = sy + (row - 1) * 3.2f * s + 2f * s;
                batch.draw(sprite, px - 8f * s, py, 16f * s, 16f * s);
            }
        }
        batch.setColor(Color.WHITE);
        BitmapFont label = fonts.label();
        for (Object[] l : labels) {
            float sx = (Float) l[0];
            float sy = (Float) l[1];
            float s = (Float) l[2];
            Visual v = (Visual) l[3];
            String text = (String) l[4];
            float tw = (Float) l[5];
            Army a = (Army) l[6];
            float pw = Math.max(30f * s, tw + 12f);
            float cx = sx + 1f * s + pw / 2f;
            float cy = sy + (38f - 10f) * s;
            if (infoMode == com.jianghan.fengyun.core.Settings.ArmyInfo.HIDDEN) {
                continue;
            }
            label.setColor(paint.set(1f, 0.98f, 0.9f, v.alpha));
            label.draw(batch, text, cx - tw / 2f, cy + label.getCapHeight() * 0.5f);
            if (infoMode == com.jianghan.fengyun.core.Settings.ArmyInfo.BRIEF) {
                continue;
            }
            // 兵力数
            label.getData().setScale(0.8f);
            glyphs.setText(label, String.format("%,d", v.men));
            label.setColor(paint.set(0.95f, 0.95f, 0.88f, v.alpha));
            label.draw(batch, glyphs, sx - glyphs.width / 2f, sy - 11f * s);
            label.getData().setScale(1f);
            if (a.status() == ArmyStatus.RETREATING) {
                label.setColor(paint.set(1f, 0.75f, 0.45f, v.alpha));
                label.draw(batch, "退", sx + pw + 4f * s, sy + 30f * s);
            } else if (a.status() == ArmyStatus.CAMP) {
                label.setColor(paint.set(0.8f, 0.9f, 1f, v.alpha));
                label.draw(batch, "营", sx + pw + 4f * s, sy + 30f * s);
            }
        }
        batch.end();
    }

    /** 野外工事：营垒画成小帐篷，渡口画成小船与栈桥，施工中的半透明并标出进度。 */
    public void drawSites(
        ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, PerspectiveCamera camera, float distance, Campaign campaign
    ) {
        if (campaign.sites().isEmpty()) {
            return;
        }
        float k = scaleFor(distance);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        List<Object[]> tags = new ArrayList<>();
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (var site : campaign.sites()) {
            if (!project(camera, layout.centerX(site.hex()), layout.centerY(site.hex()), tmp)) {
                continue;
            }
            float al = site.done() ? 1f : 0.55f;
            colorOf(campaign.faction(site.factionId()).colorRgb(), base);
            float sx = tmp.x;
            float sy = tmp.y;
            boolean solid = site.done() && site.kind().garrison()
                && com.jianghan.fengyun.core.map.terrain.CityModels.scaleFor(distance) >= 0.03f;
            if (solid) {
                tags.add(new Object[] {sx, sy, site});
                continue;
            }
            // 地面圈
            shapes.setColor(paint.set(0f, 0f, 0f, 0.25f * al));
            shapes.ellipse(sx - 18f * k, sy - 6f * k, 36f * k, 12f * k, 20);
            if (site.kind() == com.jianghan.fengyun.sim.army.WorkSite.Kind.FORTRESS) {
                shapes.setColor(paint.set(0.55f, 0.46f, 0.30f, al));
                shapes.rect(sx - 11f * k, sy - 2f * k, 22f * k, 12f * k);
                shapes.setColor(paint.set(base.r, base.g, base.b, al));
                shapes.rect(sx - 11f * k, sy + 8f * k, 22f * k, 2.2f * k);
            } else if (site.kind() == com.jianghan.fengyun.sim.army.WorkSite.Kind.CAMP) {
                shapes.setColor(paint.set(0.80f, 0.74f, 0.58f, al));
                shapes.triangle(sx - 12f * k, sy, sx + 12f * k, sy, sx, sy + 15f * k);
                shapes.setColor(paint.set(0.45f, 0.38f, 0.26f, al));
                shapes.triangle(sx - 3f * k, sy, sx + 3f * k, sy, sx, sy + 8f * k);
                shapes.setColor(paint.set(base.r, base.g, base.b, al));
                shapes.rect(sx - 0.7f * k, sy + 15f * k, 1.4f * k, 8f * k);
                shapes.triangle(sx + 0.7f * k, sy + 23f * k, sx + 8f * k, sy + 20f * k, sx + 0.7f * k, sy + 17f * k);
            } else {
                shapes.setColor(paint.set(0.40f, 0.28f, 0.16f, al));
                shapes.rect(sx - 14f * k, sy - 1f * k, 28f * k, 3f * k);
                shapes.setColor(paint.set(0.58f, 0.42f, 0.24f, al));
                shapes.ellipse(sx - 9f * k, sy + 2f * k, 18f * k, 7f * k, 16);
                shapes.setColor(paint.set(0.30f, 0.20f, 0.12f, al));
                shapes.rect(sx - 0.6f * k, sy + 5f * k, 1.2f * k, 12f * k);
                shapes.setColor(paint.set(base.r, base.g, base.b, al));
                shapes.triangle(sx + 0.6f * k, sy + 16f * k, sx + 8f * k, sy + 8f * k, sx + 0.6f * k, sy + 7f * k);
            }
            if (!site.done()) {
                float bw = 28f * k;
                shapes.setColor(paint.set(0f, 0f, 0f, 0.6f));
                shapes.rect(sx - bw / 2f, sy - 10f * k, bw, 3f * k);
                shapes.setColor(paint.set(0.95f, 0.8f, 0.4f, 1f));
                shapes.rect(sx - bw / 2f, sy - 10f * k, bw * site.daysDone() / site.kind().days(), 3f * k);
            }
            tags.add(new Object[] {sx, sy, site});
        }
        shapes.end();
        batch.begin();
        BitmapFont label = fonts.label();
        label.getData().setScale(0.75f);
        for (Object[] t : tags) {
            var site = (com.jianghan.fengyun.sim.army.WorkSite) t[2];
            String text = siteName(campaign, site) + (site.done() ? "" : "（" + site.daysDone() + "/" + site.kind().days() + "）");
            if (site.done() && site.durabilityMax() > 0) {
                text += " 耐久 " + site.durability() + "/" + site.durabilityMax();
            }
            glyphs.setText(label, text);
            label.setColor(paint.set(1f, 0.96f, 0.82f, 0.95f));
            label.draw(batch, text, (Float) t[0] - glyphs.width / 2f, (Float) t[1] - 13f * k);
        }
        label.getData().setScale(1f);
        batch.end();
    }

    private static String siteName(Campaign campaign, com.jianghan.fengyun.sim.army.WorkSite site) {
        if (site.kind() == com.jianghan.fengyun.sim.army.WorkSite.Kind.FORTRESS) {
            var hold = campaign.map().landmarkAt(site.hex());
            if (hold != null) {
                return hold.name();
            }
        }
        return site.kind().label();
    }

    private static Army armyOrNull(Campaign campaign, String id) {
        for (Army a : campaign.armies()) {
            if (a.id().equals(id)) {
                return a;
            }
        }
        return null;
    }

    private static com.jianghan.fengyun.sim.army.TroopType mainTroop(Army a) {
        com.jianghan.fengyun.sim.army.TroopType best = com.jianghan.fengyun.sim.army.TroopType.INFANTRY;
        int men = -1;
        for (var slot : a.slots()) {
            if (slot.men() > men) {
                men = slot.men();
                best = slot.troop();
            }
        }
        return best;
    }

    private void drawBody(
        ShapeRenderer s, float sx, float sy, float k, Visual v, Army a, boolean selected, float time, float textW,
        com.jianghan.fengyun.sim.army.TroopType troop, boolean soldiers
    ) {
        float al = v.alpha;
        // 落地阴影与选中环
        s.setColor(paint.set(SHADOW.r, SHADOW.g, SHADOW.b, SHADOW.a * al));
        s.ellipse(sx - 20f * k, sy - 6f * k, 40f * k, 12f * k, 20);
        if (selected) {
            s.setColor(paint.set(GOLD.r, GOLD.g, GOLD.b, al));
            s.ellipse(sx - 25f * k, sy - 9f * k, 50f * k, 18f * k, 24);
            s.setColor(paint.set(0.12f, 0.1f, 0.06f, al));
            s.ellipse(sx - 22.5f * k, sy - 7.2f * k, 45f * k, 14.4f * k, 24);
        }
        // 小兵：每千人一队，最多九个。有兵种贴图时改由 SpriteBatch 画。
        if (soldiers) {
            int n = Math.max(2, Math.min(9, v.men / 1000 + 2));
            for (int i = 0; i < n; i++) {
                int col = i % 3;
                int row = i / 3;
                float px = sx + (col - 1) * 9f * k + (row % 2) * 3f * k;
                float py = sy + (row - 1) * 3.2f * k + 2f * k;
                drawSoldier(s, px, py, k, al, troop);
            }
        }
        // 旗杆与旗面
        float top = sy + 40f * k;
        s.setColor(paint.set(POLE.r, POLE.g, POLE.b, al));
        s.rect(sx - 0.9f * k, sy + 2f * k, 1.8f * k, 38f * k);
        s.setColor(paint.set(GOLD.r, GOLD.g, GOLD.b, al));
        s.circle(sx, top + 1f * k, 1.8f * k, 8);
        float pw = Math.max(30f * k, textW + 12f);
        float ph = 20f * k;
        int strips = 9;
        float sw = pw / strips;
        boolean calm = a.status() == ArmyStatus.CAMP;
        boolean moving = !calm && a.status() != ArmyStatus.DISBANDED;
        for (int i = 0; i < strips; i++) {
            float wave = (float) Math.sin(time * (moving ? 6f : 2.2f) - i * 0.75f) * (moving ? 2.1f : 0.9f) * k * (i / (float) strips);
            float droop = a.status() == ArmyStatus.RETREATING ? -i * 0.35f * k : 0f;
            float x0 = sx + 0.9f * k + i * sw;
            float y0 = top - ph + wave + droop;
            s.setColor(paint.set(dark.r, dark.g, dark.b, al));
            s.rect(x0, y0 - 1.2f * k, sw + 0.6f, ph + 2.4f * k);
            s.setColor(paint.set(base.r, base.g, base.b, al));
            s.rect(x0, y0, sw + 0.6f, ph);
        }
        // 燕尾
        float tailWave = (float) Math.sin(time * 6f - strips * 0.75f) * 1.6f * k;
        s.setColor(paint.set(base.r, base.g, base.b, al));
        s.triangle(sx + 0.9f * k + pw, top - ph + tailWave, sx + 0.9f * k + pw, top + tailWave,
            sx + 0.9f * k + pw - 5f * k, top - ph / 2f + tailWave);
        if (selected) {
            s.setColor(paint.set(GOLD.r, GOLD.g, GOLD.b, al));
            s.rect(sx + 0.9f * k, top - 1f * k, pw, 1.6f * k);
            s.rect(sx + 0.9f * k, top - ph - 0.6f * k, pw, 1.6f * k);
        }
        // 兵力条
        float bw = 34f * k;
        float init = Math.max(1, a.initialMen());
        float frac = Math.max(0f, Math.min(1f, v.men / init));
        s.setColor(paint.set(0f, 0f, 0f, 0.6f * al));
        s.rect(sx - bw / 2f, sy - 18f * k, bw, 3.6f * k);
        s.setColor(paint.set(1f - frac, 0.3f + 0.6f * frac, 0.22f, al));
        s.rect(sx - bw / 2f + 0.5f, sy - 17.5f * k, (bw - 1f) * frac, 2.6f * k);
        // 受击闪白
        if (v.flash > 0f) {
            s.setColor(paint.set(1f, 1f, 1f, Math.min(0.75f, v.flash) * al));
            s.ellipse(sx - 18f * k, sy - 4f * k, 36f * k, 22f * k, 16);
        }
    }

    private void drawSoldier(
        ShapeRenderer s, float px, float py, float k, float al,
        com.jianghan.fengyun.sim.army.TroopType troop
    ) {
        switch (troop) {
            case CAVALRY -> {
                s.setColor(paint.set(0.36f, 0.24f, 0.14f, al));
                s.ellipse(px - 4.2f * k, py, 8.4f * k, 3.4f * k, 10);
                s.rect(px + 2.6f * k, py + 2.2f * k, 2.4f * k, 3.2f * k);
            }
            case SIEGE -> {
                s.setColor(paint.set(0.40f, 0.28f, 0.16f, al));
                s.rect(px - 3.4f * k, py, 6.8f * k, 3.2f * k);
                s.circle(px - 2.2f * k, py, 1.3f * k, 8);
                s.circle(px + 2.2f * k, py, 1.3f * k, 8);
            }
            default -> {
            }
        }
        s.setColor(paint.set(0.22f, 0.2f, 0.18f, al));
        if (troop == com.jianghan.fengyun.sim.army.TroopType.SPEAR) {
            s.rect(px + 2.2f * k, py, 0.8f * k, 13.5f * k);
        } else if (troop == com.jianghan.fengyun.sim.army.TroopType.ARCHER) {
            s.arc(px + 2.4f * k, py + 5.5f * k, 3.2f * k, 250f, 220f, 8);
        } else if (troop != com.jianghan.fengyun.sim.army.TroopType.SIEGE) {
            s.rect(px + 2f * k, py, 0.9f * k, 11f * k);
        }
        s.setColor(paint.set(dark.r, dark.g, dark.b, al));
        s.rect(px - 2.4f * k, py + (troop == com.jianghan.fengyun.sim.army.TroopType.CAVALRY ? 2.4f * k : 0f),
            4.8f * k, 5.6f * k);
        s.setColor(paint.set(base.r, base.g, base.b, al));
        s.rect(px - 2.4f * k, py + 2.2f * k + (troop == com.jianghan.fengyun.sim.army.TroopType.CAVALRY ? 2.4f * k : 0f),
            4.8f * k, 3.4f * k);
        s.setColor(paint.set(SKIN.r, SKIN.g, SKIN.b, al));
        float head = troop == com.jianghan.fengyun.sim.army.TroopType.CAVALRY ? 9.6f : 7.4f;
        s.circle(px, py + head * k, 2f * k, 8);
        s.setColor(paint.set(0.18f, 0.18f, 0.2f, al));
        s.arc(px, py + (head + 0.4f) * k, 2.2f * k, 0f, 180f, 6);
    }

    /** 屏幕点（UI 坐标，y 向上）下的军队，没有返回 null。优先最近（屏幕靠下）的。 */
    public String armyAt(PerspectiveCamera camera, float distance, Campaign campaign, float uiX, float uiY) {
        float k = scaleFor(distance);
        String best = null;
        float bestY = Float.MAX_VALUE;
        for (Visual v : visuals.values()) {
            Army a = armyOrNull(campaign, v.id);
            if (a == null || !project(camera, v.x + v.offX, v.y + v.offY, tmp)) {
                continue;
            }
            float x0 = tmp.x - 22f * k;
            float x1 = tmp.x + 52f * k;
            float y0 = tmp.y - 14f * k;
            float y1 = tmp.y + 46f * k;
            if (uiX >= x0 && uiX <= x1 && uiY >= y0 && uiY <= y1 && tmp.y < bestY) {
                best = v.id;
                bestY = tmp.y;
            }
        }
        return best;
    }

    /** 某格中心的屏幕坐标（UI 坐标，y 向上）；在视野外返回 null。 */
    public float[] screenOf(PerspectiveCamera camera, Hex h) {
        if (!project(camera, layout.centerX(h), layout.centerY(h), tmp2)) {
            return null;
        }
        return new float[] {tmp2.x, tmp2.y};
    }

    /** 画一条行军路线（虚线）和终点标记。shapes 须未处于 begin 状态。 */
    public void drawRoute(ShapeRenderer shapes, PerspectiveCamera camera, List<Hex> path, int from, Color color) {
        if (path == null || path.size() - from < 2) {
            return;
        }
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glLineWidth(3f);
        shapes.begin(ShapeRenderer.ShapeType.Line);
        shapes.setColor(color);
        boolean havePrev = false;
        float px = 0f;
        float py = 0f;
        for (int i = from; i < path.size(); i++) {
            Hex hx = path.get(i);
            boolean ok = project(camera, layout.centerX(hx), layout.centerY(hx), tmp2);
            if (!ok) {
                havePrev = false;
                continue;
            }
            if (havePrev) {
                float dx = tmp2.x - px;
                float dy = tmp2.y - py;
                shapes.line(px, py, px + dx * 0.62f, py + dy * 0.62f);
            }
            px = tmp2.x;
            py = tmp2.y;
            havePrev = true;
        }
        shapes.end();
        Hex end = path.get(path.size() - 1);
        if (project(camera, layout.centerX(end), layout.centerY(end), tmp2)) {
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            shapes.setColor(color);
            float r = 7f;
            shapes.triangle(tmp2.x - r, tmp2.y, tmp2.x, tmp2.y + r, tmp2.x + r, tmp2.y);
            shapes.triangle(tmp2.x - r, tmp2.y, tmp2.x, tmp2.y - r, tmp2.x + r, tmp2.y);
            shapes.end();
        }
    }
}