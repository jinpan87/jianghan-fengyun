package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.economy.CityOutlook;
import com.jianghan.fengyun.sim.faction.Faction;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.Stats5;
import com.jianghan.fengyun.sim.campaign.Campaign;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 城池信息面板：基础数值、兵种池、旬末收支预览、驻城武将。
 * 以弹框形式贴在城池旁边（随地图拖动跟随，并夹在屏幕内），右上角有关闭按钮；
 * 只读展示，不修改任何游戏状态——内政与军事行动走左键城池命令菜单（{@link CityMenu}）。
 */
public final class CityPanel {

    public static final float WIDTH = 448f;
    private static final float ROW = 40f;
    private static final float FACE = 34f;

    private static final float PAD = 16f;
    private static final float LINE = 23f;
    private static final float GAP = 36f;
    private static final float MARGIN = 8f;
    private static final float CLOSE = 22f;

    private static final Color BG = new Color(0.07f, 0.09f, 0.08f, 0.93f);
    private static final Color EDGE = new Color(0.60f, 0.50f, 0.28f, 1f);
    private static final Color TEXT = new Color(0.92f, 0.90f, 0.82f, 1f);
    private static final Color DIM = new Color(0.62f, 0.62f, 0.56f, 1f);
    private static final Color ACCENT = new Color(0.91f, 0.77f, 0.42f, 1f);
    private static final Color GOOD = new Color(0.55f, 0.85f, 0.55f, 1f);
    private static final Color BAD = new Color(0.95f, 0.50f, 0.45f, 1f);
    private static final Color HIGH = new Color(1f, 0.85f, 0.35f, 1f);

    private final GlyphLayout glyphs = new GlyphLayout();
    private final Color factionColor = new Color();
    private final OfficerCard officerCard = new OfficerCard();
    private Officer hoverOfficer;

    /** 弹框左下角与高度（y 向上的 UI 坐标系），由 {@link #layout} 每帧更新。 */
    private float boxX;
    private float boxY;
    private float boxH;

    /** 弹框内容总高度：标题 3 行 + 四个分区 + 武将表。 */
    static float contentHeight(int officers) {
        float h = PAD * 2f;
        h += 28f + LINE + LINE + LINE + 4f;         // 标题、等级、太守、战况
        h += LINE * 6f + 4f;                        // 城市：分区头 + 5 行
        h += LINE * 4f + 4f;                        // 兵种池：分区头 + 两行兵种 + 器械
        h += LINE * 4f + 4f;                        // 收支：分区头 + 月 / 季 / 增兵三行
        h += LINE * 2f + ROW * officers;            // 武将：分区头 + 表头 + 每人一行（带头像）
        h += LINE + 2f;                             // 底部提示
        return h;
    }

    /**
     * 按城池在屏幕上的位置摆放弹框：优先放在城右侧，放不下换到左侧，纵向居中并夹在屏幕内。
     *
     * @param anchorX 城池屏幕 x
     * @param anchorY 城池屏幕 y（UI 坐标，向上）
     */
    public void layout(float anchorX, float anchorY, int officers, float screenWidth, float screenHeight) {
        boxH = contentHeight(officers);
        float x = anchorX + GAP;
        if (x + WIDTH > screenWidth - MARGIN) {
            x = anchorX - GAP - WIDTH;
        }
        boxX = Math.max(MARGIN, Math.min(x, screenWidth - WIDTH - MARGIN));
        float y = anchorY - boxH / 2f;
        boxY = Math.min(Math.max(y, MARGIN), screenHeight - MARGIN - boxH);
    }

    /**
     * 若弹框压住右下雷达，尽量上移或左移，让小地图工具条仍可点。
     *
     * @param radarLeft 雷达左缘
     * @param radarTop 雷达工具条上缘（含按钮）
     */
    public void keepClearOf(float radarLeft, float radarTop, float screenWidth, float screenHeight) {
        if (boxX + WIDTH <= radarLeft || boxY >= radarTop) {
            return;
        }
        float up = radarTop + 6f;
        if (up + boxH <= screenHeight - MARGIN) {
            boxY = up;
            return;
        }
        boxX = Math.max(MARGIN, radarLeft - WIDTH - 8f);
        boxY = Math.min(Math.max(boxY, MARGIN), screenHeight - MARGIN - boxH);
    }

    public boolean contains(float x, float y) {
        return x >= boxX && x <= boxX + WIDTH && y >= boxY && y <= boxY + boxH;
    }

    public boolean closeHit(float x, float y) {
        float cx = boxX + WIDTH - CLOSE - 8f;
        float cy = boxY + boxH - CLOSE - 8f;
        return x >= cx && x <= cx + CLOSE && y >= cy && y <= cy + CLOSE;
    }

    public void draw(
        ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts,
        Campaign campaign, City city, float mouseX, float mouseY
    ) {
        float x0 = boxX;
        float top = boxY + boxH;

        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(EDGE);
        shapes.rect(x0 - 2f, boxY - 2f, WIDTH + 4f, boxH + 4f);
        shapes.setColor(BG);
        shapes.rect(x0, boxY, WIDTH, boxH);
        boolean overClose = closeHit(mouseX, mouseY);
        shapes.setColor(overClose ? BAD : EDGE);
        float cx = x0 + WIDTH - CLOSE - 8f;
        float cy = top - CLOSE - 8f;
        shapes.rect(cx, cy, CLOSE, CLOSE);
        shapes.setColor(BG);
        shapes.rect(cx + 2f, cy + 2f, CLOSE - 4f, CLOSE - 4f);
        shapes.end();
        Gdx.gl.glLineWidth(2f);
        shapes.begin(ShapeRenderer.ShapeType.Line);
        shapes.setColor(overClose ? BAD : TEXT);
        shapes.line(cx + 6f, cy + 6f, cx + CLOSE - 6f, cy + CLOSE - 6f);
        shapes.line(cx + 6f, cy + CLOSE - 6f, cx + CLOSE - 6f, cy + 6f);
        shapes.end();

        BitmapFont title = fonts.title();
        BitmapFont body = fonts.body();
        boolean blank = Campaign.blank(city.factionId());
        Faction faction = blank ? null : campaign.faction(city.factionId());
        factionColor.set((campaign.factionColor(city.factionId()) << 8) | 0xFF);

        batch.begin();
        float x = x0 + PAD;
        float y = top - PAD;

        // 标题行：城名 + 势力
        glyphs.setText(title, city.name());
        title.setColor(TEXT);
        title.draw(batch, glyphs, x, y);
        float nameW = glyphs.width;
        body.setColor(factionColor.cpy().lerp(Color.WHITE, 0.35f));
        String owner = blank ? "空白" : faction.name()
            + (campaign.isFounded(faction.id()) ? "（已建国）" : "") + " · " + faction.personality().label();
        body.draw(batch, owner, x + nameW + 14f, y - 3f);
        y -= 28f;

        String governor = campaign.governorOf(city)
            .map(g -> g.name() + "（治理 " + oneDecimal(campaign.governanceScore(city)) + "）")
            .orElse("空缺（代理 40）");
        String province = city.province().isEmpty() ? "" : city.province() + " · ";
        text(body, province + city.tier().label() + " · 格 (" + city.hex().q() + "," + city.hex().r() + ")", x, y, DIM, batch);
        y -= LINE;
        text(body, "太守 " + governor, x, y, DIM, batch);
        y -= LINE;
        String war = com.jianghan.fengyun.sim.battle.SiegePressure.status(campaign, city);
        text(body, "战况 " + war, x, y, "平稳".equals(war) ? DIM : BAD, batch);
        y -= LINE + 4f;

        // 城市
        y = section(batch, body, "城市", x, y);
        y = twoCols(batch, body, x, y,
            "人口", num(city.population()) + " / " + num(city.tier().populationCap()),
            "民心", String.valueOf(city.loyalty()));
        y = twoCols(batch, body, x, y,
            "农业", city.agriculture() + " / " + city.tier().developmentCap(),
            "商业", city.commerce() + " / " + city.tier().developmentCap());
        y = twoCols(batch, body, x, y,
            "金", num(city.gold()),
            "粮", num(city.food()));
        y = twoCols(batch, body, x, y,
            "城墙", num(city.wall()) + " / " + num(city.wallMax()),
            "训练", String.valueOf(city.training()));
        y = twoCols(batch, body, x, y,
            "士气", String.valueOf(city.morale()),
            "驻军", num(city.pool().total()));
        y -= 4f;

        // 兵种池
        y = section(batch, body,
            "兵种池  " + num(city.pool().total()) + " / " + num(city.garrisonCap()), x, y);
        TroopType[] row1 = {TroopType.CAVALRY, TroopType.INFANTRY, TroopType.SPEAR};
        TroopType[] row2 = {TroopType.ARCHER, TroopType.SIEGE};
        y = troopRow(batch, body, city, row1, x, y);
        y = troopRow(batch, body, city, row2, x, y, "伤兵 " + num(city.pool().totalWounded()));
        text(body, "器械  冲车 " + city.engines().ram() + "  井阑 " + city.engines().tower()
            + "  投石 " + city.engines().catapult(), x, y, DIM, batch);
        y -= LINE + 4f;

        // 收支预览：金按月、粮按季、增兵按旬
        CityOutlook p = CityOutlook.of(campaign, city);
        y = section(batch, body,
            "收支预计（" + campaign.season().label() + "，无战事，含监管加成）", x, y);
        text(body, "月税金", x, y, DIM, batch);
        text(body, "+" + num(p.monthTax()) + " / 军饷 -" + num(p.monthPayroll()), x + 60f, y,
            p.monthNetGold() >= 0 ? GOOD : BAD, batch);
        text(body, p.decadesToMonthEnd() == 0 ? "本旬末结" : "再 " + p.decadesToMonthEnd() + " 旬", x + 340f, y, DIM, batch);
        y -= LINE;
        text(body, "季粮", x, y, DIM, batch);
        text(body, "+" + num(p.quarterGrain()) + " / 口粮 -" + num(p.quarterRation()), x + 60f, y,
            p.quarterNetFood() >= 0 ? GOOD : BAD, batch);
        text(body, p.decadesToQuarterEnd() == 0 ? "本旬末结" : "再 " + p.decadesToQuarterEnd() + " 旬", x + 340f, y, DIM, batch);
        y -= LINE;
        text(body, "增兵", x, y, DIM, batch);
        text(body, !city.recruiting() ? "常设征兵未开启"
            : p.decadeRecruit() > 0 ? "本旬末 +" + num(p.decadeRecruit()) + " 人"
            : "本旬不增：" + (p.recruitBlocker() == null ? "金粮不足" : p.recruitBlocker()),
            x + 60f, y, p.decadeRecruit() > 0 && city.recruiting() ? GOOD : DIM, batch);
        y -= LINE + 4f;

        // 武将
        List<Officer> officers = campaign.officersIn(city.id()).stream()
            .sorted(Comparator.comparingInt((Officer o) -> o.role().ordinal()))
            .toList();
        y = section(batch, body, "驻城武将 " + officers.size(), x, y);
        float[] cols = {0f, 124f, 166f, 208f, 250f, 292f, 338f, 386f};
        String[] heads = {"姓名", "统", "武", "智", "政", "魅", "岗位", "专长"};
        for (int i = 0; i < heads.length; i++) {
            text(body, heads[i], x + cols[i], y, DIM, batch);
        }
        y -= LINE;
        List<float[]> faces = new ArrayList<>();
        hoverOfficer = null;
        for (Officer o : officers) {
            Stats5 s = o.stats();
            if (mouseX >= boxX && mouseX <= boxX + WIDTH && mouseY <= y && mouseY > y - ROW) {
                hoverOfficer = o;
            }
            faces.add(new float[] {x, y - ROW + (ROW - FACE) / 2f});
            y -= (ROW - LINE) / 2f;
            text(body, o.name(), x + 44f, y, TEXT, batch);
            statCell(batch, body, s.lead(), x + cols[1], y);
            statCell(batch, body, s.war(), x + cols[2], y);
            statCell(batch, body, s.intel(), x + cols[3], y);
            statCell(batch, body, s.pol(), x + cols[4], y);
            statCell(batch, body, s.cha(), x + cols[5], y);
            text(body, o.role().label(), x + cols[6], y,
                o.role().ordinal() == 0 ? ACCENT : DIM, batch);
            text(body, o.person().specialty().label(), x + cols[7], y, DIM, batch);
            y -= LINE + (ROW - LINE) / 2f;
        }
        boolean mine = faction != null && faction.isPlayer();
        text(body, mine ? "左键城池：设施监管 / 出征" : "左键选中己方部队后可进攻此城", x, boxY + PAD - 2f + LINE * 0.5f, DIM, batch);
        batch.end();

        // 头像：有 portraits/{id}.png 用贴图，否则回退程序半身像
        int rgb = campaign.factionColor(city.factionId());
        com.badlogic.gdx.graphics.g2d.TextureRegion[] portraits =
            new com.badlogic.gdx.graphics.g2d.TextureRegion[officers.size()];
        for (int i = 0; i < officers.size(); i++) {
            portraits[i] = Portraits.cached(shapes, officers.get(i).person(), rgb);
        }
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (int i = 0; i < officers.size(); i++) {
            float[] f = faces.get(i);
            shapes.setColor(EDGE);
            shapes.rect(f[0] - 1.5f, f[1] - 1.5f, FACE + 3f, FACE + 3f);
        }
        shapes.end();
        batch.begin();
        batch.setColor(Color.WHITE);
        for (int i = 0; i < officers.size(); i++) {
            float[] f = faces.get(i);
            batch.draw(portraits[i], f[0], f[1], FACE, FACE);
        }
        batch.end();
        if (hoverOfficer != null) {
            officerCard.draw(shapes, batch, fonts, campaign, hoverOfficer, mouseX, mouseY,
                Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        }
    }

    private float section(SpriteBatch batch, BitmapFont font, String label, float x, float y) {
        text(font, "◆ " + label, x, y, ACCENT, batch);
        return y - LINE;
    }

    private float twoCols(
        SpriteBatch batch, BitmapFont font, float x, float y,
        String k1, String v1, String k2, String v2
    ) {
        text(font, k1, x, y, DIM, batch);
        text(font, v1, x + 60f, y, TEXT, batch);
        text(font, k2, x + 230f, y, DIM, batch);
        text(font, v2, x + 304f, y, TEXT, batch);
        return y - LINE;
    }

    private float troopRow(
        SpriteBatch batch, BitmapFont font, City city, TroopType[] types, float x, float y
    ) {
        return troopRow(batch, font, city, types, x, y, null);
    }

    private float troopRow(
        SpriteBatch batch, BitmapFont font, City city, TroopType[] types, float x, float y, String extra
    ) {
        for (int i = 0; i < types.length; i++) {
            float cx = x + i * 135f;
            text(font, types[i].label(), cx, y, DIM, batch);
            text(font, num(city.pool().ready(types[i])), cx + 56f, y, TEXT, batch);
        }
        if (extra != null) {
            text(font, extra, x + types.length * 135f, y, DIM, batch);
        }
        return y - LINE;
    }

    private void statCell(SpriteBatch batch, BitmapFont font, int value, float x, float y) {
        Color c = value >= 90 ? HIGH : value >= 80 ? GOOD : value < 50 ? DIM : TEXT;
        text(font, String.valueOf(value), x, y, c, batch);
    }

    private void text(BitmapFont font, String s, float x, float y, Color color, SpriteBatch batch) {
        font.setColor(color);
        font.draw(batch, s, x, y);
    }

    private static String num(int v) {
        return String.format("%,d", v);
    }

    private static String signed(int v) {
        return (v >= 0 ? "+" : "-") + String.format("%,d", Math.abs(v));
    }

    private static String oneDecimal(double v) {
        return String.format("%.1f", v);
    }
}
