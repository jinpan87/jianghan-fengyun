package com.jianghan.fengyun.sim.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.Formation;
import com.jianghan.fengyun.sim.army.Mission;
import com.jianghan.fengyun.sim.army.SlotId;
import com.jianghan.fengyun.sim.army.SlotPlan;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

class CombatEngageTest {

    private final Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);

    @Test
    void frontContactHitsVanguardThenOverflows() {
        Army atk = fieldArmy(campaign.city("xiaopei"), 1800, TroopType.INFANTRY, SlotId.VANGUARD);
        Army def = fieldArmy(campaign.city("xiaopei"), 1800, TroopType.INFANTRY, SlotId.VANGUARD, atk.generalId());
        Hex[] pair = adjacentPair();
        place(atk, pair[0], pair[1]);
        place(def, pair[1], pair[0]);
        def.slot(SlotId.VANGUARD).setMen(1);
        def.slot(SlotId.CENTER).setTroop(TroopType.INFANTRY);
        def.slot(SlotId.CENTER).setMen(800);
        assertEquals(SlotId.VANGUARD, Combat.facingSlot(def, atk.hex()));
        int centerBefore = def.slot(SlotId.CENTER).men();
        Strike hit = Combat.fieldStrike(campaign, atk, def);
        assertEquals(0, def.slot(SlotId.VANGUARD).men());
        assertTrue(hit.applied() > 1, "前锋打穿后应继续打中军");
        assertTrue(def.slot(SlotId.CENTER).men() < centerBefore);
    }

    @Test
    void flankContactHitsTheWing() {
        Army atk = fieldArmy(campaign.city("xiaopei"), 1400, TroopType.INFANTRY, SlotId.VANGUARD);
        Army def = fieldArmy(campaign.city("xiaopei"), 1400, TroopType.SPEAR, SlotId.LEFT, atk.generalId());
        Hex[] pair = adjacentPair();
        place(def, pair[1], pair[0]);
        Hex flank = sideHex(def.hex(), pair[0]);
        place(atk, flank, def.hex());
        def.slot(SlotId.VANGUARD).setMen(0);
        def.slot(SlotId.LEFT).setTroop(TroopType.SPEAR);
        def.slot(SlotId.LEFT).setMen(700);
        def.slot(SlotId.RIGHT).setTroop(TroopType.CAVALRY);
        def.slot(SlotId.RIGHT).setMen(700);
        SlotId expect = Combat.facingSlot(def, atk.hex());
        assertTrue(expect == SlotId.LEFT || expect == SlotId.RIGHT, "侧面应打翼，实际 " + expect);
        int wingBefore = def.slot(expect).men();
        Combat.fieldStrike(campaign, atk, def);
        assertTrue(def.slot(expect).men() < wingBefore);
    }

    @Test
    void rearArchersVolleyAtDistanceTwo() {
        Army atk = fieldArmy(campaign.city("xiaopei"), 1200, TroopType.ARCHER, SlotId.REAR);
        Army def = fieldArmy(campaign.city("xiaopei"), 1200, TroopType.INFANTRY, SlotId.VANGUARD, atk.generalId());
        Hex[] pair = distanceTwo();
        place(atk, pair[0], pair[1]);
        place(def, pair[1], pair[0]);
        atk.slot(SlotId.REAR).setTroop(TroopType.ARCHER);
        atk.slot(SlotId.REAR).setMen(1200);
        int before = def.men();
        Strike hit = Combat.fieldVolley(campaign, atk, def);
        assertTrue(hit.applied() > 0);
        assertTrue(def.men() < before);
        assertEquals(SlotId.REAR, hit.attackerSlot());
    }

    @Test
    void adjacentArchersFightInMelee() {
        Army atk = fieldArmy(campaign.city("xiaopei"), 1000, TroopType.ARCHER, SlotId.REAR);
        Army def = fieldArmy(campaign.city("xiaopei"), 1000, TroopType.INFANTRY, SlotId.VANGUARD, atk.generalId());
        Hex[] pair = adjacentPair();
        place(atk, pair[0], pair[1]);
        place(def, pair[1], pair[0]);
        atk.slot(SlotId.REAR).setTroop(TroopType.ARCHER);
        atk.slot(SlotId.REAR).setMen(1000);
        Strike melee = Combat.fieldStrike(campaign, atk, def);
        Campaign other = JianghanScenario.create(JianghanScenario.LIU);
        Army atk2 = fieldArmy(other, other.city("xiaopei"), 1000, TroopType.ARCHER, SlotId.REAR);
        Army def2 = fieldArmy(other, other.city("xiaopei"), 1000, TroopType.INFANTRY, SlotId.VANGUARD, atk2.generalId());
        Hex[] far = distanceTwo(other);
        place(atk2, far[0], far[1]);
        place(def2, far[1], far[0]);
        atk2.slot(SlotId.REAR).setTroop(TroopType.ARCHER);
        atk2.slot(SlotId.REAR).setMen(1000);
        Strike ranged = Combat.fieldVolley(other, atk2, def2);
        assertTrue(ranged.applied() > melee.applied(), "远射不应吃近战 0.50");
    }

    private Army fieldArmy(City from, int men, TroopType troop, SlotId slot) {
        return fieldArmy(campaign, from, men, troop, slot, null);
    }

    private Army fieldArmy(City from, int men, TroopType troop, SlotId slot, String excludeGeneral) {
        return fieldArmy(campaign, from, men, troop, slot, excludeGeneral);
    }

    private Army fieldArmy(Campaign camp, City from, int men, TroopType troop, SlotId slot) {
        return fieldArmy(camp, from, men, troop, slot, null);
    }

    private Army fieldArmy(Campaign camp, City from, int men, TroopType troop, SlotId slot, String excludeGeneral) {
        Officer general = camp.officersIn(from.id()).stream()
            .filter(o -> !o.id().equals(from.governorId()))
            .filter(o -> excludeGeneral == null || !o.id().equals(excludeGeneral))
            .max(Comparator.comparingInt(o -> o.stats().lead())).orElseThrow();
        Hex target = HexMath.neighbors(from.hex()).stream()
            .filter(h -> camp.map().contains(h) && camp.cityAt(h).isEmpty())
            .findFirst().orElse(HexMath.neighbors(from.hex()).get(0));
        var order = new Armies.Sortie(from.id(), general.id(), null, List.of(), List.of(), Formation.BALANCED,
            List.of(new SlotPlan(slot, troop, men)), 2000, target, Mission.moveTo(target));
        return Armies.sortie(camp, order);
    }

    private void place(Army army, Hex at, Hex face) {
        army.setHex(at);
        army.setPath(List.of(at, face));
        army.setMission(Mission.moveTo(face));
        army.clearMarch();
    }

    private Hex[] adjacentPair() {
        return adjacentPair(campaign);
    }

    private Hex[] adjacentPair(Campaign camp) {
        Hex origin = camp.city("xiaopei").hex();
        for (Hex a : HexMath.neighbors(origin)) {
            if (!camp.map().contains(a) || camp.cityAt(a).isPresent() || !Armies.passable(camp, a)) {
                continue;
            }
            for (Hex b : HexMath.neighbors(a)) {
                if (!camp.map().contains(b) || camp.cityAt(b).isPresent() || !Armies.passable(camp, b)) {
                    continue;
                }
                if (HexMath.distance(a, b) == 1) {
                    return new Hex[] {a, b};
                }
            }
        }
        throw new IllegalStateException("找不到相邻空格");
    }

    private Hex sideHex(Hex defender, Hex front) {
        int facing = HexMath.direction(defender, front);
        for (Hex n : HexMath.neighbors(defender)) {
            if (!campaign.map().contains(n) || campaign.cityAt(n).isPresent() || !Armies.passable(campaign, n)) {
                continue;
            }
            int rel = HexMath.relative(facing, HexMath.direction(defender, n));
            if (rel == 1 || rel == 2 || rel == 4 || rel == 5) {
                return n;
            }
        }
        throw new IllegalStateException("找不到侧面空格");
    }

    private Hex[] distanceTwo() {
        return distanceTwo(campaign);
    }

    private Hex[] distanceTwo(Campaign camp) {
        Hex origin = camp.city("xiaopei").hex();
        for (int dq = -6; dq <= 6; dq++) {
            for (int dr = -6; dr <= 6; dr++) {
                Hex a = new Hex(origin.q() + dq, origin.r() + dr);
                if (!camp.map().contains(a) || camp.cityAt(a).isPresent() || !Armies.passable(camp, a)) {
                    continue;
                }
                for (int eq = -2; eq <= 2; eq++) {
                    for (int er = -2; er <= 2; er++) {
                        Hex b = new Hex(a.q() + eq, a.r() + er);
                        if (HexMath.distance(a, b) != 2 || !camp.map().contains(b)
                            || camp.cityAt(b).isPresent() || !Armies.passable(camp, b)) {
                            continue;
                        }
                        return new Hex[] {a, b};
                    }
                }
            }
        }
        throw new IllegalStateException("找不到距离 2 的空格");
    }
}
