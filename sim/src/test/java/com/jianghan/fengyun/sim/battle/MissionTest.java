package com.jianghan.fengyun.sim.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.Formation;
import com.jianghan.fengyun.sim.army.Marching;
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
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

class MissionTest {

    private final Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
    private final City home = campaign.city("xiaopei");
    private final City enemy = campaign.city("puyang");

    private Army sortie(City from, Hex target, Mission mission, int men) {
        Officer general = campaign.officersIn(from.id()).stream().filter(o -> !o.id().equals(from.governorId()))
            .max(Comparator.comparingInt(o -> o.stats().lead())).orElseThrow();
        var s = new Armies.Sortie(from.id(), general.id(), null, List.of(), List.of(), Formation.BALANCED,
            List.of(new SlotPlan(SlotId.VANGUARD, TroopType.INFANTRY, men)), 3000, target, mission);
        return Armies.sortie(campaign, s);
    }

    private List<WarEvent> runDecade() {
        WarRunner r = new WarRunner(campaign);
        var all = new java.util.ArrayList<WarEvent>();
        while (r.hasNext()) {
            all.add(r.next());
        }
        return all;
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
                        || campaign.cityAt(h).isPresent() || campaign.map().terrainAt(h) == com.jianghan.fengyun.sim.world.Terrain.RIVER) {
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

    @Test
    void campIsBuiltInOneDayAndCostsGoldAndFood() {
        Hex spot = freeLandNear(home.hex(), 2, 3, h -> true);
        int gold = home.gold();
        Army a = sortie(home, spot, Mission.buildCamp(spot), 1500);
        int foodBefore = a.food();
        for (int i = 0; i < 3 && !campaign.hasCamp(home.factionId(), spot); i++) {
            runDecade();
        }
        assertTrue(campaign.hasCamp(home.factionId(), spot), "营垒应建成");
        assertEquals(gold - 50, home.gold());
        assertTrue(a.food() <= foodBefore - 100);
        assertNull(a.mission(), "任务完成后清空");
    }

    @Test
    void ferryNeedsCampAndRiverbankAndTakesFourDays() {
        City riverCity = campaign.city("lujiang");
        Hex bank = freeLandNear(riverCity.hex(), 1, 8, campaign::isRiverbank);
        Army a = sortie(riverCity, bank, Mission.buildCamp(bank), 1200);
        for (int i = 0; i < 4 && !campaign.hasCamp(riverCity.factionId(), bank); i++) {
            runDecade();
        }
        assertTrue(campaign.hasCamp(riverCity.factionId(), bank));
        assertTrue(Armies.order(campaign, a, Mission.buildFerry(bank)).isEmpty());
        int gold = riverCity.gold();
        runDecade();
        assertTrue(campaign.hasFerry(riverCity.factionId(), bank), "四天内应建成渡口");
        assertEquals(gold - 400, riverCity.gold());
        // 渡口让出岸入河更省
        Hex river = null;
        for (Hex n : HexMath.neighbors(bank)) {
            if (campaign.map().terrainAt(n) == com.jianghan.fengyun.sim.world.Terrain.RIVER
                && campaign.map().roadAt(n) == com.jianghan.fengyun.sim.world.RoadGrade.NONE) {
                river = n;
            }
        }
        if (river != null) {
            int plain = Marching.enterCost(campaign.map(), bank, river, List.of(TroopType.INFANTRY), false, false);
            int ferry = Marching.enterCost(campaign.map(), bank, river, List.of(TroopType.INFANTRY), false, true);
            assertTrue(ferry < plain);
        }
    }

    @Test
    void ferryRejectedWithoutCampOrOffTheRiver() {
        City riverCity = campaign.city("lujiang");
        Hex bank = freeLandNear(riverCity.hex(), 1, 8, campaign::isRiverbank);
        Army a = sortie(riverCity, bank, Mission.moveTo(bank), 1200);
        assertEquals("该格须先建成军营", Armies.order(campaign, a, Mission.buildFerry(bank)).orElseThrow());
        Hex inland = freeLandNear(riverCity.hex(), 2, 6, h -> !campaign.isRiverbank(h)
            && campaign.sites().stream().noneMatch(s -> s.hex().equals(h))
            && campaign.map().landmarkAt(h) == null);
        campaign.sites().add(fakeCamp(inland, riverCity.factionId()));
        assertEquals("渡口须建在大河岸边", Armies.order(campaign, a, Mission.buildFerry(inland)).orElseThrow());
    }

    private WorkSite fakeCamp(Hex h) {
        return fakeCamp(h, home.factionId());
    }

    private WorkSite fakeCamp(Hex h, String factionId) {
        WorkSite s = new WorkSite(WorkSite.Kind.CAMP, h, factionId);
        s.markPaid();
        s.addDay();
        return s;
    }

    @Test
    void besiegeDamagesMarketAndWall() {
        int wall = enemy.wall();
        int commerce = enemy.commerce();
        Army a = sortie(home, enemy.hex(), Mission.attackCity(enemy.hex(), Mission.CityStance.BESIEGE), 3000);
        for (int i = 0; i < 6 && HexMath.distance(a.hex(), enemy.hex()) > 1; i++) {
            runDecade();
        }
        assertTrue(HexMath.distance(a.hex(), enemy.hex()) <= 1, "围城军应到达城下");
        int wallAtGate = enemy.wall();
        int commerceAtGate = enemy.commerce();
        runDecade();
        if (campaign.city("puyang").factionId().equals(enemy.factionId())) {
            assertTrue(enemy.wall() < wallAtGate || enemy.wall() < wall, "围而不攻每日损坏城墙");
            assertTrue(enemy.commerce() < commerceAtGate || enemy.commerce() < commerce, "围而不攻每日损坏集市");
        }
    }

    @Test
    void assaultDamagesTheWall() {
        int wall = enemy.wall();
        sortie(home, enemy.hex(), Mission.attackCity(enemy.hex(), Mission.CityStance.ASSAULT), 3000);
        for (int i = 0; i < 6 && enemy.wall() == wall; i++) {
            runDecade();
        }
        assertTrue(enemy.wall() < wall);
    }

    @Test
    void expelStopsOnceTargetLeavesOurTerritory() {
        Army foe = sortie(enemy, freeLandNear(enemy.hex(), 3, 4, h -> true), Mission.moveTo(enemy.hex()), 1500);
        Army mine = sortie(home, freeLandNear(home.hex(), 2, 3, h -> true), Mission.moveTo(home.hex()), 1500);
        boolean foeInOurLand = campaign.territory().factionAt(foe.hex())
            .map(f -> f.equals(home.factionId())).orElse(false);
        assertTrue(Armies.order(campaign, mine, Mission.attackArmy(foe.id(), foe.hex(), Mission.ArmyStance.EXPEL))
            .isEmpty());
        if (!foeInOurLand) {
            runDecade();
            assertNull(mine.mission(), "目标不在我军领地，驱逐立即结束");
        } else {
            assertNotNull(mine.mission());
        }
    }

    @Test
    void defendHoldsGroundAndAnnihilateChases() {
        Hex spot = freeLandNear(enemy.hex(), 3, 4, h -> true);
        Army foe = sortie(enemy, spot, Mission.moveTo(spot), 2500);
        Army guard = sortie(home, freeLandNear(home.hex(), 2, 3, h -> true), Mission.moveTo(home.hex()), 1500);
        Hex post = guard.hex();
        assertTrue(Armies.order(campaign, guard, Mission.attackArmy(foe.id(), foe.hex(), Mission.ArmyStance.DEFEND))
            .isEmpty());
        for (int i = 0; i < 3; i++) {
            runDecade();
        }
        if (foe.active() && HexMath.distance(foe.hex(), post) > 1) {
            assertEquals(post, guard.hex(), "防守不追击");
        }
        assertFalse(guard.status() == com.jianghan.fengyun.sim.army.ArmyStatus.DISBANDED && guard.men() > 0);
    }

    @Test
    void annihilateKeepsChasingUntilContact() {
        Hex spot = freeLandNear(enemy.hex(), 3, 4, h -> true);
        Army foe = sortie(enemy, spot, Mission.moveTo(spot), 800);
        Army hunter = sortie(home, freeLandNear(home.hex(), 2, 3, h -> true), Mission.moveTo(home.hex()), 3500);
        assertTrue(Armies.order(campaign, hunter,
            Mission.attackArmy(foe.id(), foe.hex(), Mission.ArmyStance.ANNIHILATE)).isEmpty());
        boolean clashed = false;
        for (int i = 0; i < 8 && !clashed; i++) {
            clashed = runDecade().stream().anyMatch(e -> e instanceof WarEvent.Clash);
        }
        assertTrue(clashed, "歼灭任务应追上并交战");
    }

    @Test
    void reorderReplacesMissionAndRouteAndKeepsOldOnFailure() {
        Hex a = freeLandNear(home.hex(), 4, 8, h -> true);
        Hex b = freeLandNear(home.hex(), 9, 14, h -> true);
        Army army = sortie(home, a, Mission.moveTo(a), 1500);
        assertEquals(a, army.mission().target());
        assertEquals(a, army.path().get(army.path().size() - 1));

        // 改令：目的地换成 b，旧路线整体作废
        assertTrue(Armies.order(campaign, army, Mission.moveTo(b)).isEmpty());
        assertEquals(b, army.mission().target());
        assertEquals(b, army.path().get(army.path().size() - 1));
        assertEquals(army.hex(), army.path().get(0));
        assertTrue(Armies.etaDays(campaign, army) >= 1);

        // 改令失败（目标就是当前格）：原任务与路线保持
        var before = army.path();
        assertTrue(Armies.order(campaign, army, Mission.moveTo(army.hex())).isPresent());
        assertEquals(b, army.mission().target());
        assertEquals(before, army.path());
    }
}
