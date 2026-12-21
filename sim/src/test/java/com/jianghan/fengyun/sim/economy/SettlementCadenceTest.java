package com.jianghan.fengyun.sim.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.battle.DecadeSettlement;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.Facility;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import org.junit.jupiter.api.Test;

class SettlementCadenceTest {

    private final Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
    private final City city = campaign.city("xiaopei");

    private void quiet() {
        // 只测本城：其他势力不干扰
        campaign.cities().forEach(c -> {
            if (c != city) {
                c.setGold(0).setFood(0);
            }
        });
    }

    @Test
    void goldOnlyChangesAtMonthEndAndFoodAtQuarterEnd() {
        quiet();
        int gold0 = city.gold();
        int food0 = city.food();
        for (int i = 1; i <= 2; i++) {
            DecadeSettlement.settle(campaign);
            assertEquals(gold0, city.gold(), "第 " + i + " 旬不入金");
            assertEquals(food0, city.food(), "第 " + i + " 旬不入粮");
        }
        DecadeSettlement.settle(campaign);
        assertTrue(city.gold() != gold0, "第 3 旬月末应结金");
        assertEquals(food0, city.food());
        int gold3 = city.gold();
        for (int i = 4; i <= 8; i++) {
            DecadeSettlement.settle(campaign);
        }
        assertEquals(food0, city.food(), "季末前不动粮");
        assertTrue(city.gold() != gold3);
        DecadeSettlement.settle(campaign);
        assertTrue(city.food() != food0, "第 9 旬季末应结粮");
    }

    @Test
    void monthlyIncomeIsThreeDecadesOfTheFormula() {
        CityOutlook o = CityOutlook.of(campaign, city);
        assertEquals(o.decadeTax() * 3, o.monthTax());
        assertEquals(o.decadePayroll() * 3, o.monthPayroll());
        assertEquals(o.decadeGrain() * 9, o.quarterGrain());
        assertEquals(o.dailyFood() * 90, o.quarterRation());
    }

    @Test
    void supervisorRaisesIncomeByGovernanceUpToTwentyPercent() {
        CityOutlook before = CityOutlook.of(campaign, city);
        Officer best = campaign.officersIn(city.id()).stream()
            .max(java.util.Comparator.comparingDouble(Supervision::governScore)).orElseThrow();
        Supervision.assign(campaign, city, Facility.MARKET, best);
        Supervision.assign(campaign, city, Facility.FARM,
            campaign.officersIn(city.id()).stream().filter(o -> o != best).findFirst().orElseThrow());
        CityOutlook after = CityOutlook.of(campaign, city);
        assertTrue(after.monthTax() > before.monthTax());
        assertTrue(after.quarterGrain() > before.quarterGrain());
        assertTrue(after.monthTax() <= before.monthTax() * 1.2 + 3);
        assertTrue(Supervision.bonusOf(best) <= 0.20);
    }

    @Test
    void supervisorLeavingCityVoidsTheBonus() {
        Officer o = campaign.officersIn(city.id()).get(0);
        Supervision.assign(campaign, city, Facility.MARKET, o);
        assertTrue(Supervision.bonus(campaign, city, Facility.MARKET) > 0);
        o.placeInArmy("a1", com.jianghan.fengyun.sim.officer.OfficerRole.LIEUTENANT);
        assertEquals(0.0, Supervision.bonus(campaign, city, Facility.MARKET));
    }

    @Test
    void oneOfficerSupervisesOnlyOneFacility() {
        Officer o = campaign.officersIn(city.id()).get(0);
        Supervision.assign(campaign, city, Facility.MARKET, o);
        assertTrue(Supervision.blocker(campaign, city, Facility.FARM, o).isPresent());
    }

    @Test
    void recruitingGrowsEveryDecadeAndStopsAtCap() {
        city.setRecruiting(true);
        city.setGold(100_000).setFood(100_000);
        int before = city.pool().total();
        int n = Recruiting.amount(campaign, city);
        assertTrue(n > 0 && n % 100 == 0);
        DecadeSettlement.settle(campaign);
        assertEquals(before + n, city.pool().total());
        city.pool().setReady(TroopType.INFANTRY, city.garrisonCap() - city.pool().total() + city.pool().ready(TroopType.INFANTRY));
        assertEquals(city.garrisonCap(), city.pool().total());
        int gold = city.gold();
        int pop = city.population();
        assertEquals(0, Recruiting.amount(campaign, city));
        assertEquals("驻军已满", Recruiting.blocker(city));
        assertEquals(0, Recruiting.apply(campaign, city));
        assertEquals(gold, city.gold());
        assertEquals(pop, city.population());
        city.validate();
    }

    @Test
    void thirtySixDecadesKeepCitiesValid() {
        for (int i = 0; i < 36; i++) {
            com.jianghan.fengyun.sim.ai.AiPlanner.plan(campaign);
            DecadeSettlement.settle(campaign);
        }
        campaign.cities().forEach(City::validate);
    }
}