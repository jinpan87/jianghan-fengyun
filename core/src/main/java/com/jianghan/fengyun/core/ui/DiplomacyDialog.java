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

/** 战略阶段的外交与计略（设计书 16.6、16.7）。 */
public final class DiplomacyDialog {

    public enum Mode { DIPLOMACY, PLOT }

    private static final float W = 700f;
    private static final float H = 540f;

    private final Canvas canvas = new Canvas();
    private Campaign campaign;
    private City city;
    private Mode mode = Mode.DIPLOMACY;
    private boolean open;
    private float x0;
    private float y0;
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
        this.focusFaction = campaign.factions().stream()
            .filter(f -> !f.id().equals(city.factionId()))
            .map(Faction::id).findFirst().orElse(null);
        this.open = true;
    }

    public void close() {
        open = false;
    }

    public void escape() {
        close();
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
        float y = y0 + H - 80f;
        List<Faction> others = campaign.factions().stream()
            .filter(f -> !f.id().equals(city.factionId()) && !campaign.citiesOf(f.id()).isEmpty()).toList();
        float bx = x0 + 22f;
        for (Faction f : others) {
            boolean sel = f.id().equals(focusFaction);
            canvas.button(fonts, f.name() + " 关系" + campaign.relation(city.factionId(), f.id()),
                bx, y - 8f, 200f, 28f, true, () -> focusFaction = f.id());
            if (sel) {
                canvas.rect(bx, y - 12f, 200f, 2f, Canvas.ACCENT);
            }
            bx += 210f;
        }
        y -= 48f;
        if (focusFaction == null) {
            canvas.text(body, "没有可往来的势力。", x0 + 22f, y, Canvas.DIM);
            canvas.flush(shapes, batch);
            return;
        }
        if (mode == Mode.DIPLOMACY) {
            drawDiplo(fonts, body, y);
        } else {
            drawPlot(fonts, body, y);
        }
        canvas.flush(shapes, batch);
    }

    private void drawDiplo(UiFonts fonts, BitmapFont body, float y) {
        String from = city.factionId();
        String to = focusFaction;
        canvas.text(body, campaign.alliedOrTruce(from, to) ? "当前：同盟或停战，双方不交战" : "当前：可以交战",
            x0 + 22f, y, Canvas.DIM);
        y -= 36f;
        Optional<String> d = Diplomacy.diplomacyBlocker(campaign, from, to);
        canvas.button(fonts, "亲善 200金", x0 + 22f, y - 8f, 150f, 32f,
            d.isEmpty() && city.gold() >= Diplomacy.GOODWILL_GOLD,
            () -> run(() -> Diplomacy.goodwill(campaign, city, to)));
        Optional<String> ally = Diplomacy.allyBlocker(campaign, from, to);
        canvas.button(fonts, ally.orElse("同盟 九旬"), x0 + 186f, y - 8f, 160f, 32f, ally.isEmpty(),
            () -> run(() -> Diplomacy.ally(campaign, city, to)));
        Optional<String> truce = Diplomacy.truceBlocker(campaign, from, to);
        canvas.button(fonts, truce.orElse("停战 三旬"), x0 + 360f, y - 8f, 160f, 32f, truce.isEmpty(),
            () -> run(() -> Diplomacy.truce(campaign, city, to)));
        y -= 48f;
        Optional<String> sur = Surrender.factionBlocker(campaign, from, to);
        double rate = Surrender.factionRate(campaign, from, to);
        canvas.text(body, "劝降势力：总兵力十倍。成功率约 " + Math.round(rate * 100) + "%。失败关系 −10。",
            x0 + 22f, y, Canvas.DIM);
        y -= 36f;
        canvas.button(fonts, sur.orElse("劝降势力"), x0 + 22f, y - 8f, 180f, 32f, sur.isEmpty(),
            () -> run(() -> Surrender.faction(campaign, from, to)));
    }

    private void drawPlot(UiFonts fonts, BitmapFont body, float y) {
        String to = focusFaction;
        Optional<String> plot = Diplomacy.plotBlocker(campaign, city, to);
        canvas.text(body, plot.orElse("由本城智力最高的武将执行。每势力每旬一次。"), x0 + 22f, y,
            plot.isEmpty() ? Canvas.DIM : Canvas.BAD);
        y -= 32f;
        canvas.text(body, "离间：100 金，指定对方一座城，成功则一名非太守武将忠诚 −15。", x0 + 22f, y, Canvas.DIM);
        y -= 30f;
        for (City c : campaign.citiesOf(to)) {
            canvas.button(fonts, "离间 " + c.name(), x0 + 22f, y - 8f, 180f, 28f,
                plot.isEmpty() && city.gold() >= Diplomacy.SOW_GOLD,
                () -> run(() -> Diplomacy.sow(campaign, city, c.id())));
            y -= 34f;
        }
        y -= 8f;
        canvas.text(body, "伪报：80 金，指定对方一支部队，成功则士气 −8。", x0 + 22f, y, Canvas.DIM);
        y -= 30f;
        for (Army a : campaign.armies()) {
            if (!a.factionId().equals(to)) {
                continue;
            }
            canvas.button(fonts, "伪报 " + campaign.bannerText(a) + "字旗", x0 + 22f, y - 8f, 220f, 28f,
                plot.isEmpty() && city.gold() >= Diplomacy.FALSE_GOLD,
                () -> run(() -> Diplomacy.falseReport(campaign, city, a.id())));
            y -= 34f;
            if (y < y0 + 20f) {
                break;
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
