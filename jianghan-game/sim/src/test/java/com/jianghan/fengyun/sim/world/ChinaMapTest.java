package com.jianghan.fengyun.sim.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ChinaMapTest {

    private static final WorldMap MAP = ChinaMapFactory.create();

    private static Terrain at(double lon, double lat) {
        return MAP.terrainAt(GeoProjection.hexAt(lon, lat));
    }

    @Test
    void sizeMatchesProjection() {
        assertEquals(420, MAP.width());
        assertEquals(498, MAP.height());
    }

    @Test
    void sameSeedGivesSameMapAndDifferentSeedDiffers() {
        WorldMap a = ChinaMapFactory.create(7L);
        WorldMap b = ChinaMapFactory.create(7L);
        WorldMap c = ChinaMapFactory.create(8L);
        int diff = 0;
        for (int row = 0; row < a.height(); row++) {
            for (int col = 0; col < a.width(); col++) {
                Hex h = WorldMap.hexAt(col, row);
                assertEquals(a.terrainAt(h), b.terrainAt(h));
                if (a.terrainAt(h) != c.terrainAt(h)) {
                    diff++;
                }
            }
        }
        assertEquals(a.edgeCount(), b.edgeCount());
        assertTrue(diff > 0, "不同种子应有差异");
    }

    @Test
    void seaLiesEastOfTheCoastAndLandInside() {
        assertEquals(Terrain.WATER, at(124.5, 30.0), "东海");
        assertEquals(Terrain.WATER, at(120.0, 38.3), "渤海");
        assertNotEquals(Terrain.WATER, at(114.0, 34.0), "中原不是水");
        assertNotEquals(Terrain.WATER, at(104.0, 30.6), "成都不是水");
        assertEquals(Terrain.WATER, at(123.5, 36.0), "黄海");
        assertEquals(Terrain.WATER, at(113.5, 19.5), "南海");
    }

    @Test
    void lakesArePresent() {
        Terrain dongting = at(112.95, 29.3);
        assertTrue(dongting == Terrain.WATER || dongting == Terrain.WETLAND, "洞庭湖区应是水或湿地: " + dongting);
        Terrain poyang = at(116.35, 29.2);
        assertTrue(poyang == Terrain.WATER || poyang == Terrain.WETLAND, "鄱阳湖区应是水或湿地: " + poyang);
        assertEquals(Terrain.WATER, at(120.2, 31.2), "太湖");
    }

    @Test
    void tibetanPlateauIsHighAndNorthChinaPlainIsLow() {
        int high = 0;
        int total = 0;
        for (double lat = 28; lat <= 34; lat += 0.6) {
            for (double lon = 97.5; lon <= 100.5; lon += 0.6) {
                total++;
                Terrain t = at(lon, lat);
                if (t == Terrain.PEAK || t == Terrain.PASS) {
                    high++;
                }
            }
        }
        assertTrue(high * 10 >= total * 8, "青藏高原东缘应以山峰/山道为主: " + high + "/" + total);

        int plain = 0;
        int n = 0;
        for (double lat = 33.5; lat <= 38.0; lat += 0.6) {
            for (double lon = 114.5; lon <= 118.0; lon += 0.6) {
                n++;
                Terrain t = at(lon, lat);
                if (t == Terrain.PLAIN || t == Terrain.FOREST) {
                    plain++;
                }
            }
        }
        assertTrue(plain * 10 >= n * 8, "华北平原应以平地为主: " + plain + "/" + n);
    }

    @Test
    void mapHasAllTerrainKindsExceptManMade() {
        Map<Terrain, Integer> count = new EnumMap<>(Terrain.class);
        for (int row = 0; row < MAP.height(); row++) {
            for (int col = 0; col < MAP.width(); col++) {
                count.merge(MAP.terrainAt(WorldMap.hexAt(col, row)), 1, Integer::sum);
            }
        }
        for (Terrain t : new Terrain[] {
            Terrain.PLAIN, Terrain.FOREST, Terrain.HILL, Terrain.PASS, Terrain.WETLAND, Terrain.PEAK, Terrain.WATER}) {
            assertTrue(count.getOrDefault(t, 0) > 20, t.label() + " 太少: " + count.get(t));
        }
        int land = MAP.width() * MAP.height() - count.get(Terrain.WATER);
        assertTrue(land > 2000, "陆地格数应足够多: " + land);
    }

    @Test
    void smallRiversAreEdgesAndBigRiversAreChannels() {
        long river = MAP.edges().stream().filter(e -> e.kind() == EdgeKind.RIVER).count();
        assertTrue(river > 200, "小河的格边应足够多: " + river);
        MAP.edges().forEach(e -> assertEquals(1, HexMath.distance(e.a(), e.b())));
        int channel = 0;
        for (int row = 0; row < MAP.height(); row++) {
            for (int col = 0; col < MAP.width(); col++) {
                if (MAP.terrainAt(WorldMap.hexAt(col, row)) == Terrain.RIVER) {
                    channel++;
                }
            }
        }
        assertTrue(channel > 1500, "大河河道格应足够多: " + channel);
    }

    /** 从某格出发，只走河道与水域，能走到的所有格。 */
    private static java.util.Set<Hex> waterway(Hex start) {
        java.util.Set<Hex> seen = new java.util.HashSet<>();
        java.util.ArrayDeque<Hex> queue = new java.util.ArrayDeque<>();
        seen.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            Hex h = queue.poll();
            for (Hex n : HexMath.neighbors(h)) {
                Terrain t = MAP.terrainAt(n);
                if (MAP.contains(n) && (t == Terrain.RIVER || t == Terrain.WATER) && seen.add(n)) {
                    queue.add(n);
                }
            }
        }
        return seen;
    }

    private static boolean reachable(java.util.Set<Hex> water, double lon, double lat) {
        Hex target = GeoProjection.hexAt(lon, lat);
        return water.stream().anyMatch(h -> HexMath.distance(h, target) <= 5);
    }

    private static Hex channelNear(double lon, double lat) {
        Hex center = GeoProjection.hexAt(lon, lat);
        for (int d = 0; d <= 12; d++) {
            for (int dq = -d; dq <= d; dq++) {
                for (int dr = -d; dr <= d; dr++) {
                    Hex h = new Hex(center.q() + dq, center.r() + dr);
                    if (MAP.contains(h) && HexMath.distance(center, h) == d && MAP.terrainAt(h) == Terrain.RIVER) {
                        return h;
                    }
                }
            }
        }
        throw new AssertionError("附近没有河道格: " + lon + "," + lat);
    }

    @Test
    void yangtzeIsOneContinuousWaterwayFromSichuanToTheSea() {
        // 武汉一带的长江河道，向上能走到重庆，向下能走到建业与入海口。
        java.util.Set<Hex> water = waterway(channelNear(114.3, 30.6));
        assertTrue(reachable(water, 106.55, 29.6), "武汉应能沿长江走到重庆");
        assertTrue(reachable(water, 118.7, 32.1), "武汉应能沿长江走到建业");
        assertTrue(reachable(water, 123.5, 31.0), "长江应通到东海");
    }

    @Test
    void hanRiverJoinsTheYangtze() {
        java.util.Set<Hex> water = waterway(channelNear(114.3, 30.6));
        assertTrue(reachable(water, 112.2, 32.05), "汉水应从襄阳一路通到武汉汇入长江");
    }

    @Test
    void yellowRiverReachesTheSea() {
        java.util.Set<Hex> water = waterway(channelNear(115.5, 35.9));
        assertTrue(reachable(water, 119.5, 38.0), "东汉黄河应从中原一路通到渤海");
        assertTrue(reachable(water, 111.0, 39.0), "黄河应通到上游的河套");
    }
    @Test
    void projectionRoundTrip() {
        for (int row : new int[] {0, 1, 160, 331}) {
            for (int col : new int[] {0, 10, 279}) {
                Hex h = WorldMap.hexAt(col, row);
                Hex back = GeoProjection.hexAt(GeoProjection.lon(col, row), GeoProjection.lat(row));
                assertEquals(h, back);
            }
        }
    }

    @Test
    void desertsAndGrasslandsAreMarked() {
        assertEquals(Terrain.SAND, at(108.9, 38.6), "毛乌素是沙地");
        assertEquals(Terrain.SAND, at(102.0, 40.2), "巴丹吉林是沙地");
        assertTrue(at(104.0, 30.7) != Terrain.SAND, "成都平原不是沙地");
        long sand = 0;
        long grass = 0;
        for (int r = 0; r < MAP.height(); r++) {
            for (int c = 0; c < MAP.width(); c++) {
                Terrain t = MAP.terrainAt(WorldMap.hexAt(c, r));
                sand += t == Terrain.SAND ? 1 : 0;
                grass += t == Terrain.GRASS ? 1 : 0;
            }
        }
        assertTrue(sand > 500 && grass > 500, "沙地 " + sand + " 草原 " + grass);
    }
}
