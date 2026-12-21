package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.ArmyStatus;
import com.jianghan.fengyun.sim.army.CombatStats;
import com.jianghan.fengyun.sim.army.FormationSlot;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.Stats5;
import com.jianghan.fengyun.sim.campaign.Campaign;
import java.util.ArrayList;
import java.util.List;

/**
 * 军队信息卡：军旗、主将头像与能力、军师裨将随行、各阵位兵种与兵力、士气疲劳粮草，
 * 己方部队在战略阶段还有「扎营」「撤回最近城」两个指令。作为浮窗靠屏幕右侧（设计书 15.4）。
 */
public final class ArmyPanel {

    /** 面板上的指令。 */
    public interface Actions {
        void camp(Army army);

        void retreat(Army army);

        void toggleDuel(Army army);

        void close();
    }

    private static final float W = 420f;
    private static final float PAD = 14f;
    private static final float LINE = 22f;

    private final Canvas canvas = new Canvas();
    private float x;
    private float y;
    private float h;

    public boolean contains(float px, float py) {
        return px >= x && px <= x + W && py >= y && py <= y + h;
    }

    /** 若信息窗压住右下雷达，上移到雷达工具条之上。 */
    public void keepClearOf(float radarTop, float screenHeight) {
        if (y >= radarTop) {
            return;
        }
        float up = radarTop + 6f;
        if (up + h <= screenHeight - 52f) {
            y = up;
        } else {
            y = Math.max(12f, screenHeight - 52f - h);
        }
    }

    public boolean click(float px, float py) {
        return canvas.click(px, py);
    }

    private static float height(Army a) {
        return PAD * 2 + 36f + 6f + 68f + 6f + LINE * 2 + 4f + 2 * LINE + 4f + LINE * 5 + 10f + 34f;
    }

    public void draw(
        ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, Campaign campaign, Army a,
        float sw, float sh, boolean canOrder, Actions actions, float mx, float my
    ) {
        draw(shapes, batch, fonts, campaign, a, sw, sh, canOrder, actions, mx, my, 0f, 0f);
    }

    public void draw(
        ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, Campaign campaign, Army a,
        float sw, float sh, boolean canOrder, Actions actions, float mx, float my, float radarTop, float radarLeft
    ) {
        h = height(a);
        x = sw - W - 12f;
        if (radarLeft > 0f) {
            x = Math.min(x, radarLeft - W - 8f);
        }
        y = Math.max(12f, Math.min(sh - h - 52f, (sh - h) / 2f));
        if (radarTop > 0f && (radarLeft <= 0f || x + W > radarLeft)) {
            keepClearOf(radarTop, sh);
        }
        canvas.begin(mx, my);
        canvas.panel(x, y, W, h);
        BitmapFont title = fonts.title();
        BitmapFont body = fonts.body();
        BitmapFont label = fonts.label();
        int rgb = campaign.faction(a.factionId()).colorRgb();
        Color fc = new Color((rgb << 8) | 0xFF);
        float top = y + h - PAD;

        // 标题：军旗色块 + 旗号 + 状态
        String banner = campaign.bannerText(a);
        float bw = Math.max(44f, canvas.width(label, banner) + 18f);
        canvas.rect(x + PAD - 2f, top - 32f, bw + 4f, 34f, new Color(fc).mul(0.5f, 0.5f, 0.5f, 1f));
        canvas.rect(x + PAD, top - 30f, bw, 30f, fc);
        canvas.text(label, banner, x + PAD + 9f, top - 9f, new Color(1f, 0.98f, 0.9f, 1f));
        boolean mine = campaign.faction(a.factionId()).isPlayer();
        canvas.text(body, campaign.faction(a.factionId()).name() + (mine ? "军 · " : "军（敌） · ") + a.status().label(),
            x + PAD + bw + 14f, top - 9f, mine ? Canvas.TEXT : Canvas.BAD);
        canvas.button(fonts, "×", x + W - PAD - 26f, top - 30f, 26f, 26f, true, actions::close);
        top -= 36f + 6f;

        // 主将
        Officer general = campaign.officer(a.generalId());
        canvas.portrait(general.person(), rgb, x + PAD, top - 68f, 68f);
        float tx = x + PAD + 80f;
        canvas.text(title, general.name(), tx, top - 20f, Canvas.ACCENT);
        Stats5 s = general.stats();
        canvas.text(body, "统" + s.lead() + "  武" + s.war() + "  智" + s.intel(), tx, top - 42f, Canvas.TEXT);
        canvas.text(body, "主将 · " + general.person().specialty().label() + " · 阵型 " + a.formation().label(),
            tx, top - 62f, Canvas.DIM);
        top -= 68f + 6f;

        canvas.text(body, "军师 " + nameOf(campaign, a.strategistId()) + "   裨将 " + names(campaign, a.lieutenantIds()),
            x + PAD, top - 16f, Canvas.DIM);
        top -= LINE;
        canvas.text(body, "随行 " + names(campaign, a.retinueIds()), x + PAD, top - 16f, Canvas.DIM);
        top -= LINE + 4f;

        // 阵位两列排
        float colW = (W - PAD * 2) / 2f;
        int n = 0;
        for (FormationSlot sl : a.slots()) {
            if (sl.men() <= 0 && sl.wounded() <= 0) {
                continue;
            }
            float cx = x + PAD + (n % 2) * colW;
            float cy = top - (n / 2) * LINE;
            String cap = a.captain(sl.slot()) == null ? "" : " · " + campaign.officer(a.captain(sl.slot())).name();
            canvas.text(body, sl.slot().label() + " " + sl.troop().label() + cap, cx, cy - 16f, Canvas.TEXT);
            canvas.textRight(body, String.format("%,d", sl.men()) + (sl.wounded() > 0 ? "(伤" + sl.wounded() + ")" : ""),
                cx + colW - 10f, cy - 16f, Canvas.ACCENT);
            n++;
        }
        top -= 2 * LINE + 4f;

        int need = CombatStats.dailyFoodNeed(a.men(), a.wounded(), true);
        canvas.text(body, "兵力 " + String.format("%,d", a.men()) + " / " + String.format("%,d", a.initialMen())
            + "   训练 " + a.training(), x + PAD, top - 16f, Canvas.TEXT);
        top -= LINE;
        int days = need == 0 ? 0 : a.food() / need;
        canvas.text(body, "士气 " + a.morale() + "  疲劳 " + a.fatigue() + "  军粮 " + String.format("%,d", a.food())
            + "（" + days + " 日）", x + PAD, top - 16f, a.morale() < 30 || days <= 3 ? Canvas.BAD : Canvas.TEXT);
        top -= LINE;
        boolean supplyOpen = com.jianghan.fengyun.sim.army.SupplyLine.open(campaign, a);
        canvas.text(body, supplyOpen ? "粮道畅通" : "粮道已断", x + PAD, top - 16f,
            supplyOpen ? Canvas.TEXT : Canvas.BAD);
        top -= LINE;
        int eta = com.jianghan.fengyun.sim.army.Armies.etaDays(campaign, a);
        canvas.text(body, "任务：" + (a.mission() == null ? "无（原地待命）" : a.mission().describe()
            + (eta > 0 ? "（约 " + eta + " 日）" : "")), x + PAD, top - 16f,
            a.mission() == null ? Canvas.DIM : Canvas.ACCENT);
        top -= LINE;
        String duelCap = a.captain(com.jianghan.fengyun.sim.army.SlotId.VANGUARD);
        if (duelCap == null) {
            duelCap = a.generalId();
        }
        canvas.text(body, "单挑将 " + campaign.officer(duelCap).name()
            + "  ·  遇敌单挑 " + (a.duelEnabled() ? "开" : "关"), x + PAD, top - 16f, Canvas.DIM);
        top -= LINE + 10f;

        boolean orders = mine && canOrder && a.status() != ArmyStatus.RETREATING;
        canvas.button(fonts, "扎营", x + PAD, top - 34f, 70f, 34f, orders, () -> actions.camp(a));
        canvas.button(fonts, "撤回", x + PAD + 78f, top - 34f, 70f, 34f, orders, () -> actions.retreat(a));
        canvas.button(fonts, a.duelEnabled() ? "单挑：开" : "单挑：关", x + PAD + 156f, top - 34f, 90f, 34f,
            orders, () -> actions.toggleDuel(a));
        String hint = !mine ? "选己方部队后可下令"
            : !canOrder ? "战事进行中，下旬再下令"
            : a.status() == ArmyStatus.RETREATING ? "部队正在撤退，无法下令"
            : "点格或拖旗规划路线";
        canvas.text(body, hint, x + PAD + 254f, top - 34f + 24f, orders ? Canvas.ACCENT : Canvas.DIM);
        canvas.flush(shapes, batch);
    }
    private static String nameOf(Campaign campaign, String id) {
        return id == null ? "无" : campaign.officer(id).name();
    }

    private static String names(Campaign campaign, List<String> ids) {
        if (ids.isEmpty()) {
            return "无";
        }
        List<String> n = new ArrayList<>();
        for (String id : ids) {
            n.add(campaign.officer(id).name());
        }
        return String.join("、", n);
    }
}