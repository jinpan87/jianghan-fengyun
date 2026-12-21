package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * 通用弹出菜单：标题 + 若干行（可带右侧说明、可灰显），点中启用行时回调其数据。
 * 用于部队任务、内政指令选监管武将等。坐标为 UI 坐标（y 向上）。
 */
public final class PopupMenu<T> {

    /** 一行；header 为分区头，不可点。 */
    public record Item<T>(String label, String note, boolean enabled, T data, boolean header) {
        public static <T> Item<T> of(String label, String note, boolean enabled, T data) {
            return new Item<>(label, note, enabled, data, false);
        }

        public static <T> Item<T> header(String label) {
            return new Item<>(label, "", false, null, true);
        }
    }

    private static final float ROW = 28f;
    private static final float HEADER = 24f;
    private static final float TITLE = 34f;
    private static final float PAD = 6f;

    private final Canvas canvas = new Canvas();
    private final List<Item<T>> items = new ArrayList<>();
    private String title = "";
    private float width = 300f;
    private boolean open;
    private float x;
    private float y;
    private float height;
    private Consumer<T> onPick = d -> { };
    private String hint = "";

    public boolean isOpen() {
        return open;
    }

    public void close() {
        open = false;
        items.clear();
    }

    /** 在 (anchorX, anchorY) 打开：左上角贴着光标，放不下就向内收。 */
    public void open(String title, List<Item<T>> list, float width, float anchorX, float anchorY,
        float screenW, float screenH, Consumer<T> onPick) {
        this.title = title;
        this.items.clear();
        this.items.addAll(list);
        this.width = width;
        this.onPick = onPick;
        this.open = true;
        this.hint = "";
        height = TITLE + PAD * 2f;
        for (Item<T> it : items) {
            height += it.header ? HEADER : ROW;
        }
        x = Math.max(4f, Math.min(anchorX, screenW - width - 4f));
        float top = Math.max(height + 4f, Math.min(anchorY, screenH - 4f));
        y = top - height;
    }

    public boolean contains(float px, float py) {
        return open && px >= x && px <= x + width && py >= y && py <= y + height;
    }

    /** 光标下的可点击行。 */
    public Optional<Item<T>> itemAt(float px, float py) {
        if (!contains(px, py)) {
            return Optional.empty();
        }
        float top = y + height - PAD - TITLE;
        for (Item<T> it : items) {
            float h = it.header ? HEADER : ROW;
            if (!it.header && py <= top && py > top - h) {
                return Optional.of(it);
            }
            top -= h;
        }
        return Optional.empty();
    }

    /** 点击：启用行触发回调并关闭；灰显行只给出说明。返回是否吃掉了点击。 */
    public boolean click(float px, float py) {
        if (!contains(px, py)) {
            return false;
        }
        Optional<Item<T>> it = itemAt(px, py);
        if (it.isPresent() && it.get().enabled) {
            T data = it.get().data;
            close();
            onPick.accept(data);
        } else if (it.isPresent()) {
            hint = it.get().note;
        }
        return true;
    }

    public void draw(ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, float mx, float my) {
        if (!open) {
            return;
        }
        canvas.begin(mx, my);
        canvas.panel(x, y, width, height);
        BitmapFont body = fonts.body();
        canvas.text(body, title, x + 14f, y + height - PAD - 9f, Canvas.ACCENT);
        float top = y + height - PAD - TITLE;
        canvas.rect(x + 8f, top + 2f, width - 16f, 1.5f, Canvas.EDGE);
        Item<T> hover = itemAt(mx, my).filter(Item::enabled).orElse(null);
        for (Item<T> it : items) {
            float h = it.header ? HEADER : ROW;
            if (it == hover) {
                canvas.rect(x + 4f, top - h, width - 8f, h, new Color(0.30f, 0.26f, 0.12f, 1f));
            }
            if (it.header) {
                canvas.text(body, "◆ " + it.label, x + 14f, top - 5f, Canvas.ACCENT);
            } else {
                canvas.text(body, it.label, x + 22f, top - 7f, it.enabled ? Canvas.TEXT : Canvas.DIM);
                if (!it.note.isEmpty()) {
                    canvas.textRight(body, it.note, x + width - 12f, top - 7f, it.enabled ? Canvas.ACCENT : Canvas.DIM);
                }
            }
            top -= h;
        }
        canvas.flush(shapes, batch);
    }
}
