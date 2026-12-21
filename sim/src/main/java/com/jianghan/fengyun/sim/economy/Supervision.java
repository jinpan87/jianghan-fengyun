package com.jianghan.fengyun.sim.economy;

import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.Facility;
import com.jianghan.fengyun.sim.officer.Job;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import java.util.Optional;

/**
 * 设施监管（设计书 4.4）：监管武将的治理分 G = 0.7政 + 0.3魅，加成 b = 0.20 × G / 100，G=100 为满格 +20%。
 * 无人监管、监管人不在本城或被俘时加成为 0。
 */
public final class Supervision {

    public static final double MAX_BONUS = 0.20;

    private Supervision() {
    }

    /** 武将治理分，1–100。 */
    public static double governScore(Officer o) {
        return Job.GOVERN.score(o.stats());
    }

    public static double bonusOf(Officer o) {
        return MAX_BONUS * governScore(o) / 100.0;
    }

    /** 该设施当前有效的监管武将。 */
    public static Optional<Officer> supervisor(Campaign campaign, City city, Facility facility) {
        String id = city.supervisorId(facility);
        if (id == null) {
            return Optional.empty();
        }
        Officer o = campaign.officer(id);
        if (o.isCaptured() || !city.id().equals(o.cityId()) || !o.factionId().equals(city.factionId())) {
            return Optional.empty();
        }
        return Optional.of(o);
    }

    public static double bonus(Campaign campaign, City city, Facility facility) {
        return supervisor(campaign, city, facility).map(Supervision::bonusOf).orElse(0.0);
    }

    /** 该武将在哪个设施上任监管（本城内），没有则 null。 */
    public static Facility facilityOf(Campaign campaign, City city, Officer o) {
        for (Facility f : Facility.values()) {
            if (supervisor(campaign, city, f).map(s -> s.id().equals(o.id())).orElse(false)) {
                return f;
            }
        }
        return null;
    }

    /** 任命监管的不可行原因，可以则为空。 */
    public static Optional<String> blocker(Campaign campaign, City city, Facility facility, Officer o) {
        if (o.isCaptured() || !city.id().equals(o.cityId())) {
            return Optional.of(o.name() + " 不在本城");
        }
        Facility other = facilityOf(campaign, city, o);
        if (other != null && other != facility) {
            return Optional.of(o.name() + " 已在监管" + other.label());
        }
        return Optional.empty();
    }

    /** 任命；原监管人自动卸任。校验失败抛 IllegalStateException。 */
    public static void assign(Campaign campaign, City city, Facility facility, Officer o) {
        Optional<String> why = blocker(campaign, city, facility, o);
        if (why.isPresent()) {
            throw new IllegalStateException(why.get());
        }
        city.setSupervisor(facility, o.id());
    }

    public static void clear(City city, Facility facility) {
        city.setSupervisor(facility, null);
    }
}