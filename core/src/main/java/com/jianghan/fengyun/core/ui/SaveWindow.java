package com.jianghan.fengyun.core.ui;

import com.jianghan.fengyun.core.SaveStore;
import com.jianghan.fengyun.sim.campaign.CampaignSave;
import java.util.List;
import java.util.function.Consumer;

/** 局内保存与读取：列出历史存档（设计书第 42 节）。 */
public final class SaveWindow extends ModalWindow {

    public enum Mode { SAVE, LOAD }

    private Mode mode = Mode.LOAD;
    private List<SaveStore.Entry> saves = List.of();
    private float scroll;
    private Runnable onSave = () -> { };
    private Consumer<SaveStore.Entry> onLoad = e -> { };

    public void open(Mode mode, List<SaveStore.Entry> saves, Runnable onSave, Consumer<SaveStore.Entry> onLoad) {
        this.mode = mode;
        this.saves = saves;
        this.onSave = onSave;
        this.onLoad = onLoad;
        this.scroll = 0f;
        open();
    }

    public boolean scroll(float amount) {
        if (!isOpen()) {
            return false;
        }
        scroll = Math.max(0f, scroll + amount * 28f);
        return true;
    }

    @Override
    protected float width() {
        return 760f;
    }

    @Override
    protected float height() {
        return 520f;
    }

    @Override
    protected String title() {
        return mode == Mode.SAVE ? "保存进度" : "读取进度";
    }

    @Override
    protected void content(UiFonts fonts, float left, float top, float w) {
        if (mode == Mode.SAVE) {
            canvas.button(fonts, "保存当前进度", left, top - 36f, 180f, 36f, true, onSave);
            canvas.text(fonts.body(), "会新写一份历史存档，旧档保留。", left + 196f, top - 12f, Canvas.DIM);
        }
        float listTop = mode == Mode.SAVE ? top - 70f : top - 10f;
        if (saves.isEmpty()) {
            canvas.text(fonts.body(), "还没有存档", left, listTop - 20f, Canvas.DIM);
            return;
        }
        float y = listTop + scroll;
        float floor = top - height() + 90f;
        for (SaveStore.Entry e : saves) {
            if (y < floor) {
                break;
            }
            if (y < listTop + 20f) {
                CampaignSave.Meta m = e.meta();
                String line = m.savedAt() + "   " + m.scenarioName() + "   " + m.playerName()
                    + "   " + m.year() + "年" + m.month() + "月 第" + m.decade() + "旬";
                canvas.rect(left, y - 28f, w, 32f, canvas.hover(left, y - 28f, w, 32f) ? Canvas.BTN_HOVER : Canvas.BTN);
                canvas.text(fonts.body(), line, left + 10f, y - 6f, Canvas.TEXT);
                if (mode == Mode.LOAD) {
                    canvas.hit(left, y - 28f, w, 32f, () -> onLoad.accept(e));
                }
            }
            y -= 38f;
        }
    }
}
