package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Hex;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/** 分兵对话框（设计书 22.5）：选定分出人数与先头主将。 */
public final class SplitDialog {

    private static final float W = 520f;
    private static final float H = 420f;

    private final Canvas canvas = new Canvas();
    private Campaign campaign;
    private Army army;
    private int men = Armies.MIN_SPLIT;
    private String generalId;
    private boolean open;
    private float x0;
    private float y0;
    private Consumer<Army> onSplit = a -> { };

    public boolean isOpen() {
        return open;
    }

    public void setOnSplit(Consumer<Army> onSplit) {
        this.onSplit = onSplit;
    }

    public void open(Campaign campaign, Army army) {
        this.campaign = campaign;
        this.army = army;
        this.men = Math.max(Armies.MIN_SPLIT, army.men() * 3 / 10);
        if (army.men() - men < Armies.MIN_SPLIT) {
            men = Math.max(Armies.MIN_SPLIT, army.men() - Armies.MIN_SPLIT);
        }
        this.generalId = Armies.officersOf(campaign, army).stream()
            .map(Officer::id)
            .filter(id -> !id.equals(army.generalId()))
            .findFirst().orElse(null);
        this.open = true;
    }

    public void close() {
        open = false;
    }

    public void escape() {
        close();
    }

    public boolean contains(float x, float y) {
        return open && x >= x0 && x <= x0 + W && y >= y0 && y <= y0 + H;
    }

    public boolean press(float x, float y) {
        return open && canvas.press(x, y);
    }

    public void draw(ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, float sw, float sh, float mx, float my) {
        if (!open || army == null) {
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
        canvas.text(title, "分兵 · " + campaign.bannerText(army) + "字旗", x0 + 18f, y0 + H - 28f, Canvas.ACCENT);
        canvas.text(body, "原军 " + army.men() + " 人，先头另占相邻空格，其余武将留在原军。",
            x0 + 18f, y0 + H - 58f, Canvas.TEXT);
        canvas.text(body, "分出 " + men + " 人", x0 + 18f, y0 + H - 92f, Canvas.ACCENT);
        canvas.button(fonts, "−500", x0 + 150f, y0 + H - 108f, 70f, 30f, men - 500 >= Armies.MIN_SPLIT, () -> men -= 500);
        canvas.button(fonts, "+500", x0 + 230f, y0 + H - 108f, 70f, 30f,
            army.men() - (men + 500) >= Armies.MIN_SPLIT, () -> men += 500);
        canvas.button(fonts, "三成", x0 + 310f, y0 + H - 108f, 70f, 30f, true, () -> {
            men = Math.max(Armies.MIN_SPLIT, army.men() * 3 / 10);
            if (army.men() - men < Armies.MIN_SPLIT) {
                men = army.men() - Armies.MIN_SPLIT;
            }
        });
        canvas.text(body, "先头主将", x0 + 18f, y0 + H - 142f, Canvas.DIM);
        List<Officer> officers = Armies.officersOf(campaign, army);
        float y = y0 + H - 168f;
        for (Officer o : officers) {
            if (o.id().equals(army.generalId())) {
                continue;
            }
            boolean on = o.id().equals(generalId);
            canvas.button(fonts, o.name(), x0 + 18f, y - 26f, 120f, 28f, true, () -> generalId = o.id());
            if (on) {
                canvas.text(body, "已选", x0 + 146f, y - 8f, Canvas.GOOD);
            }
            y -= 34f;
        }
        Hex spawn = Armies.splitHex(campaign, army);
        Optional<String> why = Armies.splitBlocker(campaign, army, generalId, men);
        String foot = why.orElse(spawn == null ? "没有落点" : "先头落在格 (" + spawn.q() + "," + spawn.r() + ")");
        canvas.text(body, foot, x0 + 18f, y0 + 58f, why.isPresent() ? Canvas.BAD : Canvas.DIM);
        canvas.button(fonts, "取消", x0 + W - 200f, y0 + 16f, 80f, 32f, true, this::close);
        canvas.button(fonts, "分兵", x0 + W - 108f, y0 + 16f, 80f, 32f, why.isEmpty(), () -> {
            Army van = Armies.split(campaign, army, generalId, men);
            close();
            onSplit.accept(van);
        });
        canvas.flush(shapes, batch);
    }
}
