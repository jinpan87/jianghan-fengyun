package com.jianghan.fengyun.sim.battle;

import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.Facility;
import com.jianghan.fengyun.sim.economy.CityEconomy;
import com.jianghan.fengyun.sim.economy.CityOutlook;
import com.jianghan.fengyun.sim.economy.CityTurnPreview;
import com.jianghan.fengyun.sim.economy.FacilityWork;
import com.jianghan.fengyun.sim.economy.Recruiting;
import com.jianghan.fengyun.sim.economy.Supervision;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.economy.Season;
import com.jianghan.fengyun.sim.officer.Loyalty;
import com.jianghan.fengyun.sim.world.HexMath;

/**
 * 旬末结算（设计书 4.3）：
 * 每旬——设施监管办事、增兵、伤兵恢复、人口增长、民心维护；
 * 月末（每第 3 旬）——税金入账再发饷；季末（每第 9 旬）——产粮入账再扣守军口粮。
 * 先入账再支出，缺额不透支，缺额按比例扣士气。
 */
public final class DecadeSettlement {

    private DecadeSettlement() {
    }

    /** 结算全部城池并进入下一旬，返回一句摘要。 */
    public static String settle(Campaign campaign) {
        WarJudge.judge(campaign);
        int d = campaign.decade();
        boolean monthEnd = d % CityOutlook.DECADES_PER_MONTH == 0;
        boolean quarterEnd = d % CityOutlook.DECADES_PER_QUARTER == 0;
        int shortGold = 0;
        int shortFood = 0;
        int recruited = 0;
        for (City city : campaign.cities()) {
            boolean captured = campaign.capturedThisDecade().contains(city.id());
            boolean besieged = isBesieged(campaign, city);
            double trade = captured ? 0.0 : besieged ? 0.6 : 1.0;
            double govern = campaign.governanceScore(city);
            CityTurnPreview p = CityEconomy.preview(
                city, govern, campaign.officersIn(city.id()).size(), campaign.season(), trade);

            // 先让设施监管办事（改变农商等），再入账与招兵
            FacilityWork.resolve(campaign, city);

            if (monthEnd) {
                int tax = (int) Math.floor(p.tax() * (1 + Supervision.bonus(campaign, city, Facility.MARKET)) + 1e-9)
                    * CityOutlook.DECADES_PER_MONTH;
                int pay = p.payroll() * CityOutlook.DECADES_PER_MONTH;
                city.setGold(city.gold() + tax);
                if (city.gold() >= pay) {
                    city.setGold(city.gold() - pay);
                } else {
                    double miss = (pay - city.gold()) / (double) Math.max(1, pay);
                    city.setGold(0);
                    city.setMorale(Math.max(0, city.morale() - (int) Math.ceil(12 * miss)));
                    shortGold++;
                }
            }
            if (quarterEnd) {
                int grain = (int) Math.floor(p.grain() * (1 + Supervision.bonus(campaign, city, Facility.FARM)) + 1e-9)
                    * CityOutlook.DECADES_PER_QUARTER;
                int ration = p.tenDayFood() * CityOutlook.DECADES_PER_QUARTER;
                int food = city.food() + grain - ration;
                if (food < 0) {
                    double miss = -food / (double) Math.max(1, ration);
                    city.setMorale(Math.max(0, city.morale() - (int) Math.ceil(12 * Math.min(1, miss))));
                    food = 0;
                    shortFood++;
                }
                city.setFood(food);
            }

            if (city.recruiting() && !captured) {
                recruited += Recruiting.apply(campaign, city);
            }

            if (!besieged && !captured) {
                double office = Supervision.bonus(campaign, city, Facility.OFFICE);
                int delta = (int) (city.population() * (city.loyalty() - 60) / 20_000.0 * (1 + office));
                city.setPopulation(Math.min(city.tier().populationCap(), city.population() + Math.max(0, delta)));
                int maintain = (int) ((govern - 60) / 20);
                if (maintain > 0 && office > 0) {
                    maintain += (int) Math.floor(2 * Supervision.governScore(
                        Supervision.supervisor(campaign, city, Facility.OFFICE).orElseThrow()) / 100.0);
                }
                city.setLoyalty(Math.max(0, Math.min(100, city.loyalty() + maintain)));
                heal(city, 0.25);
            } else if (besieged) {
                city.setLoyalty(Math.max(0, city.loyalty() - 3));
            }
        }
        campaign.capturedThisDecade().clear();
        Season before = campaign.season();
        campaign.advanceDecade();
        campaign.beginDecade();
        if (campaign.season() != before) {
            Loyalty.seasonTurn(campaign);
        }
        String weather = campaign.raining() ? "雨" : "晴";
        String extra = (monthEnd ? "，月末税金与军饷已结" : "")
            + (quarterEnd ? "，季末产粮与口粮已结" : "")
            + (recruited > 0 ? "，各城增兵 " + recruited : "")
            + (shortGold > 0 ? "，" + shortGold + " 城军饷不足" : "")
            + (shortFood > 0 ? "，" + shortFood + " 城缺粮" : "");
        String summary = "第 " + campaign.decade() + " 旬开始，天气：" + weather + extra + "。";
        campaign.log(summary);
        return summary;
    }

    /** 两支以上敌军贴城、且没有友军时视为被围。 */
    public static boolean isBesieged(Campaign campaign, City city) {
        int enemies = 0;
        int friends = 0;
        for (Army a : campaign.armies()) {
            if (HexMath.distance(a.hex(), city.hex()) != 1) {
                continue;
            }
            if (a.factionId().equals(city.factionId())) {
                friends++;
            } else if (a.mission() != null && a.mission().kind() == com.jianghan.fengyun.sim.army.Mission.MissionKind.ATTACK_CITY
                && a.mission().cityStance() == com.jianghan.fengyun.sim.army.Mission.CityStance.BESIEGE) {
                enemies += 2;
            } else {
                enemies++;
            }
        }
        return enemies >= 2 && friends == 0;
    }

    private static void heal(City city, double rate) {
        for (TroopType t : TroopType.values()) {
            int heal = (int) Math.floor(city.pool().wounded(t) * rate);
            city.pool().setWounded(t, city.pool().wounded(t) - heal);
            city.pool().setReady(t, city.pool().ready(t) + heal);
        }
    }
}