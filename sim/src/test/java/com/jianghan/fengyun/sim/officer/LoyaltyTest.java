package com.jianghan.fengyun.sim.officer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import com.jianghan.fengyun.sim.city.City;
import org.junit.jupiter.api.Test;

class LoyaltyTest {

    @Test
    void rulerAndSwornBrothersStayFullyLoyal() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        Officer liu = campaign.officer(campaign.rulerId(JianghanScenario.LIU));
        Officer guan = campaign.officers().stream().filter(o -> "关羽".equals(o.name())).findFirst().orElseThrow();
        Officer zhang = campaign.officers().stream().filter(o -> "张飞".equals(o.name())).findFirst().orElseThrow();
        assertEquals(100, liu.loyalty());
        assertEquals(100, guan.loyalty());
        assertEquals(100, zhang.loyalty());
        Loyalty.set(campaign, guan, 40);
        assertEquals(100, guan.loyalty());
        City city = campaign.city("xiaopei");
        assertTrue(Court.rewardBlocker(campaign, city, liu.id()).isPresent());
        assertTrue(Court.rewardBlocker(campaign, city, guan.id()).isPresent());
    }

    @Test
    void zhouYuIsSwornBrotherOfSunCe() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.SUNCE);
        Officer zhou = campaign.officers().stream().filter(o -> "周瑜".equals(o.name())).findFirst().orElseThrow();
        assertEquals(100, zhou.loyalty());
        assertTrue(Loyalty.fixed(campaign, zhou));
    }

    @Test
    void distantAffinityDropsAfterSeasonChange() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.YUANSHAO);
        Officer zhanghe = campaign.officers().stream().filter(o -> "张郃".equals(o.name())).findFirst().orElseThrow();
        Officer ruler = campaign.officer(campaign.rulerId(JianghanScenario.YUANSHAO));
        assertTrue(Bonds.distance(zhanghe.person().affinity(), ruler.person().affinity()) > 25);
        int before = zhanghe.loyalty();
        assertEquals(80, before);
        boolean dropped = false;
        for (int i = 0; i < 12 && !dropped; i++) {
            campaign.restoreClock(campaign.year(), campaign.month(), campaign.decade() + 1, 0,
                campaign.season(), campaign.raining());
            Loyalty.seasonTurn(campaign);
            dropped = zhanghe.loyalty() < before;
            before = Math.min(before, zhanghe.loyalty());
        }
        assertTrue(dropped, "相性差大于 25 的武将换季后应降低忠诚");
        assertEquals(100, ruler.loyalty());
    }
}
