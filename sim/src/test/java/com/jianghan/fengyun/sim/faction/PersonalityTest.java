package com.jianghan.fengyun.sim.faction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.ai.AiPlanner;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PersonalityTest {

    @Test
    void labelsAreTheThreeAmbitions() {
        assertEquals("统一州郡", Personality.COMMANDERY.label());
        assertEquals("统一地方", Personality.REGION.label());
        assertEquals("统一全国", Personality.NATION.label());
    }

    @Test
    void expansionScopeFollowsOwnedAndNeighboringProvinces() {
        Set<String> xu = Set.of("徐州");
        assertTrue(Personality.COMMANDERY.allows("徐州", xu));
        assertFalse(Personality.COMMANDERY.allows("兖州", xu));
        assertTrue(Personality.REGION.allows("兖州", xu));
        assertFalse(Personality.REGION.allows("益州", xu));
        assertTrue(Personality.NATION.allows("益州", xu));
    }

    @Test
    void taoqianOnlyTargetsXuzhou() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        Faction tao = campaign.faction(JianghanScenario.TAOQIAN);
        City target = AiPlanner.nearestTarget(campaign, tao, campaign.city("xiapi").hex());
        assertEquals("xiaopei", target.id());
        assertEquals("徐州", target.province());
    }
}
