package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Court;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.Person;
import com.jianghan.fengyun.sim.campaign.Campaign;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/** 内政：褒奖、酒馆招揽、招降俘虏（设计书 16.1、16.5）。 */
public final class CourtDialog {

    public enum Mode { REWARD, TAVERN, RECRUIT }

    private static final float W = 640f;
    private static final float H = 520f;

    private final Canvas canvas = new Canvas();
    private Campaign campaign;
    private City city;
    private Mode mode = Mode.REWARD;
    private boolean open;
    private float x0;
    private float y0;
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
        String head = switch (mode) {
            case REWARD -> "褒奖武将";
            case TAVERN -> "酒馆招揽";
            case RECRUIT -> "招降俘虏";
        };
        canvas.text(title, city.name() + " · " + head, x0 + 22f, y0 + H - 28f, Canvas.ACCENT);
        canvas.button(fonts, "关闭", x0 + W - 100f, y0 + H - 44f, 80f, 30f, true, this::close);
        canvas.rect(x0 + 16f, y0 + H - 56f, W - 32f, 1.5f, Canvas.EDGE);
        float y = y0 + H - 84f;
        switch (mode) {
            case REWARD -> drawReward(fonts, body, y);
            case TAVERN -> drawTavern(fonts, body, y);
            case RECRUIT -> drawRecruit(fonts, body, y);
        }
        canvas.flush(shapes, batch);
    }

    private void drawReward(UiFonts fonts, BitmapFont body, float y) {
        canvas.text(body, "花费 100 金，忠诚按本城最高魅力上升。君主与义兄弟不必褒奖。", x0 + 22f, y, Canvas.DIM);
        y -= 28f;
        List<Officer> list = campaign.officersIn(city.id()).stream()
            .filter(o -> !o.isCaptured() && o.factionId().equals(city.factionId()))
            .filter(o -> !com.jianghan.fengyun.sim.officer.Loyalty.skipReward(campaign, o))
            .toList();
        if (list.isEmpty()) {
            canvas.text(body, "本城没有需要褒奖的武将。", x0 + 22f, y, Canvas.DIM);
            return;
        }
        for (Officer o : list) {
            Optional<String> why = Court.rewardBlocker(campaign, city, o.id());
            canvas.text(body, o.name() + "  忠诚 " + o.loyalty() + "  技能 " + o.person().skill().label(),
                x0 + 22f, y, Canvas.TEXT);
            canvas.button(fonts, why.isEmpty() ? "褒奖" : why.get(), x0 + W - 220f, y - 8f, 190f, 26f,
                why.isEmpty(), () -> run(() -> Court.reward(campaign, city, o.id())));
            y -= 34f;
            if (y < y0 + 24f) {
                break;
            }
        }
    }

    private void drawTavern(UiFonts fonts, BitmapFont body, float y) {
        Optional<Person> visitor = campaign.tavernVisitor(city.id());
        if (visitor.isEmpty()) {
            canvas.text(body, "本旬酒馆没有在野武将。", x0 + 22f, y, Canvas.DIM);
            return;
        }
        Person p = visitor.get();
        canvas.text(body, p.name() + "  统" + p.stats().lead() + " 武" + p.stats().war()
            + " 智" + p.stats().intel() + " 政" + p.stats().pol() + " 魅" + p.stats().cha(),
            x0 + 22f, y, Canvas.TEXT);
        y -= 26f;
        canvas.text(body, "志向 " + p.ambition() + "  技能 " + p.skill().label() + " · " + p.skill().effect(),
            x0 + 22f, y, Canvas.DIM);
        y -= 26f;
        double rate = Court.tavernRate(campaign, city, p);
        canvas.text(body, "花费 100 金，成功率约 " + Math.round(rate * 100) + "%。失败不退金，此人离开。",
            x0 + 22f, y, Canvas.DIM);
        y -= 40f;
        Optional<String> why = Court.tavernBlocker(campaign, city);
        canvas.button(fonts, why.orElse("招揽"), x0 + 22f, y - 10f, 160f, 34f, why.isEmpty(),
            () -> run(() -> Court.tavernRecruit(campaign, city)));
    }

    private void drawRecruit(UiFonts fonts, BitmapFont body, float y) {
        canvas.text(body, "花费 80 金。成功则入城待命、忠诚置 60；失败忠诚 −5。", x0 + 22f, y, Canvas.DIM);
        y -= 28f;
        List<Officer> list = campaign.officers().stream()
            .filter(o -> o.isCaptured() && city.id().equals(o.prisonCityId())
                && city.factionId().equals(o.capturedBy()))
            .toList();
        if (list.isEmpty()) {
            canvas.text(body, "本城没有俘虏。", x0 + 22f, y, Canvas.DIM);
            return;
        }
        for (Officer o : list) {
            Optional<String> why = Court.recruitBlocker(campaign, city, o.id());
            double rate = Court.recruitRate(campaign, city, o);
            canvas.text(body, o.name() + "  忠诚 " + o.loyalty() + "  约 " + Math.round(rate * 100) + "%",
                x0 + 22f, y, Canvas.TEXT);
            canvas.button(fonts, why.isEmpty() ? "招降" : why.get(), x0 + W - 220f, y - 8f, 190f, 26f,
                why.isEmpty(), () -> run(() -> Court.recruit(campaign, city, o.id())));
            y -= 34f;
            if (y < y0 + 24f) {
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
