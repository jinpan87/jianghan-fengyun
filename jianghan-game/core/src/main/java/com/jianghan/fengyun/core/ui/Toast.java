package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;

/** 屏幕下方居中的一句提示，几秒后淡出。 */
public final class Toast {

    private static final float LIFE = 3.2f;
    private static final float FADE = 0.6f;
    private static final Color GOOD = new Color(0.62f, 0.90f, 0.60f, 1f);
    private static final Color BAD = new Color(0.97f, 0.55f, 0.48f, 1f);
    private static final Color BG = new Color(0.05f, 0.07f, 0.06f, 0.92f);

    private final GlyphLayout glyphs = new GlyphLayout();
    private final Color color = new Color();
    private String message;
    private boolean good;
    private float age = LIFE;

    public void show(String text, boolean success) {
        message = text;
        good = success;
        age = 0f;
    }

    public void draw(ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, float delta, float screenWidth) {
        if (message == null || age >= LIFE) {
            return;
        }
        age += delta;
        float alpha = Math.min(1f, (LIFE - age) / FADE);
        glyphs.setText(fonts.body(), message);
        float w = glyphs.width + 36f;
        float x = (screenWidth - w) / 2f;
        float y = 54f;

        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(BG.r, BG.g, BG.b, BG.a * alpha);
        shapes.rect(x, y, w, 36f);
        shapes.end();

        batch.begin();
        Color base = good ? GOOD : BAD;
        fonts.body().setColor(color.set(base.r, base.g, base.b, alpha));
        fonts.body().draw(batch, message, x + 18f, y + 25f);
        batch.end();
    }
}