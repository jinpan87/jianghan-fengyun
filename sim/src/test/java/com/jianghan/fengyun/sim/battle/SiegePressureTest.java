package com.jianghan.fengyun.sim.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.Formation;
import com.jianghan.fengyun.sim.army.Marching;
import com.jianghan.fengyun.sim.army.Mission;
import com.jianghan.fengyun.sim.army.SlotId;
import com.jianghan.fengyun.sim.army.SlotPlan;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.Facility;
import com.jianghan.fengyun.sim.economy.FacilityWork;
import com.jianghan.fengyun.sim.economy.Supervision;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

class SiegePressureTest {

    private final Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
    private final City home = campaign.city("xiaopei");
    private final City enemy = campaign.city("puyang");

    private Army sortie(City from, Hex target, Mission mission, int men) {
        Officer general = campaign.officersIn(from.id()).stream().filter(o -> !o.id().equals(from.governorId()))
            .max(Comparator.comparingInt(o -> o.stats().lead())).orElseThrow();
        var s = new Armies.Sortie(from.id(), general.id(), null, List.of(), List.of(), Formation.BALANCED,
            List.of(new SlotPlan(SlotId.VANGUARD, TroopType.INFANTRY, men)), 4000, target, mission);
        return Armies.sortie(campaign, s);
    }

    private void runDecade() {
        WarRunner r = new WarRunner(campaign);
        while (r.hasNext()) {
            r.next();
        }
    }

    private Hex freeLandNear(Hex center, int min, int max, java.util.function.Predicate<Hex> extra) {
        for (int r = min; r <= max; r++) {
            for (int dq = -r; dq <= r; dq++) {
                for (int dr = -r; dr <= r; dr++) {
                    Hex h = new Hex(center.q() + dq, center.r() + dr);
                    if (HexMath.distance(center, h) != r || !campaign.map().contains(h)) {
                        continue;
                    }
                    if (Marching.baseEnterCost(campaign.map().terrainAt(h)) == Marching.BLOCKED
                        || campaign.cityAt(h).isPresent()
                        || campaign.map().terrainAt(h) == com.jianghan.fengyun.sim.world.Terrain.RIVER) {
                        continue;
                    }
                    if (extra.test(h)) {
                        return h;
                    }
                }
            }
        }
        throw new IllegalStateException("找不到合适的格");
    }

    private void marchUntilAdjacent(Army army, City city) {
        for (int i = 0; i < 8 && army.active() && HexMath.distance(army.hex(), city.hex()) > 1; i++) {
            runDecade();
        }
        assertTrue(army.active() && HexMath.distance(army.hex(), city.hex()) <= 1, "部队应到达城下");
    }

    @Test
    void wallZeroCapturesEvenWhenGarrisonHolds() {
        enemy.setWall(0);
        enemy.setMorale(80);
        assertTrue(enemy.pool().totalReady() > 0);
        Army army = sortie(home, enemy.hex(), Mission.attackCity(enemy.hex(), Mission.CityStance.ASSAULT), 2500);
        boolean captured = false;
        for (int i = 0; i < 8 && !captured; i++) {
            WarRunner r = new WarRunner(campaign);
            while (r.hasNext()) {
                if (r.next() instanceof WarEvent.Capture) {
                    captured = true;
                }
            }
        }
        assertTrue(captured, "城墙为 0 且有相邻敌军时应占领");
        assertEquals(JianghanScenario.LIU, campaign.city("puyang").factionId());
        assertFalse(army.active());
    }

    @Test
    void emptyGarrisonCapturesEvenWhenWallStands() {
        for (TroopType t : TroopType.values()) {
            enemy.pool().setReady(t, 0);
        }
        int wall = enemy.wall();
        assertTrue(wall > 0);
        sortie(home, enemy.hex(), Mission.attackCity(enemy.hex(), Mission.CityStance.ASSAULT), 2500);
        boolean captured = false;
        for (int i = 0; i < 8 && !captured; i++) {
            WarRunner r = new WarRunner(campaign);
            while (r.hasNext()) {
                if (r.next() instanceof WarEvent.Capture) {
                    captured = true;
                }
            }
        }
        assertTrue(captured, "守军可战兵为 0 且有相邻敌军时应占领");
        assertEquals(JianghanScenario.LIU, campaign.city("puyang").factionId());
    }

    @Test
    void wallDoesNotRepairWhileUnderAttack() {
        Hex gate = freeLandNear(home.hex(), 1, 1, h -> true);
        Army foe = sortie(enemy, gate, Mission.moveTo(gate), 2000);
        marchUntilAdjacent(foe, home);
        Officer mason = campaign.officersIn(home.id()).stream()
            .filter(o -> !o.id().equals(home.governorId())).findFirst().orElseThrow();
        Supervision.assign(campaign, home, Facility.TOWER, mason);
        home.setWall(400);
        assertEquals("遭攻击或包围，不能修城", FacilityWork.idleReason(campaign, home, Facility.TOWER).orElseThrow());
        FacilityWork.resolve(campaign, home);
        assertEquals(400, home.wall(), "城下有战事时城墙不能修复");
        int wall = home.wall();
        runDecade();
        assertTrue(home.wall() < wall, "遭攻击时城墙应继续下降");
    }

    @Test
    void invasionDrainsFoodAndLoyalty() {
        Hex land = freeLandNear(home.hex(), 2, 6, h -> campaign.territory().cityAt(h)
            .map(home.id()::equals).orElse(false));
        Army foe = sortie(enemy, land, Mission.moveTo(land), 2000);
        boolean arrived = false;
        for (int i = 0; i < 8 && !arrived; i++) {
            runDecade();
            arrived = foe.active() && campaign.territory().cityAt(foe.hex()).map(home.id()::equals).orElse(false);
        }
        assertTrue(arrived, "敌军应进入江陵所属领地");
        int food = home.food();
        int loyalty = home.loyalty();
        runDecade();
        assertTrue(home.food() < food, "敌军进入江陵所属领地后，该城粮食应减少");
        assertTrue(home.loyalty() < loyalty, "领地被侵时民心应下降");
    }
}
