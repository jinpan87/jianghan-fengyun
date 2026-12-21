package com.jianghan.fengyun.sim.army;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.battle.WarRunner;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

class SplitMergeTest {

    private final Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);

    private Army sortie(City from, int men) {
        Officer general = campaign.officersIn(from.id()).stream()
            .filter(o -> !o.id().equals(from.governorId()))
            .max(Comparator.comparingInt(o -> o.stats().lead())).orElseThrow();
        List<String> rest = campaign.officersIn(from.id()).stream()
            .filter(o -> !o.id().equals(general.id()) && !o.id().equals(from.governorId()))
            .map(Officer::id).limit(2).toList();
        Hex target = HexMath.neighbors(from.hex()).get(0);
        var order = new Armies.Sortie(from.id(), general.id(), rest.isEmpty() ? null : rest.get(0),
            rest.size() < 2 ? List.of() : List.of(rest.get(1)), List.of(), Formation.BALANCED,
            List.of(new SlotPlan(SlotId.VANGUARD, TroopType.INFANTRY, men)), 4000, target, Mission.moveTo(target));
        return Armies.sortie(campaign, order);
    }

    @Test
    void splitKeepsMenFoodAndOfficers() {
        Army army = sortie(campaign.city("xiaopei"), 3000);
        int men = army.men();
        int food = army.food();
        int officers = Armies.officersOf(campaign, army).size();
        String vanLead = Armies.officersOf(campaign, army).stream()
            .map(Officer::id).filter(id -> !id.equals(army.generalId())).findFirst().orElseThrow();
        Army van = Armies.split(campaign, army, vanLead, 1000);
        assertEquals(1000, van.men());
        assertEquals(2000, army.men());
        assertEquals(men, army.men() + van.men());
        assertEquals(food, army.food() + van.food());
        assertEquals(officers, Armies.officersOf(campaign, army).size() + Armies.officersOf(campaign, van).size());
        assertEquals(1, HexMath.distance(army.hex(), van.hex()));
        assertEquals(vanLead, van.generalId());
    }

    @Test
    void mergeRestoresTheSplitArmy() {
        Army army = sortie(campaign.city("xiaopei"), 3000);
        int men = army.men();
        String vanLead = Armies.officersOf(campaign, army).stream()
            .map(Officer::id).filter(id -> !id.equals(army.generalId())).findFirst().orElseThrow();
        Army van = Armies.split(campaign, army, vanLead, 1000);
        assertTrue(Armies.mergeBlocker(campaign, army, van).isEmpty());
        Armies.merge(campaign, army, van);
        assertEquals(men, army.men());
        assertTrue(campaign.armies().stream().noneMatch(a -> a.id().equals(van.id())));
    }

    @Test
    void followWaitsWhileVanguardTouchesEnemyThenClosesIn() {
        Army main = sortie(campaign.city("xiaopei"), 3000);
        String vanLead = Armies.officersOf(campaign, main).stream()
            .map(Officer::id).filter(id -> !id.equals(main.generalId())).findFirst().orElseThrow();
        Army van = Armies.split(campaign, main, vanLead, 1000);
        City foeCity = campaign.city("puyang");
        Officer foeLead = campaign.officersIn(foeCity.id()).stream()
            .filter(o -> !o.id().equals(foeCity.governorId()))
            .max(Comparator.comparingInt(o -> o.stats().lead())).orElseThrow();
        Hex foeTarget = HexMath.neighbors(foeCity.hex()).get(0);
        Army foe = Armies.sortie(campaign, new Armies.Sortie(foeCity.id(), foeLead.id(), null, List.of(), List.of(),
            Formation.BALANCED, List.of(new SlotPlan(SlotId.VANGUARD, TroopType.INFANTRY, 1500)),
            3000, foeTarget, Mission.moveTo(foeTarget)));
        Hex beside = HexMath.neighbors(van.hex()).stream()
            .filter(h -> campaign.map().contains(h) && campaign.armyAt(h).isEmpty()
                && campaign.cityAt(h).isEmpty() && Armies.passable(campaign, h)
                && !h.equals(main.hex()))
            .findFirst().orElseThrow();
        foe.setHex(beside);
        foe.setPath(List.of(beside));
        foe.setMission(null);
        foe.setStatus(ArmyStatus.CAMP);
        Hex back = HexMath.neighbors(main.hex()).stream()
            .filter(h -> campaign.map().contains(h) && campaign.armyAt(h).isEmpty()
                && campaign.cityAt(h).isEmpty() && Armies.passable(campaign, h)
                && HexMath.distance(h, van.hex()) > 1)
            .findFirst().orElseThrow();
        main.setHex(back);
        main.setPath(List.of(back));
        assertEquals(1, HexMath.distance(van.hex(), foe.hex()));
        assertTrue(HexMath.distance(main.hex(), van.hex()) > 1);
        Armies.order(campaign, main, Mission.follow(van.id(), van.hex()));
        Hex before = main.hex();
        WarRunner run = new WarRunner(campaign);
        while (run.hasNext()) {
            var ev = run.next();
            if (ev instanceof com.jianghan.fengyun.sim.battle.WarEvent.DayStart d && d.day() == 2) {
                break;
            }
        }
        assertEquals(before, main.hex(), "先头接敌时大军应留在原地");
        Hex away = HexMath.neighbors(foeCity.hex()).stream()
            .filter(h -> campaign.armyAt(h).isEmpty() && campaign.cityAt(h).isEmpty()
                && HexMath.distance(h, van.hex()) > 1)
            .findFirst().orElse(foe.hex());
        foe.setHex(away);
        foe.setPath(List.of(away));
        foe.setStatus(ArmyStatus.CAMP);
        int dist = HexMath.distance(main.hex(), van.hex());
        WarRunner run2 = new WarRunner(campaign);
        while (run2.hasNext()) {
            run2.next();
        }
        assertTrue(HexMath.distance(main.hex(), van.hex()) <= dist);
        assertTrue(HexMath.distance(main.hex(), van.hex()) <= 1 || main.mission() != null);
    }
}
