package com.jianghan.fengyun.sim.world;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 关隘两侧用山石或河流隔开，只留关城这一格可走（设计书第 62 节）。
 * 先检查不经过该关时两侧是否仍能走到，再封路。
 */
final class PassWorks {

    private PassWorks() {
    }

    static void seal(WorldMap map) {
        for (Landmark mark : map.landmarks()) {
            if (mark.kind() != Landmark.Kind.PASS) {
                continue;
            }
            sealOne(map, mark.hex());
        }
        map.refreshWaters();
    }

    /** 关隘旁的河面不铺路，避免陆军沿桥绕开关城。 */
    static void keepGatesUnbridged(WorldMap map) {
        for (Landmark mark : map.landmarks()) {
            if (mark.kind() != Landmark.Kind.PASS) {
                continue;
            }
            for (Hex n : HexMath.neighbors(mark.hex())) {
                if (map.contains(n) && map.sailable(n)) {
                    map.setRoad(n, RoadGrade.NONE);
                }
            }
        }
    }

    /**
     * 拆桥之后把引道重新接到关城，保证关隘两侧仍从关城通过。
     */
    static void relinkGates(WorldMap map) {
        for (Landmark mark : map.landmarks()) {
            if (mark.kind() != Landmark.Kind.PASS) {
                continue;
            }
            Hex gate = mark.hex();
            map.upgradeRoad(gate, RoadGrade.MOUNTAIN);
            for (Hex door : HexMath.neighbors(gate)) {
                if (!map.contains(door) || map.terrainAt(door) == Terrain.PEAK || map.seaAt(door)) {
                    continue;
                }
                for (Hex n : HexMath.neighbors(door)) {
                    if (n.equals(gate) || !map.contains(n)) {
                        continue;
                    }
                    if (map.roadAt(n) != RoadGrade.NONE) {
                        map.upgradeRoad(door, RoadGrade.MOUNTAIN);
                        break;
                    }
                }
            }
        }
    }

    private static void sealOne(WorldMap map, Hex gate) {
        List<Hex> land = new ArrayList<>();
        for (Hex n : HexMath.neighbors(gate)) {
            if (!map.contains(n)) {
                continue;
            }
            Terrain t = map.terrainAt(n);
            if (t == Terrain.CITY || t == Terrain.GATE) {
                continue;
            }
            if (map.sailable(n) || t == Terrain.WATER || t == Terrain.PEAK) {
                continue;
            }
            land.add(n);
        }
        if (land.size() < 2) {
            return;
        }
        Hex a = land.get(0);
        Hex b = land.get(1);
        int best = -1;
        for (int i = 0; i < land.size(); i++) {
            for (int j = i + 1; j < land.size(); j++) {
                int d = HexMath.distance(land.get(i), land.get(j));
                if (d > best) {
                    best = d;
                    a = land.get(i);
                    b = land.get(j);
                }
            }
        }
        boolean bypass = canReachAvoiding(map, a, b, gate);
        Set<Hex> keep = new HashSet<>();
        keep.add(a);
        keep.add(b);
        keep.add(gate);
        for (Hex n : HexMath.neighbors(gate)) {
            if (!map.contains(n) || keep.contains(n)) {
                continue;
            }
            Terrain t = map.terrainAt(n);
            if (t == Terrain.CITY || t == Terrain.GATE || map.sailable(n) || t == Terrain.WATER) {
                continue;
            }
            if (bypass || t != Terrain.PEAK) {
                map.set(n, Terrain.PEAK);
            }
        }
        for (Hex side : List.of(a, b)) {
            for (Hex n : HexMath.neighbors(side)) {
                if (!map.contains(n) || keep.contains(n) || n.equals(gate)) {
                    continue;
                }
                if (HexMath.distance(n, gate) != 2) {
                    continue;
                }
                Terrain t = map.terrainAt(n);
                if (t == Terrain.CITY || t == Terrain.GATE || map.sailable(n) || t == Terrain.WATER
                    || t == Terrain.PEAK) {
                    continue;
                }
                boolean touchesKeep = false;
                for (Hex k : keep) {
                    if (HexMath.distance(n, k) == 1 && !k.equals(gate)) {
                        touchesKeep = true;
                        break;
                    }
                }
                if (!touchesKeep && bypass) {
                    map.set(n, Terrain.PEAK);
                }
            }
        }
        cutBypass(map, a, b, gate, keep);
        map.set(gate, Terrain.GATE);
    }

    /** 若仍能绕开关城，就把绕行路上靠近关隘的陆地改成山峰。 */
    private static void cutBypass(WorldMap map, Hex a, Hex b, Hex gate, Set<Hex> keep) {
        for (int guard = 0; guard < 24 && canReachAvoiding(map, a, b, gate); guard++) {
            List<Hex> path = avoidingPath(map, a, b, gate);
            if (path == null) {
                return;
            }
            boolean cut = false;
            for (Hex h : path) {
                if (keep.contains(h) || HexMath.distance(h, gate) > 3) {
                    continue;
                }
                Terrain t = map.terrainAt(h);
                if (t == Terrain.CITY || t == Terrain.GATE || map.sailable(h) || t == Terrain.WATER
                    || t == Terrain.PEAK) {
                    continue;
                }
                map.set(h, Terrain.PEAK);
                cut = true;
                break;
            }
            if (!cut) {
                return;
            }
        }
    }

    private static List<Hex> avoidingPath(WorldMap map, Hex start, Hex goal, Hex blocked) {
        ArrayList<Hex> q = new ArrayList<>();
        java.util.Map<Hex, Hex> came = new java.util.HashMap<>();
        q.add(start);
        came.put(start, null);
        came.put(blocked, blocked);
        int qi = 0;
        while (qi < q.size()) {
            Hex h = q.get(qi++);
            for (Hex n : HexMath.neighbors(h)) {
                if (!map.contains(n) || came.containsKey(n)) {
                    continue;
                }
                Terrain t = map.terrainAt(n);
                if (t == Terrain.PEAK || t == Terrain.WATER || t == Terrain.RIVER
                    || map.sailable(n) || map.seaAt(n)) {
                    continue;
                }
                came.put(n, h);
                if (n.equals(goal)) {
                    List<Hex> path = new ArrayList<>();
                    for (Hex c = goal; c != null; c = came.get(c)) {
                        path.add(c);
                    }
                    return path;
                }
                q.add(n);
            }
        }
        return null;
    }

    /** 不经过关隘格时，两侧陆地是否仍能走到。 */
    static boolean canReachAvoiding(WorldMap map, Hex start, Hex goal, Hex blocked) {
        if (start.equals(goal)) {
            return true;
        }
        ArrayList<Hex> q = new ArrayList<>();
        Set<Hex> seen = new HashSet<>();
        q.add(start);
        seen.add(start);
        seen.add(blocked);
        int qi = 0;
        while (qi < q.size()) {
            Hex h = q.get(qi++);
            for (Hex n : HexMath.neighbors(h)) {
                if (!map.contains(n) || seen.contains(n)) {
                    continue;
                }
                Terrain t = map.terrainAt(n);
                if (t == Terrain.PEAK || t == Terrain.WATER || t == Terrain.RIVER
                    || map.sailable(n) || map.seaAt(n)) {
                    continue;
                }
                if (n.equals(goal)) {
                    return true;
                }
                seen.add(n);
                q.add(n);
            }
        }
        return false;
    }

    static List<Hex> landSides(WorldMap map, Hex gate) {
        List<Hex> land = new ArrayList<>();
        for (Hex n : HexMath.neighbors(gate)) {
            if (map.contains(n) && map.terrainAt(n) != Terrain.PEAK && map.terrainAt(n) != Terrain.WATER
                && !map.sailable(n) && !map.seaAt(n)) {
                land.add(n);
            }
        }
        land.sort(Comparator.comparingInt(h -> HexMath.distance(h, gate)));
        return land;
    }
}
