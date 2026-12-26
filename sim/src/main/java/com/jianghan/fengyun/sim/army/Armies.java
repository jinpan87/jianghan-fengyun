package com.jianghan.fengyun.sim.army;

import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.Engines;
import com.jianghan.fengyun.sim.officer.Job;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.OfficerRole;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import com.jianghan.fengyun.sim.world.Terrain;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 军队的编成与解编：出征（从城兵种池抽兵）、入城（兵与人退回城里）。
 * 兵只在城池与军队之间搬运，不凭空增减（设计书 4A.3「禁止双计」）。
 */
public final class Armies {

    public static final int MAX_LIEUTENANTS = 3;

    /**
     * 出征指令。
     *
     * @param slots   阵位 → (兵种, 人数) 表，每个阵位至多一项，空阵位不参战
     * @param mission 出发后的任务；为 null 时按目标自动判断（敌城攻城，否则到达）
     */
    public record Sortie(
        String cityId,
        String generalId,
        String strategistId,
        List<String> lieutenantIds,
        List<String> retinueIds,
        Formation formation,
        List<SlotPlan> slots,
        int food,
        Hex target,
        Mission mission
    ) {
        public Sortie {
            lieutenantIds = List.copyOf(lieutenantIds);
            retinueIds = List.copyOf(retinueIds);
            slots = List.copyOf(slots);
        }

        /** 兼容写法：各兵种按固定阵位（步前锋、枪左翼、骑右翼、弓后军、攻城中军）编成。 */
        public Sortie(String cityId, String generalId, String strategistId, List<String> lieutenantIds,
            List<String> retinueIds, Formation formation, Map<TroopType, Integer> troops, int food, Hex target) {
            this(cityId, generalId, strategistId, lieutenantIds, retinueIds, formation,
                fromTroops(troops), food, target, null);
        }

        public Sortie withMission(Mission m) {
            return new Sortie(cityId, generalId, strategistId, lieutenantIds, retinueIds, formation,
                slots, food, target, m);
        }

        public Sortie withSlots(List<SlotPlan> newSlots) {
            return new Sortie(cityId, generalId, strategistId, lieutenantIds, retinueIds, formation,
                newSlots, food, target, mission);
        }

        public int totalMen() {
            return slots.stream().mapToInt(SlotPlan::men).sum();
        }

        /** 按兵种合计的出兵数。 */
        public Map<TroopType, Integer> troops() {
            EnumMap<TroopType, Integer> m = new EnumMap<>(TroopType.class);
            for (SlotPlan p : slots) {
                if (p.men() > 0) {
                    m.merge(p.troop(), p.men(), Integer::sum);
                }
            }
            return m;
        }
    }

    private static List<SlotPlan> fromTroops(Map<TroopType, Integer> troops) {
        List<SlotPlan> out = new ArrayList<>();
        for (Map.Entry<TroopType, Integer> e : troops.entrySet()) {
            if (e.getValue() != null && e.getValue() > 0) {
                out.add(new SlotPlan(slotFor(e.getKey()), e.getKey(), e.getValue()));
            }
        }
        return out;
    }
    private Armies() {
    }

    /** 按阵型模板把各兵种人数排进阵位（一个兵种一个阵位）。 */
    public static List<SlotPlan> layout(Formation formation, Map<TroopType, Integer> troops) {
        List<SlotPlan> out = new ArrayList<>();
        for (Map.Entry<TroopType, Integer> e : troops.entrySet()) {
            if (e.getValue() != null && e.getValue() > 0) {
                out.add(new SlotPlan(formation.slotFor(e.getKey()), e.getKey(), e.getValue()));
            }
        }
        return out;
    }

    /** 阵位与主兵种的固定对应。 */
    public static SlotId slotFor(TroopType t) {
        return switch (t) {
            case INFANTRY -> SlotId.VANGUARD;
            case SPEAR -> SlotId.LEFT;
            case CAVALRY -> SlotId.RIGHT;
            case ARCHER -> SlotId.REAR;
            case SIEGE -> SlotId.CENTER;
        };
    }

    /** 出征不成立的原因；合法时为空。 */
    public static Optional<String> blocker(Campaign campaign, Sortie s) {
        City city = campaign.city(s.cityId());
        Officer general = campaign.officer(s.generalId());
        if (general.cityId() == null || !general.cityId().equals(city.id()) || general.isCaptured()) {
            return Optional.of("主将不在本城");
        }
        if (s.lieutenantIds().size() > MAX_LIEUTENANTS) {
            return Optional.of("裨将最多 " + MAX_LIEUTENANTS + " 人");
        }
        List<String> all = new ArrayList<>();
        all.add(s.generalId());
        if (s.strategistId() != null) {
            all.add(s.strategistId());
        }
        all.addAll(s.lieutenantIds());
        all.addAll(s.retinueIds());
        if (all.stream().distinct().count() != all.size()) {
            return Optional.of("同一武将不能担任多个职务");
        }
        for (String id : all) {
            Officer o = campaign.officer(id);
            if (o.cityId() == null || !o.cityId().equals(city.id())) {
                return Optional.of(o.name() + "不在本城");
            }
        }
        int total = s.totalMen();
        if (total <= 0) {
            return Optional.of("未分配兵力");
        }
        if (total > CombatStats.leadCap(general.stats().lead())) {
            return Optional.of("超过主将带兵上限 " + CombatStats.leadCap(general.stats().lead()));
        }
        java.util.Set<SlotId> seen = new java.util.HashSet<>();
        java.util.Set<String> captains = new java.util.HashSet<>();
        for (SlotPlan p : s.slots()) {
            if (p.men() < 0) {
                return Optional.of("阵位人数不能为负");
            }
            if (!seen.add(p.slot())) {
                return Optional.of(p.slot().label() + "重复编成");
            }
            if (p.officerId() != null) {
                if (!all.contains(p.officerId())) {
                    return Optional.of(p.slot().label() + "带队武将须在本军编制内");
                }
                if (!captains.add(p.officerId())) {
                    return Optional.of("同一武将不能带领两个阵位");
                }
            }
        }
        for (Map.Entry<TroopType, Integer> e : s.troops().entrySet()) {
            if (e.getValue() > city.pool().ready(e.getKey())) {
                return Optional.of(e.getKey().label() + "不足");
            }
        }
        if (s.food() <= 0) {
            return Optional.of("未携带军粮");
        }
        if (s.food() > city.food()) {
            return Optional.of("城中军粮不足");
        }
        if (s.target().equals(city.hex())) {
            return Optional.of("目标不能是出发城");
        }
        if (campaign.ferryCannotStation(s.target())) {
            return Optional.of("渡口不能屯兵");
        }
        return Optional.empty();
    }

    /** 执行出征；调用前应当先 {@link #blocker} 校验。路线不通时抛 IllegalStateException。 */
    public static Army sortie(Campaign campaign, Sortie s) {
        String err = blocker(campaign, s).orElse(null);
        if (err != null) {
            throw new IllegalStateException(err);
        }
        City city = campaign.city(s.cityId());
        List<TroopType> troops = s.troops().entrySet().stream()
            .filter(e -> e.getValue() > 0).map(Map.Entry::getKey).toList();
        boolean rain = campaign.raining();
        List<Hex> route = campaign.findRoute(city.hex(), s.target(), troops, rain, city.factionId(), false);
        if (route == null || route.size() < 2) {
            throw new IllegalStateException("无可行军路线");
        }
        Hex spawn = route.get(1);
        if (campaign.armyAt(spawn).isPresent() || campaign.cityAt(spawn).isPresent()) {
            spawn = freeNeighbor(campaign, city.hex(), route.get(route.size() - 1));
            if (spawn == null) {
                throw new IllegalStateException("城门外无处安营");
            }
            route = campaign.findRoute(spawn, s.target(), troops, rain, city.factionId());
            if (route == null) {
                throw new IllegalStateException("无可行军路线");
            }
        } else {
            route = route.subList(1, route.size());
        }

        Army army = new Army(campaign.nextArmyId(), city.factionId(), city.id(), spawn, s.formation(), s.generalId());
        for (SlotId id : SlotId.values()) {
            army.slots().add(new FormationSlot(id, defaultTroop(id), 0, 0));
        }
        for (SlotPlan p : s.slots()) {
            if (p.men() <= 0) {
                continue;
            }
            city.pool().setReady(p.troop(), city.pool().ready(p.troop()) - p.men());
            FormationSlot fs = army.slot(p.slot());
            fs.setTroop(p.troop());
            fs.setMen(p.men());
            if (p.officerId() != null) {
                army.setCaptain(p.slot(), p.officerId());
            }
        }
        if (army.captain(SlotId.VANGUARD) == null) {
            army.setCaptain(SlotId.VANGUARD, s.generalId());
        }
        city.setFood(city.food() - s.food());
        boolean crew = army.slots().stream().anyMatch(x -> x.troop() == TroopType.SIEGE && x.men() > 0);
        if (crew && city.engines().total() > 0) {
            army.setEngines(city.engines());
            city.setEngines(Engines.NONE);
        }
        army.setInitialMen(army.men());
        army.setFood(s.food());
        army.setTraining(city.training());
        army.setMorale(city.morale());
        army.setStrategistId(s.strategistId());
        army.lieutenantIds().addAll(s.lieutenantIds());
        army.retinueIds().addAll(s.retinueIds());
        army.setPath(route);
        army.setMoveLeft(0);
        army.setMission(s.mission() != null ? s.mission() : defaultMission(campaign, city, s.target()));
        campaign.addArmy(army);

        assign(campaign, city, army, s.generalId(), OfficerRole.GENERAL);
        if (s.strategistId() != null) {
            assign(campaign, city, army, s.strategistId(), OfficerRole.STRATEGIST);
        }
        for (String id : s.lieutenantIds()) {
            assign(campaign, city, army, id, OfficerRole.LIEUTENANT);
        }
        for (String id : s.retinueIds()) {
            assign(campaign, city, army, id, OfficerRole.RETINUE);
        }
        ensureGovernor(campaign, city);
        campaign.log(city.name() + "出征：" + campaign.officer(s.generalId()).name() + "率 " + army.men()
            + " 人出城。");
        return army;
    }

    /** 给野外军队下达行军令（任务为「到达」）：改令清空余移动点，重新规划路线。 */
    public static Optional<String> march(Campaign campaign, Army army, Hex target) {
        Optional<String> err = route(campaign, army, target);
        if (err.isEmpty()) {
            army.setMission(Mission.moveTo(target));
        }
        return err;
    }

    /** 按剩余路线估计还需几日到达（入格点数之和 ÷ 每日移动点，向上取整）；没有路线返回 0。 */
    public static int etaDays(Campaign campaign, Army army) {
        if (!army.hasRoute()) {
            return 0;
        }
        List<TroopType> troops = army.slots().stream().filter(s -> s.men() > 0).map(FormationSlot::troop).toList();
        int points = 0;
        List<Hex> path = army.path();
        for (int i = army.pathIndex(); i + 1 < path.size(); i++) {
            boolean embarked = i == army.pathIndex() ? army.embarked()
                : Marching.openWater(campaign.map(), path.get(i));
            int c = Marching.enterCost(campaign.map(), path.get(i), path.get(i + 1), troops, campaign.raining(),
                campaign.hasFerry(path.get(i)), embarked, campaign.hasFerry(path.get(i + 1)));
            points += c == Marching.BLOCKED ? 6 : c;
        }
        int move = Math.max(1, Marching.movePointsFor(troops));
        return Math.max(1, (points + move - 1) / move);
    }

    /** 只规划路线，不改任务。 */
    public static Optional<String> route(Campaign campaign, Army army, Hex target) {
        if (army.status() == ArmyStatus.RETREATING) {
            return Optional.of("部队正在撤退");
        }
        if (target.equals(army.hex())) {
            return Optional.of("已在该格");
        }
        List<TroopType> troops = army.slots().stream().filter(s -> s.men() > 0).map(FormationSlot::troop).toList();
        List<Hex> route = campaign.findRoute(army.hex(), target, troops, campaign.raining(), army.factionId(),
            army.embarked());
        if (route == null || route.size() < 2) {
            return Optional.of("无可行军路线");
        }
        army.setPath(route);
        army.setMoveLeft(0);
        army.setStatus(ArmyStatus.FIELD);
        return Optional.empty();
    }

    /** 不能下达该任务的原因；可以则为空。 */
    public static Optional<String> missionBlocker(Campaign campaign, Army army, Mission m) {
        return missionBlocker(campaign, army, army.factionId(), army.hex(), m);
    }

    /**
     * 任务可行性检查。出征前还没有军队时 army 传 null，并给出势力与出发格（出发城）。
     */
    public static Optional<String> missionBlocker(Campaign campaign, Army army, String f, Hex from, Mission m) {
        if (army != null && army.status() == ArmyStatus.RETREATING) {
            return Optional.of("部队正在撤退");
        }
        Hex t = m.target();
        if (!campaign.map().contains(t)) {
            return Optional.of("目标越界");
        }
        switch (m.kind()) {
            case MOVE_TO -> {
                if (t.equals(from)) {
                    return Optional.of("已在该格");
                }
                if (!passable(campaign, t)) {
                    return Optional.of("该格不可通行");
                }
                if (campaign.ferryCannotStation(t)) {
                    return Optional.of("渡口不能屯兵");
                }
                City c = campaign.cityAt(t).orElse(null);
                if (c != null && !c.factionId().equals(f)) {
                    return Optional.of("敌城请改选「攻城」");
                }
            }
            case BUILD_HOLD -> {
                var hold = holdBlocker(campaign, army, f, t);
                if (hold.isPresent()) {
                    return hold;
                }
            }
            case BUILD_CAMP, BUILD_FERRY -> {
                if (!passable(campaign, t) || campaign.cityAt(t).isPresent()) {
                    return Optional.of("该格不能施工");
                }
                com.jianghan.fengyun.sim.world.Landmark hold = campaign.map().landmarkAt(t);
                if (hold != null && hold.buildable()) {
                    return Optional.of("指定空位只能建城塞");
                }
                if (campaign.armyAt(t).filter(x -> x != army).isPresent()) {
                    return Optional.of("该格已有部队");
                }
                boolean occupied = campaign.sites().stream().anyMatch(s -> s.hex().equals(t)
                    && !(m.kind() == Mission.MissionKind.BUILD_FERRY && s.kind() == WorkSite.Kind.CAMP
                        && s.factionId().equals(f)));
                if (occupied) {
                    return Optional.of("该格已有工事");
                }
                if (m.kind() == Mission.MissionKind.BUILD_FERRY) {
                    if (!campaign.isRiverbank(t)) {
                        return Optional.of("渡口须建在大河岸边");
                    }
                    if (!campaign.hasCamp(f, t)) {
                        return Optional.of("该格须先建成军营");
                    }
                    if (campaign.hasFerry(f, t)) {
                        return Optional.of("该格已有渡口");
                    }
                } else if (campaign.hasCamp(f, t)) {
                    return Optional.of("该格已有军营");
                }
            }
            case ATTACK_ARMY -> {
                Army target = campaign.armies().stream().filter(x -> x.id().equals(m.targetArmy())).findFirst().orElse(null);
                if (target == null) {
                    return Optional.of("目标部队不存在");
                }
                if (target.factionId().equals(f)) {
                    return Optional.of("不能攻击友军");
                }
                if (!campaign.hostile(f, target.factionId())) {
                    return Optional.of("同盟或停战期间不能交战");
                }
            }
            case FOLLOW -> {
                Army van = campaign.armies().stream().filter(x -> x.id().equals(m.targetArmy())).findFirst().orElse(null);
                if (van == null || !van.factionId().equals(f)) {
                    return Optional.of("只能跟进己方仍在野外的部队");
                }
                if (army != null && van.id().equals(army.id())) {
                    return Optional.of("不能跟进自己");
                }
            }
            case ATTACK_CITY -> {
                City c = campaign.cityAt(t).orElse(null);
                if (c == null || c.factionId().equals(f)) {
                    return Optional.of("目标不是敌方城池");
                }
                if (!campaign.hostile(f, c.factionId())) {
                    return Optional.of("同盟或停战期间不能攻城");
                }
                if (m.cityStance() == Mission.CityStance.SURRENDER && army != null
                    && HexMath.distance(army.hex(), c.hex()) <= 1) {
                    return com.jianghan.fengyun.sim.battle.Surrender.cityBlocker(campaign, army, c);
                }
            }
            default -> { }
        }
        return Optional.empty();
    }

    private static Optional<String> holdBlocker(Campaign campaign, Army army, String f, Hex t) {
        if (!passable(campaign, t) || campaign.cityAt(t).isPresent()) {
            return Optional.of("该格不能建设");
        }
        com.jianghan.fengyun.sim.world.Landmark hold = campaign.map().landmarkAt(t);
        if (hold == null || !hold.buildable()) {
            return Optional.of("只能在留出的据点建设");
        }
        if (hold.built()) {
            return Optional.of("城塞已经建成");
        }
        if (hold.owner() != null && !hold.owner().equals(f)) {
            return Optional.of("据点已被他方占据");
        }
        if (campaign.armyAt(t).filter(x -> x != army).isPresent()) {
            return Optional.of("该格已有部队");
        }
        return Optional.empty();
    }

    /** 给野外军队下达任务并规划路线。 */
    public static Optional<String> order(Campaign campaign, Army army, Mission requested) {
        return order(campaign, army, requested, null);
    }

    /**
     * 下达任务。planned 为玩家画出的路线；终点不是任务目标时，从草稿终点再接到目标。
     * 路线不通时原任务与原路线不变。
     */
    public static Optional<String> order(Campaign campaign, Army army, Mission requested, List<Hex> planned) {
        Mission m = requested;
        Optional<String> why = missionBlocker(campaign, army, m);
        if (why.isPresent()) {
            return why;
        }
        Hex goal = m.target();
        if (m.kind() == Mission.MissionKind.ATTACK_ARMY) {
            goal = campaign.armies().stream().filter(x -> x.id().equals(requested.targetArmy())).findFirst()
                .orElseThrow().hex();
            m = m.withTarget(goal);
        }
        boolean stay = goal.equals(army.hex())
            || m.kind() == Mission.MissionKind.FOLLOW
            || ((m.kind() == Mission.MissionKind.ATTACK_ARMY || m.kind() == Mission.MissionKind.ATTACK_CITY)
                && HexMath.distance(army.hex(), goal) <= 1)
            || (m.kind() == Mission.MissionKind.ATTACK_ARMY && m.armyStance() == Mission.ArmyStance.DEFEND);
        if (stay) {
            army.setPath(List.of(army.hex()));
            army.setMoveLeft(0);
            army.setStatus(ArmyStatus.CAMP);
        } else if (planned != null && planned.size() >= 2) {
            Hex end = planned.get(planned.size() - 1);
            Optional<String> bad = RoutePlan.blocker(campaign, army, planned, end);
            if (bad.isPresent()) {
                return bad;
            }
            List<Hex> path = RoutePlan.complete(campaign, army, planned, goal);
            if (path == null) {
                return Optional.of("无可行军路线");
            }
            bad = RoutePlan.blocker(campaign, army, path, goal);
            if (bad.isPresent()) {
                return bad;
            }
            army.setPath(path);
            army.setMoveLeft(0);
            army.setStatus(ArmyStatus.FIELD);
        } else {
            Optional<String> err = route(campaign, army, goal);
            if (err.isPresent()) {
                return err;
            }
        }
        army.setMission(m);
        return Optional.empty();
    }
    private static Mission defaultMission(Campaign campaign, City from, Hex target) {
        return campaign.cityAt(target)
            .filter(c -> !c.factionId().equals(from.factionId()))
            .map(c -> Mission.attackCity(target, Mission.CityStance.ASSAULT))
            .orElseGet(() -> Mission.moveTo(target));
    }

    private static TroopType defaultTroop(SlotId id) {
        return switch (id) {
            case VANGUARD -> TroopType.INFANTRY;
            case CENTER -> TroopType.SIEGE;
            case LEFT -> TroopType.SPEAR;
            case RIGHT -> TroopType.CAVALRY;
            case REAR -> TroopType.ARCHER;
        };
    }

    private static void assign(Campaign campaign, City city, Army army, String officerId, OfficerRole role) {
        Officer o = campaign.officer(officerId);
        if (officerId.equals(city.governorId())) {
            city.setGovernorId(null);
        }
        o.placeInArmy(army.id(), role);
    }

    private static Hex freeNeighbor(Campaign campaign, Hex around, Hex toward) {
        Hex best = null;
        int bestDist = Integer.MAX_VALUE;
        for (Hex n : HexMath.neighbors(around)) {
            if (!campaign.map().contains(n) || campaign.armyAt(n).isPresent() || campaign.cityAt(n).isPresent()) {
                continue;
            }
            if (Marching.baseEnterCost(campaign.map().terrainAt(n)) == Marching.BLOCKED) {
                continue;
            }
            int d = HexMath.distance(n, toward);
            if (d < bestDist) {
                bestDist = d;
                best = n;
            }
        }
        return best;
    }

    /** 城里没有太守时，由在城武将中治理分最高者接任。 */
    public static void ensureGovernor(Campaign campaign, City city) {
        if (city.governorId() != null) {
            return;
        }
        Officer best = null;
        double bestScore = -1;
        for (Officer o : campaign.officersIn(city.id())) {
            if (!o.factionId().equals(city.factionId()) || o.isCaptured()) {
                continue;
            }
            double sc = Job.GOVERN.score(o.stats());
            if (sc > bestScore) {
                bestScore = sc;
                best = o;
            }
        }
        if (best != null) {
            best.placeInCity(city.id(), OfficerRole.GOVERNOR);
            city.setGovernorId(best.id());
        }
    }

    /**
     * 军队整编入城：兵、伤兵、粮、器械、武将都退回城里，军队注销。城里放不下的兵遣散归农。
     *
     * @return 遣散人数
     */
    public static int enterCity(Campaign campaign, Army army, City city) {
        int room = city.garrisonCap() - city.pool().total();
        int dismissed = 0;
        for (FormationSlot s : army.slots()) {
            int men = s.men();
            int hurt = s.wounded();
            int takeMen = Math.min(men, Math.max(0, room));
            room -= takeMen;
            int takeHurt = Math.min(hurt, Math.max(0, room));
            room -= takeHurt;
            city.pool().setReady(s.troop(), city.pool().ready(s.troop()) + takeMen);
            city.pool().setWounded(s.troop(), city.pool().wounded(s.troop()) + takeHurt);
            dismissed += (men - takeMen) + (hurt - takeHurt);
            s.setMen(0);
            s.setWounded(0);
        }
        city.setPopulation(Math.min(city.tier().populationCap(), city.population() + dismissed));
        city.setFood(city.food() + army.food());
        city.setEngines(new Engines(
            city.engines().ram() + army.engines().ram(),
            city.engines().tower() + army.engines().tower(),
            city.engines().catapult() + army.engines().catapult()));
        army.setFood(0);
        for (Officer o : campaign.officers()) {
            if (army.id().equals(o.armyId())) {
                o.placeInCity(city.id(), OfficerRole.IDLE);
            }
        }
        army.setStatus(ArmyStatus.DISBANDED);
        ensureGovernor(campaign, city);
        return dismissed;
    }

    /** 最近的己方城池（按格距）；没有则 null。 */
    public static City nearestOwnCity(Campaign campaign, String factionId, Hex from) {
        City best = null;
        int bestD = Integer.MAX_VALUE;
        for (City c : campaign.citiesOf(factionId)) {
            int d = HexMath.distance(from, c.hex());
            if (d < bestD) {
                bestD = d;
                best = c;
            }
        }
        return best;
    }

    public static City nearestEnemyCity(Campaign campaign, String factionId, Hex from) {
        City best = null;
        int bestD = Integer.MAX_VALUE;
        for (City c : campaign.cities()) {
            if (c.factionId().equals(factionId) || !campaign.hostile(factionId, c.factionId())) {
                continue;
            }
            int d = HexMath.distance(from, c.hex());
            if (d == 1 && d < bestD) {
                bestD = d;
                best = c;
            }
        }
        return best;
    }

    public static boolean passable(Campaign campaign, Hex h) {
        if (campaign.map().sailable(h)) {
            return true;
        }
        Terrain t = campaign.map().terrainAt(h);
        return Marching.baseEnterCost(t) != Marching.BLOCKED;
    }

    /** 分兵最少人数（设计书 22.2）。 */
    public static final int MIN_SPLIT = 500;

    /** 军中未俘、未受伤的武将。 */
    public static List<Officer> officersOf(Campaign campaign, Army army) {
        List<Officer> out = new ArrayList<>();
        for (Officer o : campaign.officers()) {
            if (army.id().equals(o.armyId()) && !o.isCaptured() && !o.injured()) {
                out.add(o);
            }
        }
        return out;
    }

    /** 先头落点：朝目的地的相邻空陆格。 */
    public static Hex splitHex(Campaign campaign, Army army) {
        Hex toward = army.destination() == null ? army.hex() : army.destination();
        return freeNeighbor(campaign, army.hex(), toward);
    }

    /** 分兵指令：先头自选职务、阵型、阵位与粮械（设计书 70.1）。 */
    public record SplitOrder(
        String generalId,
        String strategistId,
        List<String> lieutenantIds,
        List<String> retinueIds,
        Formation formation,
        List<SlotPlan> slots,
        Integer food,
        Engines engines
    ) {
        public SplitOrder {
            lieutenantIds = lieutenantIds == null ? List.of() : List.copyOf(lieutenantIds);
            retinueIds = retinueIds == null ? List.of() : List.copyOf(retinueIds);
            slots = slots == null ? List.of() : List.copyOf(slots);
        }

        public int totalMen() {
            return slots.stream().mapToInt(SlotPlan::men).sum();
        }

        public Map<TroopType, Integer> troops() {
            EnumMap<TroopType, Integer> m = new EnumMap<>(TroopType.class);
            for (SlotPlan p : slots) {
                if (p.men() > 0) {
                    m.merge(p.troop(), p.men(), Integer::sum);
                }
            }
            return m;
        }
    }

    /** 不能分兵的原因；可以则为空。 */
    public static Optional<String> splitBlocker(Campaign campaign, Army army, String generalId, int men) {
        return splitBlocker(campaign, army, defaultSplitOrder(army, generalId, men));
    }

    public static Optional<String> splitBlocker(Campaign campaign, Army army, SplitOrder order) {
        if (army.status() == ArmyStatus.RETREATING) {
            return Optional.of("部队正在撤退");
        }
        int men = order.totalMen();
        if (men < MIN_SPLIT) {
            return Optional.of("分出的兵力至少 " + MIN_SPLIT);
        }
        if (army.men() - men < MIN_SPLIT) {
            return Optional.of("原军至少留下 " + MIN_SPLIT + " 可战兵");
        }
        List<Officer> officers = officersOf(campaign, army);
        if (officers.size() < 2) {
            return Optional.of("军中至少要有两名可用武将");
        }
        if (order.generalId() == null || order.generalId().equals(army.generalId())) {
            return Optional.of("先头主将不能是原军主将");
        }
        List<String> all = new ArrayList<>();
        all.add(order.generalId());
        if (order.strategistId() != null) {
            all.add(order.strategistId());
        }
        all.addAll(order.lieutenantIds());
        all.addAll(order.retinueIds());
        if (all.stream().distinct().count() != all.size()) {
            return Optional.of("同一武将不能担任多个职务");
        }
        for (String id : all) {
            if (officers.stream().noneMatch(o -> o.id().equals(id))) {
                return Optional.of("先头武将不在本军");
            }
        }
        Officer lead = campaign.officer(order.generalId());
        if (men > CombatStats.leadCap(lead.stats().lead())) {
            return Optional.of("超过主将带兵上限 " + CombatStats.leadCap(lead.stats().lead()));
        }
        EnumMap<TroopType, Integer> stock = troopStock(army);
        for (Map.Entry<TroopType, Integer> e : order.troops().entrySet()) {
            if (e.getValue() > stock.getOrDefault(e.getKey(), 0)) {
                return Optional.of(e.getKey().label() + "不足");
            }
        }
        java.util.Set<SlotId> seen = new java.util.HashSet<>();
        java.util.Set<String> captains = new java.util.HashSet<>();
        for (SlotPlan p : order.slots()) {
            if (p.men() < 0) {
                return Optional.of("阵位人数不能为负");
            }
            if (!seen.add(p.slot())) {
                return Optional.of(p.slot().label() + "重复编成");
            }
            if (p.officerId() != null) {
                if (!all.contains(p.officerId())) {
                    return Optional.of(p.slot().label() + "带队武将须在先头编制内");
                }
                if (!captains.add(p.officerId())) {
                    return Optional.of("同一武将不能带领两个阵位");
                }
            }
        }
        int food = order.food() == null ? defaultSplitFood(army, men) : order.food();
        if (food < 0 || food > army.food()) {
            return Optional.of("先头军粮不能超过原军");
        }
        Engines gear = order.engines() == null ? defaultSplitEngines(army, men) : order.engines();
        if (gear.ram() > army.engines().ram() || gear.tower() > army.engines().tower()
            || gear.catapult() > army.engines().catapult()) {
            return Optional.of("先头器械不能超过原军");
        }
        if (splitHex(campaign, army) == null) {
            return Optional.of("旁边没有空地安顿先头");
        }
        return Optional.empty();
    }

    /** 分出先头。调用前先 {@link #splitBlocker}。按人数比例拆兵，兼容旧调用。 */
    public static Army split(Campaign campaign, Army army, String generalId, int men) {
        return split(campaign, army, defaultSplitOrder(army, generalId, men));
    }

    /** 按编成分出先头。原军留下的兵留在原来的阵位。 */
    public static Army split(Campaign campaign, Army army, SplitOrder order) {
        String err = splitBlocker(campaign, army, order).orElse(null);
        if (err != null) {
            throw new IllegalStateException(err);
        }
        int men = order.totalMen();
        int total = army.men();
        EnumMap<TroopType, Integer> giveHurt = new EnumMap<>(TroopType.class);
        for (Map.Entry<TroopType, Integer> e : order.troops().entrySet()) {
            int ready = troopStock(army).getOrDefault(e.getKey(), 0);
            int wounded = troopWounded(army, e.getKey());
            int hurt = ready <= 0 ? 0 : wounded * e.getValue() / ready;
            giveHurt.put(e.getKey(), hurt);
            deductTroop(army, e.getKey(), e.getValue(), hurt);
        }
        int food = order.food() == null ? defaultSplitFood(army, men) : order.food();
        Engines giveGear = order.engines() == null ? defaultSplitEngines(army, men) : order.engines();
        army.setFood(army.food() - food);
        army.setEngines(new Engines(army.engines().ram() - giveGear.ram(), army.engines().tower() - giveGear.tower(),
            army.engines().catapult() - giveGear.catapult()));

        Hex spawn = splitHex(campaign, army);
        Army van = new Army(campaign.nextArmyId(), army.factionId(), army.payCityId(), spawn, order.formation(),
            order.generalId());
        for (SlotId id : SlotId.values()) {
            van.slots().add(new FormationSlot(id, defaultTroop(id), 0, 0));
        }
        for (SlotPlan p : order.slots()) {
            if (p.men() <= 0) {
                continue;
            }
            FormationSlot fs = van.slot(p.slot());
            fs.setTroop(p.troop());
            fs.setMen(p.men());
            if (p.officerId() != null) {
                van.setCaptain(p.slot(), p.officerId());
            }
        }
        for (Map.Entry<TroopType, Integer> e : giveHurt.entrySet()) {
            if (e.getValue() <= 0) {
                continue;
            }
            FormationSlot slot = van.slots().stream().filter(s -> s.troop() == e.getKey() && s.men() > 0)
                .findFirst().orElse(van.slots().get(0));
            slot.setWounded(slot.wounded() + e.getValue());
        }
        if (van.captain(SlotId.VANGUARD) == null) {
            van.setCaptain(SlotId.VANGUARD, order.generalId());
        }
        van.setFood(food);
        van.setEngines(giveGear);
        van.setTraining(army.training());
        van.setMorale(army.morale());
        van.setFatigue(army.fatigue());
        van.setInitialMen(van.men());
        van.setStatus(ArmyStatus.CAMP);
        van.setPath(List.of(spawn));
        van.setDuelEnabled(army.duelEnabled());
        van.setStrategistId(order.strategistId());
        van.lieutenantIds().addAll(order.lieutenantIds());
        van.retinueIds().addAll(order.retinueIds());
        campaign.addArmy(van);

        campaign.officer(order.generalId()).placeInArmy(van.id(), OfficerRole.GENERAL);
        if (order.strategistId() != null) {
            campaign.officer(order.strategistId()).placeInArmy(van.id(), OfficerRole.STRATEGIST);
        }
        for (String id : order.lieutenantIds()) {
            campaign.officer(id).placeInArmy(van.id(), OfficerRole.LIEUTENANT);
        }
        for (String id : order.retinueIds()) {
            campaign.officer(id).placeInArmy(van.id(), OfficerRole.RETINUE);
        }
        for (String id : allVanOfficers(order)) {
            army.clearCaptain(id);
            if (id.equals(army.strategistId())) {
                army.setStrategistId(null);
            }
            army.lieutenantIds().remove(id);
            army.retinueIds().remove(id);
        }
        army.setInitialMen(army.men());
        if (army.captain(SlotId.VANGUARD) == null) {
            army.setCaptain(SlotId.VANGUARD, army.generalId());
        }
        campaign.log(campaign.officer(order.generalId()).name() + "分兵 " + van.men() + " 人，原军留下 " + army.men() + " 人。");
        return van;
    }

    public static final int REFORM_GOLD = 50;

    /** 不能布阵的原因；可以则为空。 */
    public static Optional<String> reformBlocker(Campaign campaign, Army army) {
        if (army.status() == ArmyStatus.RETREATING) {
            return Optional.of("部队正在撤退");
        }
        if (engaged(campaign, army)) {
            return Optional.of("接战中不能布阵");
        }
        City pay = campaign.city(army.payCityId());
        if (pay == null || pay.gold() < REFORM_GOLD) {
            return Optional.of("发饷城金不足 " + REFORM_GOLD);
        }
        return Optional.empty();
    }

    /** 布阵：只重排本军阵型、阵位与带队，兵力与兵种人数不变。 */
    public static void reform(Campaign campaign, Army army, Formation formation, List<SlotPlan> slots) {
        String err = reformBlocker(campaign, army).orElse(null);
        if (err != null) {
            throw new IllegalStateException(err);
        }
        EnumMap<TroopType, Integer> before = troopStock(army);
        EnumMap<TroopType, Integer> after = new EnumMap<>(TroopType.class);
        java.util.Set<SlotId> seen = new java.util.HashSet<>();
        java.util.Set<String> captains = new java.util.HashSet<>();
        List<String> officers = officersOf(campaign, army).stream().map(Officer::id).toList();
        int men = 0;
        for (SlotPlan p : slots) {
            if (p.men() < 0) {
                throw new IllegalStateException("阵位人数不能为负");
            }
            if (!seen.add(p.slot())) {
                throw new IllegalStateException(p.slot().label() + "重复编成");
            }
            if (p.officerId() != null) {
                if (!officers.contains(p.officerId())) {
                    throw new IllegalStateException("带队武将须在本军");
                }
                if (!captains.add(p.officerId())) {
                    throw new IllegalStateException("同一武将不能带领两个阵位");
                }
            }
            men += p.men();
            if (p.men() > 0) {
                after.merge(p.troop(), p.men(), Integer::sum);
            }
        }
        if (men != army.men()) {
            throw new IllegalStateException("布阵不能增减兵力");
        }
        for (TroopType t : TroopType.values()) {
            int left = before.get(t) == null ? 0 : before.get(t);
            int right = after.get(t) == null ? 0 : after.get(t);
            if (left != right) {
                throw new IllegalStateException("布阵不能改各兵种人数");
            }
        }
        EnumMap<TroopType, Integer> hurt = new EnumMap<>(TroopType.class);
        for (FormationSlot s : army.slots()) {
            hurt.merge(s.troop(), s.wounded(), Integer::sum);
            s.setMen(0);
            s.setWounded(0);
            army.setCaptain(s.slot(), null);
        }
        army.setFormation(formation);
        for (SlotPlan p : slots) {
            if (p.men() <= 0) {
                continue;
            }
            FormationSlot fs = army.slot(p.slot());
            fs.setTroop(p.troop());
            fs.setMen(p.men());
            if (p.officerId() != null) {
                army.setCaptain(p.slot(), p.officerId());
            }
        }
        for (Map.Entry<TroopType, Integer> e : hurt.entrySet()) {
            if (e.getValue() <= 0) {
                continue;
            }
            FormationSlot slot = army.slots().stream().filter(s -> s.troop() == e.getKey() && s.men() > 0)
                .findFirst().orElse(army.slots().get(0));
            slot.setWounded(slot.wounded() + e.getValue());
        }
        if (army.captain(SlotId.VANGUARD) == null) {
            army.setCaptain(SlotId.VANGUARD, army.generalId());
        }
        City pay = campaign.city(army.payCityId());
        pay.setGold(pay.gold() - REFORM_GOLD);
        army.setFatigue(Math.min(100, army.fatigue() + 2));
        campaign.log(campaign.bannerText(army) + "字旗布阵，耗金 " + REFORM_GOLD + "。");
    }

    private static SplitOrder defaultSplitOrder(Army army, String generalId, int men) {
        int total = Math.max(1, army.men());
        EnumMap<TroopType, Integer> give = new EnumMap<>(TroopType.class);
        int got = 0;
        List<TroopType> types = new ArrayList<>();
        for (TroopType t : TroopType.values()) {
            int have = 0;
            for (FormationSlot s : army.slots()) {
                if (s.troop() == t) {
                    have += s.men();
                }
            }
            if (have <= 0) {
                continue;
            }
            int take = have * men / total;
            give.put(t, take);
            got += take;
            types.add(t);
        }
        int diff = men - got;
        for (TroopType t : types) {
            if (diff == 0) {
                break;
            }
            int have = 0;
            for (FormationSlot s : army.slots()) {
                if (s.troop() == t) {
                    have += s.men();
                }
            }
            int room = diff > 0 ? have - give.get(t) : give.get(t);
            if (room <= 0) {
                continue;
            }
            int step = Math.min(room, Math.abs(diff));
            give.put(t, give.get(t) + (diff > 0 ? step : -step));
            diff += diff > 0 ? -step : step;
        }
        give.entrySet().removeIf(e -> e.getValue() <= 0);
        return new SplitOrder(generalId, null, List.of(), List.of(), army.formation(),
            layout(army.formation(), give), null, null);
    }

    private static int defaultSplitFood(Army army, int men) {
        return army.men() <= 0 ? 0 : army.food() * men / army.men();
    }

    private static Engines defaultSplitEngines(Army army, int men) {
        int total = Math.max(1, army.men());
        Engines gear = army.engines();
        return new Engines(gear.ram() * men / total, gear.tower() * men / total, gear.catapult() * men / total);
    }

    private static EnumMap<TroopType, Integer> troopStock(Army army) {
        EnumMap<TroopType, Integer> m = new EnumMap<>(TroopType.class);
        for (FormationSlot s : army.slots()) {
            m.merge(s.troop(), s.men(), Integer::sum);
        }
        return m;
    }

    private static int troopWounded(Army army, TroopType troop) {
        int n = 0;
        for (FormationSlot s : army.slots()) {
            if (s.troop() == troop) {
                n += s.wounded();
            }
        }
        return n;
    }

    private static void deductTroop(Army army, TroopType troop, int men, int wounded) {
        int left = men;
        int hurt = wounded;
        for (FormationSlot s : army.slots()) {
            if (s.troop() != troop || left <= 0) {
                continue;
            }
            int take = Math.min(s.men(), left);
            s.setMen(s.men() - take);
            left -= take;
            int drop = Math.min(s.wounded(), hurt);
            s.setWounded(s.wounded() - drop);
            hurt -= drop;
        }
        if (hurt > 0) {
            for (FormationSlot s : army.slots()) {
                if (s.troop() != troop) {
                    continue;
                }
                int drop = Math.min(s.wounded(), hurt);
                s.setWounded(s.wounded() - drop);
                hurt -= drop;
            }
        }
    }

    private static List<String> allVanOfficers(SplitOrder order) {
        List<String> all = new ArrayList<>();
        all.add(order.generalId());
        if (order.strategistId() != null) {
            all.add(order.strategistId());
        }
        all.addAll(order.lieutenantIds());
        all.addAll(order.retinueIds());
        return all;
    }

    private static boolean engaged(Campaign campaign, Army army) {
        for (Army o : campaign.armies()) {
            if (campaign.hostile(army.factionId(), o.factionId()) && HexMath.distance(o.hex(), army.hex()) == 1) {
                return true;
            }
        }
        for (City c : campaign.cities()) {
            if (campaign.hostile(army.factionId(), c.factionId()) && HexMath.distance(c.hex(), army.hex()) == 1) {
                return true;
            }
        }
        return false;
    }

    /** 不能合兵的原因；可以则为空。join 并入 keep。 */
    public static Optional<String> mergeBlocker(Campaign campaign, Army keep, Army join) {
        if (keep.id().equals(join.id())) {
            return Optional.of("不能与自己合兵");
        }
        if (!keep.factionId().equals(join.factionId())) {
            return Optional.of("只能与己方部队合兵");
        }
        if (keep.status() == ArmyStatus.RETREATING || join.status() == ArmyStatus.RETREATING) {
            return Optional.of("撤退中的部队不能合兵");
        }
        if (HexMath.distance(keep.hex(), join.hex()) > 1) {
            return Optional.of("两军须同格或相邻");
        }
        int cap = CombatStats.leadCap(campaign.officer(keep.generalId()).stats().lead());
        if (keep.men() + join.men() > cap) {
            return Optional.of("超过主将带兵上限 " + cap);
        }
        return Optional.empty();
    }

    /** 把 join 并入 keep，join 注销。 */
    public static void merge(Campaign campaign, Army keep, Army join) {
        String err = mergeBlocker(campaign, keep, join).orElse(null);
        if (err != null) {
            throw new IllegalStateException(err);
        }
        int menA = keep.men();
        int menB = join.men();
        int men = menA + menB;
        if (men > 0) {
            keep.setTraining((keep.training() * menA + join.training() * menB) / men);
            keep.setMorale((keep.morale() * menA + join.morale() * menB) / men);
            keep.setFatigue((keep.fatigue() * menA + join.fatigue() * menB) / men);
        }
        EnumMap<TroopType, Integer> ready = new EnumMap<>(TroopType.class);
        EnumMap<TroopType, Integer> hurt = new EnumMap<>(TroopType.class);
        collect(keep, ready, hurt);
        collect(join, ready, hurt);
        fill(keep, ready, hurt);
        keep.setFood(keep.food() + join.food());
        keep.setEngines(new Engines(
            keep.engines().ram() + join.engines().ram(),
            keep.engines().tower() + join.engines().tower(),
            keep.engines().catapult() + join.engines().catapult()));
        keep.setInitialMen(keep.men());
        for (Officer o : campaign.officers()) {
            if (!join.id().equals(o.armyId())) {
                continue;
            }
            o.placeInArmy(keep.id(), OfficerRole.RETINUE);
            if (!keep.retinueIds().contains(o.id()) && !o.id().equals(keep.generalId())
                && !o.id().equals(keep.strategistId()) && !keep.lieutenantIds().contains(o.id())) {
                keep.retinueIds().add(o.id());
            }
        }
        join.setStatus(ArmyStatus.DISBANDED);
        join.slots().forEach(s -> {
            s.setMen(0);
            s.setWounded(0);
        });
        join.setFood(0);
        join.setEngines(Engines.NONE);
        if (keep.mission() != null && keep.mission().kind() == Mission.MissionKind.FOLLOW
            && join.id().equals(keep.mission().targetArmy())) {
            keep.setMission(null);
            keep.setStatus(ArmyStatus.CAMP);
        }
        campaign.log(campaign.bannerText(join) + "字旗并入" + campaign.bannerText(keep) + "字旗，现有 " + keep.men() + " 人。");
    }

    private static void collect(Army army, EnumMap<TroopType, Integer> ready, EnumMap<TroopType, Integer> hurt) {
        for (FormationSlot s : army.slots()) {
            ready.merge(s.troop(), s.men(), Integer::sum);
            hurt.merge(s.troop(), s.wounded(), Integer::sum);
        }
    }

    private static void fill(Army army, EnumMap<TroopType, Integer> ready, EnumMap<TroopType, Integer> hurt) {
        for (FormationSlot s : army.slots()) {
            s.setMen(0);
            s.setWounded(0);
        }
        for (SlotPlan p : layout(army.formation(), ready)) {
            FormationSlot slot = army.slot(p.slot());
            slot.setTroop(p.troop());
            slot.setMen(p.men());
        }
        for (Map.Entry<TroopType, Integer> e : hurt.entrySet()) {
            if (e.getValue() <= 0) {
                continue;
            }
            FormationSlot slot = army.slots().stream().filter(s -> s.troop() == e.getKey() && s.men() > 0)
                .findFirst().orElse(army.slots().get(0));
            slot.setWounded(slot.wounded() + e.getValue());
        }
    }

    private static void rebuild(Army army) {
        EnumMap<TroopType, Integer> ready = new EnumMap<>(TroopType.class);
        EnumMap<TroopType, Integer> hurt = new EnumMap<>(TroopType.class);
        collect(army, ready, hurt);
        fill(army, ready, hurt);
    }
}