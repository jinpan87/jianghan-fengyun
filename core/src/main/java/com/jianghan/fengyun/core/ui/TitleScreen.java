package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.jianghan.fengyun.core.SaveStore;
import com.jianghan.fengyun.sim.faction.Faction;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.CampaignSave;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import java.util.List;
import java.util.function.Consumer;

/** 标题：新的剧情、历史存档、退出游戏（设计书第 42 节）。 */
public final class TitleScreen {

    public enum Page { HOME, SCENARIO, FACTION, HISTORY }

    private final Canvas canvas = new Canvas();
    private boolean open;
    private Page page = Page.HOME;
    private String scenarioId = CampaignSave.SCENARIO;
    private String factionId = JianghanScenario.LIU;
    private List<Faction> factions = List.of();
    private List<SaveStore.Entry> saves = List.of();
    private float historyScroll;
    private Runnable onNewGame = () -> { };
    private Consumer<SaveStore.Entry> onLoad = e -> { };
    private Runnable onExit = () -> { };
    private java.util.function.Supplier<List<SaveStore.Entry>> loadSaves = List::of;

    public boolean isOpen() {
        return open;
    }

    public Page page() {
        return page;
    }

    public String factionId() {
        return factionId;
    }

    public void open(Campaign backdrop, List<SaveStore.Entry> saves, Runnable onNewGame,
        Consumer<SaveStore.Entry> onLoad, Runnable onExit,
        java.util.function.Supplier<List<SaveStore.Entry>> loadSaves) {
        this.factions = backdrop.factions();
        this.saves = saves;
        this.onNewGame = onNewGame;
        this.onLoad = onLoad;
        this.onExit = onExit;
        this.loadSaves = loadSaves;
        this.page = Page.HOME;
        this.factionId = JianghanScenario.LIU;
        this.historyScroll = 0f;
        this.open = true;
    }

    public void close() {
        open = false;
    }

    public void showHistory(List<SaveStore.Entry> saves) {
        this.saves = saves;
        this.page = Page.HISTORY;
        this.historyScroll = 0f;
        this.open = true;
    }

    public void openPage(Page page) {
        this.page = page;
        if (page == Page.HISTORY) {
            this.saves = loadSaves.get();
            this.historyScroll = 0f;
        }
    }

    public void selectFaction(String factionId) {
        this.factionId = factionId;
        this.page = Page.FACTION;
    }

    public boolean press(float x, float y) {
        return open && canvas.press(x, y);
    }

    public boolean scroll(float amount) {
        if (!open || page != Page.HISTORY) {
            return false;
        }
        historyScroll = Math.max(0f, historyScroll + amount * 28f);
        return true;
    }

    public void escape() {
        if (!open) {
            return;
        }
        if (page == Page.HOME) {
            onExit.run();
        } else if (page == Page.FACTION) {
            page = Page.SCENARIO;
        } else {
            page = Page.HOME;
        }
    }

    public void draw(ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, float sw, float sh, float mx, float my) {
        if (!open) {
            return;
        }
        canvas.begin(mx, my);
        canvas.rect(0, 0, sw, sh, new Color(0.02f, 0.03f, 0.04f, 0.62f));
        canvas.hit(0, 0, sw, sh, () -> { });
        float w = page == Page.FACTION || page == Page.HISTORY ? 760f : 460f;
        float h = page == Page.FACTION ? 620f : page == Page.HISTORY ? 520f : 360f;
        float x0 = (sw - w) / 2f;
        float y0 = (sh - h) / 2f;
        canvas.panel(x0, y0, w, h);
        float left = x0 + 28f;
        float top = y0 + h;
        canvas.text(fonts.title(), "江汉风云", left, top - 28f, Canvas.ACCENT);
        canvas.rect(left, top - 52f, w - 56f, 1.5f, Canvas.EDGE);
        switch (page) {
            case HOME -> home(fonts, left, top, w);
            case SCENARIO -> scenario(fonts, left, top, w);
            case FACTION -> faction(fonts, left, top, w, h);
            case HISTORY -> history(fonts, left, top, w, h);
        }
        canvas.flush(shapes, batch);
    }

    private void home(UiFonts fonts, float left, float top, float w) {
        canvas.text(fonts.body(), "群雄逐鹿，江汉未定。", left, top - 78f, Canvas.DIM);
        canvas.button(fonts, "新的剧情", left, top - 160f, w - 56f, 44f, true, () -> page = Page.SCENARIO);
        canvas.button(fonts, "历史存档", left, top - 216f, w - 56f, 44f, true, () -> {
            saves = loadSaves.get();
            historyScroll = 0f;
            page = Page.HISTORY;
        });
        canvas.button(fonts, "退出游戏", left, top - 272f, w - 56f, 44f, true, onExit);
    }

    private void scenario(UiFonts fonts, float left, float top, float w) {
        canvas.text(fonts.body(), "选择剧情", left, top - 78f, Canvas.TEXT);
        boolean on = CampaignSave.SCENARIO.equals(scenarioId);
        canvas.rect(left - 1f, top - 140f, w - 54f, 46f, on ? Canvas.ACCENT : Canvas.EDGE);
        canvas.rect(left, top - 139f, w - 56f, 44f, on ? new Color(0.40f, 0.33f, 0.12f, 1f) : Canvas.BTN);
        canvas.text(fonts.body(), CampaignSave.SCENARIO_NAME, left + 16f, top - 112f, Canvas.ACCENT);
        canvas.hit(left, top - 139f, w - 56f, 44f, () -> scenarioId = CampaignSave.SCENARIO);
        canvas.button(fonts, "下一步", left, top - 220f, 140f, 40f, true, () -> page = Page.FACTION);
        canvas.button(fonts, "返回", left + 156f, top - 220f, 140f, 40f, true, () -> page = Page.HOME);
    }

    private void faction(UiFonts fonts, float left, float top, float w, float h) {
        canvas.text(fonts.body(), "选择玩家势力", left, top - 78f, Canvas.TEXT);
        float colW = (w - 72f) / 2f;
        for (int i = 0; i < factions.size(); i++) {
            Faction f = factions.get(i);
            int col = i % 2;
            int row = i / 2;
            float x = left + col * (colW + 16f);
            float y = top - 118f - row * 36f;
            boolean on = f.id().equals(factionId);
            canvas.rect(x - 1f, y - 1f, colW + 2f, 32f, on ? Canvas.ACCENT : Canvas.EDGE);
            canvas.rect(x, y, colW, 30f, on ? new Color(0.40f, 0.33f, 0.12f, 1f)
                : canvas.hover(x, y, colW, 30f) ? Canvas.BTN_HOVER : Canvas.BTN);
            canvas.text(fonts.body(), f.name() + "  ·  " + f.personality().label(), x + 10f, y + 21f,
                on ? Canvas.ACCENT : Canvas.TEXT);
            canvas.hit(x, y, colW, 30f, () -> factionId = f.id());
        }
        canvas.button(fonts, "开始", left, top - h + 78f, 140f, 40f, true, onNewGame);
        canvas.button(fonts, "返回", left + 156f, top - h + 78f, 140f, 40f, true, () -> page = Page.SCENARIO);
    }

    private void history(UiFonts fonts, float left, float top, float w, float h) {
        canvas.text(fonts.body(), "历史存档", left, top - 78f, Canvas.TEXT);
        if (saves.isEmpty()) {
            canvas.text(fonts.body(), "还没有存档", left, top - 120f, Canvas.DIM);
        } else {
            float y = top - 110f + historyScroll;
            float floor = top - h + 90f;
            for (SaveStore.Entry e : saves) {
                if (y < floor) {
                    break;
                }
                if (y < top - 90f) {
                    CampaignSave.Meta m = e.meta();
                    String line = m.savedAt() + "   " + m.scenarioName() + "   " + m.playerName()
                        + "   " + m.year() + "年" + m.month() + "月 第" + m.decade() + "旬";
                    canvas.rect(left, y - 28f, w - 56f, 32f,
                        canvas.hover(left, y - 28f, w - 56f, 32f) ? Canvas.BTN_HOVER : Canvas.BTN);
                    canvas.text(fonts.body(), line, left + 10f, y - 6f, Canvas.TEXT);
                    canvas.hit(left, y - 28f, w - 56f, 32f, () -> onLoad.accept(e));
                }
                y -= 38f;
            }
        }
        canvas.button(fonts, "返回", left, top - h + 78f, 140f, 40f, true, () -> page = Page.HOME);
    }
}
