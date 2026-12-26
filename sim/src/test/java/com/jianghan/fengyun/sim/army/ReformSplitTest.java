package com.jianghan.fengyun.sim.army;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReformSplitTest {

    private final Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);

    @Test
    void splitKeepsChosenSlotsAndOriginalGeneral() {
        Army army = mixedArmy(3000);
        String vanLead = Armies.officersOf(campaign, army).stream()
            .map(Officer::id).filter(id -> !id.equals(army.generalId())).findFirst().orElseThrow();
        int food = army.food();
        var order = new Armies.SplitOrder(vanLead, null, List.of(), List.of(), Formation.WEDGE,
            List.of(
                new SlotPlan(SlotId.VANGUARD, TroopType.CAVALRY, 400),
                new SlotPlan(SlotId.REAR, TroopType.ARCHER, 600)
            ), null, null);
        assertTrue(Armies.splitBlocker(campaign, army, order).isEmpty(),
            Armies.splitBlocker(campaign, army, order).orElse(""));
        Army van = Armies.split(campaign, army, order);
        assertEquals(vanLead, van.generalId());
        assertEquals(Formation.WEDGE, van.formation());
        assertEquals(400, van.slot(SlotId.VANGUARD).men());
        assertEquals(TroopType.CAVALRY, van.slot(SlotId.VANGUARD).troop());
        assertEquals(600, van.slot(SlotId.REAR).men());
        assertEquals(2000, army.men());
        assertEquals(3000, army.men() + van.men());
        assertEquals(food, army.food() + van.food());
        assertTrue(army.generalId() != null && !army.generalId().equals(vanLead));
    }

    @Test
    void reformRearrangesWithoutChangingTroopCounts() {
        Army army = mixedArmy(2400);
        City pay = campaign.city(army.payCityId());
        pay.setGold(200);
        int gold = pay.gold();
        int fatigue = army.fatigue();
        java.util.EnumMap<TroopType, Integer> counts = new java.util.EnumMap<>(TroopType.class);
        for (FormationSlot s : army.slots()) {
            counts.merge(s.troop(), s.men(), Integer::sum);
        }
        int infantry = counts.getOrDefault(TroopType.INFANTRY, 0);
        assertTrue(Armies.reformBlocker(campaign, army).isEmpty(),
            Armies.reformBlocker(campaign, army).orElse("") + " counts=" + counts);
        Armies.reform(campaign, army, Formation.CRANE, Armies.layout(Formation.CRANE, counts));
        assertEquals(Formation.CRANE, army.formation());
        assertEquals(2400, army.men());
        assertEquals(gold - Armies.REFORM_GOLD, pay.gold());
        assertEquals(fatigue + 2, army.fatigue());
        assertEquals(infantry, army.slot(SlotId.CENTER).men());
    }

    private Army mixedArmy(int men) {
        City from = campaign.city("xiaopei");
        from.pool().setReady(TroopType.INFANTRY, 4000);
        from.pool().setReady(TroopType.SPEAR, 2000);
        from.pool().setReady(TroopType.CAVALRY, 2000);
        from.pool().setReady(TroopType.ARCHER, 2000);
        from.setFood(20_000);
        Officer general = campaign.officersIn(from.id()).stream()
            .filter(o -> !o.id().equals(from.governorId()))
            .max(Comparator.comparingInt(o -> o.stats().lead())).orElseThrow();
        List<String> rest = campaign.officersIn(from.id()).stream()
            .filter(o -> !o.id().equals(general.id()) && !o.id().equals(from.governorId()))
            .map(Officer::id).limit(2).toList();
        Hex target = HexMath.neighbors(from.hex()).stream()
            .filter(h -> campaign.map().contains(h) && campaign.cityAt(h).isEmpty() && Armies.passable(campaign, h))
            .findFirst().orElseThrow();
        int inf = men * 4 / 10;
        int spear = men * 2 / 10;
        int cav = men * 2 / 10;
        int arc = men - inf - spear - cav;
        return Armies.sortie(campaign, new Armies.Sortie(from.id(), general.id(),
            rest.isEmpty() ? null : rest.get(0), rest.size() < 2 ? List.of() : List.of(rest.get(1)), List.of(),
            Formation.BALANCED, List.of(
                new SlotPlan(SlotId.VANGUARD, TroopType.INFANTRY, inf),
                new SlotPlan(SlotId.LEFT, TroopType.SPEAR, spear),
                new SlotPlan(SlotId.RIGHT, TroopType.CAVALRY, cav),
                new SlotPlan(SlotId.REAR, TroopType.ARCHER, arc)
            ), 4000, target, Mission.moveTo(target)));
    }
}
