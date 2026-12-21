package com.jianghan.fengyun.core.ui;

/** 确认窗口：一句话加「确定」「取消」。 */
public final class ConfirmWindow extends ModalWindow {

    private String title = "";
    private String message = "";
    private Runnable onOk = () -> { };

    public void ask(String title, String message, Runnable onOk) {
        this.title = title;
        this.message = message;
        this.onOk = onOk;
        open();
    }

    @Override
    protected float width() {
        return 520f;
    }

    @Override
    protected float height() {
        return 210f;
    }

    @Override
    protected String title() {
        return title;
    }

    @Override
    protected void content(UiFonts fonts, float left, float top, float w) {
        canvas.text(fonts.body(), message, left, top - 10f, Canvas.TEXT);
        canvas.button(fonts, "确定", left, top - 100f, 120f, 38f, true, () -> {
            close();
            onOk.run();
        });
        canvas.button(fonts, "取消", left + 140f, top - 100f, 120f, 38f, true, this::close);
    }
}
