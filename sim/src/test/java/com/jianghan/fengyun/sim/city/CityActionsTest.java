package com.jianghan.fengyun.sim.city;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.economy.FacilityWork;
import com.jianghan.fengyun.sim.economy.Supervision;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.OfficerRole;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import java.util.List;
import org.junit.jupiter.api.Test;

class CityActionsTest {

    private final Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
    private final City own = campaign.city("xiaopei");
    private final City enemy = campaign.city("xiapi");

    private List<Officer> officers() {
        return campaign.officersIn(own.id()).stream().filter(o -> !o.isCaptured()).toList();
    }

    @Test
    void vacantFacilityDoesNothing() {
        for (Facility f : Facility.values()) {
            Supervision.clear(own, f);
        }
        int agri = own.agriculture();
        int commerce = own.commerce();
        int wall = own.wall();
        FacilityWork.resolve(campaign, own);
        assertEquals(agri, own.agriculture());
        assertEquals(commerce, own.commerce());
        assertEquals(wall, own.wall());
        assertEquals("空缺，不办事", FacilityWork.preview(campaign, own, Facility.FARM));
    }

    @Test
    void supervisedFacilityWorksAutomaticallyAtDecadeEnd() {
        own.setAgriculture(20).setCommerce(20).setLoyalty(50).setTraining(30);
        List<Officer> os = officers();
        Facility[] fs = Facility.values();
        for (int i = 0; i < fs.length && i < os.size(); i++) {
            Supervision.assign(campaign, own, fs[i], os.get(i));
        }
        int gold = own.gold();
        int food = own.food();
        String preview = FacilityWork.preview(campaign, own, Facility.FARM);
        assertTrue(preview.startsWith("农业 20 → "), preview);
        FacilityWork.resolve(campaign, own);
        assertTrue(own.agriculture() > 20);
        assertTrue(own.commerce() > 20 || os.size() < 2);
        assertEquals(gold, own.gold(), "监管办事不扣金粮");
        assertEquals(food, own.food());
        own.validate();
    }

    @Test
    void supervisorLeavingStopsTheWork() {
        own.setAgriculture(20);
        Officer o = officers().get(0);
        Supervision.assign(campaign, own, Facility.FARM, o);
        o.placeInArmy("armyX", OfficerRole.LIEUTENANT);
        FacilityWork.resolve(campaign, own);
        assertEquals(20, own.agriculture());
    }

    @Test
    void capturedCityDoesNotWorkThatDecade() {
        own.setAgriculture(20);
        Supervision.assign(campaign, own, Facility.FARM, officers().get(0));
        campaign.capturedThisDecade().add(own.id());
        FacilityWork.resolve(campaign, own);
        assertEquals(20, own.agriculture());
    }

    @Test
    void capsAreRespected() {
        own.setTraining(100).setMorale(100).setLoyalty(100);
        Supervision.assign(campaign, own, Facility.DRILL, officers().get(0));
        Supervision.assign(campaign, own, Facility.OFFICE, officers().get(1));
        assertEquals("训练士气已满", FacilityWork.preview(campaign, own, Facility.DRILL));
        assertEquals("民心已满", FacilityWork.preview(campaign, own, Facility.OFFICE));
        FacilityWork.resolve(campaign, own);
        assertEquals(100, own.training());
        assertEquals(100, own.loyalty());
    }

    @Test
    void betterSupervisorGivesMoreGrowth() {
        own.setAgriculture(10);
        List<Officer> sorted = officers().stream()
            .sorted((a, b) -> Double.compare(FacilityWork.score(Facility.FARM, b), FacilityWork.score(Facility.FARM, a)))
            .toList();
        int best = FacilityWork.gain(own, Facility.FARM, sorted.get(0));
        int worst = FacilityWork.gain(own, Facility.FARM, sorted.get(sorted.size() - 1));
        assertTrue(best >= worst);
    }

    @Test
    void enemyCitiesAndUnopenedActionsAreBlocked() {
        assertEquals("非我方城池", CityActions.blocker(campaign, enemy, CityAction.FOUND, true).orElseThrow());
        assertEquals("未开放", CityActions.blocker(campaign, own, CityAction.TRANSFER, true).orElseThrow());
        assertTrue(CityActions.blocker(campaign, own, CityAction.MARCH, true).isEmpty());
        assertThrows(IllegalStateException.class, () -> CityActions.perform(campaign, own, CityAction.MARCH, true));
    }

    @Test
    void repeatedDecadesNeverBreakCityLimits() {
        List<Officer> os = officers();
        Facility[] fs = Facility.values();
        for (int i = 0; i < fs.length && i < os.size(); i++) {
            Supervision.assign(campaign, own, fs[i], os.get(i));
        }
        for (int i = 0; i < 100; i++) {
            own.setWall(Math.max(0, own.wall() - 500));
            FacilityWork.resolve(campaign, own);
        }
        own.validate();
    }
}
