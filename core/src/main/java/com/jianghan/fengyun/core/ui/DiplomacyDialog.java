package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.faction.Faction;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.diplomacy.Diplomacy;
import com.jianghan.fengyun.sim.battle.Surrender;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/** 战略阶段的外交与计略（设计书 16.6、16.7）。对方势力按名单列出，可滚动选择。 */
public final class DiplomacyDialog {

    public enum Mode { DIPLOMACY, PLOT }

    private static final float W = 780f;
    private static final float H = 560f;
    private static final float LIST_W = 268f;
    private static final float ROW = 30f;

    private final Canvas canvas = new Canvas();
    private Campaign campaign;
    private City city;
    private Mode mode = Mode.DIPLOMACY;
    private boolean open;
    private float x0;
    private float y0;
    private float scroll;
    private String focusFaction;
    private Consumer<String> onResult = t -> { };

    public boolean isOpen() {
        return open;
    }

    public void setOnResult(Consumer<String> onResult) {
        this.onResult = onResult;
    }

    public void open(Campaign campaign, City city, Mode mode) {
        this.campaign = campaign;
        this.city = city;
        this.mode = mode;
        this.scroll = 0f;
        this.focusFaction = others().stream().map(Faction::id).findFirst().orElse(null);
        this.open = true;
    }

    public void close() {
        open = false;
    }

    public void escape() {
        close();
    }

    /** 窗口打开时滚轮翻看对方势力名单。 */
    public boolean scroll(float amount) {
        if (!open) {
            return false;
        }
        scroll = Math.max(0f, scroll + amount * ROW);
        return true;
    }

    public boolean press(float x, float y) {
        return open && canvas.press(x, y);
    }

    public void drag(float x, float y) {
        if (open) {
            canvas.drag(x, y);
        }
    }

    public void release(float x, float y) {
        if (open) {
            canvas.release(x, y);
        }
    }

    public void draw(ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, float sw, float sh, float mx, float my) {
        if (!open) {
            return;
        }
        x0 = (sw - W) / 2f;
        y0 = (sh - H) / 2f;
        canvas.begin(mx, my);
        canvas.rect(0, 0, sw, sh, new Color(0f, 0f, 0f, 0.45f));
        canvas.hit(0, 0, sw, sh, () -> { });
        canvas.panel(x0, y0, W, H);
        BitmapFont title = fonts.title();
        BitmapFont body = fonts.body();
        canvas.text(title, city.name() + " · " + (mode == Mode.DIPLOMACY ? "外交" : "计略"),
            x0 + 22f, y0 + H - 28f, Canvas.ACCENT);
        canvas.button(fonts, "关闭", x0 + W - 100f, y0 + H - 44f, 80f, 30f, true, this::close);

        List<Faction> others = others();
        if (focusFaction != null && others.stream().noneMatch(f -> f.id().equals(focusFaction))) {
            focusFaction = others.isEmpty() ? null : others.get(0).id();
        }
        drawFactionList(fonts, body, others);

        float right = x0 + 22f + LIST_W + 22f;
        float y = y0 + H - 80f;
        if (focusFaction == null) {
            canvas.text(body, "没有可往来的势力。", right, y, Canvas.DIM);
            canvas.flush(shapes, batch);
            return;
        }
        if (mode == Mode.DIPLOMACY) {
            drawDiplo(fonts, body, right, y);
        } else {
            drawPlot(fonts, body, right, y);
        }
        canvas.flush(shapes, batch);
    }

    private List<Faction> others() {
        if (campaign == null || city == null) {
            return List.of();
        }
        return campaign.factions().stream()
            .filter(f -> !f.id().equals(city.factionId()) && !campaign.citiesOf(f.id()).isEmpty())
            .toList();
    }

    private void drawFactionList(UiFonts fonts, BitmapFont body, List<Faction> others) {
        float listX = x0 + 22f;
        float listTop = y0 + H - 78f;
        float listBottom = y0 + 36f;
        float headerH = 24f;
        float areaTop = listTop - headerH;
        float areaH = areaTop - listBottom;
        canvas.text(body, "对方势力", listX, listTop, Canvas.DIM);
        canvas.rect(listX, listBottom, LIST_W, areaH, new Color(0.10f, 0.11f, 0.10f, 1f));
        float maxScroll = Math.max(0f, others.size() * ROW - areaH);
        scroll = Math.min(scroll, maxScroll);
        for (int i = 0; i < others.size(); i++) {
            float ry = areaTop - (i + 1) * ROW + scroll;
            if (ry < listBottom + 1f || ry + ROW > areaTop + 0.5f) {
                continue;
            }
            Faction f = others.get(i);
            boolean sel = f.id().equals(focusFaction);
            boolean hov = canvas.hover(listX + 2f, ry, LIST_W - 10f, ROW);
            if (sel) {
                canvas.rect(listX + 2f, ry, LIST_W - 10f, ROW, new Color(0.30f, 0.26f, 0.12f, 0.95f));
            } else if (hov) {
                canvas.rect(listX + 2f, ry, LIST_W - 10f, ROW, new Color(0.22f, 0.20f, 0.12f, 0.85f));
            }
            Color chip = new Color((f.colorRgb() << 8) | 0xFF);
            canvas.rect(listX + 10f, ry + 9f, 12f, 12f, chip);
            canvas.text(body, f.name(), listX + 30f, ry + 20f, sel ? Canvas.ACCENT : Canvas.TEXT);
            canvas.textRight(body, "关系 " + campaign.relation(city.factionId(), f.id()),
                listX + LIST_W - 18f, ry + 20f, Canvas.DIM);
            String id = f.id();
            canvas.hit(listX + 2f, ry, LIST_W - 10f, ROW, () -> focusFaction = id);
        }
        if (maxScroll > 0f) {
            float bar = Math.max(24f, areaH * areaH / (others.size() * ROW));
            float frac = scroll / maxScroll;
            canvas.rect(listX + LIST_W - 5f, areaTop - bar - (areaH - bar) * frac, 3f, bar, Canvas.EDGE);
            canvas.text(body, "滚轮翻页", listX, y0 + 16f, Canvas.DIM);
        }
    }

    private void drawDiplo(UiFonts fonts, BitmapFont body, float left, float y) {
        String from = city.factionId();
        String to = focusFaction;
        canvas.text(body, "当前往来：" + campaign.factionName(to), left, y, Canvas.TEXT);
        y -= 28f;
        canvas.text(body, campaign.alliedOrTruce(from, to) ? "当前：同盟或停战，双方不交战" : "当前：可以交战",
            left, y, Canvas.DIM);
        y -= 36f;
        Optional<String> d = Diplomacy.diplomacyBlocker(campaign, from, to);
        canvas.button(fonts, "亲善 200金", left, y - 8f, 150f, 32f,
            d.isEmpty() && city.gold() >= Diplomacy.GOODWILL_GOLD,
            () -> run(() -> Diplomacy.goodwill(campaign, city, to)));
        Optional<String> ally = Diplomacy.allyBlocker(campaign, from, to);
        canvas.button(fonts, ally.orElse("同盟 九旬"), left + 164f, y - 8f, 160f, 32f, ally.isEmpty(),
            () -> run(() -> Diplomacy.ally(campaign, city, to)));
        y -= 44f;
        Optional<String> truce = Diplomacy.truceBlocker(campaign, from, to);
        canvas.button(fonts, truce.orElse("停战 三旬"), left, y - 8f, 160f, 32f, truce.isEmpty(),
            () -> run(() -> Diplomacy.truce(campaign, city, to)));
        y -= 48f;
        Optional<String> sur = Surrender.factionBlocker(campaign, from, to);
        double rate = Surrender.factionRate(campaign, from, to);
        canvas.text(body, "劝降势力：总兵力十倍。成功率约 " + Math.round(rate * 100) + "%。失败关系 −10。",
            left, y, Canvas.DIM);
        y -= 36f;
        canvas.button(fonts, sur.orElse("劝降势力"), left, y - 8f, 180f, 32f, sur.isEmpty(),
            () -> run(() -> Surrender.faction(campaign, from, to)));
    }

    private void drawPlot(UiFonts fonts, BitmapFont body, float left, float y) {
        String to = focusFaction;
        Optional<String> plot = Diplomacy.plotBlocker(campaign, city, to);
        canvas.text(body, "当前往来：" + campaign.factionName(to), left, y, Canvas.TEXT);
        y -= 28f;
        canvas.text(body, plot.orElse("由本城智力最高的武将执行。每势力每旬一次。"), left, y,
            plot.isEmpty() ? Canvas.DIM : Canvas.BAD);
        y -= 32f;
        canvas.text(body, "离间：100 金，指定对方一座城，成功则一名非太守武将忠诚 −15。", left, y, Canvas.DIM);
        y -= 30f;
        for (City c : campaign.citiesOf(to)) {
            canvas.button(fonts, "离间 " + c.name(), left, y - 8f, 180f, 28f,
                plot.isEmpty() && city.gold() >= Diplomacy.SOW_GOLD,
                () -> run(() -> Diplomacy.sow(campaign, city, c.id())));
            y -= 34f;
            if (y < y0 + 20f) {
                return;
            }
        }
        y -= 8f;
        canvas.text(body, "伪报：80 金，指定对方一支部队，成功则士气 −8。", left, y, Canvas.DIM);
        y -= 30f;
        for (Army a : campaign.armies()) {
            if (!a.factionId().equals(to)) {
                continue;
            }
            canvas.button(fonts, "伪报 " + campaign.bannerText(a) + "字旗", left, y - 8f, 220f, 28f,
                plot.isEmpty() && city.gold() >= Diplomacy.FALSE_GOLD,
                () -> run(() -> Diplomacy.falseReport(campaign, city, a.id())));
            y -= 34f;
            if (y < y0 + 20f) {
                return;
            }
        }
    }

    private void run(java.util.function.Supplier<String> action) {
        try {
            onResult.accept(action.get());
        } catch (IllegalStateException e) {
            onResult.accept(e.getMessage());
        }
    }
}
