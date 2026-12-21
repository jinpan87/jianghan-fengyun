package com.jianghan.fengyun.sim.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.Formation;
import com.jianghan.fengyun.sim.army.Marching;
import com.jianghan.fengyun.sim.army.Mission;
import com.jianghan.fengyun.sim.army.SlotId;
import com.jianghan.fengyun.sim.army.SlotPlan;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.battle.WarRunner;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

class RoadLandmarkTest {

    private final Campaign campaign = JianghanScenario.create(JianghanScenario.LIUBIAO);

    @Test
    void fanchengAndGonganAreEmptyBuildSites() {
        Landmark fan = campaign.map().landmarkNamed("樊城");
        Landmark gong = campaign.map().landmarkNamed("公安");
        assertNotNull(fan);
        assertNotNull(gong);
        assertTrue(fan.buildable());
        assertEquals(0, fan.stage());
        assertEquals(0, gong.stage());
        assertFalse(campaign.cityAt(fan.hex()).isPresent());
        assertTrue(campaign.cities().stream().noneMatch(c -> c.name().equals("樊城")));
        assertTrue(campaign.cities().stream().anyMatch(c -> c.id().equals("hefei")));
        assertTrue(HexMath.distance(fan.hex(), campaign.city("xiangyang").hex()) <= 9);
    }

    @Test
    void passesAndPortsAreMarked() {
        Landmark hulao = campaign.map().landmarkNamed("虎牢关");
        Landmark jiange = campaign.map().landmarkNamed("剑阁");
        Landmark baima = campaign.map().landmarkNamed("白马");
        Landmark xiakou = campaign.map().landmarkNamed("夏口");
        assertEquals(Terrain.GATE, campaign.map().terrainAt(hulao.hex()));
        assertEquals(Terrain.GATE, campaign.map().terrainAt(jiange.hex()));
        assertTrue(baima.port());
        assertTrue(xiakou.port());
        assertEquals(8, campaign.map().landmarks().stream().filter(l -> l.kind() == Landmark.Kind.PASS).count());
        assertTrue(campaign.map().landmarks().stream().filter(Landmark::buildable).count() >= 60);
    }

    @Test
    void roadsChangeMarchCost() {
        WorldMap map = campaign.map();
        Hex highway = find(map, RoadGrade.HIGHWAY, Terrain.PLAIN);
        Hex mountain = findRoad(map, RoadGrade.MOUNTAIN);
        assertNotNull(highway, "应有平地大路");
        assertNotNull(mountain, "应有山路");
        assertEquals(1, Marching.enterCost(map, null, highway, List.of(TroopType.INFANTRY), false));
        assertEquals(3, Marching.enterCost(map, null, mountain, List.of(TroopType.INFANTRY), false));
        assertEquals(1, Marching.enterCost(map, null, highway, List.of(TroopType.INFANTRY), true));
        Hex trail = find(map, RoadGrade.TRAIL, Terrain.PLAIN);
        if (trail != null) {
            assertEquals(2, Marching.enterCost(map, null, trail, List.of(TroopType.INFANTRY), false));
        }
        assertTrue(map.roadCount() > 200);
        assertTrue(roadBetween(campaign.city("xuchang").hex(), campaign.city("luoyang").hex()));
    }

    @Test
    void armyCanRaiseAFortressAtFancheng() {
        City home = campaign.city("xiangyang");
        Landmark fan = campaign.map().landmarkNamed("樊城");
        Officer general = campaign.officersIn(home.id()).stream().filter(o -> !o.id().equals(home.governorId()))
            .max(Comparator.comparingInt(o -> o.stats().lead())).orElseThrow();
        var sortie = new Armies.Sortie(home.id(), general.id(), null, List.of(), List.of(), Formation.BALANCED,
            List.of(new SlotPlan(SlotId.VANGUARD, TroopType.INFANTRY, 1600)), 3000, fan.hex(), Mission.buildHold(fan.hex()));
        Army army = Armies.sortie(campaign, sortie);
        assertTrue(Armies.order(campaign, army, Mission.buildHold(fan.hex())).isEmpty());
        assertEquals("指定空位只能建城塞",
            Armies.missionBlocker(campaign, army, Mission.buildCamp(fan.hex())).orElseThrow());
        for (int i = 0; i < 12 && !fan.built(); i++) {
            runDecade();
        }
        assertTrue(fan.built(), "樊城应建成城塞");
        assertEquals("樊城", fan.name());
        assertEquals(JianghanScenario.LIUBIAO, fan.owner());
        Hex plain = fan.hex();
        for (Hex n : HexMath.neighbors(fan.hex())) {
            if (campaign.map().landmarkAt(n) == null && campaign.map().terrainAt(n) == Terrain.PLAIN) {
                plain = n;
                break;
            }
        }
        assertEquals("只能在留出的据点建设",
            Armies.missionBlocker(campaign, army, Mission.buildHold(plain)).orElseThrow());
    }

    private void runDecade() {
        WarRunner r = new WarRunner(campaign);
        while (r.hasNext()) {
            r.next();
        }
    }

    private static Hex find(WorldMap map, RoadGrade grade, Terrain terrain) {
        for (int row = 0; row < map.height(); row++) {
            for (int col = 0; col < map.width(); col++) {
                Hex h = WorldMap.hexAt(col, row);
                if (map.roadAt(h) == grade && map.terrainAt(h) == terrain) {
                    return h;
                }
            }
        }
        return null;
    }

    private static Hex findRoad(WorldMap map, RoadGrade grade) {
        for (int row = 0; row < map.height(); row++) {
            for (int col = 0; col < map.width(); col++) {
                Hex h = WorldMap.hexAt(col, row);
                if (map.roadAt(h) == grade && map.terrainAt(h) != Terrain.GATE) {
                    return h;
                }
            }
        }
        return null;
    }

    private boolean roadBetween(Hex a, Hex b) {
        List<Hex> path = RoadNetwork.path(campaign.map(), a, b);
        if (path == null) {
            return false;
        }
        return path.stream().anyMatch(h -> campaign.map().roadAt(h) == RoadGrade.HIGHWAY
            && campaign.map().terrainAt(h) == Terrain.PLAIN);
    }
}
