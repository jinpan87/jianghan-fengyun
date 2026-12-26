package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;

/**
 * 居中的模态窗口底座：压暗背景、金边面板、标题与「关闭」按钮，内容由子类绘制。
 * 窗口打开时不让点击穿透到地图；Esc 或点「关闭」退出。
 */
public abstract class ModalWindow {

    protected final Canvas canvas = new Canvas();
    private boolean open;
    private float x0;
    private float y0;

    protected abstract float width();

    protected abstract float height();

    protected abstract String title();

    /** 绘制内容；(left, top) 是内容区左上角（UI 坐标 y 向上），w 为内容区宽度。 */
    protected abstract void content(UiFonts fonts, float left, float top, float w);

    public boolean isOpen() {
        return open;
    }

    public void open() {
        open = true;
    }

    public void close() {
        open = false;
    }

    /** Esc：默认直接关闭。 */
    public void escape() {
        close();
    }

    /** 是否显示关闭按钮。俘获处置必须选完才能离开。 */
    protected boolean closable() {
        return true;
    }

    public boolean press(float x, float y) {
        return open && canvas.press(x, y);
    }

    /** 点击与按下相同：按钮立刻触发，滑条开始拖。 */
    public boolean click(float x, float y) {
        return press(x, y);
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

    public final void draw(ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, float sw, float sh, float mx, float my) {
        if (!open) {
            return;
        }
        float w = width();
        float h = height();
        x0 = (sw - w) / 2f;
        y0 = (sh - h) / 2f;
        canvas.begin(mx, my);
        canvas.rect(0, 0, sw, sh, new Color(0f, 0f, 0f, 0.45f));
        canvas.hit(0, 0, sw, sh, () -> { });
        canvas.panel(x0, y0, w, h);
        float top = y0 + h;
        canvas.text(fonts.title(), title(), x0 + 22f, top - 22f, Canvas.ACCENT);
        if (closable()) {
            canvas.button(fonts, "关闭", x0 + w - 100f, top - 14f - 30f, 80f, 30f, true, this::escape);
        }
        canvas.rect(x0 + 16f, top - 56f, w - 32f, 1.5f, Canvas.EDGE);
        content(fonts, x0 + 22f, top - 70f, w - 44f);
        canvas.flush(shapes, batch);
    }
}
