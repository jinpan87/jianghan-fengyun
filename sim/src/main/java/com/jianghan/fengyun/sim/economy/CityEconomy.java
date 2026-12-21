package com.jianghan.fengyun.sim.economy;

import com.jianghan.fengyun.sim.city.City;

/**
 * 旬末收支公式（设计书 4.3）。所有中间值保留精度，最后入账才取整：
 * 下取整用于金粮入账，上取整用于费用与耗粮。
 */
public final class CityEconomy {

    /** 无太守时按 40 计代理治理能力（设计书第 2 节）。 */
    public static final double ACTING_GOVERNANCE = 40.0;

    /** 每名所辖武将每旬的军饷（金）。 */
    public static final int OFFICER_PAY = 20;

    /** 避免二进制浮点误差把 700 算成 699.9999999。 */
    private static final double EPS = 1e-9;

    private CityEconomy() {
    }

    /** 民心系数 = 0.60 + 0.005H。 */
    public static double loyaltyFactor(int loyalty) {
        return 0.60 + 0.005 * loyalty;
    }

    /** 治理系数 = 0.84 + 0.002 × 太守治理分；治理 80 时为 1。 */
    public static double governanceFactor(double governance) {
        return 0.84 + 0.002 * governance;
    }

    /**
     * @param governance  太守治理分，无太守时传 {@link #ACTING_GOVERNANCE}
     * @param officerCount 该城所辖武将数
     * @param tradeFactor 通商系数：正常 1，被围 0.6，当旬易主 0
     */
    public static CityTurnPreview preview(
        City city, double governance, int officerCount, Season season, double tradeFactor
    ) {
        double loyalty = loyaltyFactor(city.loyalty());
        double govern = governanceFactor(governance);

        int tax = floor(
            (200 + city.population() / 500.0 + 5 * city.commerce()) * loyalty * govern * tradeFactor);
        int grain = floor(
            (400 + city.population() / 200.0 + 10 * city.agriculture())
                * loyalty * govern * season.grainFactor() * tradeFactor);

        int payroll = ceil(city.pool().total() / 100.0) + OFFICER_PAY * officerCount;
        int dailyFood = ceil((city.pool().totalReady() + 0.5 * city.pool().totalWounded()) / 100.0);
        return new CityTurnPreview(tax, grain, payroll, dailyFood, governance);
    }

    private static int floor(double v) {
        return (int) Math.floor(v + EPS);
    }

    private static int ceil(double v) {
        return (int) Math.ceil(v - EPS);
    }
}
