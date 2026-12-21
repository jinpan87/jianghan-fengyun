package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.jianghan.fengyun.core.Settings;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.faction.Faction;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import java.util.ArrayList;
import java.util.List;

/**
 * 常驻界面（设计书 15.2，参照《三国志11 威力加强版》）：
 * 左上状态条与四个按钮、右上「？」「×」、左侧跳转列表、左下「进行」按钮与事件日志、右下小地图工具条。
 * 其余信息都是浮窗，不在这里。
 */
public final class Chrome {

    /** 按钮与列表点击的回调。 */
    public interface Host {
        void endStrategy();

        void togglePause();

        void setSpeed(float speed);

        void toggleFollow();

        void skip();

        void openOverview();

        void openIntel();

        void openSystemMenu(float x, float y);

        void openHelp();

        void askExit();

        void cycleArmyInfo();

        void toggleGrid();

        void toggleRadar();

        void jumpCity(City city);

        void jumpOfficer(Officer officer);

        void jumpArmy(Army army);
    }

    /** 每帧由游戏填入的显示状态。 */
    public static final class State {
        public String phaseText = "";
        public boolean executing;
        /** 弹窗、选目标等期间，「进行」与演出控制不可点。 */
        public boolean blocked;
        public boolean paused;
        public float speed = 1f;
        public boolean follow;
        public Settings.ArmyInfo armyInfo = Settings.ArmyInfo.FULL;
        public boolean grid;
        public boolean radarVisible = true;
        /** 小地图左边缘、上边缘（含边框，UI 坐标 y 向上）。 */
        public float radarLeft;
        public float radarTop;
        public float radarWidth;
    }

    private static final float M = 12f;
    private static final float PAD = 12f;
    private static final float LINE = 24f;
    private static final float BTN_W = 98f;
    private static final float BTN_H = 30f;
    private static final float LIST_W = 214f;
    private static final float ROW = 25f;
    private static final float LOG_W = 500f;
    private static final int LOG_LINES = 5;
    private static final float LOG_LINE = 21f;
    private static final float GO_W = 128f;
    private static final String[] TABS = {"城市", "武将", "部队"};

    private static final Color BAR = new Color(0.07f, 0.09f, 0.08f, 0.88f);
    private static final Color ROW_HOVER = new Color(0.30f, 0.26f, 0.12f, 0.9f);
    private static final Color TAB_ON = new Color(0.34f, 0.29f, 0.13f, 1f);

    private final Canvas canvas = new Canvas();
    private int tab;
    private boolean listOpen = true;
    private float scroll;
    private float listX;
    private float listY;
    private float listW;
    private float listH;

    /** 日志栏占用的高度。 */
    public static float logHeight() {
        return LOG_LINES * LOG_LINE + 20f;
    }

    public boolean isOver(float x, float y) {
        return canvas.isOverHit(x, y) || over(x, y, listX, listY, listW, listH) || logContains(x, y);
    }

    private boolean logContains(float x, float y) {
        float lx = M + GO_W + 8f;
        return over(x, y, lx, M, LOG_W, logHeight());
    }

    public boolean click(float x, float y) {
        return canvas.click(x, y);
    }

    /** 鼠标在跳转列表上时滚轮滚动；返回是否吃掉。 */
    public boolean scroll(float x, float y, float amount) {
        if (!listOpen || !over(x, y, listX, listY, listW, listH)) {
            return false;
        }
        scroll = Math.max(0f, scroll + amount * ROW * 2f);
        return true;
    }

    private static boolean over(float x, float y, float rx, float ry, float rw, float rh) {
        return rw > 0 && x >= rx && x <= rx + rw && y >= ry && y <= ry + rh;
    }

    public void draw(
        ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, Campaign campaign, float sw, float sh,
        State st, Host host, float mx, float my
    ) {
        canvas.begin(mx, my);
        BitmapFont body = fonts.body();
        Faction player = campaign.factions().stream().filter(Faction::isPlayer).findFirst().orElse(null);

        float topEdge = drawStatus(campaign, player, st, host, fonts, body, sh);
        drawCorner(host, fonts, sw, sh);
        drawJumpList(campaign, player, host, fonts, body, topEdge, sh, st);
        drawBottom(campaign, st, host, fonts, body);
        drawRadarTools(st, host, fonts, sw);
        canvas.flush(shapes, batch);
    }

    // ------------------------------------------------------------------ 左上：状态条与四个按钮

    /** 返回按钮行下沿的 y（给跳转列表接着往下排）。 */
    private float drawStatus(
        Campaign campaign, Faction player, State st, Host host, UiFonts fonts, BitmapFont body, float sh
    ) {
        int gold = 0;
        int food = 0;
        int troops = 0;
        if (player != null) {
            for (City c : campaign.citiesOf(player.id())) {
                gold += c.gold();
                food += c.food();
                troops += c.pool().total();
            }
            for (Army a : campaign.armies()) {
                if (a.factionId().equals(player.id())) {
                    troops += a.men();
                }
            }
        }
        String l1 = campaign.year() + " 年 " + campaign.month() + " 月 · " + campaign.season().label()
            + " · 第 " + campaign.decade() + " 旬 · " + (campaign.raining() ? "雨" : "晴") + " · " + st.phaseText;
        String l2 = (player == null ? "" : player.name() + (campaign.isFounded(player.id()) ? "（已建国）" : "（未建国）") + "   ")
            + "金 " + num(gold) + "   粮 " + num(food) + "   兵 " + num(troops);
        float w = Math.max(canvas.width(body, l1), canvas.width(body, l2)) + PAD * 2f;
        w = Math.max(w, 4 * BTN_W + 3 * 6f + PAD * 2f);
        float h = PAD * 2f + LINE * 2f + 8f + BTN_H;
        float top = sh - M;
        canvas.rect(M, top - h, w, h, BAR);
        canvas.rect(M, top - h, w, 2f, Canvas.EDGE);
        canvas.text(body, l1, M + PAD, top - PAD, Canvas.TEXT);
        canvas.text(body, l2, M + PAD, top - PAD - LINE, Canvas.ACCENT);
        float by = top - h + PAD - 4f;
        String[] names = {"势力一览", "情报一览", "机能", "帮助"};
        for (int i = 0; i < names.length; i++) {
            float bx = M + PAD + i * (BTN_W + 6f);
            final int k = i;
            canvas.button(fonts, names[i], bx, by, BTN_W, BTN_H, true, () -> {
                switch (k) {
                    case 0 -> host.openOverview();
                    case 1 -> host.openIntel();
                    case 2 -> host.openSystemMenu(M + PAD + 2 * (BTN_W + 6f), by);
                    default -> host.openHelp();
                }
            });
        }
        return top - h;
    }

    // ------------------------------------------------------------------ 右上：？与 ×

    private void drawCorner(Host host, UiFonts fonts, float sw, float sh) {
        float s = 34f;
        float y = sh - M - s;
        canvas.button(fonts, "×", sw - M - s, y, s, s, true, host::askExit);
        canvas.button(fonts, "？", sw - M - s * 2f - 6f, y, s, s, true, host::openHelp);
    }

    // ------------------------------------------------------------------ 左侧：跳转列表

    private void drawJumpList(
        Campaign campaign, Faction player, Host host, UiFonts fonts, BitmapFont body, float topEdge, float sh, State st
    ) {
        float bottomLimit = M + logHeight() + (st.executing ? 52f : 0f) + 10f;
        float top = topEdge - 8f;
        if (!listOpen) {
            listX = listY = listW = listH = 0f;
            canvas.button(fonts, "▶ 列表", M, top - 28f, 86f, 28f, true, () -> listOpen = true);
            return;
        }
        float avail = Math.max(120f, top - bottomLimit);
        List<Row> rows = rows(campaign, player);
        float header = 30f;
        float want = header + 6f + rows.size() * ROW + 8f;
        float h = Math.min(avail, want);
        listX = M;
        listW = LIST_W;
        listH = h;
        listY = top - h;
        canvas.rect(listX, listY, listW, h, BAR);
        canvas.rect(listX, listY, 2f, h, Canvas.EDGE);
        // 页签
        float tw = (LIST_W - 36f) / 3f;
        for (int i = 0; i < TABS.length; i++) {
            final int k = i;
            float tx = listX + 4f + i * tw;
            canvas.rect(tx, top - header, tw - 2f, header - 4f, i == tab ? TAB_ON : Canvas.BTN);
            canvas.text(body, TABS[i], tx + (tw - 2f - canvas.width(body, TABS[i])) / 2f, top - header + 20f,
                i == tab ? Canvas.ACCENT : Canvas.DIM);
            canvas.hit(tx, top - header, tw - 2f, header - 4f, () -> {
                tab = k;
                scroll = 0f;
            });
        }
        canvas.button(fonts, "◀", listX + LIST_W - 30f, top - header, 26f, header - 4f, true, () -> listOpen = false);

        float areaTop = top - header - 4f;
        float areaH = h - header - 8f;
        float maxScroll = Math.max(0f, rows.size() * ROW - areaH);
        scroll = Math.min(scroll, maxScroll);
        for (int i = 0; i < rows.size(); i++) {
            float ry = areaTop - (i + 1) * ROW + scroll;
            if (ry < listY + 4f || ry + ROW > areaTop + 0.5f) {
                continue;
            }
            Row r = rows.get(i);
            boolean hov = canvas.hover(listX + 4f, ry, LIST_W - 8f, ROW);
            if (hov) {
                canvas.rect(listX + 4f, ry, LIST_W - 8f, ROW, ROW_HOVER);
            }
            canvas.text(body, r.left, listX + 12f, ry + ROW / 2f + 6f, r.mine ? Canvas.TEXT : Canvas.DIM);
            canvas.textRight(body, r.right, listX + LIST_W - 12f, ry + ROW / 2f + 6f, Canvas.DIM);
            canvas.hit(listX + 4f, ry, LIST_W - 8f, ROW, r.go.apply(host));
        }
        if (maxScroll > 0f) {
            float bar = Math.max(24f, areaH * areaH / (rows.size() * ROW));
            float frac = scroll / maxScroll;
            canvas.rect(listX + LIST_W - 4f, areaTop - bar - (areaH - bar) * frac, 3f, bar, Canvas.EDGE);
        }
    }

    private record Row(String left, String right, boolean mine, java.util.function.Function<Host, Runnable> go) { }

    private List<Row> rows(Campaign campaign, Faction player) {
        List<Row> out = new ArrayList<>();
        String pid = player == null ? "" : player.id();
        switch (tab) {
            case 0 -> {
                List<City> cities = new ArrayList<>(campaign.cities());
                cities.sort((a, b) -> Boolean.compare(!a.factionId().equals(pid), !b.factionId().equals(pid)));
                for (City c : cities) {
                    boolean mine = c.factionId().equals(pid);
                    out.add(new Row(c.name(), (mine ? "" : campaign.factionName(c.factionId()) + " ")
                        + kilo(c.pool().total()), mine, h -> () -> h.jumpCity(c)));
                }
            }
            case 1 -> {
                for (Officer o : campaign.officers()) {
                    if (o.isCaptured() || !o.factionId().equals(pid)) {
                        continue;
                    }
                    String where = o.cityId() != null ? campaign.city(o.cityId()).name()
                        : o.armyId() != null ? "出征" : "—";
                    out.add(new Row(o.name(), where, true, h -> () -> h.jumpOfficer(o)));
                }
            }
            default -> {
                for (Army a : campaign.armies()) {
                    if (!a.factionId().equals(pid)) {
                        continue;
                    }
                    out.add(new Row(campaign.bannerText(a) + "字旗 " + campaign.officer(a.generalId()).name(),
                        kilo(a.men()), true, h -> () -> h.jumpArmy(a)));
                }
                if (out.isEmpty()) {
                    out.add(new Row("没有野外部队", "", false, h -> () -> { }));
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ 左下：进行按钮与日志

    private void drawBottom(Campaign campaign, State st, Host host, UiFonts fonts, BitmapFont body) {
        float lh = logHeight();
        // 「进行」：战略阶段即结束战略；演出中变成「演出中」并给出控制排
        boolean can = !st.executing && !st.blocked;
        canvas.rect(M - 1f, M - 1f, GO_W + 2f, lh + 2f, can ? Canvas.EDGE : new Color(0.28f, 0.28f, 0.24f, 1f));
        boolean over = can && canvas.hover(M, M, GO_W, lh);
        canvas.rect(M, M, GO_W, lh, !can ? Canvas.BTN_OFF : over ? Canvas.BTN_HOVER : Canvas.BTN);
        String a = st.executing ? "演出中" : "进行";
        BitmapFont title = fonts.title();
        canvas.text(title, a, M + (GO_W - canvas.width(title, a)) / 2f, M + lh / 2f + 22f, can ? Canvas.ACCENT : Canvas.DIM);
        String b = st.executing ? "" : "结束战略 [Enter]";
        canvas.text(body, b, M + (GO_W - canvas.width(body, b)) / 2f, M + lh / 2f - 12f, can ? Canvas.TEXT : Canvas.DIM);
        if (can) {
            canvas.hit(M, M, GO_W, lh, host::endStrategy);
        }

        if (st.executing) {
            float x = M;
            float y = M + lh + 8f;
            float w = 84f;
            canvas.button(fonts, st.paused ? "继续[空格]" : "暂停[空格]", x, y, w, 40f, true, host::togglePause);
            canvas.button(fonts, st.speed == 1f ? "●×1" : "×1", x + w + 4f, y, 60f, 40f, true, () -> host.setSpeed(1f));
            canvas.button(fonts, st.speed == 2f ? "●×2" : "×2", x + w + 68f, y, 60f, 40f, true, () -> host.setSpeed(2f));
            canvas.button(fonts, st.speed == 4f ? "●×4" : "×4", x + w + 132f, y, 60f, 40f, true, () -> host.setSpeed(4f));
            canvas.button(fonts, st.follow ? "镜头跟随" : "镜头固定", x + w + 196f, y, 84f, 40f, true, host::toggleFollow);
            canvas.button(fonts, "跳过[Enter]", x + w + 284f, y, 88f, 40f, true, host::skip);
        }

        float lx = M + GO_W + 8f;
        List<String> log = campaign.log();
        canvas.rect(lx, M, LOG_W, lh, new Color(0.06f, 0.08f, 0.07f, 0.78f));
        for (int i = 0; i < LOG_LINES && i < log.size(); i++) {
            float al = 1f - i * 0.13f;
            canvas.text(body, log.get(i), lx + 10f, M + lh - 12f - (i + 1) * LOG_LINE + 14f,
                new Color(0.92f, 0.90f, 0.82f, al));
        }
        if (log.isEmpty()) {
            canvas.text(body, "事件：暂无", lx + 10f, M + lh - 32f, Canvas.DIM);
        }
    }

    // ------------------------------------------------------------------ 右下：小地图工具条

    private void drawRadarTools(State st, Host host, UiFonts fonts, float sw) {
        if (!st.radarVisible) {
            canvas.button(fonts, "雷达", sw - M - 64f, M, 64f, 28f, true, host::toggleRadar);
            canvas.button(fonts, "部队:" + st.armyInfo.label(), sw - M - 64f - 100f, M, 94f, 28f, true, host::cycleArmyInfo);
            canvas.button(fonts, "格子:" + (st.grid ? "开" : "关"), sw - M - 64f - 100f - 82f, M, 76f, 28f, true,
                host::toggleGrid);
            return;
        }
        float y = st.radarTop + 6f;
        float right = st.radarLeft + st.radarWidth;
        canvas.button(fonts, "收起", right - 56f, y, 56f, 26f, true, host::toggleRadar);
        canvas.button(fonts, "格子:" + (st.grid ? "开" : "关"), right - 56f - 6f - 76f, y, 76f, 26f, true, host::toggleGrid);
        canvas.button(fonts, "部队:" + st.armyInfo.label(), right - 56f - 6f - 76f - 6f - 94f, y, 94f, 26f, true,
            host::cycleArmyInfo);
    }

    // ------------------------------------------------------------------ 小工具

    private static String num(int v) {
        return String.format("%,d", v);
    }

    private static String kilo(int v) {
        return v >= 10_000 ? String.format("%.1f万", v / 10_000.0) : String.format("%,d", v);
    }
}
