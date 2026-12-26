package com.jianghan.fengyun.sim.ai;

import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.ArmyStatus;
import com.jianghan.fengyun.sim.army.CombatStats;
import com.jianghan.fengyun.sim.army.Formation;
import com.jianghan.fengyun.sim.army.Mission;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.CityAction;
import com.jianghan.fengyun.sim.city.CityActions;
import com.jianghan.fengyun.sim.city.Facility;
import com.jianghan.fengyun.sim.economy.FacilityWork;
import com.jianghan.fengyun.sim.economy.Supervision;
import com.jianghan.fengyun.sim.faction.Faction;
import com.jianghan.fengyun.sim.faction.Personality;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.HexMath;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 电脑势力的旬令：先发展内政，够兵就向最近的敌城出征，已在外的军队继续奔最近的敌城。
 * 出征条件来自原型 ai.ts：留守 4000 人，余下可动兵力 ≥ 1500 才出。
 * 出征范围与民心门槛按君主性格，见设计书第 32 节。
 */
public final class AiPlanner {

    private static final int RESERVE = 4_000;
    private static final int MIN_FORCE = 1_500;
    /** 建国最早的旬序。 */
    private static final int FOUND_DECADE = 4;
    private static final int MAX_FIELD_ARMIES = 4;

    private AiPlanner() {
    }

    /** 给所有电脑势力下旬令；在玩家点「结束战略」时调用。 */
    public static void plan(Campaign campaign) {
        for (Faction f : campaign.factions()) {
            if (!f.isPlayer()) {
                planFaction(campaign, f);
            }
        }
    }

    private static void planFaction(Campaign campaign, Faction faction) {
        List<City> mine = campaign.citiesOf(faction.id());
        if (mine.isEmpty()) {
            return;
        }
        if (!campaign.isFounded(faction.id()) && campaign.decade() >= FOUND_DECADE) {
            for (City c : mine) {
                if (CityActions.blocker(campaign, c, CityAction.FOUND, false).isEmpty()) {
                    CityActions.perform(campaign, c, CityAction.FOUND, false);
                    break;
                }
            }
        }
        considerSurrender(campaign, faction);
        if (campaign.citiesOf(faction.id()).isEmpty()) {
            return;
        }
        for (City city : campaign.citiesOf(faction.id())) {
            sortie(campaign, faction, city);
            develop(campaign, city);
        }
        mergeNearby(campaign, faction);
        splitVan(campaign, faction);
        for (Army a : List.copyOf(campaign.armies())) {
            if (a.factionId().equals(faction.id())) {
                redirect(campaign, a);
            }
        }
    }

    /** 相邻且不是跟进关系的己方部队，把较少的并入较多的。 */
    private static void mergeNearby(Campaign campaign, Faction faction) {
        boolean merged = true;
        while (merged) {
            merged = false;
            List<Army> mine = campaign.armies().stream().filter(a -> a.factionId().equals(faction.id())).toList();
            outer:
            for (int i = 0; i < mine.size(); i++) {
                for (int j = i + 1; j < mine.size(); j++) {
                    Army a = mine.get(i);
                    Army b = mine.get(j);
                    if (followingEachOther(a, b) || HexMath.distance(a.hex(), b.hex()) > 1) {
                        continue;
                    }
                    Army keep = a.men() >= b.men() ? a : b;
                    Army join = keep == a ? b : a;
                    if (Armies.mergeBlocker(campaign, keep, join).isEmpty()) {
                        Armies.merge(campaign, keep, join);
                        merged = true;
                        break outer;
                    }
                }
            }
        }
    }

    private static boolean followingEachOther(Army a, Army b) {
        return follows(a, b) || follows(b, a);
    }

    private static boolean follows(Army a, Army b) {
        return a.mission() != null && a.mission().kind() == Mission.MissionKind.FOLLOW
            && b.id().equals(a.mission().targetArmy());
    }

    /** 近敌且兵力足够时分出先头，大军改为跟进。 */
    private static void splitVan(Campaign campaign, Faction faction) {
        for (Army a : List.copyOf(campaign.armies())) {
            if (!a.factionId().equals(faction.id()) || a.men() < 4_000 || a.status() == ArmyStatus.RETREATING) {
                continue;
            }
            boolean friendNear = campaign.armies().stream().anyMatch(o -> o != a
                && o.factionId().equals(faction.id()) && HexMath.distance(o.hex(), a.hex()) <= 1);
            if (friendNear) {
                continue;
            }
            City foe = nearestTarget(campaign, faction, a.hex());
            if (foe == null || HexMath.distance(a.hex(), foe.hex()) > 3) {
                continue;
            }
            Officer vanLead = Armies.officersOf(campaign, a).stream()
                .filter(o -> !o.id().equals(a.generalId()))
                .max(Comparator.comparingInt(o -> o.stats().lead()))
                .orElse(null);
            if (vanLead == null) {
                continue;
            }
            int men = Math.max(Armies.MIN_SPLIT, a.men() * 3 / 10);
            if (a.men() - men < Armies.MIN_SPLIT || Armies.splitBlocker(campaign, a, vanLead.id(), men).isPresent()) {
                continue;
            }
            java.util.EnumMap<com.jianghan.fengyun.sim.army.TroopType, Integer> give =
                new java.util.EnumMap<>(com.jianghan.fengyun.sim.army.TroopType.class);
            int total = Math.max(1, a.men());
            int got = 0;
            for (com.jianghan.fengyun.sim.army.TroopType t : com.jianghan.fengyun.sim.army.TroopType.values()) {
                int have = 0;
                for (var slot : a.slots()) {
                    if (slot.troop() == t) {
                        have += slot.men();
                    }
                }
                int take = have * men / total;
                if (take > 0) {
                    give.put(t, take);
                    got += take;
                }
            }
            if (got < men) {
                for (var slot : a.slots()) {
                    if (got >= men) {
                        break;
                    }
                    int extra = Math.min(slot.men() - give.getOrDefault(slot.troop(), 0), men - got);
                    if (extra > 0) {
                        give.merge(slot.troop(), extra, Integer::sum);
                        got += extra;
                    }
                }
            }
            var order = new Armies.SplitOrder(vanLead.id(), null, java.util.List.of(), java.util.List.of(),
                com.jianghan.fengyun.sim.army.Formation.BALANCED, Armies.layout(
                    com.jianghan.fengyun.sim.army.Formation.BALANCED, give), null, null);
            if (Armies.splitBlocker(campaign, a, order).isPresent()) {
                continue;
            }
            Army van = Armies.split(campaign, a, order);
            Army enemy = campaign.armies().stream()
                .filter(o -> campaign.hostile(faction.id(), o.factionId()) && HexMath.distance(o.hex(), van.hex()) <= 2)
                .findFirst().orElse(null);
            if (enemy != null) {
                Armies.order(campaign, van, Mission.attackArmy(enemy.id(), enemy.hex(), Mission.ArmyStance.ANNIHILATE));
            } else {
                Armies.order(campaign, van, Mission.attackCity(foe.hex(), Mission.CityStance.ASSAULT));
            }
            Armies.order(campaign, a, Mission.follow(van.id(), van.hex()));
        }
    }

    private static void develop(Campaign campaign, City city) {
        city.setRecruiting(city.gold() > 1_200 && city.food() > 2_000
            && city.pool().total() < city.garrisonCap() * 0.8);
        // 设施监管：空缺的设施派对应岗位分最高的空闲武将，旬末自动办事
        for (Facility fac : Facility.values()) {
            if (Supervision.supervisor(campaign, city, fac).isPresent()) {
                continue;
            }
            campaign.officersIn(city.id()).stream()
                .filter(o -> !o.isCaptured() && o.factionId().equals(city.factionId())
                    && Supervision.facilityOf(campaign, city, o) == null)
                .max(Comparator.comparingDouble(o -> FacilityWork.score(fac, o)))
                .ifPresent(o -> Supervision.assign(campaign, city, fac, o));
        }
    }

    private static void sortie(Campaign campaign, Faction faction, City city) {
        long fieldArmies = campaign.armies().stream().filter(a -> a.factionId().equals(faction.id())).count();
        if (fieldArmies >= MAX_FIELD_ARMIES) {
            return;
        }
        int fighting = city.pool().totalReady() - city.pool().ready(TroopType.SIEGE);
        if (fighting - RESERVE < MIN_FORCE) {
            return;
        }
        if (city.loyalty() < faction.personality().sortieLoyalty()) {
            return;
        }
        City target = nearestTarget(campaign, faction, city.hex());
        if (target == null) {
            return;
        }
        for (Army a : campaign.armies()) {
            if (campaign.hostile(faction.id(), a.factionId())
                && HexMath.distance(a.hex(), city.hex()) <= 4) {
                return; // 敌军压境，留兵自守
            }
        }
        List<Officer> pool = new ArrayList<>(campaign.officersIn(city.id()).stream()
            .filter(o -> !o.isCaptured() && o.factionId().equals(faction.id())).toList());
        if (pool.size() < 2) {
            return;
        }
        Officer governor = campaign.governorOf(city).orElse(null);
        Officer general = pool.stream().filter(o -> o != governor)
            .max(Comparator.comparingInt(o -> o.stats().lead())).orElse(null);
        if (general == null) {
            return;
        }
        pool.remove(general);
        Officer strategist = pool.stream().filter(o -> o != governor)
            .max(Comparator.comparingInt(o -> o.stats().intel())).orElse(null);
        if (strategist != null) {
            pool.remove(strategist);
        }
        List<String> lieutenants = pool.stream().filter(o -> o != governor)
            .sorted(Comparator.comparingInt((Officer o) -> o.stats().lead()).reversed())
            .limit(2).map(Officer::id).toList();

        int spare = fighting - RESERVE;
        Map<TroopType, Integer> troops = new EnumMap<>(TroopType.class);
        troops.put(TroopType.INFANTRY, Math.min(city.pool().ready(TroopType.INFANTRY), (int) (spare * 0.4)));
        troops.put(TroopType.SPEAR, Math.min(city.pool().ready(TroopType.SPEAR), (int) (spare * 0.25)));
        troops.put(TroopType.CAVALRY, Math.min(city.pool().ready(TroopType.CAVALRY), (int) (spare * 0.2)));
        troops.put(TroopType.ARCHER, Math.min(city.pool().ready(TroopType.ARCHER), (int) (spare * 0.15)));
        int total = troops.values().stream().mapToInt(Integer::intValue).sum();
        int cap = CombatStats.leadCap(general.stats().lead());
        if (total > cap) {
            double k = cap / (double) total;
            troops.replaceAll((t, n) -> (int) (n * k));
            total = troops.values().stream().mapToInt(Integer::intValue).sum();
        }
        if (total < MIN_FORCE) {
            return;
        }
        // 路程长短决定带多少粮：每格约 0.75 天，再留 10 天围城与回撤
        int days = (int) Math.ceil(HexMath.distance(city.hex(), target.hex()) * 0.75) + 10;
        int need = (int) Math.ceil(total / 100.0 * 1.2 * days);
        int food = Math.min(city.food() - 500, need);
        if (food < need * 0.7) {
            return;
        }
        Armies.Sortie order = new Armies.Sortie(city.id(), general.id(),
            strategist == null ? null : strategist.id(), lieutenants, List.of(),
            faction.personality() == Personality.NATION ? Formation.WEDGE : Formation.BALANCED, troops, food, target.hex());
        if (Armies.blocker(campaign, order).isEmpty()) {
            try {
                Armies.sortie(campaign, order);
            } catch (IllegalStateException ignored) {
                // 路线不通就不出
            }
        }
    }

    /** 没有任务的野外军队：统一州郡与统一地方先驱逐领地内的近处敌军，其余直取性格允许的最近敌城。 */
    private static void redirect(Campaign campaign, Army a) {
        if (a.status() == ArmyStatus.RETREATING || a.mission() != null) {
            return;
        }
        Faction faction = campaign.faction(a.factionId());
        if (faction.personality().guardsLand()) {
            Army intruder = campaign.armies().stream()
                .filter(o -> campaign.hostile(a.factionId(), o.factionId()) && HexMath.distance(o.hex(), a.hex()) <= 5)
                .min(Comparator.comparingInt(o -> HexMath.distance(o.hex(), a.hex()))).orElse(null);
            if (intruder != null && campaign.territory().factionAt(intruder.hex())
                .map(f -> f.equals(a.factionId())).orElse(false)) {
                Armies.order(campaign, a, Mission.attackArmy(intruder.id(), intruder.hex(), Mission.ArmyStance.EXPEL));
                return;
            }
        }
        City target = nearestTarget(campaign, faction, a.hex());
        if (target != null) {
            Armies.order(campaign, a, Mission.attackCity(target.hex(), Mission.CityStance.ASSAULT));
        }
    }

    /** 惨败后请降，或向惨败的对方劝降。 */
    private static void considerSurrender(Campaign campaign, Faction faction) {
        if (campaign.crushed(faction.id())) {
            String victor = campaign.crushVictor(faction.id());
            if (victor != null && campaign.hostile(faction.id(), victor)
                && !campaign.citiesOf(victor).isEmpty()) {
                if (campaign.faction(victor).isPlayer()) {
                    campaign.setPendingSurrender(victor, faction.id());
                    campaign.log(faction.name() + "遣使向" + campaign.faction(victor).name() + "请降。");
                } else if (com.jianghan.fengyun.sim.battle.Surrender.factionBlocker(campaign, victor, faction.id())
                    .isEmpty()) {
                    com.jianghan.fengyun.sim.battle.Surrender.acceptOffer(campaign, victor, faction.id());
                } else {
                    com.jianghan.fengyun.sim.battle.Surrender.acceptOffer(campaign, victor, faction.id());
                }
            }
            return;
        }
        for (Faction other : campaign.factions()) {
            if (other.id().equals(faction.id()) || !campaign.crushed(other.id())) {
                continue;
            }
            if (!campaign.hostile(faction.id(), other.id())) {
                continue;
            }
            if (other.isPlayer()) {
                campaign.setPendingSurrender(faction.id(), other.id());
                campaign.log(faction.name() + "劝" + other.name() + "投降。");
                return;
            }
            if (com.jianghan.fengyun.sim.battle.Surrender.factionBlocker(campaign, faction.id(), other.id()).isEmpty()) {
                try {
                    com.jianghan.fengyun.sim.battle.Surrender.faction(campaign, faction.id(), other.id());
                } catch (IllegalStateException ignored) {
                    // 本旬已经外交过则跳过
                }
                return;
            }
        }
    }

    public static City nearestTarget(Campaign campaign, Faction faction, com.jianghan.fengyun.sim.world.Hex from) {
        Set<String> owned = ownedProvinces(campaign, faction.id());
        return campaign.cities().stream()
            .filter(c -> campaign.hostile(faction.id(), c.factionId()))
            .filter(c -> faction.personality().allows(c.province(), owned))
            .min(Comparator.comparingInt(c -> HexMath.distance(from, c.hex())))
            .orElse(null);
    }

    static Set<String> ownedProvinces(Campaign campaign, String factionId) {
        Set<String> owned = new HashSet<>();
        for (City c : campaign.citiesOf(factionId)) {
            if (!c.province().isEmpty()) {
                owned.add(c.province());
            }
        }
        return owned;
    }
}