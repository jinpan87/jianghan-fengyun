package com.jianghan.fengyun.sim.battle;

import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.ArmyStatus;
import com.jianghan.fengyun.sim.army.CombatStats;
import com.jianghan.fengyun.sim.army.FormationSlot;
import com.jianghan.fengyun.sim.army.Marching;
import com.jianghan.fengyun.sim.army.Mission;
import com.jianghan.fengyun.sim.army.SupplyLine;
import com.jianghan.fengyun.sim.army.WorkSite;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.OfficerRole;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 一旬战事的推进器（设计书 5–7，规则来自原型 turn.ts）。
 *
 * <p>它是惰性的事件流：{@link #next()} 每次只推进到下一个值得演出的事件，并把这一步对模拟状态的改动
 * 立即做完。表现层每播完一个动画再取下一条，两边就能保持同步，战局也始终可以存档。
 * 一旬 10 天，每天依次：供粮 → 各军行军 → 相邻野战 → 攻城 → 日终（疲劳、撤退与溃散判定）；第 10 天后旬末结算。
 */
public final class WarRunner {

    private final Campaign campaign;
    private final ArrayDeque<WarEvent> out = new ArrayDeque<>();
    private final ArrayDeque<Runnable> tasks = new ArrayDeque<>();
    private final Set<String> movedToday = new HashSet<>();
    private final Set<String> foughtToday = new HashSet<>();
    private boolean over;

    public WarRunner(Campaign campaign) {
        this.campaign = campaign;
        campaign.snapshotDecadeMen();
    }

    public boolean hasNext() {
        while (out.isEmpty()) {
            if (over) {
                return false;
            }
            if (!tasks.isEmpty()) {
                tasks.poll().run();
            } else if (campaign.dayInDecade() >= 10) {
                String summary = DecadeSettlement.settle(campaign);
                out.add(new WarEvent.DecadeEnd(summary));
                over = true;
            } else {
                startDay();
            }
        }
        return true;
    }

    public WarEvent next() {
        if (!hasNext()) {
            throw new IllegalStateException("战事已结束");
        }
        return out.poll();
    }

    /** 旬是否已经全部打完。 */
    public boolean finished() {
        return over && out.isEmpty();
    }

    // ------------------------------------------------------------------ 每日流程

    private void startDay() {
        int day = campaign.dayInDecade() + 1;
        campaign.setDayInDecade(day);
        movedToday.clear();
        foughtToday.clear();
        campaign.clearDailyCombat();
        for (Army a : campaign.armies()) {
            a.clearMarch();
        }
        out.add(new WarEvent.DayStart(day, campaign.raining()));
        List<Runnable> plan = new ArrayList<>();
        plan.add(this::supply);
        for (Army a : campaign.armies()) {
            String id = a.id();
            plan.add(() -> mission(id));
            plan.add(() -> march(id));
        }
        plan.add(this::planFights);
        plan.add(this::planSieges);
        plan.add(this::works);
        plan.add(this::dayEnd);
        pushAll(plan);
    }

    private void pushAll(List<Runnable> list) {
        for (int i = list.size() - 1; i >= 0; i--) {
            tasks.addFirst(list.get(i));
        }
    }

    private void supply() {
        for (Army a : campaign.armies()) {
            int need = CombatStats.dailyFoodNeed(a.men(), a.wounded(), true);
            int paid = Math.min(a.food(), need);
            a.setFood(a.food() - paid);
            double hunger = need <= 0 ? 0 : 1 - paid / (double) need;
            boolean cut = !SupplyLine.open(campaign, a);
            if (hunger > 0) {
                a.setHungryDays(a.hungryDays() + 1);
                if (cut) {
                    a.setMorale(a.morale() - 20);
                    if (a.hungryDays() == 1) {
                        out.add(new WarEvent.Note(armyName(a) + "粮道已断，军粮已尽。"));
                    }
                } else {
                    a.setMorale(a.morale() - (int) Math.ceil(12 * hunger));
                    if (a.hungryDays() == 1) {
                        out.add(new WarEvent.Note(armyName(a) + "军粮告急。"));
                    }
                    if (a.hungryDays() >= 2) {
                        startRetreat(a, "缺粮");
                    }
                }
            } else {
                a.setHungryDays(0);
            }
        }
    }

    // ------------------------------------------------------------------ 任务

    private void mission(String armyId) {
        Army a = campaign.army(armyId);
        Mission m = a.mission();
        if (!a.active() || m == null || a.status() == ArmyStatus.RETREATING) {
            return;
        }
        switch (m.kind()) {
            case MOVE_TO -> {
                if (a.hex().equals(m.target())) {
                    finish(a, "到达指定位置，原地待命");
                } else {
                    ensureRoute(a, m.target());
                }
            }
            case BUILD_CAMP, BUILD_FERRY, BUILD_HOLD -> {
                if (!a.hex().equals(m.target())) {
                    ensureRoute(a, m.target());
                }
            }
            case ATTACK_CITY -> {
                City c = campaign.cityAt(m.target()).orElse(null);
                if (c == null || c.factionId().equals(a.factionId())) {
                    finish(a, "目标城池已归我军，任务完成");
                } else if (HexMath.distance(a.hex(), c.hex()) > 1) {
                    ensureRoute(a, c.hex());
                } else if (m.cityStance() == Mission.CityStance.SURRENDER) {
                    try {
                        String text = Surrender.city(campaign, a, c);
                        out.add(new WarEvent.Note(text));
                    } catch (IllegalStateException e) {
                        out.add(new WarEvent.Note(e.getMessage()));
                    }
                    finish(a, "劝降结束");
                }
            }
            case ATTACK_ARMY -> attackArmyMission(a, m);
            case FOLLOW -> followMission(a, m);
        }
    }

    /** 先头仍与敌军相邻时大军扎营；先头脱离接战后向先头靠拢（设计书 22.4）。 */
    private void followMission(Army a, Mission m) {
        Army van = campaign.armies().stream().filter(x -> x.id().equals(m.targetArmy())).findFirst().orElse(null);
        if (van == null || van.status() == ArmyStatus.RETREATING
            || van.men() < Math.max(1, (int) Math.ceil(van.initialMen() * 0.15))) {
            finish(a, "先头已退，跟进结束");
            return;
        }
        a.setMission(m.withTarget(van.hex()));
        if (enemyArmyAdjacent(van)) {
            a.setPath(List.of(a.hex()));
            a.setMoveLeft(0);
            a.setStatus(ArmyStatus.CAMP);
            return;
        }
        if (HexMath.distance(a.hex(), van.hex()) <= 1) {
            finish(a, "已跟上先头");
            return;
        }
        ensureRoute(a, van.hex());
    }

    private void attackArmyMission(Army a, Mission m) {
        Army t = campaign.armies().stream().filter(x -> x.id().equals(m.targetArmy())).findFirst().orElse(null);
        if (t == null) {
            finish(a, "目标部队已不在野外，任务结束");
            return;
        }
        Hex goal = t.hex();
        a.setMission(m.withTarget(goal));
        switch (m.armyStance()) {
            case ANNIHILATE -> chase(a, goal);
            case EXPEL -> {
                boolean ours = campaign.territory().factionAt(goal).map(f -> f.equals(a.factionId())).orElse(false);
                if (!ours) {
                    finish(a, "敌军已被逐出我军领地，停止追击");
                } else {
                    chase(a, goal);
                }
            }
            case DEFEND -> {
                // 据守：不追击；敌军进入相邻格时由日常野战迎击
            }
        }
    }

    private void chase(Army a, Hex goal) {
        if (HexMath.distance(a.hex(), goal) > 1) {
            ensureRoute(a, goal);
        }
    }

    private void ensureRoute(Army a, Hex goal) {
        if (a.hasRoute() && goal.equals(a.destination()) && a.status() != ArmyStatus.CAMP) {
            return;
        }
        Armies.route(campaign, a, goal);
    }

    private void finish(Army a, String text) {
        a.setMission(null);
        a.setPath(List.of(a.hex()));
        a.setMoveLeft(0);
        if (a.status() == ArmyStatus.FIELD) {
            a.setStatus(ArmyStatus.CAMP);
        }
        out.add(new WarEvent.Note(armyName(a) + text + "。"));
    }

    /** 当日施工：营垒 1 日、渡口 4 日；当日接战则停工，已投入不退。 */
    private void works() {
        campaign.sites().removeIf(s -> campaign.armyAt(s.hex())
            .map(x -> !x.factionId().equals(s.factionId())).orElse(false));
        for (Army a : campaign.armies()) {
            Mission m = a.mission();
            if (m == null || a.status() == ArmyStatus.RETREATING
                || !isBuild(m.kind())
                || !a.hex().equals(m.target())) {
                continue;
            }
            WorkSite.Kind kind = kindOf(a, m.kind());
            if (alreadyBuilt(a, kind)) {
                finish(a, kind.label() + "早已建成，任务结束");
                continue;
            }
            if (m.kind() == Mission.MissionKind.BUILD_HOLD) {
                var why = Armies.missionBlocker(campaign, a, m);
                if (why.isPresent()) {
                    finish(a, why.get());
                    continue;
                }
            }
            if (foughtToday.contains(a.id()) || enemyArmyAdjacent(a)) {
                continue;
            }
            if (kind == WorkSite.Kind.FERRY
                && (!campaign.isRiverbank(a.hex()) || !campaign.hasCamp(a.factionId(), a.hex()))) {
                finish(a, "此处无军营或不在河岸，无法修渡口");
                continue;
            }
            WorkSite site = campaign.siteAt(a.hex(), kind).filter(s -> s.factionId().equals(a.factionId()))
                .orElse(null);
            if (site == null) {
                site = new WorkSite(kind, a.hex(), a.factionId());
                campaign.sites().add(site);
            }
            if (!site.paid()) {
                City pay = campaign.city(a.payCityId());
                if (!pay.factionId().equals(a.factionId()) || pay.gold() < kind.gold() || a.food() < kind.food()) {
                    campaign.sites().remove(site);
                    finish(a, "金粮不足，无法修建" + kind.label());
                    continue;
                }
                pay.setGold(pay.gold() - kind.gold());
                a.setFood(a.food() - kind.food());
                site.markPaid();
            }
            site.addDay();
            movedToday.add(a.id());
            out.add(new WarEvent.Work(a.id(), kind, a.hex(), site.daysDone(), kind.days()));
            if (site.done()) {
                String built = kind.label();
                if (kind == WorkSite.Kind.FORTRESS) {
                    com.jianghan.fengyun.sim.world.Landmark hold = campaign.map().landmarkAt(a.hex());
                    if (hold != null && !hold.built()) {
                        hold.advance(a.factionId());
                        campaign.map().set(a.hex(), com.jianghan.fengyun.sim.world.Terrain.FORT);
                        built = hold.name();
                    }
                }
                out.add(new WarEvent.WorkDone(a.id(), kind, a.hex()));
                campaign.log(armyName(a) + "建成" + built + "。");
                finish(a, "建成" + built);
            }
        }
    }
    // ------------------------------------------------------------------ 行军

    private void march(String armyId) {
        Army a = campaign.army(armyId);
        if (!a.active() || a.status() == ArmyStatus.CAMP) {
            return;
        }
        boolean retreating = a.status() == ArmyStatus.RETREATING;
        if (!retreating && enemyArmyAdjacent(a)) {
            a.setMoveLeft(0);
            return;
        }
        List<TroopType> troops = new ArrayList<>();
        for (FormationSlot s : a.slots()) {
            if (s.men() > 0) {
                troops.add(s.troop());
            }
        }
        int points = Marching.movePointsFor(troops) + a.formation().move() - (a.fatigue() >= 70 ? 1 : 0);
        a.setMoveLeft(Math.min(a.moveLeft(), Marching.MOVE_CARRY_CAP) + Math.max(1, points));

        while (a.active() && a.hasRoute()) {
            Hex next = a.path().get(a.pathIndex() + 1);
            Army blocker = campaign.armyAt(next).orElse(null);
            if (blocker != null) {
                if (campaign.hostile(a.factionId(), blocker.factionId()) && !retreating) {
                    a.setMoveLeft(0);
                    fight(a, blocker);
                }
                break;
            }
            City city = campaign.cityAt(next).orElse(null);
            int cost = Marching.enterCost(campaign.map(), a.hex(), next, troops, campaign.raining(),
                campaign.hasFerry(a.hex()), a.embarked() || Marching.openWater(campaign.map(), a.hex()),
                campaign.hasFerry(next));
            if (city != null && !city.factionId().equals(a.factionId())) {
                // 敌城不进，停在城下围攻
                a.setMoveLeft(0);
                a.setStatus(ArmyStatus.CAMP);
                break;
            }
            if (cost == Marching.BLOCKED || cost > a.moveLeft()) {
                break;
            }
            a.setMoveLeft(a.moveLeft() - cost);
            Hex from = a.hex();
            a.setHex(next);
            a.noteMarch(from);
            a.setEmbarked(Marching.openWater(campaign.map(), next));
            a.advancePath();
            movedToday.add(a.id());
            out.add(new WarEvent.Move(a.id(), from, next));
            if (city != null) {
                int dismissed = Armies.enterCity(campaign, a, city);
                out.add(new WarEvent.Enter(a.id(), city.id()));
                campaign.log(city.name() + "：部队入城整编" + (dismissed > 0 ? "，" + dismissed + " 人遣散归农" : "") + "。");
                return;
            }
            if (!retreating && (enemyArmyAdjacent(a) || besiegeTarget(a) != null)) {
                a.setMoveLeft(0);
                break;
            }
        }
        if (a.active() && !a.hasRoute() && a.status() == ArmyStatus.FIELD) {
            a.setStatus(ArmyStatus.CAMP);
            a.setMoveLeft(0);
        }
    }

    private boolean enemyArmyAdjacent(Army a) {
        for (Army o : campaign.armies()) {
            if (campaign.hostile(a.factionId(), o.factionId()) && HexMath.distance(o.hex(), a.hex()) == 1) {
                return true;
            }
        }
        return false;
    }

    /** 该军任务指定的敌城，已扎营在城下或目的地就是这座城时视为在围。 */
    private City besiegeTarget(Army a) {
        Mission m = a.mission();
        if (m == null || m.kind() != Mission.MissionKind.ATTACK_CITY) {
            return null;
        }
        for (City c : campaign.cities()) {
            if (c.factionId().equals(a.factionId()) || HexMath.distance(c.hex(), a.hex()) != 1
                || !c.hex().equals(m.target())) {
                continue;
            }
            if (a.status() == ArmyStatus.CAMP || c.hex().equals(a.destination())) {
                return c;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ 野战

    private void planFights() {
        List<Army> all = campaign.armies();
        List<Runnable> plan = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            for (int j = i + 1; j < all.size(); j++) {
                Army a = all.get(i);
                Army b = all.get(j);
                if (!campaign.hostile(a.factionId(), b.factionId())) {
                    continue;
                }
                int dist = HexMath.distance(a.hex(), b.hex());
                if (dist != 1 && dist != 2) {
                    continue;
                }
                String ia = a.id();
                String ib = b.id();
                boolean melee = dist == 1;
                plan.add(() -> {
                    Army x = campaign.army(ia);
                    Army y = campaign.army(ib);
                    if (!x.active() || !y.active()) {
                        return;
                    }
                    int now = HexMath.distance(x.hex(), y.hex());
                    if (melee && now == 1) {
                        fight(x, y);
                    } else if (!melee && now == 2) {
                        volley(x, y);
                    }
                });
            }
        }
        pushAll(plan);
    }

    private void fight(Army a, Army b) {
        if (!campaign.hostile(a.factionId(), b.factionId())) {
            return;
        }
        int aBefore = a.men();
        int bBefore = b.men();
        Duel.Result duel = Duel.resolve(campaign, a, b);
        if (duel != null) {
            out.add(new WarEvent.Duel(duel.armyA(), duel.armyB(), duel.officerA(), duel.officerB(),
                duel.winnerId(), duel.loserId(), duel.captured(), duel.text(), duel.tauntA(), duel.tauntB()));
        }
        if (!a.active() || !b.active()) {
            return;
        }
        Strike ab = a.status() == ArmyStatus.RETREATING ? Strike.NONE : Combat.fieldStrike(campaign, a, b);
        Strike ba = b.status() == ArmyStatus.RETREATING ? Strike.NONE : Combat.fieldStrike(campaign, b, a);
        foughtToday.add(a.id());
        foughtToday.add(b.id());
        a.setMorale(a.morale() - (int) Math.ceil(60.0 * ba.applied() / Math.max(1, a.men() + ba.applied())));
        b.setMorale(b.morale() - (int) Math.ceil(60.0 * ab.applied() / Math.max(1, b.men() + ab.applied())));
        out.add(new WarEvent.Clash(a.id(), b.id(), ab, ba, aBefore, a.men(), bBefore, b.men()));
        campaign.addBattleLoss(a.factionId(), Math.max(0, aBefore - a.men()));
        campaign.addBattleLoss(b.factionId(), Math.max(0, bBefore - b.men()));
        campaign.log("野战：" + armyName(a) + "与" + armyName(b) + "交锋，损失 " + (aBefore - a.men()) + " / "
            + (bBefore - b.men()) + "。");
        if (a.men() <= 0) {
            wipe(a, b.factionId());
        }
        if (b.men() <= 0 && b.active()) {
            wipe(b, a.factionId());
        }
        hurtGarrison(a);
        hurtGarrison(b);
    }

    /** 距离 2 的后军弓兵远射。双方都未与对方相邻时才发生。 */
    private void volley(Army a, Army b) {
        if (!campaign.hostile(a.factionId(), b.factionId())) {
            return;
        }
        if (!Combat.canVolley(a) && !Combat.canVolley(b)) {
            return;
        }
        int aBefore = a.men();
        int bBefore = b.men();
        Strike ab = a.status() == ArmyStatus.RETREATING || !Combat.canVolley(a)
            ? Strike.NONE : Combat.fieldVolley(campaign, a, b);
        Strike ba = b.status() == ArmyStatus.RETREATING || !Combat.canVolley(b)
            ? Strike.NONE : Combat.fieldVolley(campaign, b, a);
        if (ab.applied() == 0 && ba.applied() == 0) {
            return;
        }
        foughtToday.add(a.id());
        foughtToday.add(b.id());
        a.setMorale(a.morale() - (int) Math.ceil(60.0 * ba.applied() / Math.max(1, a.men() + ba.applied())));
        b.setMorale(b.morale() - (int) Math.ceil(60.0 * ab.applied() / Math.max(1, b.men() + ab.applied())));
        out.add(new WarEvent.Clash(a.id(), b.id(), ab, ba, aBefore, a.men(), bBefore, b.men()));
        campaign.addBattleLoss(a.factionId(), Math.max(0, aBefore - a.men()));
        campaign.addBattleLoss(b.factionId(), Math.max(0, bBefore - b.men()));
        campaign.log("远射：" + armyName(a) + "与" + armyName(b) + "交锋，损失 " + (aBefore - a.men()) + " / "
            + (bBefore - b.men()) + "。");
        if (a.men() <= 0) {
            wipe(a, b.factionId());
        }
        if (b.men() <= 0 && b.active()) {
            wipe(b, a.factionId());
        }
    }

    /** 交战会损耗脚下营垒或城寨的耐久，拆毁后据点退回空位。 */
    private void hurtGarrison(Army army) {
        var work = campaign.garrisonWork(army.factionId(), army.hex()).orElse(null);
        if (work == null) {
            return;
        }
        int loss = work.kind() == WorkSite.Kind.FORTRESS ? 40 : 30;
        if (!work.damage(loss)) {
            return;
        }
        campaign.sites().remove(work);
        campaign.sites().removeIf(s -> s.hex().equals(army.hex()) && s.kind().garrison());
        var hold = campaign.map().landmarkAt(army.hex());
        if (hold != null && hold.buildable()) {
            hold.clear();
            if (campaign.map().terrainAt(army.hex()) == com.jianghan.fengyun.sim.world.Terrain.FORT) {
                campaign.map().set(army.hex(), com.jianghan.fengyun.sim.world.Terrain.PLAIN);
            }
        }
        campaign.log(work.kind().label() + "耐久耗尽，已经拆除。");
        out.add(new WarEvent.Note(work.kind().label() + "耐久耗尽，已经拆除。"));
    }

    // ------------------------------------------------------------------ 攻城

    private void planSieges() {
        List<Runnable> plan = new ArrayList<>();
        for (Army a : campaign.armies()) {
            if (a.status() == ArmyStatus.RETREATING) {
                continue;
            }
            City target = besiegeTarget(a);
            if (target != null && a.mission().cityStance() == Mission.CityStance.ASSAULT) {
                String ia = a.id();
                String ic = target.id();
                plan.add(() -> siege(ia, ic));
            }
        }
        pushAll(plan);
    }

    private void siege(String armyId, String cityId) {
        Army a = campaign.army(armyId);
        City city = campaign.city(cityId);
        if (!a.active() || a.status() == ArmyStatus.RETREATING || city.factionId().equals(a.factionId())
            || !campaign.hostile(a.factionId(), city.factionId())
            || HexMath.distance(a.hex(), city.hex()) != 1) {
            return;
        }
        int wallBefore = city.wall();
        int gBefore = Combat.garrisonMen(city);
        int aBefore = a.men();
        Strike hit = Combat.siegeStrike(campaign, a, city);
        Strike counter = Combat.garrisonCounter(campaign, city, a);
        a.setMorale(a.morale() - (int) Math.ceil(60.0 * counter.applied() / Math.max(1, a.men() + counter.applied())));
        foughtToday.add(a.id());
        out.add(new WarEvent.Siege(a.id(), city.id(), hit, counter, wallBefore, city.wall(),
            gBefore, Combat.garrisonMen(city), aBefore, a.men()));
        campaign.addBattleLoss(a.factionId(), Math.max(0, aBefore - a.men()));
        campaign.addBattleLoss(city.factionId(), Math.max(0, gBefore - Combat.garrisonMen(city)));
        campaign.log("攻城：" + armyName(a) + "攻" + city.name() + "，城墙 " + city.wall() + "，守军 "
            + Combat.garrisonMen(city) + "。");
        if (a.men() <= 0) {
            wipe(a, city.factionId());
        }
    }

    private void capture(Army army, City city) {
        String old = city.factionId();
        String winner = army.factionId();
        CaptiveDisposition.captureCityOfficers(campaign, city, winner);
        city.setGovernorId(null);
        for (TroopType t : TroopType.values()) {
            city.pool().setReady(t, 0);
            city.pool().setWounded(t, 0);
        }
        city.setFactionId(winner);
        campaign.invalidateTerritory();
        city.setLoyalty(Math.max(0, city.loyalty() - 15));
        city.setAgriculture(Math.max(0, city.agriculture() - 5));
        city.setCommerce(Math.max(0, city.commerce() - 5));
        city.setGold((int) Math.floor(city.gold() * 0.8));
        city.setFood((int) Math.floor(city.food() * 0.8));
        city.setMorale(army.morale());
        campaign.capturedThisDecade().add(city.id());
        campaign.markCityFell();
        Hex from = army.hex();
        army.setHex(city.hex());
        Armies.enterCity(campaign, army, city);
        out.add(new WarEvent.Move(army.id(), from, city.hex()));
        out.add(new WarEvent.Capture(army.id(), city.id(), old, winner));
        campaign.log(city.name() + "易主：" + campaign.factionName(old) + " → " + campaign.factionName(winner) + "。");
        CaptiveDisposition.afterCapture(campaign, city, old, winner);
        checkOver();
    }

    private void tryCaptures() {
        for (City city : List.copyOf(campaign.cities())) {
            if (!SiegePressure.shouldFall(campaign, city)) {
                continue;
            }
            Army winner = SiegePressure.capturer(campaign, city);
            if (winner != null && winner.active()) {
                capture(winner, city);
            }
        }
    }

    private void checkOver() {
        String unifier = campaign.unifier();
        boolean playerGone = campaign.factions().stream()
            .anyMatch(f -> f.isPlayer() && campaign.citiesOf(f.id()).isEmpty());
        if (unifier != null) {
            out.add(new WarEvent.GameOver(unifier, campaign.faction(unifier).isPlayer()));
            tasks.clear();
            over = true;
        } else if (playerGone) {
            out.add(new WarEvent.GameOver(null, false));
            tasks.clear();
            over = true;
        }
    }

    // ------------------------------------------------------------------ 撤退、覆没、日终

    private void startRetreat(Army a, String reason) {
        if (a.status() == ArmyStatus.RETREATING || !a.active()) {
            return;
        }
        City dest = Armies.nearestOwnCity(campaign, a.factionId(), a.hex());
        if (dest == null) {
            a.setStatus(ArmyStatus.DISBANDED);
            for (Officer o : campaign.officers()) {
                if (a.id().equals(o.armyId())) {
                    o.capture("battlefield");
                }
            }
            out.add(new WarEvent.Wiped(a.id(), "battlefield", a.hex()));
            return;
        }
        List<TroopType> troops = a.slots().stream().filter(s -> s.men() > 0).map(FormationSlot::troop).toList();
        List<Hex> route = campaign.findRoute(a.hex(), dest.hex(), troops, campaign.raining(), a.factionId());
        a.setStatus(ArmyStatus.RETREATING);
        a.setMission(null);
        a.setMoveLeft(0);
        a.setPath(route == null ? List.of(a.hex()) : route);
        out.add(new WarEvent.Retreat(a.id(), reason));
        campaign.log(armyName(a) + "因" + reason + "撤往" + dest.name() + "。");
    }

    private void wipe(Army a, String byFactionId) {
        Hex at = a.hex();
        campaign.addBattleLoss(a.factionId(), a.men());
        a.setStatus(ArmyStatus.DISBANDED);
        for (Officer o : campaign.officers()) {
            if (!a.id().equals(o.armyId())) {
                continue;
            }
            City refuge = Armies.nearestOwnCity(campaign, a.factionId(), at);
            City prison = Armies.nearestOwnCity(campaign, byFactionId, at);
            if (o.role() == OfficerRole.GENERAL || refuge == null) {
                o.capture(byFactionId, prison == null ? null : prison.id());
            } else {
                o.placeInCity(refuge.id(), OfficerRole.IDLE);
            }
        }
        out.add(new WarEvent.Wiped(a.id(), byFactionId, at));
        campaign.log(armyName(a) + "全军覆没。");
        checkOver();
    }

    /** 粮尽且士气为零：士兵损失，武将能回城则回城，否则被俘。 */
    private void rout(Army a) {
        Hex at = a.hex();
        String name = armyName(a);
        campaign.addBattleLoss(a.factionId(), a.men());
        a.setStatus(ArmyStatus.DISBANDED);
        City refuge = Armies.nearestOwnCity(campaign, a.factionId(), at);
        String captor = nearestHostileFaction(a.factionId(), at);
        for (Officer o : campaign.officers()) {
            if (!a.id().equals(o.armyId())) {
                continue;
            }
            if (refuge != null) {
                o.placeInCity(refuge.id(), OfficerRole.IDLE);
            } else if (captor != null) {
                City prison = Armies.nearestOwnCity(campaign, captor, at);
                o.capture(captor, prison == null ? null : prison.id());
            } else {
                o.capture("battlefield");
            }
        }
        out.add(new WarEvent.Rout(a.id(), at));
        campaign.log(name + "粮尽士散，全军溃散。");
        checkOver();
    }

    private String nearestHostileFaction(String factionId, Hex from) {
        String best = null;
        int bestD = Integer.MAX_VALUE;
        for (Army other : campaign.armies()) {
            if (!campaign.hostile(factionId, other.factionId())) {
                continue;
            }
            int d = HexMath.distance(from, other.hex());
            if (d < bestD) {
                bestD = d;
                best = other.factionId();
            }
        }
        for (City city : campaign.cities()) {
            if (!campaign.hostile(factionId, city.factionId())) {
                continue;
            }
            int d = HexMath.distance(from, city.hex());
            if (d < bestD) {
                bestD = d;
                best = city.factionId();
            }
        }
        return best;
    }

    private void dayEnd() {
        SiegePressure.applyDaily(campaign);
        tryCaptures();
        for (Army a : campaign.armies()) {
            if (foughtToday.contains(a.id())) {
                a.setFatigue(a.fatigue() + 8);
            } else if (movedToday.contains(a.id())) {
                a.setFatigue(a.fatigue() + 4);
            } else {
                a.setFatigue(a.fatigue() - 12);
            }
            boolean cutStarving = !SupplyLine.open(campaign, a) && a.hungryDays() > 0;
            if (cutStarving && a.morale() == 0) {
                rout(a);
                continue;
            }
            boolean moraleBreak = a.morale() < 20 && !cutStarving;
            boolean menBreak = a.men() < 0.15 * a.initialMen();
            if ((moraleBreak || menBreak) && a.status() != ArmyStatus.RETREATING) {
                startRetreat(a, moraleBreak ? "士气崩溃" : "兵力不足");
            }
        }
    }

    private String armyName(Army a) {
        return campaign.bannerText(a) + "字旗";
    }

    private static boolean isBuild(Mission.MissionKind kind) {
        return kind == Mission.MissionKind.BUILD_CAMP || kind == Mission.MissionKind.BUILD_FERRY
            || kind == Mission.MissionKind.BUILD_HOLD;
    }

    private WorkSite.Kind kindOf(Army a, Mission.MissionKind kind) {
        return switch (kind) {
            case BUILD_CAMP -> WorkSite.Kind.CAMP;
            case BUILD_FERRY -> WorkSite.Kind.FERRY;
            default -> WorkSite.Kind.FORTRESS;
        };
    }

    private boolean alreadyBuilt(Army a, WorkSite.Kind kind) {
        return switch (kind) {
            case CAMP -> campaign.hasCamp(a.factionId(), a.hex());
            case FERRY -> campaign.hasFerry(a.factionId(), a.hex());
            case FORTRESS -> {
                com.jianghan.fengyun.sim.world.Landmark hold = campaign.map().landmarkAt(a.hex());
                yield hold != null && hold.built();
            }
        };
    }
}