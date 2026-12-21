package com.jianghan.fengyun.sim.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.Formation;
import com.jianghan.fengyun.sim.army.SlotId;
import com.jianghan.fengyun.sim.army.SlotPlan;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

class DuelEventTest {

    @Test
    void duelReturnsStructuredResult() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        City home = campaign.city("xiaopei");
        Officer general = campaign.officersIn(home.id()).stream()
            .filter(o -> !o.id().equals(home.governorId()))
            .max(Comparator.comparingInt(o -> o.stats().lead())).orElseThrow();
        Hex stand = HexMath.neighbors(home.hex()).stream()
            .filter(h -> campaign.map().contains(h) && Armies.passable(campaign, h)
                && campaign.cityAt(h).isEmpty() && !campaign.map().sailable(h))
            .findFirst().orElseThrow();
        Army army = Armies.sortie(campaign, new Armies.Sortie(home.id(), general.id(), null, List.of(), List.of(),
            Formation.BALANCED, List.of(new SlotPlan(SlotId.VANGUARD, TroopType.INFANTRY, 800)),
            600, stand, null));
        City foeHome = campaign.city("xiapi");
        Officer foe = campaign.officersIn(foeHome.id()).stream()
            .filter(o -> !o.id().equals(foeHome.governorId()))
            .findFirst().orElse(campaign.officer(foeHome.governorId()));
        Hex foeStand = HexMath.neighbors(army.hex()).stream()
            .filter(h -> campaign.map().contains(h) && Armies.passable(campaign, h)
                && campaign.cityAt(h).isEmpty() && campaign.armyAt(h).isEmpty() && !campaign.map().sailable(h))
            .findFirst().orElseThrow();
        Army enemy = new Army(campaign.nextArmyId(), JianghanScenario.TAOQIAN, foeHome.id(), foeStand,
            Formation.BALANCED, foe.id());
        enemy.slots().add(new com.jianghan.fengyun.sim.army.FormationSlot(SlotId.VANGUARD, TroopType.INFANTRY, 800, 0));
        enemy.setInitialMen(800);
        foe.placeInArmy(enemy.id(), com.jianghan.fengyun.sim.officer.OfficerRole.GENERAL);
        campaign.addArmy(enemy);
        Duel.Result result = Duel.resolve(campaign, army, enemy);
        assertNotNull(result);
        assertEquals(army.id(), result.armyA());
        assertEquals(enemy.id(), result.armyB());
        assertTrue(result.winnerId().equals(result.officerA()) || result.winnerId().equals(result.officerB()));
        assertTrue(result.text().contains("单挑"));
        assertTrue(result.tauntA().contains("："));
        assertTrue(result.tauntB().contains("："));
    }
}
