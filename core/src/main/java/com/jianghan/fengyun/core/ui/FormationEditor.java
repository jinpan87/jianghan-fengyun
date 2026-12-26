package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.CombatStats;
import com.jianghan.fengyun.sim.army.Formation;
import com.jianghan.fengyun.sim.army.FormationSlot;
import com.jianghan.fengyun.sim.army.SlotId;
import com.jianghan.fengyun.sim.army.SlotPlan;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.Engines;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * 出征、分兵、布阵共用的编成面板（设计书 4A.4、70）。
 * 左列武将，中列职务槽，右列阵位图；库存按模式取自城池或本军。
 */
public final class FormationEditor {

    public enum Mode { SORTIE, SPLIT, REFORM }

    private static final float W = 1080f;
    private static final float H = 704f;
    private static final TroopType[] TYPES = {
        TroopType.CAVALRY, TroopType.INFANTRY, TroopType.SPEAR, TroopType.ARCHER, TroopType.SIEGE};
    private static final SlotId[] SLOTS = SlotId.values();
    private static final String[] ROLE_NAMES = {"主将", "军师", "裨将", "裨将", "裨将", "随行", "随行"};
    private static final int ROLES = ROLE_NAMES.length;
    private static final float ROW = 46f;
    private static final float CARD_W = 144f;
    private static final float CARD_H = 88f;

    private final Canvas canvas = new Canvas();
    private Campaign campaign;
    private City city;
    private Army army;
    private Mode mode = Mode.SORTIE;
    private boolean open;
    private final EnumMap<TroopType, Integer> lockedStock = new EnumMap<>(TroopType.class);
    /** 职务槽：0 主将、1 军师、2–4 裨将、5–6 随行；值为武将 id。 */
    private final String[] roleSlots = new String[ROLES];
    private final TroopType[] slotTroop = new TroopType[SLOTS.length];
    private final int[] slotMen = new int[SLOTS.length];
    private final String[] slotCaptain = new String[SLOTS.length];
    private boolean duelEnabled = true;
    private Formation formation = Formation.BALANCED;
    private int food;
    private boolean foodAuto = true;
    private float x0;
    private float y0;
    private Consumer<FormationEditor> onConfirm = d -> { };
    private Consumer<Army> onSplit = a -> { };
    private Runnable onReform = () -> { };

    // 拖放状态
    private String dragOfficer;
    private int dragFromSlot = -1;
    private int dragSlotCard = -1;
    private float dragX;
    private float dragY;
    private final List<float[]> roleRects = new ArrayList<>();
    private final List<float[]> cardRects = new ArrayList<>();
    private final OfficerCard officerCard = new OfficerCard();
    private Officer hoverOfficer;

    public boolean isOpen() {
        return open;
    }

    public City city() {
        return city;
    }

    public Army army() {
        return army;
    }

    public Mode mode() {
        return mode;
    }

    public void close() {
        open = false;
        dragOfficer = null;
        dragSlotCard = -1;
    }

    public void setOnConfirm(Consumer<FormationEditor> onConfirm) {
        this.onConfirm = onConfirm;
    }

    public void setOnSplit(Consumer<Army> onSplit) {
        this.onSplit = onSplit;
    }

    public void setOnReform(Runnable onReform) {
        this.onReform = onReform;
    }

    public boolean contains(float x, float y) {
        return open && x >= x0 && x <= x0 + W && y >= y0 && y <= y0 + H;
    }

    public boolean press(float x, float y) {
        return open && canvas.press(x, y);
    }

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

    // ------------------------------------------------------------------ 数据

    public void open(Campaign campaign, City city) {
        openSortie(campaign, city);
    }

    public void openSortie(Campaign campaign, City city) {
        this.campaign = campaign;
        this.city = city;
        this.army = null;
        this.mode = Mode.SORTIE;
        this.open = true;
        lockedStock.clear();
        java.util.Arrays.fill(roleSlots, null);
        List<Officer> officers = officers();
        Officer general = officers.stream().filter(o -> !o.id().equals(city.governorId()))
            .max(Comparator.comparingInt((Officer o) -> o.stats().lead()))
            .orElse(officers.isEmpty() ? null : officers.get(0));
        if (general != null) {
            roleSlots[0] = general.id();
            officers.stream().filter(o -> o != general && !o.id().equals(city.governorId()))
                .max(Comparator.comparingInt((Officer o) -> o.stats().intel()))
                .ifPresent(s -> roleSlots[1] = s.id());
        }
        formation = Formation.BALANCED;
        java.util.Arrays.fill(slotCaptain, null);
        if (roleSlots[0] != null) {
            slotCaptain[indexOf(SlotId.VANGUARD)] = roleSlots[0];
        }
        duelEnabled = true;
        autoTroops();
        foodAuto = true;
        refreshFood();
    }

    public void openSplit(Campaign campaign, Army army) {
        this.campaign = campaign;
        this.army = army;
        this.city = campaign.city(army.payCityId());
        this.mode = Mode.SPLIT;
        this.open = true;
        lockedStock.clear();
        java.util.Arrays.fill(roleSlots, null);
        List<Officer> officers = officers();
        Officer general = officers.stream().filter(o -> !o.id().equals(army.generalId()))
            .max(Comparator.comparingInt((Officer o) -> o.stats().lead())).orElse(null);
        if (general != null) {
            roleSlots[0] = general.id();
        }
        formation = army.formation();
        java.util.Arrays.fill(slotCaptain, null);
        if (roleSlots[0] != null) {
            slotCaptain[indexOf(SlotId.VANGUARD)] = roleSlots[0];
        }
        duelEnabled = army.duelEnabled();
        autoTroops();
        foodAuto = true;
        refreshFood();
    }

    public void openReform(Campaign campaign, Army army) {
        this.campaign = campaign;
        this.army = army;
        this.city = campaign.city(army.payCityId());
        this.mode = Mode.REFORM;
        this.open = true;
        lockedStock.clear();
        for (TroopType t : TroopType.values()) {
            lockedStock.put(t, 0);
        }
        for (FormationSlot s : army.slots()) {
            lockedStock.merge(s.troop(), s.men(), Integer::sum);
        }
        java.util.Arrays.fill(roleSlots, null);
        roleSlots[0] = army.generalId();
        roleSlots[1] = army.strategistId();
        for (int i = 0; i < army.lieutenantIds().size() && i < 3; i++) {
            roleSlots[2 + i] = army.lieutenantIds().get(i);
        }
        for (int i = 0; i < army.retinueIds().size() && i < 2; i++) {
            roleSlots[5 + i] = army.retinueIds().get(i);
        }
        formation = army.formation();
        java.util.Arrays.fill(slotCaptain, null);
        java.util.Arrays.fill(slotMen, 0);
        for (int i = 0; i < SLOTS.length; i++) {
            FormationSlot s = army.slot(SLOTS[i]);
            slotTroop[i] = s.troop();
            slotMen[i] = s.men();
            slotCaptain[i] = army.captain(SLOTS[i]);
        }
        duelEnabled = army.duelEnabled();
        food = army.food();
        foodAuto = false;
    }

    private List<Officer> officers() {
        List<Officer> list;
        if (mode == Mode.SORTIE) {
            list = new ArrayList<>(campaign.officersIn(city.id()).stream()
                .filter(o -> !o.isCaptured() && o.factionId().equals(city.factionId())).toList());
        } else {
            list = new ArrayList<>(Armies.officersOf(campaign, army));
        }
        list.sort(Comparator.comparingInt((Officer o) -> o.role().ordinal())
            .thenComparing(Comparator.comparingInt((Officer o) -> o.stats().lead()).reversed()));
        return list;
    }

    private int stockReady(TroopType type) {
        if (mode == Mode.SORTIE) {
            return city.pool().ready(type);
        }
        if (mode == Mode.REFORM) {
            return lockedStock.getOrDefault(type, 0);
        }
        int n = 0;
        for (FormationSlot s : army.slots()) {
            if (s.troop() == type) {
                n += s.men();
            }
        }
        return n;
    }

    private int stockTotal() {
        int n = 0;
        for (TroopType t : TYPES) {
            n += stockReady(t);
        }
        return n;
    }

    private int foodCap() {
        return mode == Mode.SORTIE ? city.food() : army.food();
    }

    private Officer general() {
        return roleSlots[0] == null ? null : campaign.officer(roleSlots[0]);
    }

    private int cap() {
        Officer g = general();
        return g == null ? 0 : CombatStats.leadCap(g.stats().lead());
    }

    private int total() {
        int t = 0;
        for (int m : slotMen) {
            t += m;
        }
        return t;
    }

    private int allocated(TroopType type, int exceptSlot) {
        int t = 0;
        for (int i = 0; i < SLOTS.length; i++) {
            if (i != exceptSlot && slotTroop[i] == type) {
                t += slotMen[i];
            }
        }
        return t;
    }

    /** 该阵位人数的可拖上限：兵种库存余量与主将带兵余量的较小者。 */
    private int slotMax(int i) {
        int stock = stockReady(slotTroop[i]) - allocated(slotTroop[i], i);
        int room = cap() - (total() - slotMen[i]);
        return Math.max(0, Math.min(stock, room));
    }

    private void resetSlots() {
        for (TroopType t : TYPES) {
            slotTroop[indexOf(formation.slotFor(t))] = t;
        }
        java.util.Arrays.fill(slotMen, 0);
    }

    private static int indexOf(SlotId id) {
        for (int i = 0; i < SLOTS.length; i++) {
            if (SLOTS[i] == id) {
                return i;
            }
        }
        throw new IllegalArgumentException(String.valueOf(id));
    }

    private void autoTroops() {
        resetSlots();
        if (mode == Mode.REFORM) {
            applyTemplate(formation);
            for (TroopType t : TYPES) {
                slotMen[indexOf(formation.slotFor(t))] = stockReady(t);
            }
            refreshFood();
            return;
        }
        int avail = stockTotal() - stockReady(TroopType.SIEGE);
        double ratio = mode == Mode.SPLIT ? 0.30 : 0.75;
        int budget = Math.min(cap() == 0 ? 6000 : cap(), (int) (avail * ratio));
        if (mode == Mode.SPLIT) {
            budget = Math.max(Armies.MIN_SPLIT, Math.min(budget, army.men() - Armies.MIN_SPLIT));
        }
        double[] share = {0.20, 0.40, 0.25, 0.15};
        TroopType[] order = {TroopType.CAVALRY, TroopType.INFANTRY, TroopType.SPEAR, TroopType.ARCHER};
        for (int i = 0; i < order.length; i++) {
            int v = Math.min(stockReady(order[i]), (int) (budget * share[i]) / 100 * 100);
            slotMen[indexOf(formation.slotFor(order[i]))] = v;
        }
        refreshFood();
    }

    /** 套用阵型模板：按各兵种已编人数重新排进该阵型的阵位。 */
    private void applyTemplate(Formation f) {
        Map<TroopType, Integer> sums = new EnumMap<>(TroopType.class);
        for (int i = 0; i < SLOTS.length; i++) {
            if (slotMen[i] > 0) {
                sums.merge(slotTroop[i], slotMen[i], Integer::sum);
            }
        }
        formation = f;
        resetSlots();
        for (Map.Entry<TroopType, Integer> e : sums.entrySet()) {
            slotMen[indexOf(f.slotFor(e.getKey()))] = e.getValue();
        }
        refreshFood();
    }

    private void clampToCap() {
        int cap = cap();
        int total = total();
        if (cap > 0 && total > cap) {
            double k = cap / (double) total;
            for (int i = 0; i < slotMen.length; i++) {
                slotMen[i] = (int) (slotMen[i] * k) / 100 * 100;
            }
        }
        refreshFood();
    }

    private int dailyNeed() {
        return CombatStats.dailyFoodNeed(total(), 0, true);
    }

    private void refreshFood() {
        if (foodAuto) {
            int want = dailyNeed() * 30;
            if (mode == Mode.SPLIT) {
                food = army.men() <= 0 ? 0 : army.food() * total() / army.men();
            } else {
                food = Math.min(foodCap(), (want + 99) / 100 * 100);
            }
        }
    }

    public boolean duelEnabled() {
        return duelEnabled;
    }

    private void cycleCaptain(int slot) {
        List<String> pool = new ArrayList<>();
        for (String id : roleSlots) {
            if (id != null) {
                pool.add(id);
            }
        }
        if (pool.isEmpty()) {
            slotCaptain[slot] = null;
            return;
        }
        int cur = -1;
        if (slotCaptain[slot] != null) {
            cur = pool.indexOf(slotCaptain[slot]);
        }
        for (int step = 1; step <= pool.size() + 1; step++) {
            int next = cur + step;
            if (next >= pool.size()) {
                slotCaptain[slot] = null;
                return;
            }
            String id = pool.get(next);
            boolean used = false;
            for (int i = 0; i < slotCaptain.length; i++) {
                if (i != slot && id.equals(slotCaptain[i])) {
                    used = true;
                }
            }
            if (!used) {
                slotCaptain[slot] = id;
                return;
            }
        }
        slotCaptain[slot] = null;
    }

    private void cycleTroop(int slot) {
        int cur = 0;
        for (int i = 0; i < TYPES.length; i++) {
            if (TYPES[i] == slotTroop[slot]) {
                cur = i;
            }
        }
        slotTroop[slot] = TYPES[(cur + 1) % TYPES.length];
        slotMen[slot] = Math.min(slotMen[slot], slotMax(slot));
        refreshFood();
    }

    private void swapSlots(int a, int b) {
        TroopType t = slotTroop[a];
        slotTroop[a] = slotTroop[b];
        slotTroop[b] = t;
        int m = slotMen[a];
        slotMen[a] = slotMen[b];
        slotMen[b] = m;
        String c = slotCaptain[a];
        slotCaptain[a] = slotCaptain[b];
        slotCaptain[b] = c;
        refreshFood();
    }

    // ------------------------------------------------------------------ 职务

    private int roleOf(String officerId) {
        for (int i = 0; i < ROLES; i++) {
            if (officerId.equals(roleSlots[i])) {
                return i;
            }
        }
        return -1;
    }

    private void assign(String officerId, int slot) {
        if (mode == Mode.SPLIT && slot == 0 && army != null && officerId.equals(army.generalId())) {
            return;
        }
        if (mode == Mode.REFORM && slot == 0) {
            return;
        }
        int from = roleOf(officerId);
        String occupant = roleSlots[slot];
        if (from >= 0) {
            roleSlots[from] = occupant; // 原槽位上的人与目标槽的人互换；目标为空则原槽腾空
        }
        roleSlots[slot] = officerId; // 若原先不在任何槽，被挤下的人回到名单
        clampToCap();
    }

    private void unassign(int slot) {
        roleSlots[slot] = null;
        clampToCap();
    }

    private void autoPlace(Officer o) {
        int cur = roleOf(o.id());
        if (cur >= 0) {
            unassign(cur);
            return;
        }
        for (int i = 0; i < ROLES; i++) {
            if (roleSlots[i] == null) {
                assign(o.id(), i);
                return;
            }
        }
    }

    // ------------------------------------------------------------------ 出征指令

    /** 生成出征指令；target 由玩家随后在地图上选定，任务由调用方用 withMission 补上。 */
    public Armies.Sortie build(Hex target) {
        return buildSortie(target);
    }

    public Armies.Sortie buildSortie(Hex target) {
        List<String> lieutenants = new ArrayList<>();
        for (int i = 2; i <= 4; i++) {
            if (roleSlots[i] != null) {
                lieutenants.add(roleSlots[i]);
            }
        }
        List<String> retinue = new ArrayList<>();
        for (int i = 5; i <= 6; i++) {
            if (roleSlots[i] != null) {
                retinue.add(roleSlots[i]);
            }
        }
        List<SlotPlan> plans = new ArrayList<>();
        for (int i = 0; i < SLOTS.length; i++) {
            if (slotMen[i] > 0) {
                plans.add(new SlotPlan(SLOTS[i], slotTroop[i], slotMen[i], slotCaptain[i]));
            }
        }
        return new Armies.Sortie(city.id(), roleSlots[0], roleSlots[1], lieutenants, retinue, formation,
            plans, food, target, null);
    }

    /** 当前配置不能出征的原因；可以则为空。 */
    public Optional<String> problem() {
        if (general() == null) {
            return Optional.of("请先把一名武将拖到「主将」槽");
        }
        if (mode == Mode.SORTIE) {
            Hex probe = HexMath.neighbors(city.hex()).get(0);
            return Armies.blocker(campaign, buildSortie(probe));
        }
        if (mode == Mode.SPLIT) {
            return Armies.splitBlocker(campaign, army, buildSplit());
        }
        Optional<String> reform = Armies.reformBlocker(campaign, army);
        if (reform.isPresent()) {
            return reform;
        }
        EnumMap<TroopType, Integer> now = new EnumMap<>(TroopType.class);
        for (int i = 0; i < SLOTS.length; i++) {
            if (slotMen[i] > 0) {
                now.merge(slotTroop[i], slotMen[i], Integer::sum);
            }
        }
        for (TroopType t : TroopType.values()) {
            int left = lockedStock.get(t) == null ? 0 : lockedStock.get(t);
            int right = now.get(t) == null ? 0 : now.get(t);
            if (left != right) {
                return Optional.of("布阵不能改各兵种人数");
            }
        }
        if (total() != army.men()) {
            return Optional.of("布阵不能增减兵力");
        }
        return Optional.empty();
    }

    public Armies.SplitOrder buildSplit() {
        List<String> lieutenants = new ArrayList<>();
        for (int i = 2; i <= 4; i++) {
            if (roleSlots[i] != null) {
                lieutenants.add(roleSlots[i]);
            }
        }
        List<String> retinue = new ArrayList<>();
        for (int i = 5; i <= 6; i++) {
            if (roleSlots[i] != null) {
                retinue.add(roleSlots[i]);
            }
        }
        return new Armies.SplitOrder(roleSlots[0], roleSlots[1], lieutenants, retinue, formation, slotPlans(),
            food, defaultEngines());
    }

    public List<SlotPlan> slotPlans() {
        List<SlotPlan> plans = new ArrayList<>();
        for (int i = 0; i < SLOTS.length; i++) {
            if (slotMen[i] > 0) {
                plans.add(new SlotPlan(SLOTS[i], slotTroop[i], slotMen[i], slotCaptain[i]));
            }
        }
        return plans;
    }

    private Engines defaultEngines() {
        if (army == null || army.men() <= 0) {
            return Engines.NONE;
        }
        Engines gear = army.engines();
        int men = total();
        return new Engines(gear.ram() * men / army.men(), gear.tower() * men / army.men(),
            gear.catapult() * men / army.men());
    }

    // ------------------------------------------------------------------ 绘制

    public void draw(ShapeRenderer shapes, SpriteBatch batch, UiFonts fonts, float sw, float sh, float mx, float my) {
        if (!open) {
            return;
        }
        x0 = (sw - W) / 2f;
        y0 = (sh - H) / 2f;
        roleRects.clear();
        cardRects.clear();
        hoverOfficer = null;
        canvas.begin(mx, my);
        canvas.rect(0, 0, sw, sh, new Color(0f, 0f, 0f, 0.45f));
        canvas.hit(0, 0, sw, sh, () -> { });
        canvas.panel(x0, y0, W, H);
        BitmapFont title = fonts.title();
        BitmapFont body = fonts.body();
        float top = y0 + H;
        String heading = switch (mode) {
            case SORTIE -> "出征 · " + city.name();
            case SPLIT -> "分兵 · " + campaign.bannerText(army) + "字旗";
            case REFORM -> "布阵 · " + campaign.bannerText(army) + "字旗";
        };
        canvas.text(title, heading, x0 + 22f, top - 30f, Canvas.ACCENT);
        String purse = mode == Mode.SORTIE
            ? "金 " + num(city.gold()) + "   粮 " + num(city.food())
            : "本军 " + num(army.men()) + " 人   粮 " + num(army.food())
                + (mode == Mode.REFORM ? "   布阵耗金 " + Armies.REFORM_GOLD : "");
        canvas.textRight(body, purse, x0 + W - 22f, top - 28f, Canvas.DIM);
        canvas.rect(x0 + 16f, top - 46f, W - 32f, 1.5f, Canvas.EDGE);

        float contentTop = top - 56f;
        drawOfficerList(fonts, contentTop);
        drawRoleSlots(fonts, contentTop);
        drawFormationDiagram(fonts, contentTop);
        float below = contentTop - 22f - CARD_H - 2f * (CARD_H + 8f) - 10f;
        drawStock(fonts, below);
        drawFormationButtons(fonts, below - 62f);
        drawFood(fonts, below - 148f);
        drawBottom(fonts);
        // 拖拽中的武将头像跟着鼠标
        if (dragOfficer != null) {
            Officer o = campaign.officer(dragOfficer);
            canvas.rect(dragX - 24f, dragY - 24f, 48f, 48f, new Color(0f, 0f, 0f, 0.5f));
            canvas.portrait(o.person(), campaign.faction(o.factionId()).colorRgb(), dragX - 20f, dragY - 20f, 40f);
            canvas.text(body, o.name(), dragX + 26f, dragY + 6f, Canvas.ACCENT);
        }
        if (dragSlotCard >= 0) {
            canvas.rect(dragX - 40f, dragY - 14f, 80f, 28f, new Color(0.30f, 0.26f, 0.10f, 0.9f));
            canvas.text(body, SLOTS[dragSlotCard].label(), dragX - 28f, dragY + 6f, Canvas.TEXT);
        }
        canvas.flush(shapes, batch);
        if (hoverOfficer != null && dragOfficer == null && dragSlotCard < 0) {
            officerCard.draw(shapes, batch, fonts, campaign, hoverOfficer, mx, my, sw, sh);
        }
    }

    private void drawOfficerList(UiFonts fonts, float top) {
        BitmapFont body = fonts.body();
        float x = x0 + 22f;
        canvas.text(body, mode == Mode.SORTIE ? "◆ 在城武将（拖入职务槽或点选）" : "◆ 军中武将（拖入职务槽或点选）",
            x, top - 4f, Canvas.ACCENT);
        List<Officer> list = officers();
        float y = top - 26f;
        int shown = 0;
        for (Officer o : list) {
            if (shown++ >= 9) {
                break;
            }
            float ry = y - ROW;
            int role = roleOf(o.id());
            boolean sel = role >= 0;
            if (canvas.hover(x - 4f, ry, 330f, ROW - 4f)) {
                hoverOfficer = o;
            }
            canvas.rect(x - 4f, ry, 330f, ROW - 4f, sel ? new Color(0.20f, 0.17f, 0.08f, 1f) : new Color(0.11f, 0.12f, 0.10f, 1f));
            int rgb = campaign.faction(o.factionId()).colorRgb();
            canvas.portrait(o.person(), rgb, x, ry + 3f, 38f);
            canvas.text(body, o.name(), x + 48f, ry + 38f, Canvas.TEXT);
            if (mode == Mode.SORTIE && city != null && o.id().equals(city.governorId())) {
                canvas.text(body, "太守", x + 118f, ry + 38f, Canvas.ACCENT);
            } else if (mode != Mode.SORTIE && army != null && o.id().equals(army.generalId())) {
                canvas.text(body, "原军主将", x + 118f, ry + 38f, Canvas.ACCENT);
            }
            String stats = "统" + o.stats().lead() + " 武" + o.stats().war() + " 智" + o.stats().intel()
                + " 政" + o.stats().pol() + " 魅" + o.stats().cha();
            canvas.text(body, stats, x + 48f, ry + 17f, Canvas.DIM);
            if (sel) {
                canvas.textRight(body, ROLE_NAMES[role], x + 318f, ry + 38f, Canvas.ACCENT);
            }
            canvas.dragArea(x - 4f, ry, 330f, ROW - 4f, (px, py) -> {
                float sx = px;
                float sy = py;
                return new Canvas.Drag() {
                    @Override
                    public void move(float mx, float my) {
                        if (Math.abs(mx - sx) + Math.abs(my - sy) > 6f) {
                            dragOfficer = o.id();
                        }
                        dragX = mx;
                        dragY = my;
                    }

                    @Override
                    public void end(float mx, float my) {
                        if (dragOfficer == null) {
                            autoPlace(o);
                            return;
                        }
                        int target = roleSlotAt(mx, my);
                        if (target >= 0) {
                            assign(o.id(), target);
                        }
                        dragOfficer = null;
                    }
                };
            });
            y -= ROW;
        }
        if (list.size() > 9) {
            canvas.text(body, "（另有 " + (list.size() - 9) + " 人未列出）", x, y - 12f, Canvas.DIM);
        }
        if (list.isEmpty()) {
            canvas.text(body, mode == Mode.SORTIE ? "城中没有可用的武将" : "军中没有可用的武将", x, y - 20f, Canvas.BAD);
        }
    }

    private int roleSlotAt(float px, float py) {
        for (float[] r : roleRects) {
            if (px >= r[0] && px <= r[0] + r[2] && py >= r[1] && py <= r[1] + r[3]) {
                return (int) r[4];
            }
        }
        return -1;
    }

    private int cardAt(float px, float py) {
        for (float[] r : cardRects) {
            if (px >= r[0] && px <= r[0] + r[2] && py >= r[1] && py <= r[1] + r[3]) {
                return (int) r[4];
            }
        }
        return -1;
    }

    private void drawRoleSlots(UiFonts fonts, float top) {
        BitmapFont body = fonts.body();
        float x = x0 + 370f;
        float w = 230f;
        canvas.text(body, "◆ 职务槽", x, top - 4f, Canvas.ACCENT);
        float y = top - 26f;
        for (int i = 0; i < ROLES; i++) {
            float ry = y - ROW;
            String id = roleSlots[i];
            boolean over = dragOfficer != null && canvas.hover(x, ry, w, ROW - 4f);
            canvas.rect(x - 2f, ry - 2f, w + 4f, ROW, over ? Canvas.ACCENT : Canvas.EDGE);
            canvas.rect(x, ry, w, ROW - 4f, id == null ? new Color(0.09f, 0.10f, 0.09f, 1f) : new Color(0.17f, 0.15f, 0.08f, 1f));
            canvas.text(body, ROLE_NAMES[i], x + 8f, ry + 24f, i == 0 ? Canvas.ACCENT : Canvas.DIM);
            if (id != null) {
                Officer o = campaign.officer(id);
                if (canvas.hover(x, ry, w - 36f, ROW - 4f)) {
                    hoverOfficer = o;
                }
                canvas.portrait(o.person(), campaign.faction(o.factionId()).colorRgb(), x + 58f, ry + 3f, 38f);
                canvas.text(body, o.name(), x + 104f, ry + 34f, Canvas.TEXT);
                canvas.text(body, i == 0 ? "统" + o.stats().lead() + " 武" + o.stats().war()
                    : i == 1 ? "智" + o.stats().intel() : "统" + o.stats().lead(), x + 104f, ry + 14f, Canvas.DIM);
                int slot = i;
                canvas.button(fonts, "×", x + w - 30f, ry + 8f, 24f, 24f, true, () -> unassign(slot));
            } else {
                canvas.text(body, "拖入武将", x + 100f, ry + 24f, Canvas.DIM);
            }
            roleRects.add(new float[] {x, ry, w, ROW - 4f, i});
            y -= ROW;
        }
        canvas.text(body, "主将决定带兵上限；军师参与谋略；", x, y - 10f, Canvas.DIM);
        canvas.text(body, "裨将、随行可承担出征中的工事。", x, y - 30f, Canvas.DIM);
    }

    private void drawFormationDiagram(UiFonts fonts, float top) {
        BitmapFont body = fonts.body();
        float x = x0 + 630f;
        canvas.text(body, "◆ 阵位图  点兵种图标换兵种，拖滑条调人数，拖卡片可互换", x, top - 4f, Canvas.ACCENT);
        // 前锋在上、左右翼在两侧、中军居中、后军在下
        float[][] pos = new float[SLOTS.length][];
        for (int i = 0; i < SLOTS.length; i++) {
            float cx = 0;
            float row = 0;
            switch (SLOTS[i]) {
                case VANGUARD -> { cx = 1; row = 0; }
                case LEFT -> { cx = 0; row = 1; }
                case CENTER -> { cx = 1; row = 1; }
                case RIGHT -> { cx = 2; row = 1; }
                case REAR -> { cx = 1; row = 2; }
            }
            pos[i] = new float[] {x + cx * (CARD_W + 6f), top - 22f - CARD_H - row * (CARD_H + 8f)};
        }
        for (int i = 0; i < SLOTS.length; i++) {
            drawCard(fonts, i, pos[i][0], pos[i][1]);
        }
    }

    private void drawCard(UiFonts fonts, int i, float cx, float cy) {
        BitmapFont body = fonts.body();
        boolean over = dragSlotCard >= 0 && dragSlotCard != i && canvas.hover(cx, cy, CARD_W, CARD_H);
        canvas.rect(cx - 2f, cy - 2f, CARD_W + 4f, CARD_H + 4f, over ? Canvas.ACCENT : Canvas.EDGE);
        canvas.rect(cx, cy, CARD_W, CARD_H, slotMen[i] > 0 ? new Color(0.17f, 0.15f, 0.08f, 1f) : new Color(0.09f, 0.10f, 0.09f, 1f));
        cardRects.add(new float[] {cx, cy, CARD_W, CARD_H, i});
        final int idx = i;
        canvas.dragArea(cx, cy, CARD_W, CARD_H, (px, py) -> {
            float sx = px;
            float sy = py;
            return new Canvas.Drag() {
                @Override
                public void move(float mx, float my) {
                    if (Math.abs(mx - sx) + Math.abs(my - sy) > 8f) {
                        dragSlotCard = idx;
                    }
                    dragX = mx;
                    dragY = my;
                }

                @Override
                public void end(float mx, float my) {
                    if (dragSlotCard >= 0) {
                        int target = cardAt(mx, my);
                        if (target >= 0 && target != idx) {
                            swapSlots(idx, target);
                        }
                    }
                    dragSlotCard = -1;
                }
            };
        });
        canvas.text(body, SLOTS[i].label(), cx + 8f, cy + CARD_H - 8f, Canvas.DIM);
        // 兵种图标按钮：点一下换兵种
        canvas.button(fonts, slotTroop[i].label(), cx + CARD_W - 66f, cy + CARD_H - 30f, 60f, 24f, true, () -> cycleTroop(idx));
        String capName = slotCaptain[i] == null ? "带队：无" : "带队：" + campaign.officer(slotCaptain[i]).name();
        canvas.button(fonts, capName, cx + 6f, cy + 32f, CARD_W - 12f, 20f, slotMen[i] > 0, () -> cycleCaptain(idx));
        canvas.text(body, num(slotMen[i]), cx + 8f, cy + CARD_H - 34f, slotMen[i] > 0 ? Canvas.ACCENT : Canvas.DIM);
        int max = slotMax(i);
        int range = Math.max(100, Math.min(Math.max(stockReady(slotTroop[i]), 100), Math.max(cap(), 100)));
        canvas.slider(cx + 8f, cy + 8f, CARD_W - 16f, 16f, slotMen[i], 0, range, Math.min(max, range), 100,
            cap() > 0, v -> {
                slotMen[idx] = v;
                refreshFood();
            });
    }

    private void drawStock(UiFonts fonts, float top) {
        BitmapFont body = fonts.body();
        float x = x0 + 630f;
        canvas.text(body, mode == Mode.SORTIE ? "◆ 兵种库存（已编 / 城中可战）" : "◆ 兵种库存（已编 / 本军可战）",
            x, top - 4f, Canvas.ACCENT);
        for (int k = 0; k < TYPES.length; k++) {
            TroopType t = TYPES[k];
            float bx = x + k * 84f;
            int used = allocated(t, -1);
            int stock = stockReady(t);
            canvas.text(body, t.label(), bx, top - 22f, Canvas.TEXT);
            canvas.text(body, kilo(used) + "/" + kilo(stock), bx, top - 40f, used > stock ? Canvas.BAD : Canvas.DIM);
            float frac = stock == 0 ? 0f : Math.min(1f, used / (float) stock);
            canvas.rect(bx, top - 58f, 76f, 6f, new Color(0.14f, 0.14f, 0.12f, 1f));
            canvas.rect(bx, top - 58f, 76f * frac, 6f, Canvas.ACCENT);
        }
    }

    private void drawFormationButtons(UiFonts fonts, float top) {
        BitmapFont body = fonts.body();
        float x = x0 + 630f;
        canvas.text(body, "◆ 阵型模板（一键按兵种配比重排阵位）", x, top - 4f, Canvas.ACCENT);
        Formation[] fs = Formation.values();
        for (int i = 0; i < fs.length; i++) {
            Formation f = fs[i];
            float bx = x + i * 84f;
            boolean sel = f == formation;
            canvas.rect(bx - 2f, top - 56f, 82f, 34f, sel ? Canvas.ACCENT : Canvas.EDGE);
            canvas.button(fonts, f.label(), bx, top - 54f, 78f, 30f, true, () -> applyTemplate(f));
        }
        canvas.button(fonts, "自动配兵", x + 340f, top - 54f, 88f, 30f, true, this::autoTroops);
        canvas.text(body, formationNote(formation), x, top - 74f, Canvas.DIM);
    }

    private void drawFood(UiFonts fonts, float top) {
        BitmapFont body = fonts.body();
        float x = x0 + 630f;
        canvas.text(body, "◆ 军粮", x, top - 4f, Canvas.ACCENT);
        if (mode == Mode.REFORM) {
            canvas.text(body, "◆ 布阵只重排本军，不改兵力与粮草。费用 " + Armies.REFORM_GOLD + " 金，疲劳 +2。",
                x, top - 4f, Canvas.DIM);
            return;
        }
        canvas.textRight(body, num(food) + " / " + num(foodCap()), x + 428f, top - 4f, Canvas.TEXT);
        canvas.slider(x, top - 40f, 320f, 18f, food, 0, Math.max(100, foodCap()), Math.max(100, foodCap()), 100, true, v -> {
            foodAuto = false;
            food = v;
        });
        canvas.button(fonts, foodAuto ? "自动：开" : "自动：关", x + 338f, top - 44f, 90f, 28f, true, () -> {
            foodAuto = true;
            refreshFood();
        });
    }

    private void drawBottom(UiFonts fonts) {
        BitmapFont body = fonts.body();
        float by = y0 + 18f;
        Optional<String> problem = problem();
        int cap = cap();
        canvas.text(body, "带兵 " + num(total()) + " / 上限 " + (cap == 0 ? "—" : num(cap)), x0 + 22f, by + 64f,
            total() > cap && cap > 0 ? Canvas.BAD : Canvas.TEXT);
        canvas.text(body, "日耗粮 " + num(dailyNeed()) + "，所带军粮可支撑 "
            + (dailyNeed() == 0 ? 0 : food / dailyNeed()) + " 日", x0 + 22f, by + 40f, Canvas.DIM);
        if (problem.isPresent()) {
            canvas.text(body, problem.get(), x0 + 22f, by + 16f, Canvas.BAD);
        } else if (mode == Mode.SPLIT) {
            Hex spawn = Armies.splitHex(campaign, army);
            canvas.text(body, spawn == null ? "编成完毕" : "先头落在格 (" + spawn.q() + "," + spawn.r() + ")",
                x0 + 22f, by + 16f, Canvas.GOOD);
        } else if (mode == Mode.REFORM) {
            canvas.text(body, "编成完毕：确认后扣金并重排阵位", x0 + 22f, by + 16f, Canvas.GOOD);
        } else {
            canvas.text(body, "编成完毕：点右侧按钮，再在地图上选目标与任务", x0 + 22f, by + 16f, Canvas.GOOD);
        }
        canvas.button(fonts, duelEnabled ? "遇敌单挑：开" : "遇敌单挑：关", x0 + 360f, by, 150f, 44f, mode != Mode.REFORM,
            () -> duelEnabled = !duelEnabled);
        canvas.button(fonts, "全部清零", x0 + W - 600f, by, 100f, 44f, mode != Mode.REFORM, () -> {
            java.util.Arrays.fill(slotMen, 0);
            refreshFood();
        });
        String confirm = mode == Mode.SPLIT ? "确认分兵" : mode == Mode.REFORM ? "确认布阵" : "选择目标并出征";
        canvas.button(fonts, confirm, x0 + W - 480f, by, 200f, 44f, problem.isEmpty(), () -> {
            if (mode == Mode.SPLIT) {
                Army van = Armies.split(campaign, army, buildSplit());
                open = false;
                onSplit.accept(van);
            } else if (mode == Mode.REFORM) {
                Armies.reform(campaign, army, formation, slotPlans());
                open = false;
                onReform.run();
            } else {
                open = false;
                onConfirm.accept(this);
            }
        });
        canvas.button(fonts, "取消", x0 + W - 260f, by, 118f, 44f, true, this::close);
    }

    private static String formationNote(Formation f) {
        return switch (f) {
            case BALANCED -> "均衡：无攻防修正。步前锋、枪左翼、骑右翼、弓后军、攻城中军";
            case WEDGE -> "锋矢：攻 +12%，防 −10%。骑兵居前锋，步兵居中军";
            case GUARD -> "固守：防 +15%，攻 −10%，每日移动点 −1。枪兵居前锋";
            case CRANE -> "鹤翼：弓兵居前，两翼枪骑展开，步兵居中";
        };
    }

    private static String kilo(int v) {
        return v >= 1000 ? String.format("%.1fk", v / 1000.0) : String.valueOf(v);
    }

    private static String num(int v) {
        return String.format("%,d", v);
    }
}
