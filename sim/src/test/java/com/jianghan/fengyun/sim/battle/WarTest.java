package com.jianghan.fengyun.sim.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.ai.AiPlanner;
import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.Formation;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.CityAction;
import com.jianghan.fengyun.sim.city.CityActions;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import com.jianghan.fengyun.sim.officer.Surnames;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WarTest {

    private final Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);

    @Test
    void lossFormulaFollowsDesignBook() {
        assertEquals(60.0, Combat.rawLoss(1000, 100, 100, 1), 1e-9);
        assertEquals(96.0, Combat.rawLoss(1000, 300, 100, 1), 1e-9, "攻防比最高按 1.6");
        assertEquals(30.0, Combat.rawLoss(1000, 100, 100, 0.5), 1e-9);
        int[] loss = Combat.applyLosses(1000, 900);
        assertEquals(500, loss[0], "单次最多打掉阵位的 50%");
        assertEquals(200, loss[1], "其中 40% 转伤兵");
    }

    @Test
    void designBookHandCheckLosses() {
        assertEquals(483, (int) Math.floor(Combat.rawLoss(8000, 133, 132, 1.0)));
        assertEquals(297, (int) Math.floor(Combat.rawLoss(6000, 120, 145.2, 1.0)));
        assertEquals(604, (int) Math.floor(Combat.rawLoss(8000, 166.25, 132, 1.0)));
        assertEquals(665, (int) Math.floor(Combat.rawLoss(8000, 182.9, 132, 1.0)));
        assertEquals(386, (int) Math.floor(Combat.rawLoss(8000, 133, 165, 1.0)));
        assertEquals(290, (int) Math.floor(Combat.rawLoss(8000, 99.75, 165, 1.0)));
        assertEquals(193, (int) Math.floor(Combat.rawLoss(8000, 133, 198, 0.60)));
    }

    @Test
    void surnameHandlesCompoundNames() {
        assertEquals("诸葛", Surnames.of("诸葛亮"));
        assertEquals("夏侯", Surnames.of("夏侯惇"));
        assertEquals("关", Surnames.of("关羽"));
    }

    private Armies.Sortie order(String cityId, String targetCityId) {
        City city = campaign.city(cityId);
        List<Officer> os = campaign.officersIn(cityId);
        Officer general = os.stream().filter(o -> !o.id().equals(city.governorId()))
            .max(java.util.Comparator.comparingInt(o -> o.stats().lead())).orElseThrow();
        Map<TroopType, Integer> troops = new EnumMap<>(TroopType.class);
        troops.put(TroopType.INFANTRY, 2000);
        troops.put(TroopType.CAVALRY, 1000);
        troops.put(TroopType.ARCHER, 500);
        return new Armies.Sortie(cityId, general.id(), null, List.of(), List.of(), Formation.BALANCED, troops,
            1500, campaign.city(targetCityId).hex());
    }

    @Test
    void sortieMovesMenFoodAndOfficersOutOfTheCity() {
        City xy = campaign.city("xiaopei");
        int before = xy.pool().totalReady();
        int food = xy.food();
        Armies.Sortie s = order("xiaopei", "xiapi");
        Army army = Armies.sortie(campaign, s);
        assertEquals(before - 3500, xy.pool().totalReady());
        assertEquals(food - 1500, xy.food());
        assertEquals(3500, army.men());
        assertEquals(army.id(), campaign.officer(army.generalId()).armyId());
        assertFalse(army.hex().equals(xy.hex()));
        assertTrue(army.hasRoute());
    }

    @Test
    void bannerShowsSurnameUntilTheKingdomIsFounded() {
        Army army = Armies.sortie(campaign, order("xiaopei", "xiapi"));
        String surname = Surnames.of(campaign.officer(army.generalId()).name());
        assertEquals(surname, campaign.bannerText(army));
        City ye = campaign.city("ye");
        assertTrue(CityActions.blocker(campaign, ye, CityAction.FOUND, false).isEmpty());
        CityActions.perform(campaign, ye, CityAction.FOUND, false);
        campaign.found(JianghanScenario.LIU);
        assertEquals("刘备", campaign.bannerText(army));
        assertTrue(CityActions.blocker(campaign, ye, CityAction.FOUND, false).isPresent(), "不能重复建国");
    }

    @Test
    void runnerMarchesArmyAndEmitsMoveEventsThenSettlesDecade() {
        Army army = Armies.sortie(campaign, order("xiaopei", "puyang"));
        var start = army.hex();
        WarRunner runner = new WarRunner(campaign);
        int moves = 0;
        boolean decadeEnd = false;
        while (runner.hasNext()) {
            WarEvent e = runner.next();
            if (e instanceof WarEvent.Move) {
                moves++;
            }
            if (e instanceof WarEvent.DecadeEnd) {
                decadeEnd = true;
            }
        }
        assertTrue(moves >= 5, "十天至少走五步，实际 " + moves);
        assertTrue(decadeEnd);
        assertEquals(2, campaign.decade());
        assertFalse(start.equals(army.hex()));
        assertTrue(runner.finished());
    }

    @Test
    void longSimulationKeepsOfficersAndTroopsConsistent() {
        for (int d = 0; d < 24; d++) {
            AiPlanner.plan(campaign);
            WarRunner runner = new WarRunner(campaign);
            int guard = 0;
            while (runner.hasNext()) {
                runner.next();
                assertTrue(++guard < 100_000, "事件流不收敛");
            }
            for (Officer o : campaign.officers()) {
                int places = (o.cityId() != null ? 1 : 0) + (o.armyId() != null ? 1 : 0)
                    + (o.isCaptured() ? 1 : 0) + (o.executed() || o.wandering() ? 1 : 0);
                assertEquals(1, places, o.name() + " 必须恰好在城、军、俘虏、出逃或已斩之一");
            }
            for (City c : campaign.cities()) {
                assertTrue(c.pool().total() <= c.garrisonCap(), c.name() + " 兵位超限");
                assertTrue(c.food() >= 0 && c.gold() >= 0);
            }
            if (campaign.unifier() != null) {
                break;
            }
        }
        long found = campaign.factions().stream().filter(f -> campaign.isFounded(f.id())).count();
        assertTrue(found >= 1, "电脑势力应当在若干旬后建国");
        assertNotNull(campaign.log());
    }

    @Test
    void siegeCanTakeAnUndefendedCity() {
        City target = campaign.city("xiapi");
        for (TroopType t : TroopType.values()) {
            target.pool().setReady(t, 0);
        }
        target.setWall(0);
        Armies.Sortie s = order("xiaopei", "xiapi");
        s = new Armies.Sortie(s.cityId(), s.generalId(), null, List.of(), List.of(), s.formation(), s.troops(),
            4000, s.target());
        Army army = Armies.sortie(campaign, s);
        WarRunner runner;
        boolean captured = false;
        for (int d = 0; d < 12 && !captured; d++) {
            runner = new WarRunner(campaign);
            while (runner.hasNext()) {
                if (runner.next() instanceof WarEvent.Capture) {
                    captured = true;
                }
            }
            if (army.active() && army.food() <= 0) {
                break;
            }
        }
        assertTrue(captured, "空城无墙应被攻下");
        assertEquals(JianghanScenario.LIU, target.factionId());
        assertFalse(army.active(), "攻下后部队整编入城");
        assertTrue(target.pool().totalReady() > 0);
    }
}