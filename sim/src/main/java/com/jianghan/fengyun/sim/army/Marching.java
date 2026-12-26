package com.jianghan.fengyun.sim.army;

import com.jianghan.fengyun.sim.world.EdgeKind;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import com.jianghan.fengyun.sim.world.MapEdge;
import com.jianghan.fengyun.sim.world.RoadGrade;
import com.jianghan.fengyun.sim.world.Terrain;
import com.jianghan.fengyun.sim.world.WorldMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.Predicate;

/**
 * 行军：入格成本、每日移动点与 A* 寻路（设计书 5、48、58）。
 * 大河是河道格，湖面是内陆水域。陆军从渡口上船，乘船后在水面移动，再从渡口下船。
 */
public final class Marching {

    /** 不可通行。 */
    public static final int BLOCKED = Integer.MAX_VALUE;
    /** 移动点最多跨日保留的数量。 */
    public static final int MOVE_CARRY_CAP = 8;
    /** 乘船时水面入格点数。 */
    public static final int SAIL_COST = 5;
    /** 道路跨河的桥梁附加点数（设计书：桥梁额外 1 点）。 */
    public static final int BRIDGE_EXTRA = 1;

    private Marching() {
    }

    public static int baseEnterCost(Terrain t) {
        return switch (t) {
            case PLAIN, GRASS, CITY, CAMP, FORT -> 2;
            case FOREST, HILL, SAND, GATE -> 3;
            case PASS, WETLAND -> 4;
            case RIVER, WATER -> BLOCKED;
            case PEAK -> BLOCKED;
        };
    }

    /** 全军移动点取最慢兵种：骑兵 6、步枪弓 4、攻城兵 3。乘船时按江面 5。 */
    public static int movePointsFor(Collection<TroopType> troops) {
        if (troops.isEmpty()) {
            return 4;
        }
        int mp = 6;
        for (TroopType t : troops) {
            mp = Math.min(mp, t == TroopType.CAVALRY ? 6 : t == TroopType.SIEGE ? 3 : 4);
        }
        return mp;
    }

    public static int enterCost(WorldMap map, Hex from, Hex to, Collection<TroopType> troops, boolean raining) {
        return enterCost(map, from, to, troops, raining, false, false, false);
    }

    /** 道路铺过的河道或湖面视为桥梁，陆军可以不过船直接走过。 */
    public static boolean landBridge(WorldMap map, Hex h) {
        return h != null && map.contains(h) && map.sailable(h) && map.roadAt(h) != RoadGrade.NONE;
    }

    /** 必须乘船才能停留的水面：没有道路的河道与湖面。 */
    public static boolean openWater(WorldMap map, Hex h) {
        return h != null && map.sailable(h) && !landBridge(map, h);
    }

    /**
     * 入格成本。
     *
     * @param fromFerry 出发格有渡口，陆军可以上船
     * @param embarked  当前已乘船
     * @param toFerry   目标格有渡口，乘船部队可以下船
     */
    public static int enterCost(
        WorldMap map, Hex from, Hex to, Collection<TroopType> troops, boolean raining,
        boolean fromFerry, boolean embarked, boolean toFerry
    ) {
        Terrain terrain = map.terrainAt(to);
        boolean bridgeTo = landBridge(map, to);
        boolean waterTo = openWater(map, to);
        boolean waterFrom = from != null && openWater(map, from);
        if (bridgeTo) {
            if (embarked || waterFrom) {
                return SAIL_COST;
            }
            return map.roadAt(to).enterCost() + BRIDGE_EXTRA;
        }
        if (waterTo) {
            if (embarked || waterFrom || fromFerry) {
                return SAIL_COST;
            }
            return BLOCKED;
        }
        if (terrain == Terrain.WATER || terrain == Terrain.PEAK) {
            return BLOCKED;
        }
        if ((embarked || waterFrom) && !toFerry) {
            return BLOCKED;
        }
        int cost = baseEnterCost(terrain);
        if (cost == BLOCKED) {
            return BLOCKED;
        }
        RoadGrade road = map.roadAt(to);
        if (road != RoadGrade.NONE && terrain != Terrain.CITY && terrain != Terrain.GATE && terrain != Terrain.RIVER) {
            cost = road.enterCost();
        }
        if (from != null) {
            MapEdge edge = map.edgeBetween(from, to).orElse(null);
            if (edge != null) {
                cost += edge.kind() == EdgeKind.GREAT_RIVER ? (fromFerry ? 1 : 3) : 2;
            }
        }
        if (troops.contains(TroopType.CAVALRY) && (terrain == Terrain.PASS || terrain == Terrain.WETLAND)) {
            cost += 2;
        }
        if (raining && road == RoadGrade.NONE
            && terrain != Terrain.CITY && terrain != Terrain.CAMP && terrain != Terrain.FORT) {
            cost += 1;
        }
        return cost;
    }

    /** 兼容旧调用：fromFerry 表示出发格有渡口。未乘船。 */
    public static int enterCost(
        WorldMap map, Hex from, Hex to, Collection<TroopType> troops, boolean raining, boolean fromFerry
    ) {
        return enterCost(map, from, to, troops, raining, fromFerry, false, false);
    }

    /**
     * A* 寻路。返回含起点的路线；无路返回 null。
     *
     * @param blocked 除终点外不可进入的格（敌城、别家城池、其他势力占着的格不在这里处理）
     */
    public static List<Hex> findPath(
        WorldMap map, Hex start, Hex goal, Collection<TroopType> troops, boolean raining, Predicate<Hex> blocked
    ) {
        return findPath(map, start, goal, troops, raining, blocked, h -> false, false);
    }

    /** 同 {@link #findPath}，另给出渡口判定与出发时是否已乘船。 */
    public static List<Hex> findPath(
        WorldMap map, Hex start, Hex goal, Collection<TroopType> troops, boolean raining,
        Predicate<Hex> blocked, Predicate<Hex> ferry, boolean startEmbarked
    ) {
        if (start.equals(goal)) {
            return List.of(start);
        }
        if (!map.contains(start) || !map.contains(goal)) {
            return null;
        }
        int cols = map.width();
        int hexes = cols * map.height();
        int total = hexes * 2;
        int[] g = new int[total];
        int[] came = new int[total];
        Arrays.fill(g, Integer.MAX_VALUE);
        Arrays.fill(came, -1);
        boolean startWater = startEmbarked || openWater(map, start);
        int s = index(map, start) * 2 + (startWater ? 1 : 0);
        g[s] = 0;
        PriorityQueue<long[]> open = new PriorityQueue<>((a, b) -> Long.compare(a[0], b[0]));
        open.add(new long[] {HexMath.distance(start, goal), s});
        boolean[] closed = new boolean[total];
        int goalHex = index(map, goal);
        int found = -1;
        while (!open.isEmpty()) {
            long[] top = open.poll();
            int cur = (int) top[1];
            if (closed[cur]) {
                continue;
            }
            closed[cur] = true;
            if (cur / 2 == goalHex) {
                found = cur;
                break;
            }
            Hex ch = hexOf(cur / 2, cols);
            boolean embarked = (cur & 1) == 1;
            for (Hex nb : HexMath.neighbors(ch)) {
                if (!map.contains(nb)) {
                    continue;
                }
                int niHex = index(map, nb);
                if (niHex != goalHex && blocked.test(nb)) {
                    continue;
                }
                int step = enterCost(map, ch, nb, troops, raining, ferry.test(ch), embarked, ferry.test(nb));
                if (step == BLOCKED) {
                    continue;
                }
                boolean nextEmbarked = openWater(map, nb);
                int ni = niHex * 2 + (nextEmbarked ? 1 : 0);
                if (closed[ni]) {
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
        if (found < 0) {
            return null;
        }
        List<Hex> path = new ArrayList<>();
        for (int i = found; i != -1; i = came[i]) {
            path.add(hexOf(i / 2, cols));
        }
        Collections.reverse(path);
        return path;
    }

    private static int index(WorldMap map, Hex h) {
        return h.r() * map.width() + WorldMap.colOf(h);
    }

    private static Hex hexOf(int index, int cols) {
        return WorldMap.hexAt(index % cols, index / cols);
    }
}
