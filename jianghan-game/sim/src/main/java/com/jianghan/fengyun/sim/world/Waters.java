package com.jianghan.fengyun.sim.world;

import java.util.ArrayDeque;

/** 区分海面与内陆湖面：海面不可通行，湖面可以行船。 */
public final class Waters {

    private Waters() {
    }

    /** 从地图边缘的水域向外漫延，标出海面。其余水域是湖。 */
    public static boolean[] markSea(WorldMap map) {
        int n = map.width() * map.height();
        boolean[] sea = new boolean[n];
        ArrayDeque<Hex> q = new ArrayDeque<>();
        for (int row = 0; row < map.height(); row++) {
            for (int col = 0; col < map.width(); col++) {
                if (row != 0 && col != 0 && row != map.height() - 1 && col != map.width() - 1) {
                    continue;
                }
                Hex h = WorldMap.hexAt(col, row);
                if (map.terrainAt(h) == Terrain.WATER) {
                    int i = map.indexOf(h);
                    if (!sea[i]) {
                        sea[i] = true;
                        q.add(h);
                    }
                }
            }
        }
        while (!q.isEmpty()) {
            Hex h = q.poll();
            for (Hex nb : HexMath.neighbors(h)) {
                if (!map.contains(nb) || map.terrainAt(nb) != Terrain.WATER) {
                    continue;
                }
                int i = map.indexOf(nb);
                if (!sea[i]) {
                    sea[i] = true;
                    q.add(nb);
                }
            }
        }
        return sea;
    }
}
