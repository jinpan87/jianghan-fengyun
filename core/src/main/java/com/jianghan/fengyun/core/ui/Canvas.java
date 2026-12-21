package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.jianghan.fengyun.sim.officer.Person;
import java.util.ArrayList;
import java.util.List;

/**
 * 即时模式的 2D 界面画布：控件每帧调用 rect / text / button 登记图元与点击区，
 * {@link #flush} 一次画完（先所有矩形与头像，再所有文字），点击时由 {@link #click} 按后登记者优先触发。
 * 坐标是 UI 坐标（原点左下，y 向上）。
 */
public final class Canvas {

    public static final Color PANEL = new Color(0.07f, 0.09f, 0.08f, 0.96f);
    public static final Color EDGE = new Color(0.60f, 0.50f, 0.28f, 1f);
    public static final Color TEXT = new Color(0.92f, 0.90f, 0.82f, 1f);
    public static final Color DIM = new Color(0.62f, 0.62f, 0.56f, 1f);
    public static final Color ACCENT = new Color(0.91f, 0.77f, 0.42f, 1f);
    public static final Color GOOD = new Color(0.55f, 0.85f, 0.55f, 1f);
    public static final Color BAD = new Color(0.95f, 0.50f, 0.45f, 1f);
    public static final Color BTN = new Color(0.20f, 0.19f, 0.12f, 1f);
    public static final Color BTN_HOVER = new Color(0.34f, 0.29f, 0.13f, 1f);
    public static final Color BTN_OFF = new Color(0.13f, 0.14f, 0.13f, 1f);

    private record Rect(float x, float y, float w, float h, Color color) {
    }

    private record Txt(BitmapFont font, String text, float x, float y, Color color) {
    }

    /** 拖拽过程：按下后每次移动与松开时回调。 */
    public interface Drag {
        void move(float x, float y);

        default void end(float x, float y) {
        }
    }

    /** 在可拖拽区域按下时启动拖拽，返回 null 表示此处不开始拖拽。 */
    public interface DragStart {
        Drag begin(float x, float y);
    }

    private record Hit(float x, float y, float w, float h, Runnable action, DragStart start) {
        Hit(float x, float y, float w, float h, Runnable action) {
            this(x, y, w, h, action, null);
        }
    }

    private final List<Rect> rects = new ArrayList<>();
    private final List<Txt> texts = new ArrayList<>();
    private final List<Object[]> portraitOps = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private final List<Hit> lastHits = new ArrayList<>();
    private final GlyphLayout glyphs = new GlyphLayout();
    private float mouseX;
    private float mouseY;
    private Drag active;

    public void begin(float mouseX, float mouseY) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        rects.clear();
        texts.clear();
        portraitOps.clear();
        hits.clear();
    }

    public float mouseX() {
        return mouseX;
    }

    public float mouseY() {
        return mouseY;
    }

    public boolean hover(float x, float y, float w, float h) {
        return mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
    }

    public void rect(float x, float y, float w, float h, Color color) {
        rects.add(new Rect(x, y, w, h, new Color(color)));
    }

    /** 带金边的面板。 */
    public void panel(float x, float y, float w, float h) {
        rect(x - 2f, y - 2f, w + 4f, h + 4f, EDGE);
        rect(x, y, w, h, PANEL);
    }

    public void text(BitmapFont font, String s, float x, float y, Color color) {
        texts.add(new Txt(font, s, x, y, new Color(color)));
    }

    public float width(BitmapFont font, String s) {
        glyphs.setText(font, s);
        return glyphs.width;
    }

    public void textRight(BitmapFont font, String s, float right, float y, Color color) {
        text(font, s, right - width(font, s), y, color);
    }

    public void portrait(Person person, int factionRgb, float x, float y, float size) {
        portraitOps.add(new Object[] {person, factionRgb, x, y, size});
    }

    /** 文字按钮；enabled 为 false 时灰显且不响应。 */
    public void button(UiFonts fonts, String label, float x, float y, float w, float h, boolean enabled, Runnable action) {
        boolean over = enabled && hover(x, y, w, h);
        rect(x - 1f, y - 1f, w + 2f, h + 2f, enabled ? EDGE : new Color(0.28f, 0.28f, 0.24f, 1f));
        rect(x, y, w, h, !enabled ? BTN_OFF : over ? BTN_HOVER : BTN);
        BitmapFont f = fonts.body();
        float tw = width(f, label);
        text(f, label, x + (w - tw) / 2f, y + h / 2f + 6f, enabled ? TEXT : DIM);
        if (enabled) {
            hits.add(new Hit(x, y, w, h, action));
        }
    }

    /** 给任意矩形登记点击区（不画东西）。 */
    public void hit(float x, float y, float w, float h, Runnable action) {
        hits.add(new Hit(x, y, w, h, action));
    }

    /** 屏幕点下有无可点击区（用上一帧登记的）。 */
    public boolean isOverHit(float x, float y) {
        for (Hit h : lastHits) {
            if (x >= h.x && x <= h.x + h.w && y >= h.y && y <= h.y + h.h) {
                return true;
            }
        }
        return false;
    }

    /** 触发 (x, y) 处最上层的点击区（或开始拖拽）；没有返回 false。 */
    public boolean click(float x, float y) {
        return press(x, y);
    }

    /** 按下：最上层的点击区立即触发，可拖拽区开始拖拽。 */
    public boolean press(float x, float y) {
        for (int i = lastHits.size() - 1; i >= 0; i--) {
            Hit h = lastHits.get(i);
            if (x >= h.x && x <= h.x + h.w && y >= h.y && y <= h.y + h.h) {
                if (h.start != null) {
                    active = h.start.begin(x, y);
                    return true;
                }
                if (h.action != null) {
                    h.action.run();
                }
                return true;
            }
        }
        return false;
    }

    public boolean dragging() {
        return active != null;
    }

    /** 拖动中：把鼠标位置交给当前拖拽。 */
    public void drag(float x, float y) {
        if (active != null) {
            active.move(x, y);
        }
    }

    /** 松开：结束当前拖拽。 */
    public void release(float x, float y) {
        Drag d = active;
        active = null;
        if (d != null) {
            d.end(x, y);
        }
    }

    /** 登记可拖拽区（不画东西）。 */
    public void dragArea(float x, float y, float w, float h, DragStart start) {
        hits.add(new Hit(x, y, w, h, null, start));
    }

    /**
     * 横向滑条：画轨道、已填部分与滑块，按下或拖动时按位置换算数值（取整到 step 的倍数）。
     *
     * @param value 当前值，范围 [min, max]；max 可小于滑条的满刻度，用 hardMax 标出可拖到的上限
     */
    public void slider(float x, float y, float w, float h, int value, int min, int max, int hardMax, int step,
        boolean enabled, java.util.function.IntConsumer onChange) {
        float trackH = Math.max(6f, h * 0.35f);
        float ty = y + (h - trackH) / 2f;
        rect(x, ty, w, trackH, new Color(0.14f, 0.14f, 0.12f, 1f));
        float span = Math.max(1, max - min);
        float frac = Math.max(0f, Math.min(1f, (value - min) / span));
        float reach = Math.max(0f, Math.min(1f, (hardMax - min) / span));
        rect(x, ty, w * reach, trackH, new Color(0.28f, 0.25f, 0.14f, 1f));
        rect(x, ty, w * frac, trackH, enabled ? ACCENT : DIM);
        float kx = x + w * frac - 5f;
        rect(kx - 1f, y - 1f, 12f, h + 2f, EDGE);
        rect(kx, y, 10f, h, enabled ? TEXT : DIM);
        if (!enabled) {
            return;
        }
        dragArea(x - 4f, y - 2f, w + 8f, h + 4f, (px, py) -> {
            Drag d = (mx, my) -> {
                float f = Math.max(0f, Math.min(1f, (mx - x) / w));
                int v = min + Math.round(f * span / step) * step;
                v = Math.max(min, Math.min(Math.min(max, hardMax), v));
                onChange.accept(v);
            };
            d.move(px, py);
            return d;
        });
    }

    public void flush(ShapeRenderer shapes, SpriteBatch batch) {
        // 头像纹理先备好（需要在 shapes 空闲时往 FrameBuffer 里画）
        com.badlogic.gdx.graphics.g2d.TextureRegion[] faces = new com.badlogic.gdx.graphics.g2d.TextureRegion[portraitOps.size()];
        for (int i = 0; i < faces.length; i++) {
            Object[] p = portraitOps.get(i);
            faces[i] = Portraits.cached(shapes, (Person) p[0], (Integer) p[1]);
        }
        com.badlogic.gdx.Gdx.gl.glEnable(com.badlogic.gdx.graphics.GL20.GL_BLEND);
        com.badlogic.gdx.Gdx.gl.glBlendFunc(com.badlogic.gdx.graphics.GL20.GL_SRC_ALPHA,
            com.badlogic.gdx.graphics.GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (Rect r : rects) {
            shapes.setColor(r.color);
            shapes.rect(r.x, r.y, r.w, r.h);
        }
        for (Object[] p : portraitOps) {
            float x = (Float) p[2];
            float y = (Float) p[3];
            float size = (Float) p[4];
            shapes.setColor(EDGE);
            shapes.rect(x - 1.5f, y - 1.5f, size + 3f, size + 3f);
        }
        shapes.end();
        batch.begin();
        batch.setColor(Color.WHITE);
        for (int i = 0; i < faces.length; i++) {
            Object[] p = portraitOps.get(i);
            batch.draw(faces[i], (Float) p[2], (Float) p[3], (Float) p[4], (Float) p[4]);
        }
        for (Txt t : texts) {
            t.font.setColor(t.color);
            t.font.draw(batch, t.text, t.x, t.y);
        }
        batch.end();
        portraitOps.clear();
        lastHits.clear();
        lastHits.addAll(hits);
    }
}