package com.jianghan.fengyun.sim.army;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.battle.WarRunner;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

class RoutePlanTest {

    private final Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
    private final City home = campaign.city("xiaopei");

    private Army sortie(Hex target) {
        Officer general = campaign.officersIn(home.id()).stream().filter(o -> !o.id().equals(home.governorId()))
            .max(Comparator.comparingInt(o -> o.stats().lead())).orElseThrow();
        var s = new Armies.Sortie(home.id(), general.id(), null, List.of(), List.of(), Formation.BALANCED,
            List.of(new SlotPlan(SlotId.VANGUARD, TroopType.INFANTRY, 1500)), 3000, target, Mission.moveTo(target));
        return Armies.sortie(campaign, s);
    }

    private Hex landNear(Hex center, int dist) {
        for (int dq = -dist; dq <= dist; dq++) {
            for (int dr = -dist; dr <= dist; dr++) {
                Hex h = new Hex(center.q() + dq, center.r() + dr);
                if (HexMath.distance(center, h) != dist || !campaign.map().contains(h)) {
                    continue;
                }
                if (!Armies.passable(campaign, h) || campaign.cityAt(h).isPresent()) {
                    continue;
                }
                if (campaign.findRoute(center, h, List.of(TroopType.INFANTRY), false, home.factionId()) != null) {
                    return h;
                }
            }
        }
        throw new IllegalStateException("找不到合适的格");
    }

    @Test
    void plannedDetourIsKeptInsteadOfShortestPath() {
        Hex goal = landNear(home.hex(), 3);
        Army army = sortie(landNear(home.hex(), 2));
        List<Hex> shortest = campaign.findRoute(army.hex(), goal, RoutePlan.troopsOf(army), false, army.factionId());
        Hex via = null;
        for (Hex n : HexMath.neighbors(army.hex())) {
            if (!campaign.map().contains(n) || !Armies.passable(campaign, n) || campaign.cityAt(n).isPresent()) {
                continue;
            }
            if (shortest.contains(n)) {
                continue;
            }
            List<Hex> rest = campaign.findRoute(n, goal, RoutePlan.troopsOf(army), false, army.factionId());
            if (rest != null && rest.size() >= 2) {
                via = n;
                break;
            }
        }
        assertTrue(via != null, "应能找到一条绕开最短路的邻格");
        List<Hex> planned = new ArrayList<>();
        planned.add(army.hex());
        planned.add(via);
        planned.addAll(campaign.findRoute(via, goal, RoutePlan.troopsOf(army), false, army.factionId()).subList(1,
            campaign.findRoute(via, goal, RoutePlan.troopsOf(army), false, army.factionId()).size()));
        assertNotEquals(shortest, planned);
        assertTrue(Armies.order(campaign, army, Mission.moveTo(goal), planned).isEmpty());
        assertEquals(planned, army.path());
        Hex start = army.hex();
        WarRunner runner = new WarRunner(campaign);
        int guard = 0;
        while (runner.hasNext() && army.hex().equals(start) && guard++ < 400) {
            runner.next();
        }
        assertEquals(goal, army.destination());
        assertTrue(army.path().contains(via), "战事推进后仍应走规划的绕路");
    }

    @Test
    void jumpAndWrongStartAreRejected() {
        Hex goal = landNear(home.hex(), 2);
        Army army = sortie(landNear(home.hex(), 1));
        List<Hex> before = List.copyOf(army.path());
        Mission beforeMission = army.mission();
        Hex far = landNear(army.hex(), 3);
        List<Hex> jump = List.of(army.hex(), far);
        assertEquals("路线必须逐格相连", Armies.order(campaign, army, Mission.moveTo(far), jump).orElseThrow());
        assertEquals(before, army.path());
        assertEquals(beforeMission, army.mission());
        List<Hex> straight = campaign.findRoute(army.hex(), goal, RoutePlan.troopsOf(army), false, army.factionId());
        List<Hex> wrong = new ArrayList<>(straight);
        wrong.set(0, landNear(army.hex(), 1));
        assertEquals("路线须从部队所在格开始",
            Armies.order(campaign, army, Mission.moveTo(goal), wrong).orElseThrow());
        assertEquals(before, army.path());
        assertEquals(beforeMission, army.mission());
    }

    @Test
    void clickExtendAndDragBacktrack() {
        Hex goal = landNear(home.hex(), 2);
        Army army = sortie(landNear(home.hex(), 1));
        List<Hex> draft = RoutePlan.extend(campaign, army, List.of(), goal);
        assertTrue(draft != null && draft.size() >= 2);
        assertEquals(army.hex(), draft.get(0));
        assertEquals(goal, draft.get(draft.size() - 1));
        Hex step = HexMath.neighbors(army.hex()).stream()
            .filter(h -> campaign.map().contains(h) && Armies.passable(campaign, h) && campaign.cityAt(h).isEmpty())
            .findFirst().orElseThrow();
        List<Hex> dragged = RoutePlan.dragTo(campaign, army, List.of(army.hex()), step);
        assertEquals(step, dragged.get(dragged.size() - 1));
        List<Hex> back = RoutePlan.dragTo(campaign, army, dragged, army.hex());
        assertEquals(List.of(army.hex()), back);
    }
}
