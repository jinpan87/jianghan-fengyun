package com.jianghan.fengyun.sim.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.CampaignSave;
import com.jianghan.fengyun.sim.campaign.Dice;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.OfficerRole;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.CRC32;
import org.junit.jupiter.api.Test;

class CaptiveDispositionTest {

    @Test
    void rulerOutsideFallenCityIsNotCaptured() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        giveCity(campaign, "beihai", JianghanScenario.YUANSHAO);
        occupyWithEscape(campaign, "beihai", JianghanScenario.LIU);
        Officer ruler = campaign.officer(campaign.rulerId(JianghanScenario.YUANSHAO));
        assertFalse(ruler.isCaptured());
        assertEquals("ye", ruler.cityId());
        assertTrue(campaign.pendingCaptives().stream().noneMatch(p -> p.officerId().equals(ruler.id())));
    }

    @Test
    void rulerOftenEscapesWhenOtherCitiesRemain() {
        int escaped = 0;
        int captured = 0;
        for (int day = 0; day < 10; day++) {
            Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
            giveCity(campaign, "beihai", JianghanScenario.YUANSHAO);
            campaign.restoreClock(campaign.year(), campaign.month(), campaign.decade(), day,
                campaign.season(), campaign.raining());
            occupyWithEscape(campaign, "ye", JianghanScenario.LIU);
            Officer ruler = campaign.officer(campaign.rulerId(JianghanScenario.YUANSHAO));
            if (ruler.isCaptured()) {
                captured++;
            } else {
                escaped++;
                assertEquals("beihai", ruler.cityId());
            }
        }
        assertTrue(escaped > captured, "尚有他城时君主应多数突围，实际逃走 " + escaped + " 被俘 " + captured);
    }

    @Test
    void holdKeepsPrisonerAndReleaseReturnsHome() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        giveCity(campaign, "beihai", JianghanScenario.YUANSHAO);
        occupyWithEscape(campaign, "beihai", JianghanScenario.LIU);
        String captiveId = campaign.pendingCaptives().get(0).officerId();
        CaptiveDisposition.apply(campaign, captiveId, CaptiveDisposition.Choice.HOLD);
        Officer held = campaign.officer(captiveId);
        assertTrue(held.isCaptured());
        assertEquals("beihai", held.prisonCityId());
        assertFalse(campaign.hasPlayerPendingCaptives());

        forceCaptureCity(campaign, "ye", JianghanScenario.LIU);
        String rulerId = campaign.rulerId(JianghanScenario.YUANSHAO);
        holdUntil(campaign, rulerId);
        CaptiveDisposition.apply(campaign, rulerId, CaptiveDisposition.Choice.RELEASE);
        Officer ruler = campaign.officer(rulerId);
        assertFalse(ruler.isCaptured());
        assertEquals(JianghanScenario.YUANSHAO, ruler.factionId());
        assertFalse(campaign.citiesOf(JianghanScenario.YUANSHAO).isEmpty());
        assertTrue(campaign.citiesOf(JianghanScenario.YUANSHAO).stream()
            .anyMatch(c -> c.id().equals(ruler.cityId())));
    }

    @Test
    void recruitingCapturedRulerUsuallyAnnexesFaction() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        giveCity(campaign, "beihai", JianghanScenario.YUANSHAO);
        forceCaptureCity(campaign, "ye", JianghanScenario.LIU);
        String rulerId = campaign.rulerId(JianghanScenario.YUANSHAO);
        holdUntil(campaign, rulerId);
        Officer ruler = campaign.officer(rulerId);
        double rate = CaptiveDisposition.rulerRecruitRate(campaign, campaign.city("ye"), ruler);
        assertTrue(rate >= 0.70);
        boolean recruited = false;
        for (int day = 0; day < 10 && !recruited; day++) {
            campaign.restoreClock(campaign.year(), campaign.month(), campaign.decade(), day,
                campaign.season(), campaign.raining());
            if (Dice.roll(campaign, "rulerRecruit|" + rulerId) < rate) {
                CaptiveDisposition.apply(campaign, rulerId, CaptiveDisposition.Choice.RECRUIT);
                recruited = true;
            }
        }
        assertTrue(recruited, "君主招降应能成功");
        assertTrue(campaign.citiesOf(JianghanScenario.YUANSHAO).isEmpty());
        assertEquals(JianghanScenario.LIU, campaign.city("beihai").factionId());
        assertEquals(JianghanScenario.LIU, ruler.factionId());
    }

    @Test
    void executingRulerLetsDesignatedHeirSucceed() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        giveCity(campaign, "hanzhong", JianghanScenario.MATENG);
        Officer heir = campaign.officers().stream().filter(o -> "马超".equals(o.name())).findFirst().orElseThrow();
        heir.placeInCity("hanzhong", OfficerRole.IDLE);
        forceCaptureCity(campaign, "wuwei", JianghanScenario.LIU);
        String rulerId = campaign.rulerId(JianghanScenario.MATENG);
        holdUntil(campaign, rulerId);
        CaptiveDisposition.apply(campaign, rulerId, CaptiveDisposition.Choice.EXECUTE);
        assertTrue(campaign.officer(rulerId).executed());
        assertEquals(heir.id(), campaign.rulerId(JianghanScenario.MATENG));
        assertEquals(JianghanScenario.MATENG, campaign.city("hanzhong").factionId());
    }

    @Test
    void executingRulerWithoutHeirHandsCitiesToLocalForces() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        giveCity(campaign, "beihai", JianghanScenario.TAOQIAN);
        giveCity(campaign, "jinyang", JianghanScenario.TAOQIAN);
        forceCaptureCity(campaign, "xiapi", JianghanScenario.LIU);
        String rulerId = campaign.rulerId(JianghanScenario.TAOQIAN);
        holdUntil(campaign, rulerId);
        CaptiveDisposition.apply(campaign, rulerId, CaptiveDisposition.Choice.EXECUTE);
        assertTrue(campaign.officer(rulerId).executed());
        assertTrue(campaign.citiesOf(JianghanScenario.TAOQIAN).isEmpty());
        assertTrue(campaign.city("beihai").factionId().startsWith("indep_"));
        assertTrue(campaign.city("jinyang").factionId().startsWith("indep_"));
    }

    @Test
    void saveRoundTripKeepsPendingAndExecuted() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        forceCaptureCity(campaign, "xiapi", JianghanScenario.LIU);
        String rulerId = campaign.rulerId(JianghanScenario.TAOQIAN);
        holdUntil(campaign, rulerId);
        CaptiveDisposition.apply(campaign, rulerId, CaptiveDisposition.Choice.EXECUTE);
        forceCaptureCity(campaign, "wu", JianghanScenario.LIU);
        String text = CampaignSave.encode(campaign, "2026-12-26 18:00:00");
        Campaign loaded = CampaignSave.decode(text);
        assertTrue(loaded.officer(rulerId).executed());
        assertTrue(loaded.hasPlayerPendingCaptives());
        assertEquals(campaign.pendingCaptives().size(), loaded.pendingCaptives().size());
        assertEquals(campaign.heirId(JianghanScenario.LIU), loaded.heirId(JianghanScenario.LIU));
    }

    @Test
    void oldRuleSaveIsRejected() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        String encoded = CampaignSave.encode(campaign, "2026-12-26 18:00:00");
        String body = encoded.substring(0, encoded.lastIndexOf("\ncrc\t") + 1).replace("rule\t0.3.23", "rule\t0.3.21");
        CRC32 crc = new CRC32();
        crc.update(body.getBytes(StandardCharsets.UTF_8));
        String text = body + "crc\t" + crc.getValue() + "\n";
        try {
            CampaignSave.decode(text);
            throw new AssertionError("旧规则版本应被拒绝");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("规则版本不符"));
        }
    }

    private static void holdUntil(Campaign campaign, String officerId) {
        while (!campaign.pendingCaptives().isEmpty()
            && !campaign.pendingCaptives().get(0).officerId().equals(officerId)) {
            CaptiveDisposition.apply(campaign, campaign.pendingCaptives().get(0).officerId(),
                CaptiveDisposition.Choice.HOLD);
        }
    }

    private static void giveCity(Campaign campaign, String cityId, String factionId) {
        City city = campaign.city(cityId);
        for (Officer officer : List.copyOf(campaign.officersIn(cityId))) {
            officer.setFactionId(factionId);
        }
        city.setFactionId(factionId);
    }

    private static void occupyWithEscape(Campaign campaign, String cityId, String winner) {
        City city = campaign.city(cityId);
        String old = city.factionId();
        CaptiveDisposition.captureCityOfficers(campaign, city, winner);
        finishOccupy(campaign, city, old, winner);
    }

    private static void forceCaptureCity(Campaign campaign, String cityId, String winner) {
        City city = campaign.city(cityId);
        String old = city.factionId();
        for (Officer officer : List.copyOf(campaign.officers())) {
            if (cityId.equals(officer.cityId())) {
                officer.capture(winner, cityId);
            }
        }
        finishOccupy(campaign, city, old, winner);
    }

    private static void finishOccupy(Campaign campaign, City city, String old, String winner) {
        city.setGovernorId(null);
        city.setFactionId(winner);
        Officer captor = campaign.officers().stream()
            .filter(o -> winner.equals(o.factionId()) && o.cityId() != null && !o.isCaptured())
            .filter(o -> !o.id().equals(campaign.city(o.cityId()).governorId()))
            .findFirst()
            .orElseThrow();
        captor.placeInCity(city.id(), OfficerRole.IDLE);
        CaptiveDisposition.afterCapture(campaign, city, old, winner);
    }
}
