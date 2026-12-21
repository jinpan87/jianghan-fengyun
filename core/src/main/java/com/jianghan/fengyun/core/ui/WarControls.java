package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import java.util.List;

/**
 * 战局控制：战略阶段右下角的「结束战略」，战事阶段的暂停、倍速、镜头跟随与跳过；
 * 左下角的战报滚动栏。
 */
public final class WarControls {

    /** 控制回调。 */
    public interface Actions {
        void endStrategy();

        void togglePause();

        void setSpeed(float speed);

        void toggleFollow();

        void skip();
    }

    private static final float LOG_W = 500f;
    private static final int LOG_LINES = 5;
    private static final float LOG_LINE = 21f;

    private final Canvas canvas = new Canvas();

    public boolean click(float x, float y) {
        return canvas.click(x, y);
    }

    public boolean isOver(float x, float y) {
        return canvas.isOverHit(x, y);
    }

    /** 战报栏占用的高度，用来让军队卡片摆在它上面。 */
    public static float logHeight() {
        return LOG_LINES * LOG_LINE + 20f;
    }

    public boolean logContains(float x, float y) {
        return x >= 12f && x <= 12f + LOG_W && y >= 12f && y <= 12f + logHeight();
    }

    public void draw(
        ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, Campaign campaign, float sw,
        boolean executing, boolean blocked, boolean paused, float speed, boolean follow, Actions actions,
        float mx, float my
    ) {
        canvas.begin(mx, my);
        BitmapFont body = fonts.body();
        if (!blocked) {
            if (!executing) {
                canvas.button(fonts, "结束战略   [Enter]", sw - 252f, 22f, 232f, 54f, true, actions::endStrategy);
            } else {
                float x = sw - 20f - 6 * 84f;
                float y = 22f;
                canvas.button(fonts, paused ? "继续[空格]" : "暂停[空格]", x, y, 80f, 40f, true, actions::togglePause);
                canvas.button(fonts, speed == 1f ? "●×1" : "×1", x + 84f, y, 80f, 40f, true, () -> actions.setSpeed(1f));
                canvas.button(fonts, speed == 2f ? "●×2" : "×2", x + 168f, y, 80f, 40f, true, () -> actions.setSpeed(2f));
                canvas.button(fonts, speed == 4f ? "●×4" : "×4", x + 252f, y, 80f, 40f, true, () -> actions.setSpeed(4f));
                canvas.button(fonts, follow ? "镜头跟随" : "镜头固定", x + 336f, y, 80f, 40f, true, actions::toggleFollow);
                canvas.button(fonts, "跳过[Enter]", x + 420f, y, 80f, 40f, true, actions::skip);
            }
        }
        // 战报
        List<String> log = campaign.log();
        float lh = logHeight();
        canvas.rect(12f, 12f, LOG_W, lh, new com.badlogic.gdx.graphics.Color(0.06f, 0.08f, 0.07f, 0.72f));
        for (int i = 0; i < LOG_LINES && i < log.size(); i++) {
            float a = 1f - i * 0.13f;
            canvas.text(body, log.get(i), 22f, 12f + lh - 12f - (i + 1) * LOG_LINE + 14f,
                new com.badlogic.gdx.graphics.Color(0.92f, 0.90f, 0.82f, a));
        }
        if (log.isEmpty()) {
            canvas.text(body, "战报：暂无", 22f, 12f + lh - 32f, Canvas.DIM);
        }
        canvas.flush(shapes, batch);
    }
}