package com.jianghan.fengyun.sim.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.Formation;
import com.jianghan.fengyun.sim.army.SlotId;
import com.jianghan.fengyun.sim.army.SlotPlan;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.CampaignSave;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

class CrushSurrenderTest {

    @Test
    void blankCitiesDoNotBlockUnification() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        for (City city : campaign.cities()) {
            if (!Campaign.blank(city.factionId())) {
                city.setFactionId(JianghanScenario.LIU);
            }
        }
        assertTrue(campaign.cities().stream().anyMatch(c -> Campaign.blank(c.factionId())));
        assertEquals(JianghanScenario.LIU, campaign.unifier());
    }

    @Test
    void crushedFactionCanBeAskedWithDoubleForce() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        City city = campaign.city("xiapi");
        campaign.markCrush(JianghanScenario.TAOQIAN, JianghanScenario.LIU, 3);
        City home = campaign.city("xiaopei");
        Officer general = campaign.officersIn(home.id()).stream()
            .filter(o -> !o.id().equals(home.governorId()))
            .max(Comparator.comparingInt(o -> o.stats().lead())).orElseThrow();
        Hex stand = HexMath.neighbors(city.hex()).stream()
            .filter(h -> campaign.map().contains(h) && Armies.passable(campaign, h)
                && campaign.cityAt(h).isEmpty() && !campaign.map().sailable(h))
            .findFirst().orElseThrow();
        for (TroopType t : TroopType.values()) {
            city.pool().setReady(t, Math.min(city.pool().ready(t), 300));
        }
        int garrison = Combat.garrisonMen(city);
        Army army = Armies.sortie(campaign, new Armies.Sortie(home.id(), general.id(), null, List.of(), List.of(),
            Formation.BALANCED, List.of(new SlotPlan(SlotId.VANGUARD, TroopType.INFANTRY, Math.min(4000, Math.max(1, garrison * 3)))),
            800, stand, null));
        army.setHex(stand);
        assertTrue(Surrender.cityBlocker(campaign, army, city).isEmpty());
        assertTrue(Surrender.cityRate(campaign, army, city) >= 0.72);
        campaign.clearCrush(JianghanScenario.TAOQIAN);
        if (Surrender.adjacentMen(campaign, army.factionId(), city) < garrison * 10) {
            assertEquals("相邻兵力须达到守军的十倍", Surrender.cityBlocker(campaign, army, city).orElseThrow());
        }
    }

    @Test
    void warStateSurvivesSave() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.CAO);
        campaign.addBattleLoss(JianghanScenario.LIU, 1200);
        campaign.markCrush(JianghanScenario.LIU, JianghanScenario.CAO, 2);
        String text = CampaignSave.encode(campaign, "2026-12-22 01:00:00");
        Campaign loaded = CampaignSave.decode(text);
        assertEquals(1200, loaded.totalLoss(JianghanScenario.LIU));
        assertTrue(loaded.crushed(JianghanScenario.LIU));
        assertEquals(JianghanScenario.CAO, loaded.crushVictor(JianghanScenario.LIU));
    }

    @Test
    void oldFormatIsRejected() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        String text = CampaignSave.encode(campaign, "2026-12-22 01:00:00").replace("JHSAVE\t2", "JHSAVE\t1");
        int crcAt = text.lastIndexOf("\ncrc\t");
        String body = text.substring(0, crcAt + 1);
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String broken = body + "crc\t" + crc.getValue() + "\n";
        IllegalArgumentException err = org.junit.jupiter.api.Assertions.assertThrows(
            IllegalArgumentException.class, () -> CampaignSave.decode(broken));
        assertEquals("存档格式版本不符", err.getMessage());
    }

    @Test
    void unifyIgnoresBlankAndNeedsOneOwner() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        assertNull(campaign.unifier());
        assertFalse(campaign.citiesOf(JianghanScenario.LIU).isEmpty());
        assertNotNull(campaign.city("xuchang"));
        assertTrue(Campaign.blank(campaign.city("xuchang").factionId()));
    }
}
