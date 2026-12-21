package com.jianghan.fengyun.sim.world;

import java.util.Map;

/**
 * 哪些河是「大河」：能行船、能在河面上行军作战。
 * 大河在地图上占据一整条首尾贯通的河道格（{@link Terrain#RIVER}）；
 * 其余小河仍只是格与格之间的河岸线，需要涉水渡过。
 */
public final class NavigableRivers {

    /** 河名 → 河道宽度（格）。长江最宽，占 2 格；其余 1 格。 */
    private static final Map<String, Integer> WIDTH = Map.ofEntries(
        Map.entry("长江", 2),
        Map.entry("黄河", 1),
        Map.entry("汉水", 1),
        Map.entry("淮河", 1),
        Map.entry("湘江", 1),
        Map.entry("沅水", 1),
        Map.entry("赣江", 1),
        Map.entry("渭河", 1),
        Map.entry("嘉陵江", 1),
        Map.entry("岷江", 1));

    /** 黄河只有进入黄土高原东侧的平缓河段才可行船（以西是高原峡谷）。 */
    private static final double YELLOW_NAVIGABLE_FROM_LON = 105.5;

    private NavigableRivers() {
    }

    /** 0 = 不是大河；1、2 = 河道宽度（格）。 */
    public static int channelWidth(RiverData.River river) {
        return WIDTH.getOrDefault(river.name(), 0);
    }

    /** 河上这一经度处是否在可行船的范围内。 */
    public static boolean includes(RiverData.River river, double lon) {
        if ("黄河".equals(river.name())) {
            return lon >= YELLOW_NAVIGABLE_FROM_LON;
        }
        return true;
    }
}