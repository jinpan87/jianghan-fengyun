package com.jianghan.fengyun.sim.economy;

/**
 * 一座城在无战事、无新命令时的旬末收支预览（设计书 4.3 与算例 A）。
 *
 * @param tax          税金（金）
 * @param grain        净产粮（粮，已扣居民自用）
 * @param payroll      军饷（金），含兵饷与武将俸禄
 * @param dailyFood    日耗粮
 * @param governance   采用的太守治理分
 */
public record CityTurnPreview(int tax, int grain, int payroll, int dailyFood, double governance) {

    /** 十个游戏日的军粮消耗，旬末不再扣第二次。 */
    public int tenDayFood() {
        return dailyFood * 10;
    }

    public int netGold() {
        return tax - payroll;
    }

    public int netFood() {
        return grain - tenDayFood();
    }
}
