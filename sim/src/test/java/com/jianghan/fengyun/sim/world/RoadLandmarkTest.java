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
import java.util.Map;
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
    void roadsFollowSan10Links() {
        Map<String, List<String>> expected = San10Roads.links();
        for (Map.Entry<String, List<String>> entry : expected.entrySet()) {
            assertEquals(entry.getValue(), roadLinks(entry.getKey()), entry.getKey());
        }
        assertEquals(List.of("乐浪", "安平", "白狼山"), roadLinks("襄平"));
        assertEquals(List.of("函谷关", "嵩山", "河内", "虎牢关"), roadLinks("洛阳"));
        assertTrue(roadLinks("柴桑").containsAll(List.of("九江", "鄱阳", "寻阳")));
        assertTrue(roadLinks("西城").contains("安阳"));
        assertTrue(roadLinks("赤壁").containsAll(List.of("乌林", "陆口")));
        assertTrue(roadLinks("襄阳").contains("汉津"));
        assertTrue(roadLinks("建业").containsAll(List.of("乌江", "阜陵")));
        assertFalse(roadLinks("邺").contains("安阳"));
        assertFalse(roadLinks("南皮").contains("安平"));
        assertFalse(roadLinks("合肥").contains("九江"));
        assertEquals(List.of("彭城", "谯"), roadLinks("小沛"));
        assertEquals(List.of("下邳", "小沛"), roadLinks("彭城"));
        assertTrue(roadLinks("虎牢关").contains("洛阳"));
        assertTrue(roadLinks("虎牢关").contains("官渡"));
        assertFalse(roadLinks("小沛").contains("白马"));
        assertFalse(roadLinks("下邳").contains("江夏"));
        assertFalse(roadLinks("上党").contains("洛阳"));
        Landmark xunyang = campaign.map().landmarkNamed("寻阳");
        Landmark changban = campaign.map().landmarkNamed("长坂");
        Hex chaisang = campaign.city("chaisang").hex();
        assertTrue(WorldMap.colOf(xunyang.hex()) > WorldMap.colOf(chaisang), "寻阳在柴桑以东");
        assertTrue(HexMath.distance(changban.hex(), campaign.city("xiangyang").hex())
            < HexMath.distance(campaign.city("xiangyang").hex(), campaign.city("jiangling").hex()));
        assertTrue(HexMath.distance(changban.hex(), campaign.city("jiangling").hex())
            < HexMath.distance(campaign.city("xiangyang").hex(), campaign.city("jiangling").hex()));
        assertFalse(northOfRiver(campaign.city("lujiang").hex()), "庐江应在长江北岸");
        assertTrue(campaign.city("lujiang").hex().r() > campaign.city("hefei").hex().r(), "庐江在合肥以南");
        assertFalse(northOfRiver(campaign.city("jiangxia").hex()), "江夏应在长江北岸");
        Landmark anyang = campaign.map().landmarkNamed("安阳");
        Landmark hanjin = campaign.map().landmarkNamed("汉津");
        Landmark jiujiang = campaign.map().landmarkNamed("九江");
        Landmark anping = campaign.map().landmarkNamed("安平");
        assertTrue(HexMath.distance(anyang.hex(), campaign.map().landmarkNamed("西城").hex())
            < HexMath.distance(anyang.hex(), campaign.city("ye").hex()), "安阳在汉中与西城之间");
        assertTrue(HexMath.distance(hanjin.hex(), campaign.city("xiangyang").hex())
            < HexMath.distance(hanjin.hex(), campaign.city("jiangxia").hex()), "汉津靠近襄阳");
        assertTrue(HexMath.distance(jiujiang.hex(), chaisang)
            < HexMath.distance(jiujiang.hex(), campaign.city("hefei").hex()), "九江靠近柴桑");
        assertTrue(HexMath.distance(anping.hex(), campaign.city("xiangping").hex())
            < HexMath.distance(anping.hex(), campaign.city("nanpi").hex()), "安平靠近襄平");
    }

    private List<String> roadLinks(String name) {
        WorldMap map = campaign.map();
        Map<Hex, String> names = new java.util.HashMap<>();
        java.util.Set<Hex> nodes = new java.util.HashSet<>();
        for (City city : campaign.cities()) {
            names.put(city.hex(), city.name());
            nodes.add(city.hex());
        }
        for (Landmark landmark : map.landmarks()) {
            names.put(landmark.hex(), landmark.name());
            nodes.add(landmark.hex());
        }
        Hex start = names.entrySet().stream().filter(e -> e.getValue().equals(name)).map(Map.Entry::getKey)
            .findFirst().orElseThrow();
        java.util.Set<Hex> seen = new java.util.HashSet<>();
        java.util.ArrayDeque<Hex> queue = new java.util.ArrayDeque<>();
        queue.add(start);
        seen.add(start);
        List<String> links = new java.util.ArrayList<>();
        while (!queue.isEmpty()) {
            Hex cur = queue.removeFirst();
            for (Hex n : HexMath.neighbors(cur)) {
                if (!map.contains(n) || seen.contains(n) || map.roadAt(n) == RoadGrade.NONE) {
                    continue;
                }
                seen.add(n);
                if (nodes.contains(n) && !n.equals(start)) {
                    links.add(names.get(n));
                    continue;
                }
                boolean arrived = false;
                boolean skirted = false;
                for (Hex node : nodes) {
                    if (node.equals(start)) {
                        continue;
                    }
                    int gap = HexMath.distance(n, node);
                    if (gap == 1) {
                        links.add(names.get(node));
                        arrived = true;
                    } else if (gap == 2 && HexMath.distance(start, node) > 3) {
                        skirted = true;
                    }
                }
                if (!arrived && skirted) {
                    for (Hex node : nodes) {
                        if (!node.equals(start) && HexMath.distance(n, node) == 2
                            && HexMath.distance(start, node) > 3) {
                            links.add(names.get(node));
                        }
                    }
                    arrived = true;
                }
                if (!arrived) {
                    queue.add(n);
                }
            }
        }
        return links.stream().distinct().sorted().toList();
    }

    private boolean northOfRiver(Hex city) {
        int north = 0;
        int south = 0;
        WorldMap map = campaign.map();
        for (int dq = -6; dq <= 6; dq++) {
            for (int dr = -6; dr <= 6; dr++) {
                Hex h = new Hex(city.q() + dq, city.r() + dr);
                if (!map.contains(h) || HexMath.distance(city, h) > 6 || map.terrainAt(h) != Terrain.RIVER) {
                    continue;
                }
                if (h.r() < city.r()) {
                    north++;
                } else if (h.r() > city.r()) {
                    south++;
                }
            }
        }
        return north > south;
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
