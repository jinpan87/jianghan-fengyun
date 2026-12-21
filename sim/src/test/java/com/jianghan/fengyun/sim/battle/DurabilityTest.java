package com.jianghan.fengyun.sim.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.Formation;
import com.jianghan.fengyun.sim.army.Mission;
import com.jianghan.fengyun.sim.army.SlotId;
import com.jianghan.fengyun.sim.army.SlotPlan;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.army.WorkSite;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import com.jianghan.fengyun.sim.world.Terrain;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

class DurabilityTest {

    private final Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
    private final City home = campaign.city("xiaopei");

    @Test
    void finishedCampHasDurabilityAndFerryHasNone() {
        Hex spot = free(home.hex());
        Army army = sortie(spot, Mission.buildCamp(spot));
        for (int i = 0; i < 3 && !campaign.hasCamp(home.factionId(), spot); i++) {
            run();
        }
        WorkSite camp = campaign.siteAt(spot, WorkSite.Kind.CAMP).orElseThrow();
        assertEquals(200, camp.durability());
        assertEquals(200, camp.durabilityMax());

        WorkSite ferry = new WorkSite(WorkSite.Kind.FERRY, spot, home.factionId());
        ferry.markPaid();
        for (int i = 0; i < 4; i++) {
            ferry.addDay();
        }
        assertEquals(0, ferry.durabilityMax());
        assertEquals(0, ferry.durability());
        assertFalse(ferry.damage(30));
        assertTrue(army.active());
    }

    @Test
    void ferryWithoutCampCannotBeAStation() {
        Hex bank = free(home.hex());
        WorkSite ferry = new WorkSite(WorkSite.Kind.FERRY, bank, home.factionId());
        ferry.markPaid();
        for (int i = 0; i < 4; i++) {
            ferry.addDay();
        }
        campaign.sites().add(ferry);
        assertTrue(campaign.ferryCannotStation(bank));
        Hex stand = free(bank);
        Army army = sortie(stand, Mission.moveTo(stand));
        army.setHex(stand);
        army.setPath(List.of(stand));
        assertEquals("渡口不能屯兵", Armies.order(campaign, army, Mission.moveTo(bank)).orElseThrow());
    }

    @Test
    void fightLowersCampDurability() {
        Hex spot = free(home.hex());
        WorkSite camp = new WorkSite(WorkSite.Kind.CAMP, spot, home.factionId());
        camp.markPaid();
        camp.addDay();
        campaign.sites().add(camp);
        Army defender = sortie(spot, Mission.moveTo(spot));
        City foeCity = campaign.city("puyang");
        Hex beside = HexMath.neighbors(spot).stream()
            .filter(h -> campaign.map().contains(h) && campaign.armyAt(h).isEmpty()
                && campaign.cityAt(h).isEmpty()
                && campaign.map().terrainAt(h) != Terrain.RIVER
                && campaign.map().terrainAt(h) != Terrain.WATER
                && campaign.map().terrainAt(h) != Terrain.PEAK)
            .findFirst().orElseThrow();
        Officer general = campaign.officersIn(foeCity.id()).stream()
            .filter(o -> !o.id().equals(foeCity.governorId())).findFirst().orElseThrow();
        Army attacker = Armies.sortie(campaign, new Armies.Sortie(foeCity.id(), general.id(), null, List.of(), List.of(),
            Formation.BALANCED, List.of(new SlotPlan(SlotId.VANGUARD, TroopType.INFANTRY, 1800)), 3000,
            beside, Mission.moveTo(beside)));
        attacker.setHex(beside);
        attacker.setPath(List.of(beside));
        defender.setHex(spot);
        defender.setPath(List.of(spot));
        run();
        int left = campaign.siteAt(spot, WorkSite.Kind.CAMP).map(WorkSite::durability).orElse(0);
        assertTrue(left < 200, "交战后营垒耐久应下降");
        assertTrue(attacker.active());
    }

    private Army sortie(Hex target, Mission mission) {
        Officer general = campaign.officersIn(home.id()).stream().filter(o -> !o.id().equals(home.governorId()))
            .max(Comparator.comparingInt(o -> o.stats().lead())).orElseThrow();
        return Armies.sortie(campaign, new Armies.Sortie(home.id(), general.id(), null, List.of(), List.of(),
            Formation.BALANCED, List.of(new SlotPlan(SlotId.VANGUARD, TroopType.INFANTRY, 1600)), 3000, target, mission));
    }

    private Hex free(Hex center) {
        for (int r = 1; r <= 6; r++) {
            for (Hex n : ring(center, r)) {
                if (campaign.map().contains(n) && campaign.cityAt(n).isEmpty() && campaign.armyAt(n).isEmpty()
                    && campaign.map().terrainAt(n) != Terrain.RIVER && campaign.map().terrainAt(n) != Terrain.WATER
                    && campaign.map().terrainAt(n) != Terrain.PEAK && campaign.map().landmarkAt(n) == null) {
                    return n;
                }
            }
        }
        throw new IllegalStateException("无空地");
    }

    private static List<Hex> ring(Hex center, int radius) {
        java.util.ArrayList<Hex> out = new java.util.ArrayList<>();
        for (int dq = -radius; dq <= radius; dq++) {
            for (int dr = -radius; dr <= radius; dr++) {
                Hex h = new Hex(center.q() + dq, center.r() + dr);
                if (HexMath.distance(center, h) == radius) {
                    out.add(h);
                }
            }
        }
        return out;
    }

    private void run() {
        WarRunner r = new WarRunner(campaign);
        while (r.hasNext()) {
            r.next();
        }
    }
}
