package com.jianghan.fengyun.sim.world;

/**
 * 经纬度与六边格的对应关系（等距圆柱投影，已按纬度压缩经度间距）。
 * <p>
 * 全国地图范围：东经 97°–126°、北纬 18°–43°。每格约 0.069° 经度、0.0507° 纬度，
 * 实际约 6.3 公里。地图比初版加密 1.5 倍，城池按史实位置拉开；这是游戏地图，不宣称精确还原某年疆界或距离。
 * 格的中心坐标：lon = LON0 + (col + 0.5×(row 为奇数)) × D_LON，lat = LAT0 − row × D_LAT。
 */
public final class GeoProjection {

    public static final double LON0 = 97.0;
    public static final double LAT0 = 43.0;
    public static final double D_LON = 0.069;
    public static final double D_LAT = 0.076 / 1.5;
    public static final int COLS = 420;
    public static final int ROWS = 498;

    private static final double SQRT3 = Math.sqrt(3.0);

    private GeoProjection() {
    }

    public static double lon(int col, int row) {
        return LON0 + (col + 0.5 * (row & 1)) * D_LON;
    }

    public static double lat(int row) {
        return LAT0 - row * D_LAT;
    }

    /** 经纬度在「单位六边格像素」（格边长 = 1，y 向下）里的位置。 */
    public static double[] toUnitPixel(double lon, double lat) {
        return new double[] {
            SQRT3 * (lon - LON0) / D_LON,
            1.5 * (LAT0 - lat) / D_LAT
        };
    }

    /** 经纬度所在的格；超出地图范围时返回的格 {@link WorldMap#contains} 为 false。 */
    public static Hex hexAt(double lon, double lat) {
        double[] p = toUnitPixel(lon, lat);
        return HexMath.fromPixel(p[0], p[1], 1.0);
    }
}
