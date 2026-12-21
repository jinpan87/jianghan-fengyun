package com.jianghan.fengyun.sim.world;

import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.CityTier;
import java.util.List;
import java.util.Optional;

/**
 * 势力辖区：每个陆地格归属离它「相对最近」的城池。州城权重更大，因此疆域更宽。
 * v0.3.6 起全国陆地都划入某座城，不再留下影响范围之外的无主陆地。水域仍无主。
 */
public final class Territory {

    /** 州城的疆域权重（格）。 */
    public static final int PROVINCE_REACH = 84;
    /** 郡城的疆域权重（格）。 */
    public static final int PREFECTURE_REACH = 42;
    /** 小城的疆域权重（格）。 */
    public static final int SMALL_REACH = 30;

    private final int width;
    private final int height;
    private final String[] owner;
    private final String[] cityOwner;

    private Territory(int width, int height) {
        this.width = width;
        this.height = height;
        this.owner = new String[width * height];
        this.cityOwner = new String[width * height];
    }

    public static Territory compute(WorldMap map, List<City> cities) {
        Territory t = new Territory(map.width(), map.height());
        for (int row = 0; row < map.height(); row++) {
            for (int col = 0; col < map.width(); col++) {
                Hex hex = WorldMap.hexAt(col, row);
                if (map.terrainAt(hex) == Terrain.WATER) {
                    continue;
                }
                double best = Double.MAX_VALUE;
                String factionId = null;
                String cityId = null;
                for (City city : cities) {
                    int reach = switch (city.tier()) {
                        case PROVINCE -> PROVINCE_REACH;
                        case PREFECTURE -> PREFECTURE_REACH;
                        case SMALL -> SMALL_REACH;
                    };
                    int d = HexMath.distance(hex, city.hex());
                    double score = (double) d / reach;
                    if (score < best || (score == best && cityId != null && city.id().compareTo(cityId) < 0)) {
                        best = score;
                        factionId = city.factionId() == null || city.factionId().isEmpty() ? null : city.factionId();
                        cityId = city.id();
                    }
                }
                int i = row * map.width() + col;
                t.owner[i] = factionId;
                t.cityOwner[i] = cityId;
            }
        }
        return t;
    }

    /** 该格所属势力；无主、水域或越界返回空。 */
    public Optional<String> factionAt(int col, int row) {
        if (col < 0 || row < 0 || col >= width || row >= height) {
            return Optional.empty();
        }
        return Optional.ofNullable(owner[row * width + col]);
    }

    public Optional<String> factionAt(Hex hex) {
        int row = hex.r();
        int col = hex.q() + Math.floorDiv(row, 2);
        return factionAt(col, row);
    }

    /** 该格所属城市 id；无主、水域或越界返回空。 */
    public Optional<String> cityAt(int col, int row) {
        if (col < 0 || row < 0 || col >= width || row >= height) {
            return Optional.empty();
        }
        return Optional.ofNullable(cityOwner[row * width + col]);
    }

    public Optional<String> cityAt(Hex hex) {
        int row = hex.r();
        int col = hex.q() + Math.floorDiv(row, 2);
        return cityAt(col, row);
    }
}
