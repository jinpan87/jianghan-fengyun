package com.jianghan.fengyun.sim.world;

import com.jianghan.fengyun.sim.world.RiverData.River;

/**
 * 由真实地形数据生成全国六边格地图。
 * <p>
 * 每个格在其范围内取 13 个样点（中心、半径 0.5 格一圈、0.9 格一圈）：
 * 海/湖占多数则为水域；否则按平均海拔与起伏（最高减最低）定山峰、山道、丘陵，
 * 平地再按纬度、干湿与噪声分森林、湿地、平原；河流沿真实河道描到格边上。
 * 种子只影响森林的零星分布，山川水陆完全由真实数据决定。
 */
public final class ChinaMapFactory {

    public static final long DEFAULT_SEED = 20260101L;

    /** 起伏（米）：一个格范围内最高点与最低点的差。 */
    private static final double PEAK_RELIEF = 650;
    private static final double PASS_RELIEF = 420;
    private static final double HILL_RELIEF = 130;

    /** 小于等于该等级的河流才成为格边河（再小的只在画面里出现）。 */
    private static final int MAX_EDGE_RIVER_RANK = 8;
    private static final int GREAT_RIVER_RANK = 2;

    private static final double[][] SAMPLE_OFFSETS = sampleOffsets();

    private ChinaMapFactory() {
    }

    public static WorldMap create() {
        return create(DEFAULT_SEED);
    }

    public static WorldMap create(long seed) {
        TerrainData data = TerrainData.china();
        WorldMap map = new WorldMap(GeoProjection.COLS, GeoProjection.ROWS, Terrain.WATER);

        for (int row = 0; row < map.height(); row++) {
            for (int col = 0; col < map.width(); col++) {
                map.set(WorldMap.hexAt(col, row), classify(data, col, row, seed));
            }
        }

        carveChannels(map);
        map.refreshWaters();

        for (River river : RiverData.china()) {
            if (river.rank() > MAX_EDGE_RIVER_RANK || NavigableRivers.channelWidth(river) > 0) {
                continue; // 大河已经是河道格，不再画河岸线
            }
            EdgeKind kind = river.rank() <= GREAT_RIVER_RANK ? EdgeKind.GREAT_RIVER : EdgeKind.RIVER;
            double[][] px = new double[river.points().length][];
            for (int i = 0; i < px.length; i++) {
                px[i] = GeoProjection.toUnitPixel(river.points()[i][0], river.points()[i][1]);
            }
            for (Hex[] pair : RiverTracer.trace(px)) {
                Hex a = pair[0];
                Hex b = pair[1];
                if (!map.contains(a) || !map.contains(b)) {
                    continue;
                }
                if (map.terrainAt(a) == Terrain.WATER && map.terrainAt(b) == Terrain.WATER) {
                    continue; // 入海或湖心的部分不再画
                }
                map.addEdge(a, b, kind);
            }
        }
        return map;
    }

    // ------------------------------------------------------------------ 大河河道

    /**
     * 把大河描成首尾贯通的河道格：沿河折线每隔 0.25 格取一点，点所在的格必然是河道，
     * 这样相邻取样点的格要么相同要么相邻，河道不会断。2 格宽的河再把中心距河线 1.75 以内的格也算上。
     * 水域（海、湖）保持原样；水域把河道隔开的地方，水面本身也是连通的。
     */
    private static void carveChannels(WorldMap map) {
        for (River river : RiverData.china()) {
            int width = NavigableRivers.channelWidth(river);
            if (width == 0) {
                continue;
            }
            double reach = width >= 2 ? 1.75 : 0.0;
            double[][] ll = river.points();
            for (int i = 0; i + 1 < ll.length; i++) {
                if (!NavigableRivers.includes(river, ll[i][0]) || !NavigableRivers.includes(river, ll[i + 1][0])) {
                    continue;
                }
                double[] a = GeoProjection.toUnitPixel(ll[i][0], ll[i][1]);
                double[] b = GeoProjection.toUnitPixel(ll[i + 1][0], ll[i + 1][1]);
                int n = Math.max(1, (int) Math.ceil(Math.hypot(b[0] - a[0], b[1] - a[1]) / 0.25));
                for (int k = 0; k <= n; k++) {
                    double x = a[0] + (b[0] - a[0]) * k / n;
                    double y = a[1] + (b[1] - a[1]) * k / n;
                    Hex c = HexMath.fromPixel(x, y, 1.0);
                    markChannel(map, c);
                    if (reach > 0) {
                        for (int dq = -2; dq <= 2; dq++) {
                            for (int dr = -2; dr <= 2; dr++) {
                                Hex h = new Hex(c.q() + dq, c.r() + dr);
                                if (HexMath.distance(c, h) > 2) {
                                    continue;
                                }
                                double[] pc = HexMath.toPixel(h, 1.0);
                                if (Math.hypot(pc[0] - x, pc[1] - y) <= reach) {
                                    markChannel(map, h);
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private static void markChannel(WorldMap map, Hex h) {
        if (map.contains(h) && map.terrainAt(h) != Terrain.WATER) {
            map.set(h, Terrain.RIVER);
        }
    }

    // ------------------------------------------------------------------ 地形判定

    private static Terrain classify(TerrainData data, int col, int row, long seed) {
        double lon = GeoProjection.lon(col, row);
        double lat = GeoProjection.lat(row);

        int sea = 0;
        int lake = 0;
        double sum = 0;
        double lo = Double.MAX_VALUE;
        double hi = -Double.MAX_VALUE;
        for (double[] o : SAMPLE_OFFSETS) {
            double sLon = lon + o[0] * GeoProjection.D_LON;
            double sLat = lat + o[1] * GeoProjection.D_LAT;
            byte m = data.maskAt(sLon, sLat);
            if (m == TerrainData.SEA) {
                sea++;
            } else if (m == TerrainData.LAKE) {
                lake++;
            }
            double e = Math.max(0.0, data.elevationAt(sLon, sLat));
            sum += e;
            lo = Math.min(lo, e);
            hi = Math.max(hi, e);
        }
        int n = SAMPLE_OFFSETS.length;
        if (sea * 2 >= n || lake * 3 >= n) {
            return Terrain.WATER;
        }

        double mean = sum / n;
        double relief = hi - lo;
        if (mean >= 4300 || (mean >= 2200 && relief >= PEAK_RELIEF)) {
            return Terrain.PEAK;
        }
        if (mean >= 3000 || relief >= PASS_RELIEF || (mean >= 1500 && relief >= 320)) {
            return Terrain.PASS;
        }
        if (relief >= HILL_RELIEF) {
            return Terrain.HILL;
        }
        for (double[][] zone : ChinaGeography.SAND_ZONES) {
            if (inside(lon, lat, zone) && mean < 2200) {
                return Terrain.SAND;
            }
        }
        if (mean >= 2000) {
            return Terrain.GRASS;        // 高原草甸
        }

        boolean wetEdge = lake > 0 || sea > 0;
        double marsh = Noise.fbm(col + 500, row - 300, seed + 11, 1.0 / 12.0, 2);
        if (mean < 40 && wetEdge && marsh > 0.35) {
            return Terrain.WETLAND;
        }
        for (double[][] zone : ChinaGeography.MARSH_ZONES) {
            if (inside(lon, lat, zone) && mean < 40 && marsh > 0.6) {
                return Terrain.WETLAND;
            }
        }

        double forest = Noise.fbm(col - 800, row + 200, seed + 23, 1.0 / 16.0, 2);
        boolean dryNorth = lat >= 36.0 && lon < 113.0 && mean >= 900;
        double threshold = 0.55;
        if (lat >= 35.0) {
            threshold += 0.17;       // 北方少林木
        }
        if (lon < 106.0 && lat >= 34.0) {
            threshold += 0.15;       // 西北干旱
        }
        if (mean < 100 && relief < 60) {
            threshold += 0.12;       // 平原多为农田
        }
        if (mean >= 300 && relief >= 120) {
            threshold -= 0.10;       // 山前缓坡林木较多
        }
        if (forest > threshold) {
            return Terrain.FOREST;
        }
        return dryNorth ? Terrain.GRASS : Terrain.PLAIN;
    }

    /** 一格范围内的取样偏移（以 D_LON、D_LAT 为单位）：中心 + 半径 0.5 和 0.9 各六点。 */
    private static double[][] sampleOffsets() {
        double[][] out = new double[13][];
        out[0] = new double[] {0, 0};
        int k = 1;
        for (double r : new double[] {0.5, 0.9}) {
            for (int i = 0; i < 6; i++) {
                double a = Math.toRadians(60.0 * i + (r > 0.7 ? 30.0 : 0.0));
                out[k++] = new double[] {r * Math.cos(a), r * Math.sin(a) * 0.9};
            }
        }
        return out;
    }

    /** 射线法判断点是否在多边形内。 */
    static boolean inside(double x, double y, double[][] poly) {
        boolean in = false;
        for (int i = 0, j = poly.length - 1; i < poly.length; j = i++) {
            double xi = poly[i][0];
            double yi = poly[i][1];
            double xj = poly[j][0];
            double yj = poly[j][1];
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) {
                in = !in;
            }
        }
        return in;
    }
}
