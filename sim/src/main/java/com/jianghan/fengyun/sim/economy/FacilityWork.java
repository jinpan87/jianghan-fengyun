package com.jianghan.fengyun.sim.economy;

import com.jianghan.fengyun.sim.battle.SiegePressure;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.Facility;
import com.jianghan.fengyun.sim.officer.Job;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.Specialty;
import com.jianghan.fengyun.sim.campaign.Campaign;
import java.util.Optional;

/**
 * 设施监管武将每旬末自动办的事（设计书 4.4）：不需要逐条下令，不预留金粮。
 * 农田、集市涨农业、商业，府署涨民心，校场涨训练与士气，城楼修城墙；增量乘 {@code 1+监管加成}。
 */
public final class FacilityWork {

    /** 校场每旬附带的士气增量。 */
    public static final int DRILL_MORALE = 3;

    private FacilityWork() {
    }

    /** 设施对应的岗位。 */
    public static Job job(Facility f) {
        return switch (f) {
            case FARM -> Job.AGRICULTURE;
            case MARKET -> Job.COMMERCE;
            case OFFICE -> Job.PACIFY;
            case DRILL -> Job.DRILL;
            case TOWER -> Job.WALL_REPAIR;
        };
    }

    /** 监管武将在该设施的有效岗位分 E。 */
    public static double score(Facility f, Officer o) {
        return job(f).score(o.stats());
    }

    private static double specialtyFactor(Facility f, Officer o) {
        Specialty s = o.person().specialty();
        boolean match = (f == Facility.FARM && s == Specialty.FARMER)
            || (f == Facility.MARKET && s == Specialty.MERCHANT)
            || (f == Facility.DRILL && s == Specialty.DRILLMASTER);
        return match ? 1.1 : 1.0;
    }

    /** 该监管人本旬末预计办成的增量（未截断上限前，下取整）。 */
    public static int gain(City city, Facility f, Officer o) {
        double e = score(f, o);
        double mul = (1 + Supervision.bonusOf(o)) * specialtyFactor(f, o);
        double raw = switch (f) {
            case FARM -> (2 + e / 15) * (1 - 0.6 * city.agriculture() / city.tier().developmentCap());
            case MARKET -> (2 + e / 15) * (1 - 0.6 * city.commerce() / city.tier().developmentCap());
            case OFFICE -> 3 + e / 12;
            case DRILL -> (5 + e / 8) * (1 - 0.7 * city.training() / 100.0);
            case TOWER -> 60 + 2 * e;
        };
        return (int) Math.floor(raw * mul + 1e-9);
    }

    /** 这个设施本旬末为什么办不了事；能办则为空。 */
    public static Optional<String> idleReason(Campaign campaign, City city, Facility f) {
        return switch (f) {
            case FARM -> city.agriculture() >= city.tier().developmentCap() ? Optional.of("农业已达上限") : Optional.empty();
            case MARKET -> city.commerce() >= city.tier().developmentCap() ? Optional.of("商业已达上限")
                : SiegePressure.underPressure(campaign, city) ? Optional.of("遭攻击或包围，集市受损") : Optional.empty();
            case OFFICE -> city.loyalty() >= 100 ? Optional.of("民心已满") : Optional.empty();
            case DRILL -> city.training() >= 100 && city.morale() >= 100 ? Optional.of("训练士气已满") : Optional.empty();
            case TOWER -> city.wall() >= city.wallMax() ? Optional.of("城墙完好")
                : SiegePressure.underPressure(campaign, city) ? Optional.of("遭攻击或包围，不能修城") : Optional.empty();
        };
    }

    /** 下一旬预计办成的事，例如「农业 40 → 48」；空缺或办不了时给出原因。 */
    public static String preview(Campaign campaign, City city, Facility f) {
        Optional<Officer> sup = Supervision.supervisor(campaign, city, f);
        if (sup.isEmpty()) {
            return "空缺，不办事";
        }
        Optional<String> why = idleReason(campaign, city, f);
        if (why.isPresent()) {
            return why.get();
        }
        int g = gain(city, f, sup.get());
        return switch (f) {
            case FARM -> "农业 " + city.agriculture() + " → " + Math.min(city.tier().developmentCap(), city.agriculture() + g);
            case MARKET -> "商业 " + city.commerce() + " → " + Math.min(city.tier().developmentCap(), city.commerce() + g);
            case OFFICE -> "民心 " + city.loyalty() + " → " + Math.min(100, city.loyalty() + g);
            case DRILL -> "训练 " + city.training() + " → " + Math.min(100, city.training() + g)
                + "，士气 +" + DRILL_MORALE;
            case TOWER -> "城墙 " + city.wall() + " → " + Math.min(city.wallMax(), city.wall() + g);
        };
    }

    /** 旬末办事：监管人有效才办；城池本旬刚易主则不办。 */
    public static void resolve(Campaign campaign, City city) {
        if (campaign.capturedThisDecade().contains(city.id())) {
            return;
        }
        for (Facility f : Facility.values()) {
            Optional<Officer> sup = Supervision.supervisor(campaign, city, f);
            if (sup.isEmpty() || idleReason(campaign, city, f).isPresent()) {
                continue;
            }
            int g = gain(city, f, sup.get());
            switch (f) {
                case FARM -> city.setAgriculture(Math.min(city.tier().developmentCap(), city.agriculture() + g));
                case MARKET -> city.setCommerce(Math.min(city.tier().developmentCap(), city.commerce() + g));
                case OFFICE -> city.setLoyalty(Math.min(100, city.loyalty() + g));
                case DRILL -> {
                    city.setTraining(Math.min(100, city.training() + g));
                    city.setMorale(Math.min(100, city.morale() + DRILL_MORALE));
                }
                case TOWER -> city.setWall(Math.min(city.wallMax(), city.wall() + g));
            }
        }
    }
}
