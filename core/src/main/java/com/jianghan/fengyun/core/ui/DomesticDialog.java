package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.Facility;
import com.jianghan.fengyun.sim.economy.CityOutlook;
import com.jianghan.fengyun.sim.economy.FacilityWork;
import com.jianghan.fengyun.sim.economy.Recruiting;
import com.jianghan.fengyun.sim.economy.Supervision;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 设施监管与常设征兵（设计书 4.4）：五个设施各可常驻一名监管武将，旬末自动办事，治理分越高加成越接近满格 +20%；
 * 同时显示本月税金与军饷、本季产粮与口粮、本旬增兵的预计。
 */
public final class DomesticDialog {

    private static final float W = 760f;
    private static final float H = 600f;
    private static final float ROW = 62f;

    private final Canvas canvas = new Canvas();
    private final PopupMenu<Object> picker = new PopupMenu<>();
    private final OfficerCard officerCard = new OfficerCard();
    private Officer hoverOfficer;
    private Campaign campaign;
    private City city;
    private boolean open;
    private float x0;
    private float y0;
    private float sw;
    private float sh;
    private Runnable onChange = () -> { };

    public boolean isOpen() {
        return open;
    }

    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    public void open(Campaign campaign, City city) {
        this.campaign = campaign;
        this.city = city;
        this.open = true;
        picker.close();
    }

    public void close() {
        open = false;
        picker.close();
    }

    public boolean contains(float x, float y) {
        return open && x >= x0 && x <= x0 + W && y >= y0 && y <= y0 + H;
    }

    public boolean press(float x, float y) {
        if (!open) {
            return false;
        }
        if (picker.isOpen()) {
            if (picker.click(x, y)) {
                return true;
            }
            picker.close();
        }
        return canvas.press(x, y);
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

    /** Esc：先关选择菜单，再关对话框。 */
    public void escape() {
        if (picker.isOpen()) {
            picker.close();
        } else {
            close();
        }
    }

    private void choose(Facility f, float ax, float ay) {
        List<PopupMenu.Item<Object>> items = new ArrayList<>();
        items.add(PopupMenu.Item.header(f.label() + " · 选择监管武将"));
        List<Officer> candidates = campaign.officersIn(city.id()).stream()
            .filter(o -> !o.isCaptured() && o.factionId().equals(city.factionId()))
            .sorted((a, b) -> Double.compare(Supervision.governScore(b), Supervision.governScore(a)))
            .toList();
        for (Officer o : candidates) {
            Optional<String> why = Supervision.blocker(campaign, city, f, o);
            String note = why.isPresent() ? why.get()
                : "治理 " + Math.round(Supervision.governScore(o)) + " → +"
                    + String.format("%.1f%%", Supervision.bonusOf(o) * 100);
            items.add(PopupMenu.Item.of(o.name(), note, why.isEmpty(), o));
        }
        if (Supervision.supervisor(campaign, city, f).isPresent()) {
            items.add(PopupMenu.Item.of("卸任（设施空缺，无加成）", "", true, "CLEAR"));
        }
        picker.open("监管 " + f.label(), items, 340f, ax, ay, sw, sh, data -> {
            if (data instanceof Officer o) {
                Supervision.assign(campaign, city, f, o);
            } else {
                Supervision.clear(city, f);
            }
            onChange.run();
        });
    }

    public void draw(ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, float sw, float sh, float mx, float my) {
        if (!open) {
            return;
        }
        this.sw = sw;
        this.sh = sh;
        x0 = (sw - W) / 2f;
        y0 = (sh - H) / 2f;
        hoverOfficer = null;
        canvas.begin(mx, my);
        canvas.rect(0, 0, sw, sh, new Color(0f, 0f, 0f, 0.45f));
        canvas.hit(0, 0, sw, sh, () -> { });
        canvas.panel(x0, y0, W, H);
        BitmapFont title = fonts.title();
        BitmapFont body = fonts.body();
        float top = y0 + H;
        canvas.text(title, city.name() + " · 设施监管与征兵", x0 + 22f, top - 22f, Canvas.ACCENT);
        canvas.button(fonts, "关闭", x0 + W - 100f, top - 14f - 30f, 80f, 30f, true, this::close);
        canvas.rect(x0 + 16f, top - 56f, W - 32f, 1.5f, Canvas.EDGE);

        CityOutlook o = CityOutlook.of(campaign, city);
        float y = top - 80f;
        canvas.text(body, "◆ 收支预计（含监管加成，无战事）", x0 + 22f, y, Canvas.ACCENT);
        y -= 26f;
        canvas.text(body, "本月税金 +" + num(o.monthTax()) + "   军饷 -" + num(o.monthPayroll()) + "   月净 "
            + signed(o.monthNetGold()) + " 金", x0 + 22f, y, o.monthNetGold() >= 0 ? Canvas.GOOD : Canvas.BAD);
        canvas.textRight(body, monthText(o), x0 + W - 22f, y, Canvas.DIM);
        y -= 24f;
        canvas.text(body, "本季产粮 +" + num(o.quarterGrain()) + "   守军口粮 -" + num(o.quarterRation()) + "   季净 "
            + signed(o.quarterNetFood()) + " 粮", x0 + 22f, y, o.quarterNetFood() >= 0 ? Canvas.GOOD : Canvas.BAD);
        canvas.textRight(body, quarterText(o), x0 + W - 22f, y, Canvas.DIM);
        y -= 24f;
        String recruit = !city.recruiting() ? "未开启常设征兵"
            : o.decadeRecruit() > 0 ? "本旬末预计增兵 " + num(o.decadeRecruit()) + " 人（费用 金 "
                + num(o.decadeRecruit() / 100 * Recruiting.GOLD_PER_100) + " 粮 "
                + num(o.decadeRecruit() / 100 * Recruiting.FOOD_PER_100) + "）"
            : "本旬不增兵：" + (o.recruitBlocker() == null ? "金粮或居民不足" : o.recruitBlocker());
        canvas.text(body, recruit, x0 + 22f, y, city.recruiting() && o.decadeRecruit() > 0 ? Canvas.GOOD : Canvas.DIM);
        canvas.button(fonts, city.recruiting() ? "常设征兵：开" : "常设征兵：关", x0 + W - 190f, y - 38f, 168f, 30f, true, () -> {
            city.setRecruiting(!city.recruiting());
            onChange.run();
        });
        y -= 58f;
        canvas.rect(x0 + 16f, y + 8f, W - 32f, 1.5f, Canvas.EDGE);

        canvas.text(body, "◆ 设施监管（一设施一人常驻，一人只管一处；旬末自动办事，加成上限 +20%）", x0 + 22f, y - 8f, Canvas.ACCENT);
        y -= 18f;
        int rgb = campaign.factionColor(city.factionId());
        for (Facility f : Facility.values()) {
            float ry = y - ROW;
            canvas.rect(x0 + 18f, ry, W - 36f, ROW - 6f, new Color(0.11f, 0.12f, 0.10f, 1f));
            canvas.text(body, f.label(), x0 + 30f, ry + ROW - 20f, Canvas.TEXT);
            canvas.text(body, f.effect(), x0 + 30f, ry + 14f, Canvas.DIM);
            Optional<Officer> sup = Supervision.supervisor(campaign, city, f);
            float px = x0 + 150f;
            if (sup.isPresent()) {
                Officer s = sup.get();
                if (canvas.hover(px, ry + 4f, 150f, 48f)) {
                    hoverOfficer = s;
                }
                canvas.portrait(s.person(), rgb, px, ry + 6f, 44f);
                double g = Supervision.governScore(s);
                canvas.text(body, s.name(), px + 56f, ry + ROW - 18f, Canvas.TEXT);
                canvas.text(body, "治理 " + Math.round(g), px + 56f, ry + 14f, Canvas.DIM);
                // 加成条：满格 = 治理 100 = +20%
                float bx = px + 150f;
                float bw = 220f;
                canvas.rect(bx, ry + 24f, bw, 12f, new Color(0.14f, 0.14f, 0.12f, 1f));
                canvas.rect(bx, ry + 24f, bw * (float) (g / 100.0), 12f, g >= 90 ? Canvas.ACCENT : Canvas.GOOD);
                canvas.text(body, "加成 +" + String.format("%.1f%%", Supervision.bonusOf(s) * 100) + " / 满格 +20%",
                    bx, ry + 52f, Canvas.TEXT);
                canvas.text(body, "旬末：" + FacilityWork.preview(campaign, city, f), bx, ry + 14f, Canvas.GOOD);
            } else {
                canvas.text(body, "空缺", px, ry + 30f, Canvas.DIM);
                canvas.text(body, "无监管：不办事，无加成", px + 150f, ry + 30f, Canvas.DIM);
            }
            canvas.button(fonts, sup.isPresent() ? "更换" : "任命", x0 + W - 110f, ry + 12f, 80f, 32f, true,
                () -> choose(f, canvas.mouseX(), canvas.mouseY()));
            y -= ROW;
        }
        canvas.flush(shapes, batch);
        picker.draw(shapes, batch, fonts, mx, my);
        if (hoverOfficer != null && !picker.isOpen()) {
            officerCard.draw(shapes, batch, fonts, campaign, hoverOfficer, mx, my, sw, sh);
        }
    }

    private static String monthText(CityOutlook o) {
        return o.decadesToMonthEnd() == 0 ? "本旬末结算" : "再过 " + o.decadesToMonthEnd() + " 旬结算";
    }

    private static String quarterText(CityOutlook o) {
        return o.decadesToQuarterEnd() == 0 ? "本旬末结算" : "再过 " + o.decadesToQuarterEnd() + " 旬结算";
    }

    private static String num(int v) {
        return String.format("%,d", v);
    }

    private static String signed(int v) {
        return (v >= 0 ? "+" : "-") + String.format("%,d", Math.abs(v));
    }
}
