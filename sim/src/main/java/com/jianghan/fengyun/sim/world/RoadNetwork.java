package com.jianghan.fengyun.sim.world;

import com.jianghan.fengyun.sim.city.City;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * 在城池和地标落位之后铺路。
 * 都市、据点与关隘按《三国志10》的街道相连，原作港口再接到所属地点。
 * 每条路单独走，中途不擦过别的城池据点，也不和已经铺好的路贴在一起。
 */
final class RoadNetwork {

    private RoadNetwork() {
    }

    static void build(WorldMap map, List<City> cities) {
        Map<String, Hex> nodes = new HashMap<>();
        for (City city : cities) {
            nodes.put(city.name(), city.hex());
        }
        for (Landmark landmark : map.landmarks()) {
            nodes.put(landmark.name(), landmark.hex());
        }
        Set<Hex> blocked = new HashSet<>(nodes.values());
        Set<Hex> gates = new HashSet<>();
        for (Landmark landmark : map.landmarks()) {
            if (landmark.kind() == Landmark.Kind.PASS) {
                gates.add(landmark.hex());
            }
        }
        for (String[] chain : San10Roads.HIGHWAYS) {
            paintChain(map, nodes, blocked, gates, chain, RoadGrade.HIGHWAY);
        }
        for (String[] chain : San10Roads.TRAILS) {
            paintChain(map, nodes, blocked, gates, chain, RoadGrade.TRAIL);
        }
        for (String[] chain : San10Roads.SPURS) {
            paintChain(map, nodes, blocked, gates, chain, RoadGrade.TRAIL);
        }
    }

    private static void paintChain(WorldMap map, Map<String, Hex> nodes, Set<Hex> blocked, Set<Hex> gates,
            String[] chain, RoadGrade grade) {
        for (int i = 1; i < chain.length; i++) {
            Hex from = require(nodes, chain[i - 1]);
            Hex to = require(nodes, chain[i]);
            paint(map, pavePath(map, from, to, blocked, gates), grade);
        }
    }

    /**
     * 先找一条不贴旧路、不擦过其他据点的路。
     * 隔开失败时才放宽贴靠，但仍不穿过中间的城池据点，也不踩上旧路。
     */
    private static List<Hex> pavePath(WorldMap map, Hex start, Hex goal, Set<Hex> nodes, Set<Hex> gates) {
        List<Hex> path = reasonable(search(map, start, goal, nodes, gates, true, 2, 0), start, goal);
        if (path != null) {
            return path;
        }
        path = reasonable(search(map, start, goal, nodes, gates, true, 1, 0), start, goal);
        if (path != null) {
            return path;
        }
        path = reasonable(search(map, start, goal, nodes, gates, false, 2, 0), start, goal);
        if (path != null) {
            return path;
        }
        path = reasonable(search(map, start, goal, nodes, gates, false, 1, 0), start, goal);
        if (path != null) {
            return path;
        }
        path = reasonable(search(map, start, goal, nodes, gates, false, 1, 999), start, goal);
        if (path != null) {
            return path;
        }
        return path(map, start, goal, nodes);
    }

    /** 绕开旧路失败时，丢掉明显绕远的路，免得一条短路顺着旧路网走到别处。 */
    private static List<Hex> reasonable(List<Hex> path, Hex start, Hex goal) {
        if (path == null) {
            return null;
        }
        int limit = Math.max(18, HexMath.distance(start, goal) * 4 + 10);
        return path.size() <= limit ? path : null;
    }

    /**
     * separate 不许贴旧路，clear 不许擦过其他据点，share 才允许中途踩上旧路。
     */
    private static List<Hex> search(WorldMap map, Hex start, Hex goal, Set<Hex> nodes, Set<Hex> gates,
            boolean separate, int clear, int shareRange) {
        int cols = map.width();
        int total = cols * map.height();
        int[] g = new int[total];
        int[] came = new int[total];
        Arrays.fill(g, Integer.MAX_VALUE);
        Arrays.fill(came, -1);
        int s = map.indexOf(start);
        int e = map.indexOf(goal);
        g[s] = 0;
        PriorityQueue<long[]> open = new PriorityQueue<>((a, b) -> Long.compare(a[0], b[0]));
        open.add(new long[] {HexMath.distance(start, goal), s});
        boolean[] closed = new boolean[total];
        while (!open.isEmpty()) {
            long[] top = open.poll();
            int cur = (int) top[1];
            if (closed[cur]) {
                continue;
            }
            closed[cur] = true;
            if (cur == e) {
                List<Hex> path = new ArrayList<>();
                for (int i = cur; i != -1; i = came[i]) {
                    path.add(WorldMap.hexAt(i % cols, i / cols));
                }
                Collections.reverse(path);
                return path;
            }
            Hex ch = WorldMap.hexAt(cur % cols, cur / cols);
            for (Hex nb : HexMath.neighbors(ch)) {
                if (!map.contains(nb)) {
                    continue;
                }
                int ni = map.indexOf(nb);
                if (closed[ni]) {
                    continue;
                }
                if (nodes.contains(nb) && !nb.equals(start) && !nb.equals(goal)) {
                    continue;
                }
                if (gateWater(map, nb, gates) && !nb.equals(start) && !nb.equals(goal)) {
                    continue;
                }
                if (clear > 0 && brushesOther(nb, start, goal, nodes, clear)) {
                    continue;
                }
                if (sharesOtherRoad(map, nb, start, goal)
                    && HexMath.distance(nb, start) > 1
                    && HexMath.distance(nb, goal) > 1
                    && HexMath.distance(nb, start) > shareRange
                    && HexMath.distance(nb, goal) > shareRange) {
                    continue;
                }
                if (separate && touchesOtherRoad(map, nb, start, goal)) {
                    continue;
                }
                int step = paveCost(map, nb);
                if (step >= 1000) {
                    continue;
                }
                if (!separate && touchesOtherRoad(map, nb, start, goal)) {
                    step += 60;
                }
                int tentative = g[cur] + step;
                if (tentative < g[ni]) {
                    g[ni] = tentative;
                    came[ni] = cur;
                    open.add(new long[] {tentative + HexMath.distance(nb, goal), ni});
                }
            }
        }
        return null;
    }

    private static boolean gateWater(WorldMap map, Hex h, Set<Hex> gates) {
        if (!map.sailable(h)) {
            return false;
        }
        for (Hex gate : gates) {
            if (HexMath.distance(h, gate) == 1) {
                return true;
            }
        }
        return false;
    }

    /** 中途格子离其他城池据点至少空两格，免得隔一格擦过去就算连上。 */
    private static boolean brushesOther(Hex h, Hex start, Hex goal, Set<Hex> nodes, int clear) {
        if (h.equals(start) || h.equals(goal)) {
            return false;
        }
        for (Hex node : nodes) {
            if (!node.equals(start) && !node.equals(goal) && HexMath.distance(h, node) <= clear) {
                return true;
            }
        }
        return false;
    }

    /** 中途不能踩上旧路。起点和终点是交会处，可以接着已有道路。 */
    private static boolean sharesOtherRoad(WorldMap map, Hex h, Hex start, Hex goal) {
        return !h.equals(start) && !h.equals(goal) && map.roadAt(h) != RoadGrade.NONE;
    }

    /**
     * 路中间不能和旧路相邻。只有起点或终点门口的格子，可以和同一处散开的路相贴。
     */
    private static boolean touchesOtherRoad(WorldMap map, Hex h, Hex start, Hex goal) {
        if (h.equals(start) || h.equals(goal)) {
            return false;
        }
        if (sharesOtherRoad(map, h, start, goal)) {
            return true;
        }
        boolean nearStart = HexMath.distance(h, start) == 1;
        boolean nearGoal = HexMath.distance(h, goal) == 1;
        for (Hex n : HexMath.neighbors(h)) {
            if (!map.contains(n) || n.equals(start) || n.equals(goal)) {
                continue;
            }
            if (map.roadAt(n) == RoadGrade.NONE) {
                continue;
            }
            if (nearStart && HexMath.distance(n, start) == 1) {
                continue;
            }
            if (nearGoal && HexMath.distance(n, goal) == 1) {
                continue;
            }
            return true;
        }
        return false;
    }

    private static Hex require(Map<String, Hex> nodes, String name) {
        Hex hex = nodes.get(name);
        if (hex == null) {
            throw new IllegalStateException("道路节点不存在: " + name);
        }
        return hex;
    }

    private static void paint(WorldMap map, List<Hex> path, RoadGrade grade) {
        if (path == null) {
            return;
        }
        for (Hex h : path) {
            Terrain t = map.terrainAt(h);
            if (t == Terrain.PEAK || map.seaAt(h)) {
                continue;
            }
            RoadGrade g = mountain(t) ? RoadGrade.MOUNTAIN : grade;
            map.upgradeRoad(h, g);
        }
    }

    private static boolean mountain(Terrain t) {
        return t == Terrain.HILL || t == Terrain.PASS || t == Terrain.GATE;
    }

    /** 铺路用的寻路：山峰和海不能走，河道可以涉过。中间城池绕开。已有道路更便宜。 */
    static List<Hex> path(WorldMap map, Hex start, Hex goal) {
        return path(map, start, goal, List.of());
    }

    static List<Hex> path(WorldMap map, Hex start, Hex goal, List<Hex> hubs) {
        return path(map, start, goal, new HashSet<>(hubs));
    }

    static List<Hex> path(WorldMap map, Hex start, Hex goal, Set<Hex> blocked) {
        if (start.equals(goal)) {
            return List.of(start);
        }
        int cols = map.width();
        int total = cols * map.height();
        int[] g = new int[total];
        int[] came = new int[total];
        Arrays.fill(g, Integer.MAX_VALUE);
        Arrays.fill(came, -1);
        int s = map.indexOf(start);
        int e = map.indexOf(goal);
        g[s] = 0;
        PriorityQueue<long[]> open = new PriorityQueue<>((a, b) -> Long.compare(a[0], b[0]));
        open.add(new long[] {HexMath.distance(start, goal), s});
        boolean[] closed = new boolean[total];
        while (!open.isEmpty()) {
            long[] top = open.poll();
            int cur = (int) top[1];
            if (closed[cur]) {
                continue;
            }
            closed[cur] = true;
            if (cur == e) {
                List<Hex> path = new ArrayList<>();
                for (int i = cur; i != -1; i = came[i]) {
                    path.add(WorldMap.hexAt(i % cols, i / cols));
                }
                Collections.reverse(path);
                return path;
            }
            Hex ch = WorldMap.hexAt(cur % cols, cur / cols);
            for (Hex nb : HexMath.neighbors(ch)) {
                if (!map.contains(nb)) {
                    continue;
                }
                int ni = map.indexOf(nb);
                if (closed[ni]) {
                    continue;
                }
                if (blocked.contains(nb) && !nb.equals(start) && !nb.equals(goal)) {
                    continue;
                }
                int step = paveCost(map, nb);
                if (step >= 1000) {
                    continue;
                }
                if (map.roadAt(nb) != RoadGrade.NONE) {
                    step = Math.max(1, step - 1);
                }
                int tentative = g[cur] + step;
                if (tentative < g[ni]) {
                    g[ni] = tentative;
                    came[ni] = cur;
                    open.add(new long[] {tentative + HexMath.distance(nb, goal), ni});
                }
            }
        }
        return pathAllowWaterFallback(map, start, goal);
    }

    /** 绕开中间节点失败时退回旧寻路，保证道路仍能铺上。 */
    private static List<Hex> pathAllowWaterFallback(WorldMap map, Hex start, Hex goal) {
        int cols = map.width();
        int total = cols * map.height();
        int[] g = new int[total];
        int[] came = new int[total];
        Arrays.fill(g, Integer.MAX_VALUE);
        Arrays.fill(came, -1);
        int s = map.indexOf(start);
        int e = map.indexOf(goal);
        g[s] = 0;
        PriorityQueue<long[]> open = new PriorityQueue<>((a, b) -> Long.compare(a[0], b[0]));
        open.add(new long[] {HexMath.distance(start, goal), s});
        boolean[] closed = new boolean[total];
        while (!open.isEmpty()) {
            long[] top = open.poll();
            int cur = (int) top[1];
            if (closed[cur]) {
                continue;
            }
            closed[cur] = true;
            if (cur == e) {
                List<Hex> path = new ArrayList<>();
                for (int i = cur; i != -1; i = came[i]) {
                    path.add(WorldMap.hexAt(i % cols, i / cols));
                }
                Collections.reverse(path);
                return path;
            }
            Hex ch = WorldMap.hexAt(cur % cols, cur / cols);
            for (Hex nb : HexMath.neighbors(ch)) {
                if (!map.contains(nb)) {
                    continue;
                }
                int ni = map.indexOf(nb);
                if (closed[ni]) {
                    continue;
                }
                int step = paveCost(map, nb);
                if (step >= 1000) {
                    continue;
                }
                int tentative = g[cur] + step;
                if (tentative < g[ni]) {
                    g[ni] = tentative;
                    came[ni] = cur;
                    open.add(new long[] {tentative + HexMath.distance(nb, goal), ni});
                }
            }
        }
        return null;
    }

    private static int paveCost(WorldMap map, Hex h) {
        Terrain t = map.terrainAt(h);
        if (map.seaAt(h)) {
            return 1000;
        }
        return switch (t) {
            case PLAIN, GRASS, CITY, CAMP, FORT, GATE -> 2;
            case FOREST, SAND -> 3;
            case HILL -> 4;
            case PASS, WETLAND -> 5;
            case RIVER -> 8;
            case WATER -> 12;
            case PEAK -> 1000;
        };
    }
}
