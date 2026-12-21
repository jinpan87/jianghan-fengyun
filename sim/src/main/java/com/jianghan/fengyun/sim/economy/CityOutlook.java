package com.jianghan.fengyun.sim.economy;

import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.Facility;
import com.jianghan.fengyun.sim.campaign.Campaign;

/**
 * 城市收支前瞻（设计书 4.3）：金按月、粮按季、增兵按旬，均含设施监管加成。
 * 取当前城况、无战事、无易主；实际结算以结算时的城况为准。
 */
public record CityOutlook(
    int decadeTax,
    int decadeGrain,
    int decadePayroll,
    int dailyFood,
    int monthTax,
    int monthPayroll,
    int quarterGrain,
    int quarterRation,
    int decadeRecruit,
    String recruitBlocker,
    int decadesToMonthEnd,
    int decadesToQuarterEnd
) {

    public static final int DECADES_PER_MONTH = 3;
    public static final int DECADES_PER_QUARTER = 9;

    public int monthNetGold() {
        return monthTax - monthPayroll;
    }

    public int quarterNetFood() {
        return quarterGrain - quarterRation;
    }

    public static CityOutlook of(Campaign campaign, City city) {
        return of(campaign, city, 1.0);
    }

    public static CityOutlook of(Campaign campaign, City city, double trade) {
        CityTurnPreview p = CityEconomy.preview(
            city, campaign.governanceScore(city), campaign.officersIn(city.id()).size(), campaign.season(), trade);
        int tax = bonused(p.tax(), Supervision.bonus(campaign, city, Facility.MARKET));
        int grain = bonused(p.grain(), Supervision.bonus(campaign, city, Facility.FARM));
        int d = campaign.decade();
        return new CityOutlook(
            tax, grain, p.payroll(), p.dailyFood(),
            tax * DECADES_PER_MONTH, p.payroll() * DECADES_PER_MONTH,
            grain * DECADES_PER_QUARTER, p.tenDayFood() * DECADES_PER_QUARTER,
            Recruiting.amount(campaign, city), Recruiting.blocker(city),
            (DECADES_PER_MONTH - d % DECADES_PER_MONTH) % DECADES_PER_MONTH,
            (DECADES_PER_QUARTER - d % DECADES_PER_QUARTER) % DECADES_PER_QUARTER);
    }

    private static int bonused(int base, double bonus) {
        return (int) Math.floor(base * (1 + bonus) + 1e-9);
    }
}