package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.jianghan.fengyun.sim.faction.Faction;
import com.jianghan.fengyun.sim.campaign.Campaign;

/** 左上角信息条：剧本、季节与旬序、势力图例和操作提示（三行，尽量矮，给军队面板让位）。 */
public final class Hud {

    private static final float PAD = 12f;
    private static final float LINE = 24f;
    private static final float BOX_W = 930f;
    private static final int ROWS = 3;

    private static final Color BG = new Color(0.07f, 0.09f, 0.08f, 0.85f);
    private static final Color TEXT = new Color(0.92f, 0.90f, 0.82f, 1f);
    private static final Color DIM = new Color(0.62f, 0.62f, 0.56f, 1f);

    private final Color tmp = new Color();
    private final GlyphLayout glyphs = new GlyphLayout();

    /** 信息条占用的高度（含上边距），其他面板据此避让。 */
    public static float height() {
        return 12f + PAD * 2 + LINE * ROWS;
    }

    public void draw(
        ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, Campaign campaign, float screenHeight, String status
    ) {
        float h = PAD * 2 + LINE * ROWS;
        float top = screenHeight - 12f;
        float left = 12f;
        BitmapFont body = fonts.body();
        float x = left + PAD;

        String hint = "拖动/WASD 平移 · 滚轮缩放 · 点城池/军旗看信息 · 右键城池做内政军事 · 右键空地看地形 · 选中己方军队后右键下令 · Enter 结束战略";
        glyphs.setText(body, hint);
        float hintW = glyphs.width + PAD * 2;

        // 第二行的势力图例横排，先量好每项的位置
        float[] xs = new float[campaign.factions().size()];
        String[] texts = new String[xs.length];
        float cx = x;
        for (int i = 0; i < xs.length; i++) {
            Faction f = campaign.factions().get(i);
            texts[i] = f.name() + " " + f.personality().label()
                + (campaign.isFounded(f.id()) ? " · 已建国" : " · 未建国")
                + (f.isPlayer() ? " · 玩家" : "");
            xs[i] = cx;
            glyphs.setText(body, texts[i]);
            cx += 22f + glyphs.width + 26f;
        }

        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(BG);
        shapes.rect(left, top - h, Math.max(Math.max(BOX_W, hintW), cx + PAD - left), h);
        float rowTop = top - PAD - LINE;
        for (int i = 0; i < xs.length; i++) {
            tmp.set((campaign.factions().get(i).colorRgb() << 8) | 0xFF);
            shapes.setColor(tmp);
            shapes.rect(xs[i], rowTop - 17f, 14f, 14f);
        }
        shapes.end();

        batch.begin();
        float y = top - PAD;
        String head = "江汉风云 · " + campaign.name();
        body.setColor(TEXT);
        body.draw(batch, head, x, y);
        glyphs.setText(body, head);
        body.setColor(DIM);
        body.draw(batch, "   " + campaign.year() + " 年 " + campaign.month() + " 月 · " + campaign.season().label()
            + " · 第 " + campaign.decade() + " 旬 · " + status, x + glyphs.width, y);
        y -= LINE;
        body.setColor(TEXT);
        for (int i = 0; i < xs.length; i++) {
            body.draw(batch, texts[i], xs[i] + 22f, y);
        }
        y -= LINE;
        body.setColor(DIM);
        body.draw(batch, hint, x, y);
        batch.end();
    }
}