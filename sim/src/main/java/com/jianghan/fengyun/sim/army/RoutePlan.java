package com.jianghan.fengyun.sim.army;

import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 玩家规划的行军路线：逐格相连、走得通，城池格只能作为终点（设计书第 38 节）。
 */
public final class RoutePlan {

    private RoutePlan() {
    }

    public static List<TroopType> troopsOf(Army army) {
        return army.slots().stream().filter(s -> s.men() > 0).map(FormationSlot::troop).toList();
    }

    /** 草稿为空时从部队所在格起。点回已经过的格子则退回到该格，否则从终点接到目标格。 */
    public static List<Hex> extend(Campaign campaign, Army army, List<Hex> draft, Hex to) {
        List<Hex> path = start(army, draft);
        if (to.equals(path.get(path.size() - 1))) {
            return path;
        }
        int seen = path.indexOf(to);
        if (seen >= 0) {
            return new ArrayList<>(path.subList(0, seen + 1));
        }
        if (endsOnCity(campaign, path)) {
            return null;
        }
        return appendRoute(campaign, army, path, to);
    }

    /** 拖过一格：退回上一格、接上相邻格，或在跳格时补上可行路线。 */
    public static List<Hex> dragTo(Campaign campaign, Army army, List<Hex> draft, Hex to) {
        List<Hex> path = start(army, draft);
        Hex last = path.get(path.size() - 1);
        if (to.equals(last)) {
            return path;
        }
        if (path.size() >= 2 && to.equals(path.get(path.size() - 2))) {
            path.remove(path.size() - 1);
            return path;
        }
        if (HexMath.distance(last, to) == 1) {
            if (endsOnCity(campaign, path) || !stepOpen(campaign, army, last, to, true)) {
                return path;
            }
            path.add(to);
            return path;
        }
        if (endsOnCity(campaign, path)) {
            return path;
        }
        List<Hex> filled = appendRoute(campaign, army, path, to);
        return filled == null ? path : filled;
    }

    /**
     * 草稿接到任务目标。草稿终点已是目标时原样使用；否则从草稿终点再接到目标。
     * 没有草稿时按最短可行路线。
     */
    public static List<Hex> complete(Campaign campaign, Army army, List<Hex> draft, Hex goal) {
        if (draft == null || draft.size() < 2) {
            return campaign.findRoute(army.hex(), goal, troopsOf(army), campaign.raining(), army.factionId());
        }
        if (blocker(campaign, army, draft, draft.get(draft.size() - 1)).isPresent()) {
            return null;
        }
        Hex end = draft.get(draft.size() - 1);
        if (end.equals(goal)) {
            return List.copyOf(draft);
        }
        if (campaign.cityAt(end).isPresent()) {
            return null;
        }
        List<Hex> tail = campaign.findRoute(end, goal, troopsOf(army), campaign.raining(), army.factionId());
        if (tail == null || tail.size() < 2) {
            return null;
        }
        List<Hex> joined = new ArrayList<>(draft);
        joined.addAll(tail.subList(1, tail.size()));
        return joined;
    }

    /** 路线不能使用的原因；可以使用则为空。goal 为任务终点。 */
    public static Optional<String> blocker(Campaign campaign, Army army, List<Hex> path, Hex goal) {
        if (path == null || path.size() < 2) {
            return Optional.of("路线太短");
        }
        if (!path.get(0).equals(army.hex())) {
            return Optional.of("路线须从部队所在格开始");
        }
        if (!path.get(path.size() - 1).equals(goal)) {
            return Optional.of("路线终点与任务目标不一致");
        }
        for (int i = 0; i < path.size(); i++) {
            Hex h = path.get(i);
            if (!campaign.map().contains(h) || !Armies.passable(campaign, h)) {
                return Optional.of("该格不可通行");
            }
            boolean end = i == path.size() - 1;
            City city = campaign.cityAt(h).orElse(null);
            if (city != null && !end) {
                return Optional.of("城池格只能作为终点");
            }
            if (i == 0) {
                continue;
            }
            Hex prev = path.get(i - 1);
            if (HexMath.distance(prev, h) != 1) {
                return Optional.of("路线必须逐格相连");
            }
            if (!stepOpen(campaign, army, prev, h, end)) {
                return Optional.of("该格不可通行");
            }
        }
        return Optional.empty();
    }

    private static List<Hex> start(Army army, List<Hex> draft) {
        if (draft == null || draft.isEmpty() || !draft.get(0).equals(army.hex())) {
            return new ArrayList<>(List.of(army.hex()));
        }
        return new ArrayList<>(draft);
    }

    private static boolean endsOnCity(Campaign campaign, List<Hex> path) {
        return path.size() > 1 && campaign.cityAt(path.get(path.size() - 1)).isPresent();
    }

    private static List<Hex> appendRoute(Campaign campaign, Army army, List<Hex> path, Hex to) {
        Hex from = path.get(path.size() - 1);
        List<Hex> add = campaign.findRoute(from, to, troopsOf(army), campaign.raining(), army.factionId());
        if (add == null || add.size() < 2) {
            return null;
        }
        path.addAll(add.subList(1, add.size()));
        return path;
    }

    private static boolean stepOpen(Campaign campaign, Army army, Hex from, Hex to, boolean allowCity) {
        if (!campaign.map().contains(to) || !Armies.passable(campaign, to)) {
            return false;
        }
        if (!allowCity && campaign.cityAt(to).isPresent()) {
            return false;
        }
        boolean embarked = army.embarked() || Marching.openWater(campaign.map(), from);
        if (!from.equals(army.hex())) {
            embarked = Marching.openWater(campaign.map(), from);
        }
        return Marching.enterCost(campaign.map(), from, to, troopsOf(army), campaign.raining(),
            campaign.hasFerry(from), embarked, campaign.hasFerry(to)) != Marching.BLOCKED;
    }
}
