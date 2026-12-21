package com.jianghan.fengyun.sim.diplomacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import com.jianghan.fengyun.sim.city.City;
import org.junit.jupiter.api.Test;

class DiplomacyTest {

    @Test
    void allianceStopsHostility() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        campaign.addRelation(JianghanScenario.LIU, JianghanScenario.CAO, 40);
        assertEquals(65, campaign.relation(JianghanScenario.LIU, JianghanScenario.CAO));
        City city = campaign.city("xiaopei");
        Diplomacy.ally(campaign, city, JianghanScenario.CAO);
        assertFalse(campaign.hostile(JianghanScenario.LIU, JianghanScenario.CAO));
        assertTrue(campaign.alliedOrTruce(JianghanScenario.LIU, JianghanScenario.CAO));
    }
}
