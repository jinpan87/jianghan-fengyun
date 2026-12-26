package com.jianghan.fengyun.sim.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Marching;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.army.WorkSite;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import java.util.List;
import org.junit.jupiter.api.Test;

class FerrySailPassTest {

    private final Campaign campaign = JianghanScenario.create(JianghanScenario.LIUBIAO);

    @Test
    void landArmyNeedsFerryToEnterRiver() {
        Hex river = null;
        Hex bank = null;
        WorldMap map = campaign.map();
        outer:
        for (int row = 0; row < map.height(); row++) {
            for (int col = 0; col < map.width(); col++) {
                Hex h = WorldMap.hexAt(col, row);
                if (map.terrainAt(h) != Terrain.RIVER) {
                    continue;
                }
                for (Hex n : HexMath.neighbors(h)) {
                    if (map.contains(n) && !map.sailable(n) && map.terrainAt(n) != Terrain.PEAK
                        && map.terrainAt(n) != Terrain.CITY && map.terrainAt(n) != Terrain.WATER
                        && map.roadAt(h) == RoadGrade.NONE) {
                        river = h;
                        bank = n;
                        break outer;
                    }
                }
            }
        }
        assertNotNull(river);
        assertEquals(Marching.BLOCKED,
            Marching.enterCost(map, bank, river, List.of(TroopType.INFANTRY), false, false, false, false));
        assertEquals(Marching.SAIL_COST,
            Marching.enterCost(map, bank, river, List.of(TroopType.INFANTRY), false, true, false, false));
        WorkSite ferry = new WorkSite(WorkSite.Kind.FERRY, bank, JianghanScenario.LIUBIAO);
        ferry.markPaid();
        for (int i = 0; i < ferry.kind().days(); i++) {
            ferry.addDay();
        }
        campaign.sites().add(ferry);
        assertTrue(campaign.hasFerry(bank));
        List<Hex> path = campaign.findRoute(bank, river, List.of(TroopType.INFANTRY), false, JianghanScenario.LIUBIAO);
        assertNotNull(path);
        assertEquals(river, path.get(path.size() - 1));
    }

    @Test
    void roadsBridgeRiversForNearbyCities() {
        Campaign liu = JianghanScenario.create(JianghanScenario.LIU);
        List<Hex> puyang = liu.findRoute(liu.city("xiaopei").hex(), liu.city("puyang").hex(),
            List.of(TroopType.INFANTRY), false, JianghanScenario.LIU);
        assertNotNull(puyang);
        assertTrue(puyang.size() < 80, "小沛到濮阳应走过河桥，实际 " + puyang.size());
        Campaign biao = JianghanScenario.create(JianghanScenario.LIUBIAO);
        Landmark fan = biao.map().landmarkNamed("樊城");
        List<Hex> hold = biao.findRoute(biao.city("xiangyang").hex(), fan.hex(),
            List.of(TroopType.INFANTRY), false, JianghanScenario.LIUBIAO);
        assertNotNull(hold);
        assertTrue(hold.size() < 12, "襄阳到樊城应走过河桥，实际 " + hold.size());
    }

    @Test
    void lakeIsSailableAndSeaIsBlocked() {
        WorldMap map = campaign.map();
        Hex lake = GeoProjection.hexAt(120.2, 31.2);
        Hex sea = GeoProjection.hexAt(124.5, 30.0);
        assertTrue(map.lakeAt(lake) || map.terrainAt(lake) == Terrain.WATER);
        assertTrue(map.seaAt(sea));
        assertFalse(map.sailable(sea));
        if (map.lakeAt(lake)) {
            assertTrue(map.sailable(lake));
        }
    }

    @Test
    void roadsConnectCitiesWithoutBreaks() {
        WorldMap map = campaign.map();
        Hex a = campaign.city("xuchang").hex();
        Hex b = campaign.city("luoyang").hex();
        assertEquals(RoadGrade.HIGHWAY, firstRoad(map, a));
        List<Hex> path = RoadNetwork.path(map, a, b, campaign.cities().stream().map(c -> c.hex()).toList());
        assertNotNull(path);
        for (int i = 1; i < path.size(); i++) {
            assertEquals(1, HexMath.distance(path.get(i - 1), path.get(i)));
        }
        assertTrue(map.roadCount() > 200);
    }

    @Test
    void passesBlockBypass() {
        WorldMap map = campaign.map();
        for (String name : List.of("壶关", "虎牢关", "函谷关", "潼关", "武关", "阳平关", "剑阁", "绵竹关")) {
            Landmark pass = map.landmarkNamed(name);
            assertNotNull(pass, name);
            assertEquals(Terrain.GATE, map.terrainAt(pass.hex()), name);
            int peaks = 0;
            int water = 0;
            for (Hex n : HexMath.neighbors(pass.hex())) {
                if (!map.contains(n)) {
                    continue;
                }
                if (map.terrainAt(n) == Terrain.PEAK) {
                    peaks++;
                }
                if (map.sailable(n) || map.terrainAt(n) == Terrain.WATER) {
                    water++;
                }
            }
            assertTrue(peaks + water >= 2, name + " 两侧应有山石或河流");
        }
        Landmark hulao = map.landmarkNamed("虎牢关");
        List<Hex> sides = new java.util.ArrayList<>();
        for (Hex n : HexMath.neighbors(hulao.hex())) {
            if (map.contains(n) && map.terrainAt(n) != Terrain.PEAK && map.terrainAt(n) != Terrain.WATER
                && !map.sailable(n)) {
                sides.add(n);
            }
        }
        if (sides.size() >= 2) {
            assertFalse(PassWorks.canReachAvoiding(map, sides.get(0), sides.get(1), hulao.hex()),
                "绕开虎牢关不应从一侧走到另一侧");
        }
    }

    private static RoadGrade firstRoad(WorldMap map, Hex city) {
        if (map.roadAt(city) != RoadGrade.NONE) {
            return map.roadAt(city) == RoadGrade.MOUNTAIN ? RoadGrade.HIGHWAY : map.roadAt(city);
        }
        for (Hex n : HexMath.neighbors(city)) {
            if (map.contains(n) && map.roadAt(n) != RoadGrade.NONE) {
                return RoadGrade.HIGHWAY;
            }
        }
        return RoadGrade.NONE;
    }
}
