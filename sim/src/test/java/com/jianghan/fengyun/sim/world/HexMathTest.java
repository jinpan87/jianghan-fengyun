package com.jianghan.fengyun.sim.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class HexMathTest {

    @Test
    void distanceMatchesAxialFormula() {
        assertEquals(0, HexMath.distance(new Hex(2, 3), new Hex(2, 3)));
        assertEquals(1, HexMath.distance(new Hex(0, 0), new Hex(1, 0)));
        assertEquals(1, HexMath.distance(new Hex(0, 0), new Hex(1, -1)));
        assertEquals(2, HexMath.distance(new Hex(0, 0), new Hex(1, 1)));
        assertEquals(5, HexMath.distance(new Hex(0, 0), new Hex(-3, 5)));
    }

    @Test
    void everyNeighborIsAtDistanceOne() {
        Hex origin = new Hex(4, -2);
        List<Hex> ns = HexMath.neighbors(origin);
        assertEquals(6, ns.size());
        for (Hex n : ns) {
            assertEquals(1, HexMath.distance(origin, n));
        }
    }

    @Test
    void pixelRoundTripReturnsSameHex() {
        double size = 28;
        for (int q = -8; q <= 8; q++) {
            for (int r = -8; r <= 8; r++) {
                Hex h = new Hex(q, r);
                double[] p = HexMath.toPixel(h, size);
                assertEquals(h, HexMath.fromPixel(p[0], p[1], size), "中心点应回到本格 " + h);
                // 靠近中心的偏移点也应落在本格
                assertEquals(h, HexMath.fromPixel(p[0] + 6, p[1] - 5, size), "偏移点 " + h);
            }
        }
    }

    @Test
    void toPixelMatchesPrototypeValues() {
        // 原型 hexToPixel({q:1,r:2}, 28): x = 28*(sqrt3*1 + sqrt3/2*2), y = 28*3
        double[] p = HexMath.toPixel(new Hex(1, 2), 28);
        assertEquals(28 * (Math.sqrt(3) * 2), p[0], 1e-9);
        assertEquals(84.0, p[1], 1e-9);
    }

    @Test
    void worldMapUsesRectangularLayout() {
        WorldMap map = new WorldMap(6, 4, Terrain.PLAIN);
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 6; col++) {
                Hex h = WorldMap.hexAt(col, row);
                assertTrue(map.contains(h), "应在图内 " + h);
                assertEquals(col, WorldMap.colOf(h));
            }
        }
        assertFalse(map.contains(WorldMap.hexAt(6, 0)));
        assertFalse(map.contains(WorldMap.hexAt(0, 4)));
        assertFalse(map.contains(WorldMap.hexAt(-1, 0)));
        assertEquals(Terrain.PEAK, map.terrainAt(WorldMap.hexAt(99, 99)));
    }

}
