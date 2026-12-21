package com.jianghan.fengyun.sim.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.TroopPool;
import com.jianghan.fengyun.sim.officer.Job;
import com.jianghan.fengyun.sim.officer.Stats5;
import com.jianghan.fengyun.sim.world.Hex;
import org.junit.jupiter.api.Test;

/** 对照设计书 4.3 的算例 A：春季、基准郡城、治理 80、五名武将、十日无战事。 */
class CityEconomyTest {

    private static City baselineCity() {
        City c = City.baselinePrefecture("x", "襄阳", new Hex(0, 0), "liu");
        c.setPool(new TroopPool()
            .setReady(TroopType.INFANTRY, 4_000)
            .setReady(TroopType.SPEAR, 2_500)
            .setReady(TroopType.CAVALRY, 1_500)
            .setReady(TroopType.ARCHER, 1_500)
            .setReady(TroopType.SIEGE, 500));
        return c;
    }

    @Test
    void workedExampleA() {
        City city = baselineCity();
        double governance = Job.GOVERN.score(new Stats5(60, 60, 60, 80, 80)); // 0.7×80+0.3×80 = 80
        assertEquals(80.0, governance, 1e-9);

        CityTurnPreview p = CityEconomy.preview(city, governance, 5, Season.SPRING, 1.0);

        assertEquals(700, p.tax());
        assertEquals(1_280, p.grain());
        assertEquals(200, p.payroll());
        assertEquals(100, p.dailyFood());
        assertEquals(500, p.netGold());
        assertEquals(280, p.netFood());
    }

    @Test
    void commerceScoreMatchesExample() {
        // 政治 90、魅力 80 的武将兴商，设计书给出 E = 87。
        assertEquals(87.0, Job.COMMERCE.score(new Stats5(50, 50, 50, 90, 80)), 1e-9);
    }

    @Test
    void seasonsAverageToOne() {
        double sum = 0;
        for (Season s : Season.values()) {
            sum += s.grainFactor();
        }
        assertEquals(1.0, sum / 4, 1e-9);
        assertEquals(Season.SPRING, Season.ofMonth(3));
        assertEquals(Season.SUMMER, Season.ofMonth(4));
        assertEquals(Season.WINTER, Season.ofMonth(12));
    }

    @Test
    void besiegedCityHasReducedTradeAndConqueredHasNone() {
        City city = baselineCity();
        CityTurnPreview besieged = CityEconomy.preview(city, 80, 5, Season.SPRING, 0.6);
        assertEquals(420, besieged.tax()); // 700 × 0.6
        CityTurnPreview taken = CityEconomy.preview(city, 80, 5, Season.SPRING, 0.0);
        assertEquals(0, taken.tax());
        assertEquals(0, taken.grain());
    }

    @Test
    void woundedCountForPayAndHalfForFood() {
        City city = baselineCity();
        city.pool().setWounded(TroopType.INFANTRY, 1_000);
        CityTurnPreview p = CityEconomy.preview(city, 80, 5, Season.SPRING, 1.0);
        assertEquals(110 + 100, p.payroll());  // ceil(11,000/100) + 20×5
        assertEquals(105, p.dailyFood());      // ceil((10,000 + 0.5×1,000)/100)
    }

    @Test
    void outOfRangeStatsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Stats5(0, 50, 50, 50, 50));
        assertThrows(IllegalArgumentException.class, () -> new Stats5(50, 50, 50, 50, 101));
    }
}
