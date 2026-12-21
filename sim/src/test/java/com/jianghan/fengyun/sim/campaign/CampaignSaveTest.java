package com.jianghan.fengyun.sim.campaign;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.Formation;
import com.jianghan.fengyun.sim.army.SlotId;
import com.jianghan.fengyun.sim.army.SlotPlan;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.army.WorkSite;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.OfficerRole;
import com.jianghan.fengyun.sim.officer.Person;
import com.jianghan.fengyun.sim.world.Landmark;
import com.jianghan.fengyun.sim.world.Terrain;
import java.util.List;
import org.junit.jupiter.api.Test;

class CampaignSaveTest {

    @Test
    void roundTripKeepsProgressAndUnfinishedOrders() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.CAO);
        City city = campaign.city("chenliu");
        city.setGold(4321);
        campaign.found(JianghanScenario.CAO);
        campaign.addRelation(JianghanScenario.CAO, JianghanScenario.LIU, 10);
        campaign.log("测试战报");
        Officer general = campaign.officersIn(city.id()).stream()
            .filter(o -> !o.id().equals(city.governorId()))
            .findFirst()
            .orElseThrow();
        Armies.Sortie sortie = new Armies.Sortie(city.id(), general.id(), null, List.of(), List.of(),
            Formation.BALANCED, List.of(new SlotPlan(SlotId.VANGUARD, TroopType.INFANTRY, 800)),
            600, campaign.city("puyang").hex(), null);
        Army army = Armies.sortie(campaign, sortie);
        city.setFood(2100);
        Landmark fan = campaign.map().landmarks().stream().filter(m -> m.id().equals("fancheng")).findFirst().orElseThrow();
        fan.advance(JianghanScenario.CAO);
        campaign.map().set(fan.hex(), Terrain.FORT);
        WorkSite hold = new WorkSite(WorkSite.Kind.FORTRESS, fan.hex(), JianghanScenario.CAO);
        hold.restore(5, true, 360);
        campaign.sites().add(hold);
        Person visitor = campaign.tavernVisitor("chenliu").orElseThrow();
        Officer recruited = new Officer("o_" + visitor.id(), visitor, JianghanScenario.CAO, "chenliu", OfficerRole.IDLE);
        campaign.addOfficer(recruited);
        campaign.clearTavern("chenliu");
        campaign.markTavernTried("chenliu");

        String text = CampaignSave.encode(campaign, "2026-12-22 00:10:00");
        CampaignSave.Meta meta = CampaignSave.peek(text);
        assertEquals("群雄割据 · 兴平元年六月", meta.scenarioName());
        assertEquals(JianghanScenario.CAO, meta.playerId());
        assertEquals("曹操", meta.playerName());
        assertEquals(194, meta.year());
        assertEquals(6, meta.month());

        Campaign loaded = CampaignSave.decode(text);
        assertEquals(JianghanScenario.CAO, loaded.playerFactionId());
        assertTrue(loaded.faction(JianghanScenario.CAO).isPlayer());
        assertEquals(4321, loaded.city("chenliu").gold());
        assertEquals(2100, loaded.city("chenliu").food());
        assertTrue(loaded.isFounded(JianghanScenario.CAO));
        assertEquals(campaign.relation(JianghanScenario.CAO, JianghanScenario.LIU),
            loaded.relation(JianghanScenario.CAO, JianghanScenario.LIU));
        assertTrue(loaded.log().contains("测试战报"));
        assertEquals(campaign.log(), loaded.log());
        assertEquals(1, loaded.armies().size());
        Army again = loaded.armies().get(0);
        assertEquals(army.id(), again.id());
        assertEquals(army.hex(), again.hex());
        assertEquals(army.men(), again.men());
        assertEquals(army.path(), again.path());
        assertEquals(army.pathIndex(), again.pathIndex());
        assertEquals(army.mission().kind(), again.mission().kind());
        assertEquals(army.food(), again.food());
        assertEquals(Terrain.FORT, loaded.map().terrainAt(fan.hex()));
        Landmark loadedFan = loaded.map().landmarks().stream().filter(m -> m.id().equals("fancheng")).findFirst().orElseThrow();
        assertEquals(1, loadedFan.stage());
        assertEquals(JianghanScenario.CAO, loadedFan.owner());
        assertEquals(360, loaded.sites().get(0).durability());
        assertTrue(loaded.officers().stream().anyMatch(o -> o.id().equals(recruited.id())));
        assertTrue(loaded.tavernTried("chenliu"));
        assertEquals(campaign.armySerial(), loaded.armySerial());
        assertEquals(campaign.year(), loaded.year());
        assertEquals(campaign.month(), loaded.month());
        assertEquals(campaign.decade(), loaded.decade());
    }

    @Test
    void brokenChecksumIsRejected() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        String text = CampaignSave.encode(campaign, "2026-12-22 00:10:00");
        String broken = text.replaceFirst("crc\t\\d+", "crc\t1");
        IllegalArgumentException err = assertThrows(IllegalArgumentException.class, () -> CampaignSave.decode(broken));
        assertEquals("存档校验失败", err.getMessage());
    }

    @Test
    void newGameKeepsChosenPlayer() {
        Campaign liu = JianghanScenario.create(JianghanScenario.LIU);
        Campaign cao = JianghanScenario.create(JianghanScenario.CAO);
        assertEquals(JianghanScenario.LIU, liu.playerFactionId());
        assertEquals(JianghanScenario.CAO, cao.playerFactionId());
        assertTrue(cao.faction(JianghanScenario.CAO).isPlayer());
        assertTrue(!cao.faction(JianghanScenario.LIU).isPlayer());
    }
}
