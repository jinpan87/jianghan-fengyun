package com.jianghan.fengyun.sim.world;

import com.jianghan.fengyun.sim.city.City;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * 在城池和地标落位之后铺路。
 * 都市之间按邻近城连大路，参照《三国志10》的邻接，再保证全国互通。
 * 都市通往据点、关隘、港口走小路。铺路绕开中间城池。
 */
final class RoadNetwork {

    private RoadNetwork() {
    }

    static void build(WorldMap map, List<City> cities) {
        List<Hex> hubs = new ArrayList<>();
        for (City city : cities) {
            hubs.add(city.hex());
        }
        Set<Long> linked = new HashSet<>();
        for (int i = 0; i < hubs.size(); i++) {
            List<int[]> near = new ArrayList<>();
            for (int j = 0; j < hubs.size(); j++) {
                if (i == j) {
                    continue;
                }
                near.add(new int[] {HexMath.distance(hubs.get(i), hubs.get(j)), j});
            }
            near.sort((a, b) -> Integer.compare(a[0], b[0]));
            int added = 0;
            for (int[] item : near) {
                if (item[0] > 34 && added >= 2) {
                    break;
                }
                if (added >= 3) {
                    break;
                }
                int j = item[1];
                long key = pair(i, j);
                if (linked.add(key)) {
                    paint(map, path(map, hubs.get(i), hubs.get(j), hubs), RoadGrade.HIGHWAY);
                }
                added++;
            }
        }
        for (int[] edge : spanning(hubs)) {
            paint(map, path(map, hubs.get(edge[0]), hubs.get(edge[1]), hubs), RoadGrade.HIGHWAY);
        }
        for (Landmark landmark : map.landmarks()) {
            Hex city = nearestHub(hubs, landmark.hex());
            paint(map, path(map, city, landmark.hex(), hubs), RoadGrade.TRAIL);
        }
    }

    private static long pair(int a, int b) {
        int lo = Math.min(a, b);
        int hi = Math.max(a, b);
        return (((long) lo) << 32) | (hi & 0xffffffffL);
    }

    private static int[][] spanning(List<Hex> hubs) {
        int n = hubs.size();
        boolean[] used = new boolean[n];
        int[] parent = new int[n];
        int[] best = new int[n];
        Arrays.fill(best, Integer.MAX_VALUE);
        used[0] = true;
        for (int i = 1; i < n; i++) {
            best[i] = HexMath.distance(hubs.get(0), hubs.get(i));
            parent[i] = 0;
        }
        int[][] edges = new int[n - 1][2];
        for (int e = 0; e < n - 1; e++) {
            int pick = -1;
            for (int i = 0; i < n; i++) {
                if (!used[i] && (pick < 0 || best[i] < best[pick])) {
                    pick = i;
                }
            }
            used[pick] = true;
            edges[e][0] = parent[pick];
            edges[e][1] = pick;
            for (int i = 0; i < n; i++) {
                int d = HexMath.distance(hubs.get(pick), hubs.get(i));
                if (!used[i] && d < best[i]) {
                    best[i] = d;
                    parent[i] = pick;
                }
            }
        }
        return edges;
    }

    private static Hex nearestHub(List<Hex> hubs, Hex from) {
        Hex best = hubs.get(0);
        int dist = Integer.MAX_VALUE;
        for (Hex hub : hubs) {
            int d = HexMath.distance(hub, from);
            if (d < dist) {
                dist = d;
                best = hub;
            }
        }
        return best;
    }

    private static void paint(WorldMap map, List<Hex> path, RoadGrade grade) {
        if (path == null) {
            return;
        }
        for (Hex h : path) {
            Terrain t = map.terrainAt(h);
            if (t == Terrain.WATER || t == Terrain.PEAK) {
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
        if (start.equals(goal)) {
            return List.of(start);
        }
        Set<Hex> cities = new HashSet<>(hubs);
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
                if (cities.contains(nb) && !nb.equals(start) && !nb.equals(goal)) {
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

    /** 绕城失败时退回允许穿城的旧寻路，保证道路仍能铺上。 */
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
