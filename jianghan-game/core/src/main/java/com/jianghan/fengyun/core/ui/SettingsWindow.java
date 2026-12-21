package com.jianghan.fengyun.core.ui;

import com.jianghan.fengyun.core.Settings;

/**
 * 环境设置（设计书 15.3）：改动立刻交给游戏应用并写入设置文件。
 */
public final class SettingsWindow extends ModalWindow {

    private static final float ROW = 44f;

    private Settings settings;
    private Runnable onChange = () -> { };

    public void open(Settings settings, Runnable onChange) {
        this.settings = settings;
        this.onChange = onChange;
        open();
    }

    @Override
    protected float width() {
        return 640f;
    }

    @Override
    protected float height() {
        return 20f + 70f + ROW * 8f + 70f;
    }

    @Override
    protected String title() {
        return "环境设置";
    }

    private void choose(UiFonts fonts, float left, float y, float w, String name, String[] labels, int current,
        java.util.function.IntConsumer pick) {
        canvas.text(fonts.body(), name, left, y + 24f, Canvas.TEXT);
        float bw = 86f;
        float x = left + w - labels.length * (bw + 6f) + 6f;
        for (int i = 0; i < labels.length; i++) {
            final int k = i;
            boolean on = i == current;
            canvas.rect(x + i * (bw + 6f) - 1f, y - 1f, bw + 2f, 34f, on ? Canvas.ACCENT : Canvas.EDGE);
            canvas.rect(x + i * (bw + 6f), y, bw, 32f, on ? new com.badlogic.gdx.graphics.Color(0.40f, 0.33f, 0.12f, 1f)
                : canvas.hover(x + i * (bw + 6f), y, bw, 32f) ? Canvas.BTN_HOVER : Canvas.BTN);
            float tw = canvas.width(fonts.body(), labels[i]);
            canvas.text(fonts.body(), labels[i], x + i * (bw + 6f) + (bw - tw) / 2f, y + 22f, on ? Canvas.ACCENT : Canvas.TEXT);
            canvas.hit(x + i * (bw + 6f), y, bw, 32f, () -> {
                pick.accept(k);
                onChange.run();
            });
        }
    }

    @Override
    protected void content(UiFonts fonts, float left, float top, float w) {
        float y = top - 30f;
        choose(fonts, left, y, w, "显示方式", new String[] {"全屏", "窗口"}, settings.fullscreen ? 0 : 1,
            i -> settings.fullscreen = i == 0);
        y -= ROW;
        choose(fonts, left, y, w, "背景音乐", new String[] {"开", "关"}, settings.musicOn ? 0 : 1,
            i -> settings.musicOn = i == 0);
        y -= ROW;
        canvas.text(fonts.body(), "音乐音量  " + settings.musicVolume + "%", left, y + 24f, Canvas.TEXT);
        canvas.slider(left + w - 280f, y + 4f, 280f, 24f, settings.musicVolume, 0, 100, 100, 10,
            true, v -> {
                if (v != settings.musicVolume) {
                    settings.musicVolume = v;
                    onChange.run();
                }
            });
        y -= ROW;
        choose(fonts, left, y, w, "部队情报", new String[] {"详细", "简略", "隐藏"}, settings.armyInfo.ordinal(),
            i -> settings.armyInfo = Settings.ArmyInfo.values()[i]);
        y -= ROW;
        choose(fonts, left, y, w, "地图格子", new String[] {"显示", "隐藏"}, settings.showGrid ? 0 : 1,
            i -> settings.showGrid = i == 0);
        y -= ROW;
        choose(fonts, left, y, w, "地形标注", new String[] {"显示", "隐藏"}, settings.showHexTypes ? 0 : 1,
            i -> settings.showHexTypes = i == 0);
        y -= ROW;
        choose(fonts, left, y, w, "边缘滚屏", new String[] {"开", "关"}, settings.edgeScroll ? 0 : 1,
            i -> settings.edgeScroll = i == 0);
        y -= ROW;
        int sp = settings.battleSpeed == 4 ? 2 : settings.battleSpeed == 2 ? 1 : 0;
        choose(fonts, left, y, w, "战事演出初始速度", new String[] {"×1", "×2", "×4"}, sp,
            i -> settings.battleSpeed = i == 0 ? 1 : i == 1 ? 2 : 4);
        y -= ROW + 8f;
        canvas.text(fonts.body(), "改动立即生效并自动保存；设置不影响任何战局结算。", left, y + 10f, Canvas.DIM);
    }
}
