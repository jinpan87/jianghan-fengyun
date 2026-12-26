package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.campaign.Campaign;

/** 布阵：与出征、分兵共用 {@link FormationEditor}。 */
public final class ReformDialog {

    private final FormationEditor editor = new FormationEditor();

    public boolean isOpen() {
        return editor.isOpen();
    }

    public void setOnReform(Runnable onReform) {
        editor.setOnReform(onReform);
    }

    public void open(Campaign campaign, Army army) {
        editor.openReform(campaign, army);
    }

    public void close() {
        editor.close();
    }

    public void escape() {
        close();
    }

    public boolean contains(float x, float y) {
        return editor.contains(x, y);
    }

    public boolean press(float x, float y) {
        return editor.press(x, y);
    }

    public void drag(float x, float y) {
        editor.drag(x, y);
    }

    public void release(float x, float y) {
        editor.release(x, y);
    }

    public void draw(ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, float sw, float sh, float mx, float my) {
        editor.draw(shapes, batch, fonts, sw, sh, mx, my);
    }
}
