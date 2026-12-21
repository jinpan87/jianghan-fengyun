package com.jianghan.fengyun.sim.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import com.jianghan.fengyun.sim.city.City;
import org.junit.jupiter.api.Test;

class TerritoryTest {

    private static final Campaign CAMPAIGN = JianghanScenario.create(JianghanScenario.LIU);
    private static final Territory TERRITORY = Territory.compute(CAMPAIGN.map(), CAMPAIGN.cities());

    @Test
    void everyCityBelongsToItsOwnFaction() {
        for (City c : CAMPAIGN.cities()) {
            String owner = Campaign.blank(c.factionId()) ? null : c.factionId();
            assertEquals(owner, TERRITORY.factionAt(c.hex()).orElse(null), c.name());
            assertEquals(c.id(), TERRITORY.cityAt(c.hex()).orElse(null), c.name());
        }
    }

    @Test
    void seaAndFarAwayLandAreUnowned() {
        // 东海
        Hex sea = GeoProjection.hexAt(124.5, 30.0);
        assertTrue(TERRITORY.factionAt(sea).isEmpty(), "海上无主");
        // 内陆远处也划入最近城池的疆域
        Hex far = GeoProjection.hexAt(105.0, 41.5);
        assertTrue(TERRITORY.cityAt(far).isPresent(), "内陆远处应有所属城市");
    }

    @Test
    void outOfRangeIsEmpty() {
        assertTrue(TERRITORY.factionAt(-1, 0).isEmpty());
        assertTrue(TERRITORY.factionAt(0, 9999).isEmpty());
    }
}
