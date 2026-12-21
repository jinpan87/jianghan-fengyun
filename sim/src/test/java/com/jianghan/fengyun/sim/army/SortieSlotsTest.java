package com.jianghan.fengyun.sim.army;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import java.util.List;
import org.junit.jupiter.api.Test;

class SortieSlotsTest {

    private final Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
    private final City city = campaign.city("xiaopei");

    private Officer general() {
        return campaign.officersIn(city.id()).stream().filter(o -> !o.id().equals(city.governorId()))
            .max(java.util.Comparator.comparingInt(o -> o.stats().lead())).orElseThrow();
    }

    private Armies.Sortie sortie(List<SlotPlan> slots) {
        return new Armies.Sortie(city.id(), general().id(), null, List.of(), List.of(), Formation.BALANCED,
            slots, 1000, campaign.city("xiapi").hex(), null);
    }

    @Test
    void anyTroopTypeCanFillAnySlotAndStockIsConserved() {
        int cav = city.pool().ready(TroopType.CAVALRY);
        int inf = city.pool().ready(TroopType.INFANTRY);
        var s = sortie(List.of(
            new SlotPlan(SlotId.VANGUARD, TroopType.CAVALRY, 800),
            new SlotPlan(SlotId.CENTER, TroopType.INFANTRY, 700),
            new SlotPlan(SlotId.REAR, TroopType.ARCHER, 300)));
        assertTrue(Armies.blocker(campaign, s).isEmpty(), Armies.blocker(campaign, s).orElse(""));
        Army a = Armies.sortie(campaign, s);
        assertEquals(TroopType.CAVALRY, a.slot(SlotId.VANGUARD).troop());
        assertEquals(800, a.slot(SlotId.VANGUARD).men());
        assertEquals(TroopType.INFANTRY, a.slot(SlotId.CENTER).troop());
        assertEquals(1800, a.men());
        assertEquals(cav - 800, city.pool().ready(TroopType.CAVALRY));
        assertEquals(inf - 700, city.pool().ready(TroopType.INFANTRY));
    }

    @Test
    void sameTypeInTwoSlotsCannotExceedStock() {
        int stock = city.pool().ready(TroopType.CAVALRY);
        var s = sortie(List.of(
            new SlotPlan(SlotId.VANGUARD, TroopType.CAVALRY, stock),
            new SlotPlan(SlotId.RIGHT, TroopType.CAVALRY, 100)));
        assertTrue(Armies.blocker(campaign, s).orElse("").contains("不足")
            || Armies.blocker(campaign, s).orElse("").contains("上限"));
    }

    @Test
    void duplicateSlotIsRejected() {
        var s = sortie(List.of(
            new SlotPlan(SlotId.VANGUARD, TroopType.INFANTRY, 100),
            new SlotPlan(SlotId.VANGUARD, TroopType.SPEAR, 100)));
        assertTrue(Armies.blocker(campaign, s).orElseThrow().contains("重复"));
    }

    @Test
    void totalAboveGeneralCapIsRejected() {
        int cap = CombatStats.leadCap(general().stats().lead());
        int stock = city.pool().ready(TroopType.INFANTRY);
        var s = sortie(List.of(new SlotPlan(SlotId.VANGUARD, TroopType.INFANTRY, Math.min(stock, cap + 500))));
        if (stock > cap) {
            assertTrue(Armies.blocker(campaign, s).orElseThrow().contains("上限"));
        }
    }

    @Test
    void defaultMissionIsAttackCityForEnemyCityTarget() {
        var s = sortie(List.of(new SlotPlan(SlotId.VANGUARD, TroopType.INFANTRY, 500)));
        Army a = Armies.sortie(campaign, s);
        assertEquals(Mission.MissionKind.ATTACK_CITY, a.mission().kind());
    }
}