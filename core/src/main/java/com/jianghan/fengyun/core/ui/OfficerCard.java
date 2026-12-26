package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.economy.Supervision;
import com.jianghan.fengyun.sim.officer.Bonds;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.Person;
import com.jianghan.fengyun.sim.officer.Stats5;
import com.jianghan.fengyun.sim.campaign.Campaign;

/**
 * 武将详情卡（设计书 3.1）：大头像、姓名岗位专长、统武智政魅五维色条（参照三国志 11 的数值量级与色阶）、
 * 四兵种适性与治理分。悬停在武将头像或名字上时跟着鼠标弹出。
 */
public final class OfficerCard {

    private static final float W = 330f;
    private static final float H = 328f;

    private static final Color GOLD = new Color(1f, 0.85f, 0.35f, 1f);
    private static final Color GREEN = new Color(0.55f, 0.85f, 0.55f, 1f);
    private static final Color PLAIN = new Color(0.92f, 0.90f, 0.82f, 1f);
    private static final Color GREY = new Color(0.55f, 0.55f, 0.52f, 1f);

    private final Canvas canvas = new Canvas();

    /** 五维色阶：90 以上金、80–89 绿、60–79 白、60 以下灰。 */
    public static Color tier(int v) {
        return v >= 90 ? GOLD : v >= 80 ? GREEN : v >= 60 ? PLAIN : GREY;
    }

    public void draw(
        ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, Campaign campaign, Officer o,
        float mx, float my, float sw, float sh
    ) {
        float x = Math.max(6f, Math.min(mx + 18f, sw - W - 6f));
        float y = Math.max(6f, Math.min(my - H - 10f, sh - H - 6f));
        canvas.begin(-1, -1);
        canvas.panel(x, y, W, H);
        BitmapFont title = fonts.title();
        BitmapFont body = fonts.body();
        var faction = campaign.faction(o.factionId());
        float top = y + H;
        canvas.portrait(o.person(), faction.colorRgb(), x + 14f, top - 14f - 96f, 96f);
        canvas.text(title, o.name(), x + 124f, top - 30f, Canvas.ACCENT);
        String where = o.isCaptured() ? "被俘" : o.armyId() != null ? "军中 · " + o.role().label()
            : campaign.city(o.cityId()).name() + " · " + o.role().label();
        canvas.text(body, faction.name() + " · " + where, x + 124f, top - 54f, Canvas.TEXT);
        canvas.text(body, "专长 " + o.person().specialty().label(), x + 124f, top - 76f, Canvas.DIM);
        canvas.text(body, o.person().specialty().effect(), x + 124f, top - 98f, Canvas.DIM);

        Stats5 s = o.stats();
        String[] names = {"统率", "武力", "智力", "政治", "魅力"};
        int[] vals = {s.lead(), s.war(), s.intel(), s.pol(), s.cha()};
        float by = top - 124f;
        for (int i = 0; i < 5; i++) {
            float ry = by - i * 22f;
            canvas.text(body, names[i], x + 16f, ry, Canvas.DIM);
            canvas.rect(x + 66f, ry - 12f, 200f, 10f, new Color(0.14f, 0.14f, 0.12f, 1f));
            canvas.rect(x + 66f, ry - 12f, 200f * vals[i] / 100f, 10f, tier(vals[i]));
            canvas.textRight(body, String.valueOf(vals[i]), x + W - 18f, ry, tier(vals[i]));
        }
        float ay = by - 5 * 22f - 4f;
        StringBuilder apt = new StringBuilder("适性 ");
        TroopType[] types = {TroopType.CAVALRY, TroopType.INFANTRY, TroopType.SPEAR, TroopType.ARCHER};
        String[] short1 = {"骑", "步", "枪", "弓"};
        for (int i = 0; i < types.length; i++) {
            apt.append(short1[i]).append(o.person().aptitude(types[i]).name()).append("  ");
        }
        canvas.text(body, apt.toString(), x + 16f, ay, Canvas.TEXT);
        double g = Supervision.governScore(o);
        canvas.text(body, "治理分 " + Math.round(g) + "（监管满格加成 +" + String.format("%.0f%%", Supervision.MAX_BONUS * 100) + "）",
            x + 16f, ay - 22f, Canvas.DIM);
        String rulerId = campaign.rulerId(o.factionId());
        Person ruler = rulerId == null ? null : campaign.officer(rulerId).person();
        canvas.text(body, "忠诚 " + o.loyalty() + "  相性 " + o.person().affinity()
            + (ruler == null ? "" : "  " + Bonds.label(o.person(), ruler)),
            x + 16f, ay - 44f, Canvas.TEXT);
        canvas.flush(shapes, batch);
    }
}
