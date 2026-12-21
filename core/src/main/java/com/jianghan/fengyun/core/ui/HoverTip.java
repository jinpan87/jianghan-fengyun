package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import java.util.List;

/** 简易情报（设计书 15.4）：光标旁的小条，标题加几行说明。 */
public final class HoverTip {

    private final Canvas canvas = new Canvas();

    public void draw(
        ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, String title, int rgb, List<String> lines,
        float mx, float my, float sw, float sh
    ) {
        float w = canvas.width(fonts.title(), title);
        for (String l : lines) {
            w = Math.max(w, canvas.width(fonts.body(), l));
        }
        w += 34f;
        float h = 16f + 28f + lines.size() * 23f;
        float x = Math.max(6f, Math.min(mx + 18f, sw - w - 6f));
        float y = Math.max(6f, Math.min(my - h - 10f, sh - h - 6f));
        canvas.begin(-1f, -1f);
        canvas.rect(x - 1f, y - 1f, w + 2f, h + 2f, Canvas.EDGE);
        canvas.rect(x, y, w, h, new Color(0.05f, 0.07f, 0.06f, 0.95f));
        canvas.rect(x, y, 5f, h, new Color((rgb << 8) | 0xFF));
        canvas.text(fonts.title(), title, x + 16f, y + h - 8f, Canvas.ACCENT);
        for (int i = 0; i < lines.size(); i++) {
            canvas.text(fonts.body(), lines.get(i), x + 16f, y + h - 44f - i * 23f + 16f, Canvas.TEXT);
        }
        canvas.flush(shapes, batch);
    }
}
