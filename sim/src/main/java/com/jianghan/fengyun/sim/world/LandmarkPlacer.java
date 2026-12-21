package com.jianghan.fengyun.sim.world;

import java.util.HashSet;
import java.util.Set;

/** 在城池落位之后，把据点、关隘和港口贴到最近的陆地格。关隘改成关隘地形。 */
final class LandmarkPlacer {

    private LandmarkPlacer() {
    }

    static void place(WorldMap map) {
        Set<Hex> used = new HashSet<>();
        for (LandmarkAtlas.Spec spec : LandmarkAtlas.ALL) {
            Hex hex = choose(map, spec, used);
            used.add(hex);
            if (spec.kind() == Landmark.Kind.PASS) {
                map.set(hex, Terrain.GATE);
            }
            map.addLandmark(new Landmark(spec.id(), spec.name(), spec.kind(), spec.port(), hex));
        }
    }

    private static Hex choose(WorldMap map, LandmarkAtlas.Spec spec, Set<Hex> used) {
        Hex base = GeoProjection.hexAt(spec.lon(), spec.lat());
        if (!map.contains(base)) {
            throw new IllegalStateException(spec.name() + " 的经纬度落在地图之外");
        }
        double[] target = GeoProjection.toUnitPixel(spec.lon(), spec.lat());
        for (int radius = 0; radius <= 36; radius++) {
            Hex best = null;
            double bestScore = Double.MAX_VALUE;
            for (int dq = -radius; dq <= radius; dq++) {
                for (int dr = -radius; dr <= radius; dr++) {
                    Hex h = new Hex(base.q() + dq, base.r() + dr);
                    if (HexMath.distance(base, h) > radius || !map.contains(h) || used.contains(h)) {
                        continue;
                    }
                    Terrain t = map.terrainAt(h);
                    if (!land(t)) {
                        continue;
                    }
                    double[] p = HexMath.toPixel(h, 1.0);
                    double score = Math.hypot(p[0] - target[0], p[1] - target[1]) + penalty(map, spec, h, t);
                    if (score < bestScore) {
                        bestScore = score;
                        best = h;
                    }
                }
            }
            if (best != null) {
                return best;
            }
        }
        throw new IllegalStateException(spec.name() + " 附近找不到落点");
    }

    private static boolean land(Terrain t) {
        return t != Terrain.WATER && t != Terrain.RIVER && t != Terrain.PEAK && t != Terrain.CITY;
    }

    private static double penalty(WorldMap map, LandmarkAtlas.Spec spec, Hex h, Terrain t) {
        double p = 0;
        if (spec.kind() == Landmark.Kind.PASS && t != Terrain.HILL && t != Terrain.PASS && t != Terrain.GATE) {
            p += 1.2;
        }
        if (spec.port() && !nearWater(map, h)) {
            p += 2.0;
        }
        if (t == Terrain.FOREST) {
            p += 0.3;
        } else if (t == Terrain.HILL || t == Terrain.PASS) {
            p += spec.kind() == Landmark.Kind.PASS ? 0 : 0.8;
        } else if (t == Terrain.WETLAND) {
            p += 0.6;
        }
        return p;
    }

    private static boolean nearWater(WorldMap map, Hex h) {
        for (Hex n : HexMath.neighbors(h)) {
            if (!map.contains(n)) {
                continue;
            }
            Terrain t = map.terrainAt(n);
            if (t == Terrain.WATER || t == Terrain.RIVER) {
                return true;
            }
        }
        return false;
    }
}
