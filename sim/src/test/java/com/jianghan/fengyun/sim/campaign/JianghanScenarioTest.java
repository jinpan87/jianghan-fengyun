package com.jianghan.fengyun.sim.campaign;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.CityTier;
import com.jianghan.fengyun.sim.faction.Faction;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.OfficerRole;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import com.jianghan.fengyun.sim.world.Terrain;
import com.jianghan.fengyun.sim.world.WorldMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class JianghanScenarioTest {

    private static final List<String> CAPITALS = List.of(
        "ji", "ye", "jinyang", "xuchang", "luoyang", "changan", "chengdu", "xiangyang", "jianye", "changsha");
    private static final List<String> BLANKS = List.of(
        "xuchang", "luoyang", "wan", "xinye", "xiping", "wudu", "yongan", "jianning", "yunnan", "yongchang",
        "shangyong", "changsha", "lingling", "wuling", "guiyang", "chaisang", "jianan", "nanhai", "jiaozhi");

    private final Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);

    @Test
    void warlordsScenarioOpensInJune194() {
        assertEquals(19, campaign.factions().size());
        assertEquals(51, campaign.cities().size());
        assertEquals(49, campaign.officers().size());
        assertEquals(194, campaign.year());
        assertEquals(6, campaign.month());
        assertEquals("全国地图 · 群雄割据", campaign.name());
        for (String id : List.of(
            "xiangping", "ji", "luoyang", "changan", "chengdu", "changsha", "jianye", "nanhai", "jiaozhi", "hefei")) {
            assertTrue(campaign.cities().stream().anyMatch(c -> c.id().equals(id)), id);
        }
        assertEquals(JianghanScenario.YUANSHAO, campaign.city("ye").factionId());
        assertEquals(JianghanScenario.CAO, campaign.city("chenliu").factionId());
        assertEquals(JianghanScenario.LIU, campaign.city("xiaopei").factionId());
        assertEquals(JianghanScenario.SUNCE, campaign.city("lujiang").factionId());
        assertEquals(JianghanScenario.LIUBIAO, campaign.city("xiangyang").factionId());
        assertEquals(JianghanScenario.YUANSHU, campaign.city("hefei").factionId());
        assertEquals(JianghanScenario.ZHANGYANG, campaign.city("shangdang").factionId());
        assertEquals(JianghanScenario.ZHANGYANG, campaign.city("henei").factionId());
        for (String id : BLANKS) {
            assertTrue(Campaign.blank(campaign.city(id).factionId()), id + " 应为空白城");
        }
        assertEquals(3, campaign.citiesOf(JianghanScenario.YUANSHAO).size());
        assertEquals(1, campaign.citiesOf(JianghanScenario.LIU).size());
        assertEquals("统一全国", campaign.faction(JianghanScenario.CAO).personality().label());
        assertEquals("统一全国", campaign.faction(JianghanScenario.LIU).personality().label());
        assertEquals("统一地方", campaign.faction(JianghanScenario.LIUBIAO).personality().label());
        assertEquals("统一州郡", campaign.faction(JianghanScenario.TAOQIAN).personality().label());
    }

    @Test
    void capitalsAreProvinceCitiesOfTheirOwnFaction() {
        assertEquals("许昌", campaign.city("xuchang").name());
        assertEquals("成都", campaign.city("chengdu").name());
        assertEquals("建业", campaign.city("jianye").name());
        for (String id : CAPITALS) {
            City c = campaign.city(id);
            assertEquals(CityTier.PROVINCE, c.tier(), c.name());
            assertEquals(Terrain.CITY, campaign.map().terrainAt(c.hex()));
            assertFalse(c.province().isEmpty(), c.name() + " 应有州名");
        }
        assertTrue(Campaign.blank(campaign.city("xuchang").factionId()));
        assertEquals(JianghanScenario.LIUZHANG, campaign.city("chengdu").factionId());
        assertEquals(JianghanScenario.LIUYAO, campaign.city("jianye").factionId());
    }

    private Hex hexOf(String id) {
        return campaign.city(id).hex();
    }

    /** 屏幕上 r 越小越靠北，col 越小越靠西。 */
    private static boolean northOf(Hex a, Hex b) {
        return a.r() < b.r();
    }

    private static boolean westOf(Hex a, Hex b) {
        return WorldMap.colOf(a) < WorldMap.colOf(b);
    }

    /** 离城最近的河道格 / 水域格（按像素距离）。 */
    private Hex nearestWater(Hex city, Terrain kind) {
        double[] c = HexMath.toPixel(city, 1.0);
        Hex best = null;
        double bestD = Double.MAX_VALUE;
        for (int dq = -18; dq <= 18; dq++) {
            for (int dr = -18; dr <= 18; dr++) {
                Hex h = new Hex(city.q() + dq, city.r() + dr);
                if (!campaign.map().contains(h) || campaign.map().terrainAt(h) != kind) {
                    continue;
                }
                double[] p = HexMath.toPixel(h, 1.0);
                double d = Math.hypot(p[0] - c[0], p[1] - c[1]);
                if (d < bestD) {
                    bestD = d;
                    best = h;
                }
            }
        }
        return best;
    }

    /** 城周 5 格内河道格在北侧的个数减南侧的个数：大于 0 表示河在城北（城在南岸）。 */
    private int riverBalance(Hex city) {
        double cy = HexMath.toPixel(city, 1.0)[1];
        int north = 0;
        int south = 0;
        for (int dq = -5; dq <= 5; dq++) {
            for (int dr = -5; dr <= 5; dr++) {
                Hex h = new Hex(city.q() + dq, city.r() + dr);
                if (HexMath.distance(city, h) > 5 || !campaign.map().contains(h)
                    || campaign.map().terrainAt(h) != Terrain.RIVER) {
                    continue;
                }
                double y = HexMath.toPixel(h, 1.0)[1];
                if (y < cy - 0.1) {
                    north++;
                } else if (y > cy + 0.1) {
                    south++;
                }
            }
        }
        return north - south;
    }

    @Test
    void riversideCitiesAreOnTheRightBank() {
        assertTrue(riverBalance(hexOf("chaisang")) > 0, "长江应在柴桑之北");
        assertTrue(riverBalance(hexOf("jianye")) > 0, "长江应在建业之北");
        assertTrue(riverBalance(hexOf("yongan")) < 0, "长江应在永安之南");
        assertTrue(riverBalance(hexOf("lujiang")) < 0, "长江应在庐江之南");
        assertTrue(riverBalance(hexOf("jiangling")) < 0, "长江应在江陵之南");
    }

    private static final java.util.Set<String> RIVERSIDE =
        java.util.Set.of("yongan", "jiangling", "xiangyang", "chaisang", "lujiang", "jianye");

    @Test
    void riversideCitiesStandOnLandBesideTheRiver() {
        for (String id : RIVERSIDE) {
            City c = campaign.city(id);
            assertEquals(Terrain.CITY, campaign.map().terrainAt(c.hex()), c.name());
            boolean river = HexMath.neighbors(c.hex()).stream()
                .anyMatch(n -> campaign.map().contains(n) && campaign.map().terrainAt(n) == Terrain.RIVER);
            assertTrue(river, c.name() + " 应紧邻大河河道");
        }
    }

    @Test
    void citiesStandOnLandAwayFromWaterAndRivers() {
        for (City city : campaign.cities()) {
            String id = city.id();
            City c = campaign.city(id);
            assertEquals(Terrain.CITY, campaign.map().terrainAt(c.hex()), c.name());
            if (RIVERSIDE.contains(id)) {
                continue; // 靠江的城另有测试
            }
            int clear = c.tier() == CityTier.PROVINCE ? 4 : 2;
            for (int dq = -clear; dq <= clear; dq++) {
                for (int dr = -clear; dr <= clear; dr++) {
                    Hex n = new Hex(c.hex().q() + dq, c.hex().r() + dr);
                    if (HexMath.distance(c.hex(), n) >= clear || !campaign.map().contains(n)) {
                        continue;
                    }
                    Terrain t = campaign.map().terrainAt(n);
                    assertTrue(t != Terrain.WATER && t != Terrain.RIVER,
                        c.name() + " 周围 " + clear + " 格内不应有水面或河道：" + n + " " + t);
                }
            }
        }
    }

    @Test
    void xiangyangIsSouthOfTheHanRiver() {
        Hex xy = hexOf("xiangyang");
        assertTrue(riverBalance(xy) > 0, "汉水应在襄阳之北");
    }

    @Test
    void jianglingIsNorthOfTheYangtze() {
        Hex jl = hexOf("jiangling");
        assertTrue(riverBalance(jl) < 0, "长江应在江陵之南");
    }

    @Test
    void citiesKeepTheirHistoricalRelativePositions() {
        Hex xuchang = hexOf("xuchang");
        Hex xiangyang = hexOf("xiangyang");
        Hex hefei = hexOf("hefei");
        Hex chengdu = hexOf("chengdu");
        Hex jiangling = hexOf("jiangling");
        Hex yongan = hexOf("yongan");
        Hex jianye = hexOf("jianye");
        Hex chaisang = hexOf("chaisang");
        Hex lujiang = hexOf("lujiang");

        assertTrue(northOf(xuchang, xiangyang) && westOf(xiangyang, xuchang), "襄阳在许昌西南");
        assertTrue(northOf(xuchang, hefei) && westOf(xuchang, hefei), "合肥在许昌东南");
        assertTrue(northOf(hefei, lujiang), "庐江在合肥以南");
        assertTrue(westOf(hefei, jianye), "建业在合肥以东");
        assertTrue(northOf(xiangyang, jiangling), "江陵在襄阳以南");
        assertTrue(westOf(chengdu, yongan) && westOf(yongan, jiangling), "成都—永安—江陵自西向东");
        assertTrue(westOf(jiangling, chaisang) && westOf(chaisang, jianye), "江陵—柴桑—建业自西向东");
        assertTrue(northOf(jiangling, chaisang), "柴桑在江陵以南");
        assertTrue(HexMath.distance(xuchang, chengdu) > 120, "许昌到成都应相隔很远");
        assertTrue(HexMath.distance(xuchang, jianye) > 60, "许昌到建业应有一段距离");
        assertTrue(HexMath.distance(hefei, jianye) < HexMath.distance(xuchang, jianye), "合肥离建业比许昌近");
        Hex xiangping = hexOf("xiangping");
        Hex ji = hexOf("ji");
        Hex changan = hexOf("changan");
        Hex nanhai = hexOf("nanhai");
        Hex jiaozhi = hexOf("jiaozhi");
        assertTrue(northOf(xiangping, ji) && westOf(ji, xiangping), "襄平在蓟东北");
        assertTrue(westOf(chengdu, changan) && !northOf(chengdu, changan), "成都在长安西南");
        assertTrue(westOf(nanhai, jianye) && !northOf(nanhai, jianye), "南海在建业西南");
        assertTrue(westOf(jiaozhi, nanhai), "交趾在南海以西");
    }
    @Test
    void exactlyOnePlayerFaction() {
        assertEquals(1, campaign.factions().stream().filter(Faction::isPlayer).count());
        assertTrue(campaign.faction(JianghanScenario.LIU).isPlayer());
    }

    @Test
    void rulersServeInTheirSeatsAndBlankCitiesHaveNoOfficers() {
        assertEquals("曹操", campaign.governorOf(campaign.city("chenliu")).orElseThrow().name());
        assertEquals("袁绍", campaign.governorOf(campaign.city("ye")).orElseThrow().name());
        assertEquals("刘备", campaign.governorOf(campaign.city("xiaopei")).orElseThrow().name());
        assertEquals("孙策", campaign.governorOf(campaign.city("lujiang")).orElseThrow().name());
        assertEquals("刘表", campaign.governorOf(campaign.city("xiangyang")).orElseThrow().name());
        assertEquals(13, campaign.officersIn("chenliu").size());
        assertEquals(6, campaign.officersIn("xiaopei").size());
        for (String id : BLANKS) {
            assertTrue(campaign.officersIn(id).isEmpty(), id + " 开局没有武将");
            assertTrue(campaign.governorOf(campaign.city(id)).isEmpty());
        }
        for (Officer gov : campaign.officers()) {
            if (gov.role() == OfficerRole.GOVERNOR) {
                assertEquals(gov.cityId(), campaign.city(gov.cityId()).id());
                assertEquals(gov.id(), campaign.city(gov.cityId()).governorId());
            }
        }
    }

    @Test
    void citiesStandOnCityTerrainAndDoNotOverlap() {
        Set<Hex> hexes = new HashSet<>();
        for (City c : campaign.cities()) {
            assertEquals(Terrain.CITY, campaign.map().terrainAt(c.hex()), c.name());
            assertTrue(hexes.add(c.hex()), "格重复: " + c.name());
            assertEquals(c, campaign.cityAt(c.hex()).orElseThrow());
        }
        assertFalse(campaign.cityAt(new Hex(-5, -5)).isPresent());
    }

    @Test
    void citiesAreAtLeastThreeHexesApart() {
        for (City a : campaign.cities()) {
            for (City b : campaign.cities()) {
                if (a != b) {
                    assertTrue(HexMath.distance(a.hex(), b.hex()) >= 3,
                        a.name() + " 与 " + b.name() + " 太近: " + HexMath.distance(a.hex(), b.hex()));
                }
            }
        }
    }

    @Test
    void startingValuesFollowBaseline() {
        for (City c : campaign.cities()) {
            assertEquals(100_000, c.population());
            assertEquals(70, c.agriculture());
            assertEquals(60, c.commerce());
            assertEquals(80, c.loyalty());
            assertEquals(3_000, c.gold());
            assertEquals(6_000, c.food());
            assertEquals(1_000, c.wall());
            assertEquals(10_000, c.pool().total());
        }
    }

    @Test
    void eachCityStartsWithTheBaselineStores() {
        for (City c : campaign.cities()) {
            assertEquals(3_000, c.gold(), c.name());
            assertEquals(6_000, c.food(), c.name());
        }
    }

    @Test
    void cityValuesOutsideTierLimitsAreRejected() {
        City c = City.baselinePrefecture("t", "试城", new Hex(1, 1), JianghanScenario.CAO);
        c.setWall(1_001);
        assertThrows(IllegalStateException.class, c::validate);
        c.setWall(1_000).setAgriculture(86);
        assertThrows(IllegalStateException.class, c::validate);
    }

    @Test
    void officerCannotHoldCityAndArmyRoleTogether() {
        Officer o = campaign.officers().get(0);
        assertThrows(IllegalArgumentException.class, () -> o.placeInCity("xuchang", OfficerRole.GENERAL));
        assertThrows(IllegalArgumentException.class, () -> o.placeInArmy("a1", OfficerRole.GOVERNOR));
        o.placeInArmy("a1", OfficerRole.GENERAL);
        assertEquals("a1", o.armyId());
        assertEquals(null, o.cityId());
    }
}
