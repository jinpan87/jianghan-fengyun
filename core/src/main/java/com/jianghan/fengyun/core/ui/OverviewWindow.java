package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.faction.Faction;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 势力一览与情报一览（设计书 15.5）：只读表格；情报一览里点一行跳到该城。
 */
public final class OverviewWindow extends ModalWindow {

    /** 窗口内容。 */
    public enum Mode { FACTIONS, CITIES }

    private Campaign campaign;
    private Mode mode = Mode.FACTIONS;
    private Consumer<City> onJump = c -> { };
    private float scroll;

    public void open(Campaign campaign, Mode mode, Consumer<City> onJump) {
        this.campaign = campaign;
        this.mode = mode;
        this.onJump = onJump;
        this.scroll = 0f;
        open();
    }

    /** 窗口打开时滚轮翻看名单。 */
    public boolean scroll(float amount) {
        if (!isOpen()) {
            return false;
        }
        scroll = Math.max(0f, scroll + amount * 36f);
        return true;
    }

    @Override
    protected float width() {
        return 860f;
    }

    @Override
    protected float height() {
        return mode == Mode.FACTIONS ? 560f : 520f;
    }

    @Override
    protected String title() {
        return mode == Mode.FACTIONS ? "势力一览" : "情报一览 · 城池";
    }

    @Override
    protected void content(UiFonts fonts, float left, float top, float w) {
        BitmapFont body = fonts.body();
        if (mode == Mode.FACTIONS) {
            factions(body, left, top, w);
        } else {
            cities(body, left, top, w);
        }
    }

    private void factions(BitmapFont body, float left, float top, float w) {
        float[] cols = {0f, 150f, 280f, 360f, 470f, 580f, 670f, 750f};
        String[] heads = {"势力", "性格", "城池", "兵力", "金", "粮", "武将", "建国"};
        header(body, left, top, cols, heads);
        float floor = top - height() + 96f;
        float content = 19 * 34f + 40f;
        for (Faction f : campaign.factions()) {
            content += 26f;
            int names = 0;
            for (City c : campaign.citiesOf(f.id())) {
                names += c.name().length() + 1;
                if (names > 36) {
                    content += 22f;
                    names = c.name().length();
                }
            }
        }
        List<City> blanks = campaign.cities().stream().filter(c -> Campaign.blank(c.factionId())).toList();
        if (!blanks.isEmpty()) {
            content += 26f;
            int names = 0;
            for (City c : blanks) {
                names += c.name().length() + 1;
                if (names > 36) {
                    content += 22f;
                    names = c.name().length();
                }
            }
        }
        float maxScroll = Math.max(0f, content - (height() - 140f));
        scroll = Math.min(scroll, maxScroll);
        float y = top - 30f + scroll;
        for (Faction f : campaign.factions()) {
            if (y <= top - 8f && y >= floor) {
                List<City> cities = campaign.citiesOf(f.id());
                int gold = 0;
                int food = 0;
                int troops = 0;
                for (City c : cities) {
                    gold += c.gold();
                    food += c.food();
                    troops += c.pool().total();
                }
                int field = 0;
                for (Army a : campaign.armies()) {
                    if (a.factionId().equals(f.id())) {
                        troops += a.men();
                        field++;
                    }
                }
                int officers = 0;
                for (Officer o : campaign.officers()) {
                    if (!o.isCaptured() && o.factionId().equals(f.id())) {
                        officers++;
                    }
                }
                if (f.isPlayer()) {
                    canvas.rect(left - 6f, y - 4f, w + 12f, 28f, new Color(0.30f, 0.26f, 0.12f, 0.6f));
                }
                Color fc = new Color((f.colorRgb() << 8) | 0xFF);
                canvas.rect(left, y + 2f, 12f, 12f, fc);
                Color tc = f.isPlayer() ? Canvas.ACCENT : Canvas.TEXT;
                canvas.text(body, f.name() + (f.isPlayer() ? "（玩家）" : ""), left + 18f, y + 14f, tc);
                canvas.text(body, f.personality().label(), left + cols[1], y + 14f, Canvas.DIM);
                canvas.text(body, String.valueOf(cities.size()), left + cols[2], y + 14f, tc);
                canvas.text(body, String.format("%,d", troops) + (field > 0 ? "（含野外 " + field + " 军）" : ""),
                    left + cols[3], y + 14f, tc);
                canvas.text(body, String.format("%,d", gold), left + cols[4], y + 14f, tc);
                canvas.text(body, String.format("%,d", food), left + cols[5], y + 14f, tc);
                canvas.text(body, String.valueOf(officers), left + cols[6], y + 14f, tc);
                canvas.text(body, campaign.isFounded(f.id()) ? "已建国" : "未建国", left + cols[7], y + 14f,
                    campaign.isFounded(f.id()) ? Canvas.GOOD : Canvas.DIM);
            }
            y -= 34f;
        }
        y -= 10f;
        if (y <= top - 8f && y >= floor) {
            canvas.rect(left, y + 12f, w, 1.5f, Canvas.EDGE);
        }
        y -= 8f;
        for (Faction f : campaign.factions()) {
            y = cityLine(body, left, top, floor, y, f.name() + "：", campaign.citiesOf(f.id()), Canvas.TEXT);
        }
        y = cityLine(body, left, top, floor, y, "空白：", blanks, Canvas.DIM);
        canvas.text(body, "滚轮翻页", left, top - height() + 88f, Canvas.DIM);
    }

    private float cityLine(BitmapFont body, float left, float top, float floor, float y,
        String prefix, List<City> owned, Color color) {
        StringBuilder line = new StringBuilder(prefix);
        if (owned.isEmpty()) {
            if (y <= top - 8f && y >= floor) {
                canvas.text(body, line + "无", left, y, color);
            }
            return y - 24f;
        }
        for (int i = 0; i < owned.size(); i++) {
            String piece = owned.get(i).name() + (i + 1 < owned.size() ? "、" : "");
            if (line.length() + piece.length() > 36) {
                if (y <= top - 8f && y >= floor) {
                    canvas.text(body, line.toString(), left, y, color);
                }
                y -= 22f;
                line = new StringBuilder("　　");
            }
            line.append(piece);
        }
        if (y <= top - 8f && y >= floor) {
            canvas.text(body, line.toString(), left, y, color);
        }
        return y - 26f;
    }

    private void cities(BitmapFont body, float left, float top, float w) {
        float[] cols = {0f, 120f, 240f, 330f, 420f, 560f, 680f};
        String[] heads = {"城池", "势力", "人口", "民心", "兵力", "金", "粮"};
        header(body, left, top, cols, heads);
        float floor = top - height() + 96f;
        List<City> rows = new ArrayList<>(campaign.cities());
        float maxScroll = Math.max(0f, rows.size() * 30f - (height() - 140f));
        scroll = Math.min(scroll, maxScroll);
        float y = top - 30f + scroll;
        for (City c : rows) {
            if (y > top - 8f || y < floor) {
                y -= 30f;
                continue;
            }
            boolean mine = campaign.playerOwns(c.factionId());
            boolean hov = canvas.hover(left - 6f, y - 4f, w + 12f, 28f);
            if (hov) {
                canvas.rect(left - 6f, y - 4f, w + 12f, 28f, new Color(0.30f, 0.26f, 0.12f, 0.9f));
            } else if (mine) {
                canvas.rect(left - 6f, y - 4f, w + 12f, 28f, new Color(0.30f, 0.26f, 0.12f, 0.35f));
            }
            Color tc = mine ? Canvas.ACCENT : Canvas.TEXT;
            int rgb = campaign.factionColor(c.factionId());
            canvas.text(body, c.name(), left + cols[0], y + 14f, tc);
            canvas.text(body, campaign.factionName(c.factionId()), left + cols[1], y + 14f,
                new Color((rgb << 8) | 0xFF).lerp(Color.WHITE, 0.3f));
            canvas.text(body, String.format("%,d", c.population()), left + cols[2], y + 14f, tc);
            canvas.text(body, String.valueOf(c.loyalty()), left + cols[3], y + 14f, c.loyalty() < 50 ? Canvas.BAD : tc);
            canvas.text(body, String.format("%,d", c.pool().total()), left + cols[4], y + 14f, tc);
            canvas.text(body, String.format("%,d", c.gold()), left + cols[5], y + 14f, tc);
            canvas.text(body, String.format("%,d", c.food()), left + cols[6], y + 14f, tc);
            canvas.hit(left - 6f, y - 4f, w + 12f, 28f, () -> {
                close();
                onJump.accept(c);
            });
            y -= 30f;
        }
        canvas.text(body, "点一行跳转到该城 · 滚轮翻页", left, top - height() + 88f, Canvas.DIM);
    }

    private void header(BitmapFont body, float left, float top, float[] cols, String[] heads) {
        for (int i = 0; i < heads.length; i++) {
            canvas.text(body, heads[i], left + cols[i] + (i == 0 && heads.length == 8 ? 18f : 0f), top, Canvas.DIM);
        }
    }
}
