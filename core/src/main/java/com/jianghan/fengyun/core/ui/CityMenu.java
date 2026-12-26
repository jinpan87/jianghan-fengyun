package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.CityAction;
import com.jianghan.fengyun.sim.city.CityActions;
import com.jianghan.fengyun.sim.campaign.Campaign;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 左键城池弹出的命令菜单（设计书 15.4）：玩家自己的城列出内政与军事行动（带花费，条件不满足的灰显并注明原因）；
 * 别家的城只有「查看城池信息」和「进攻：先选中己方部队」。
 * 所有坐标都是 UI 坐标系（原点在左下，y 向上）。
 */
public final class CityMenu {

    /** 菜单行的用途。 */
    public enum Kind { INFO, FACILITY, REWARD, TAVERN, RECRUIT, DIPLOMACY, PLOT, ACTION, HINT }

    /** 菜单一行。 */
    public record Entry(String label, String note, CityAction action, boolean enabled, boolean header, Kind kind) {
        public Entry(String label, String note, CityAction action, boolean enabled, boolean header) {
            this(label, note, action, enabled, header,
                header ? Kind.HINT : action == null ? (enabled ? Kind.INFO : Kind.HINT) : Kind.ACTION);
        }
    }

    private static final float WIDTH = 300f;
    private static final float ROW = 28f;
    private static final float HEADER = 24f;
    private static final float TITLE = 34f;
    private static final float PAD = 6f;

    private static final Color BG = new Color(0.07f, 0.09f, 0.08f, 0.96f);
    private static final Color EDGE = new Color(0.60f, 0.50f, 0.28f, 1f);
    private static final Color HOVER = new Color(0.30f, 0.26f, 0.12f, 1f);
    private static final Color TEXT = new Color(0.92f, 0.90f, 0.82f, 1f);
    private static final Color DIM = new Color(0.50f, 0.50f, 0.46f, 1f);
    private static final Color ACCENT = new Color(0.91f, 0.77f, 0.42f, 1f);

    private final GlyphLayout glyphs = new GlyphLayout();
    private final List<Entry> entries = new ArrayList<>();
    private City city;
    private String title = "";
    private float x;
    private float y;
    private float height;

    public boolean isOpen() {
        return city != null;
    }

    public City city() {
        return city;
    }

    public void close() {
        city = null;
        entries.clear();
    }

    /** 在 (anchorX, anchorY) 处打开菜单：左上角贴着光标，放不下就向内收。 */
    public void open(Campaign campaign, City target, float anchorX, float anchorY, float screenWidth, float screenHeight) {
        city = target;
        entries.clear();
        title = target.name() + "  ·  " + campaign.factionName(target.factionId());
        if (campaign.playerOwns(target.factionId())) {
            addGroup(campaign, target, CityAction.Category.DOMESTIC);
            entries.add(new Entry("设施监管与常设征兵", target.recruiting() ? "征兵开" : "", null, true, false, Kind.FACILITY));
            entries.add(new Entry("褒奖武将", "100金", null, true, false, Kind.REWARD));
            String tavern = campaign.tavernVisitor(target.id()).map(p -> p.name()).orElse("无人");
            entries.add(new Entry("酒馆招揽", tavern, null, true, false, Kind.TAVERN));
            long captives = campaign.officers().stream()
                .filter(o -> o.isCaptured() && target.id().equals(o.prisonCityId())).count();
            entries.add(new Entry("招降俘虏", captives > 0 ? captives + "人" : "", null, true, false, Kind.RECRUIT));
            addGroup(campaign, target, CityAction.Category.MILITARY);
            entries.add(new Entry("外交", "", null, false, true));
            entries.add(new Entry("亲善 / 同盟 / 停战 / 劝降势力", "", null, true, false, Kind.DIPLOMACY));
            entries.add(new Entry("计略", "", null, false, true));
            entries.add(new Entry("离间 / 伪报", "", null, true, false, Kind.PLOT));
            entries.add(new Entry("查看城池信息", "", null, true, false, Kind.INFO));
        } else {
            entries.add(new Entry("查看城池信息", "", null, true, false));
            entries.add(new Entry("进攻：先选中己方部队", "", null, false, false));
        }
        height = TITLE + PAD * 2f;
        for (Entry e : entries) {
            height += e.header ? HEADER : ROW;
        }
        x = Math.max(4f, Math.min(anchorX, screenWidth - WIDTH - 4f));
        float top = Math.max(height + 4f, Math.min(anchorY, screenHeight - 4f));
        y = top - height;
        if (y < 4f) {
            y = 4f;
        }
        if (y + height > screenHeight - 4f) {
            y = Math.max(4f, screenHeight - 4f - height);
        }
    }

    private void addGroup(Campaign campaign, City target, CityAction.Category category) {
        entries.add(new Entry(category.label(), "", null, false, true));
        for (CityAction action : CityAction.values()) {
            if (action.category() != category) {
                continue;
            }
            Optional<String> blocked = CityActions.blocker(campaign, target, action, true);
            String note = blocked.orElse(CityActions.cost(action).describe());
            boolean enabled = blocked.isEmpty();
            if (!action.implemented()) {
                note = "未开放";
            }
            entries.add(new Entry(action.label(), note, action, enabled, false));
        }
    }

    public boolean contains(float px, float py) {
        return isOpen() && px >= x && px <= x + WIDTH && py >= y && py <= y + height;
    }

    /** 光标下的可点击行；没有（含分区头、标题）则为空。 */
    public Optional<Entry> entryAt(float px, float py) {
        if (!contains(px, py)) {
            return Optional.empty();
        }
        float top = y + height - PAD - TITLE;
        for (Entry e : entries) {
            float h = e.header ? HEADER : ROW;
            if (!e.header && py <= top && py > top - h) {
                return Optional.of(e);
            }
            top -= h;
        }
        return Optional.empty();
    }

    public void draw(ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, float mouseX, float mouseY) {
        if (!isOpen()) {
            return;
        }
        Entry hover = entryAt(mouseX, mouseY).filter(Entry::enabled).orElse(null);

        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(EDGE);
        shapes.rect(x - 2f, y - 2f, WIDTH + 4f, height + 4f);
        shapes.setColor(BG);
        shapes.rect(x, y, WIDTH, height);
        float top = y + height - PAD - TITLE;
        shapes.setColor(EDGE);
        shapes.rect(x + 8f, top + 2f, WIDTH - 16f, 1.5f);
        for (Entry e : entries) {
            float h = e.header ? HEADER : ROW;
            if (e == hover) {
                shapes.setColor(HOVER);
                shapes.rect(x + 4f, top - h, WIDTH - 8f, h);
            }
            top -= h;
        }
        shapes.end();

        BitmapFont body = fonts.body();
        batch.begin();
        body.setColor(ACCENT);
        body.draw(batch, title, x + 14f, y + height - PAD - 9f);
        top = y + height - PAD - TITLE;
        for (Entry e : entries) {
            float h = e.header ? HEADER : ROW;
            if (e.header) {
                body.setColor(ACCENT);
                body.draw(batch, "◆ " + e.label, x + 14f, top - 5f);
            } else {
                body.setColor(e.enabled ? TEXT : DIM);
                body.draw(batch, e.label, x + 26f, top - 7f);
                if (!e.note.isEmpty()) {
                    glyphs.setText(body, e.note);
                    body.setColor(e.enabled ? ACCENT : DIM);
                    body.draw(batch, e.note, x + WIDTH - 14f - glyphs.width, top - 7f);
                }
            }
            top -= h;
        }
        batch.end();
    }
}