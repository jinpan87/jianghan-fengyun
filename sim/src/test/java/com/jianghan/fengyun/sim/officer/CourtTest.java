package com.jianghan.fengyun.sim.officer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.Formation;
import com.jianghan.fengyun.sim.army.SlotId;
import com.jianghan.fengyun.sim.army.SlotPlan;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.battle.Duel;
import com.jianghan.fengyun.sim.battle.Surrender;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import java.util.List;
import org.junit.jupiter.api.Test;

class CourtTest {

    private final Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);

    @Test
    void rewardRaisesLoyaltyAndCostsGold() {
        City city = campaign.city("xiaopei");
        Officer ruler = campaign.officer(campaign.rulerId(JianghanScenario.LIU));
        Officer sworn = campaign.officers().stream().filter(o -> "关羽".equals(o.name())).findFirst().orElseThrow();
        assertTrue(Court.rewardBlocker(campaign, city, ruler.id()).isPresent(), "君主不必褒奖");
        assertTrue(Court.rewardBlocker(campaign, city, sworn.id()).isPresent(), "义兄弟不必褒奖");
        Officer o = campaign.officersIn(city.id()).stream()
            .filter(x -> Court.rewardBlocker(campaign, city, x.id()).isEmpty()).findFirst().orElseThrow();
        int gold = city.gold();
        int loyalty = o.loyalty();
        assertEquals(80, loyalty);
        int gain = Court.rewardGain(campaign, city);
        Court.reward(campaign, city, o.id());
        assertEquals(gold - 100, city.gold());
        assertEquals(Math.min(100, loyalty + gain), o.loyalty());
        assertTrue(Court.rewardBlocker(campaign, city, o.id()).isPresent(), "同一武将每旬只能褒奖一次");
    }

    @Test
    void tavernHasAWandererAndNamedOfficersHaveSkills() {
        City city = campaign.city("xiaopei");
        assertTrue(campaign.tavernVisitor(city.id()).isPresent());
        assertEquals(Skill.ASSAULT, campaign.officer("o_p_guanyu").person().skill());
        assertEquals(49, campaign.officers().size());
        assertTrue(campaign.people().size() > 49);
    }

    @Test
    void vanguardCaptainDefaultsToGeneral() {
        City city = campaign.city("xiaopei");
        Officer general = campaign.officersIn(city.id()).stream()
            .filter(o -> !o.id().equals(city.governorId()))
            .max(java.util.Comparator.comparingInt(o -> o.stats().lead())).orElseThrow();
        var s = new Armies.Sortie(city.id(), general.id(), null, List.of(), List.of(), Formation.BALANCED,
            List.of(new SlotPlan(SlotId.VANGUARD, TroopType.INFANTRY, 1200)), 800,
            campaign.city("xiapi").hex(), null);
        Army army = Armies.sortie(campaign, s);
        assertEquals(general.id(), army.captain(SlotId.VANGUARD));
        assertTrue(army.duelEnabled());
        assertEquals(general.id(), Duel.duelist(campaign, army).id());
    }

    @Test
    void tenfoldForceCanDemandCitySurrender() {
        City city = campaign.city("xiapi");
        for (TroopType t : TroopType.values()) {
            city.pool().setReady(t, t == TroopType.INFANTRY ? 400 : 0);
        }
        City home = campaign.city("xiaopei");
        Officer general = campaign.officersIn(home.id()).stream()
            .filter(o -> !o.id().equals(home.governorId()))
            .max(java.util.Comparator.comparingInt(o -> o.stats().lead())).orElseThrow();
        home.pool().setReady(TroopType.INFANTRY, 8_000);
        var s = new Armies.Sortie(home.id(), general.id(), null, List.of(), List.of(), Formation.BALANCED,
            List.of(new SlotPlan(SlotId.VANGUARD, TroopType.INFANTRY, 5_000)),
            2000, city.hex(), null);
        Army army = Armies.sortie(campaign, s);
        army.setHex(com.jianghan.fengyun.sim.world.HexMath.neighbors(city.hex()).get(0));
        assertTrue(Surrender.cityBlocker(campaign, army, city).isEmpty(),
            Surrender.cityBlocker(campaign, army, city).orElse(""));
        String text = Surrender.city(campaign, army, city);
        assertTrue(text.contains("投降") || text.contains("失败"));
    }
}
