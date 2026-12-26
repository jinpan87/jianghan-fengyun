package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Hex;
import java.util.Optional;
import java.util.function.Consumer;

/** 出征编成：共用 {@link FormationEditor}。 */
public final class SortieDialog {

    private final FormationEditor editor = new FormationEditor();
    private Consumer<SortieDialog> onConfirm = d -> { };

    public SortieDialog() {
        editor.setOnConfirm(e -> onConfirm.accept(this));
    }

    public boolean isOpen() {
        return editor.isOpen();
    }

    public City city() {
        return editor.city();
    }

    public void close() {
        editor.close();
    }

    public void setOnConfirm(Consumer<SortieDialog> onConfirm) {
        this.onConfirm = onConfirm;
    }

    public boolean contains(float x, float y) {
        return editor.contains(x, y);
    }

    public boolean press(float x, float y) {
        return editor.press(x, y);
    }

    public boolean click(float x, float y) {
        return editor.click(x, y);
    }

    public void drag(float x, float y) {
        editor.drag(x, y);
    }

    public void release(float x, float y) {
        editor.release(x, y);
    }

    public void open(Campaign campaign, City city) {
        editor.openSortie(campaign, city);
    }

    public boolean duelEnabled() {
        return editor.duelEnabled();
    }

    public Armies.Sortie build(Hex target) {
        return editor.buildSortie(target);
    }

    public Optional<String> problem() {
        return editor.problem();
    }

    public void draw(ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, float sw, float sh, float mx, float my) {
        editor.draw(shapes, batch, fonts, sw, sh, mx, my);
    }
}
