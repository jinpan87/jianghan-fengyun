package com.jianghan.fengyun.sim.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.ArmyStatus;
import com.jianghan.fengyun.sim.army.Formation;
import com.jianghan.fengyun.sim.army.FormationSlot;
import com.jianghan.fengyun.sim.army.SlotId;
import com.jianghan.fengyun.sim.army.SlotPlan;
import com.jianghan.fengyun.sim.army.SupplyLine;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

class SupplyLineTest {

    private final Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
    private final City home = campaign.city("xiaopei");

    @Test
    void armyBesideOwnCityHasOpenSupply() {
        Army army = sortie();
        assertTrue(SupplyLine.open(campaign, army));
    }

    @Test
    void enemyRingCutsSupply() {
        Army army = sortie();
        Hex stand = cutStand(army);
        assertFalse(SupplyLine.open(campaign, army));
        assertEquals(stand, army.hex());
    }

    @Test
    void cutSupplyWithFoodDoesNotDropMorale() {
        Army army = sortie();
        cutStand(army);
        army.setFood(3000);
        army.setMorale(60);
        runUntilDay(2);
        assertEquals(60, army.morale());
        assertTrue(army.active());
    }

    @Test
    void cutSupplyWithoutFoodDropsMoraleFastAndRoutsAtZero() {
        Army army = sortie();
        cutStand(army);
        army.setFood(0);
        army.setMorale(50);
        int homeMen = home.pool().totalReady();
        String generalId = army.generalId();

        WarRunner runner = new WarRunner(campaign);
        while (runner.hasNext()) {
            WarEvent e = runner.next();
            if (!(e instanceof WarEvent.DayStart start)) {
                continue;
            }
            if (start.day() == 2) {
                assertEquals(30, army.morale());
                assertTrue(army.active());
            } else if (start.day() == 3) {
                assertEquals(10, army.morale());
                assertTrue(army.active());
                assertTrue(army.status() != ArmyStatus.RETREATING);
            } else if (start.day() == 4) {
                break;
            }
        }
        assertFalse(army.active());
        assertEquals(ArmyStatus.DISBANDED, army.status());
        assertEquals(homeMen, home.pool().totalReady());
        Officer general = campaign.officer(generalId);
        assertEquals(home.id(), general.cityId());
        assertNull(general.armyId());
    }

    @Test
    void openSupplyWithoutFoodUsesNormalHunger() {
        Army army = sortie();
        hold(army);
        assertTrue(SupplyLine.open(campaign, army));
        army.setFood(0);
        army.setMorale(60);
        runUntilDay(2);
        assertEquals(48, army.morale());
        assertEquals(1, army.hungryDays());
        assertTrue(army.active());
    }

    private Army sortie() {
        Officer general = campaign.officersIn(home.id()).stream()
            .filter(o -> !o.id().equals(home.governorId()))
            .max(Comparator.comparingInt(o -> o.stats().lead())).orElseThrow();
        Hex target = HexMath.neighbors(home.hex()).get(0);
        return Armies.sortie(campaign, new Armies.Sortie(home.id(), general.id(), null, List.of(), List.of(),
            Formation.BALANCED, List.of(new SlotPlan(SlotId.VANGUARD, TroopType.INFANTRY, 2000)), 1500, target, null));
    }

    private void hold(Army army) {
        army.setMission(null);
        army.setPath(List.of(army.hex()));
        army.setMoveLeft(0);
    }

    private Hex cutStand(Army army) {
        Hex from = army.hex();
        Hex best = null;
        int bestD = Integer.MAX_VALUE;
        for (int r = 0; r < campaign.map().height(); r++) {
            for (int col = 0; col < campaign.map().width(); col++) {
                Hex h = com.jianghan.fengyun.sim.world.WorldMap.hexAt(col, r);
                int d = HexMath.distance(from, h);
                if (d < 4 || d >= bestD || !quietRing(h) || campaign.armyAt(h).isPresent()) {
                    continue;
                }
                bestD = d;
                best = h;
            }
        }
        assertNotNull(best, "找不到可切断粮道的空地");
        army.setHex(best);
        hold(army);
        cutSupply(best);
        assertFalse(SupplyLine.open(campaign, army), "敌军合围后粮道应断开");
        return best;
    }

    private boolean quietRing(Hex h) {
        if (!openField(h)) {
            return false;
        }
        for (Hex n : HexMath.neighbors(h)) {
            if (!openField(n)) {
                return false;
            }
        }
        for (int dq = -2; dq <= 2; dq++) {
            for (int dr = -2; dr <= 2; dr++) {
                Hex ring = new Hex(h.q() + dq, h.r() + dr);
                if (HexMath.distance(h, ring) == 2 && !openField(ring)) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean openField(Hex h) {
        return campaign.map().contains(h) && Armies.passable(campaign, h) && campaign.cityAt(h).isEmpty();
    }

    private void cutSupply(Hex stand) {
        for (int dq = -2; dq <= 2; dq++) {
            for (int dr = -2; dr <= 2; dr++) {
                Hex h = new Hex(stand.q() + dq, stand.r() + dr);
                if (HexMath.distance(stand, h) != 2 || !openField(h) || campaign.armyAt(h).isPresent()) {
                    continue;
                }
                Army blocker = new Army(campaign.nextArmyId(), JianghanScenario.CAO, "chenliu", h,
                    Formation.BALANCED, "p_caocao");
                for (SlotId id : SlotId.values()) {
                    blocker.slots().add(new FormationSlot(id, TroopType.INFANTRY, id == SlotId.VANGUARD ? 800 : 0, 0));
                }
                blocker.setInitialMen(800);
                blocker.setFood(2000);
                blocker.setMorale(80);
                hold(blocker);
                campaign.addArmy(blocker);
            }
        }
    }

    private void runUntilDay(int day) {
        WarRunner runner = new WarRunner(campaign);
        while (runner.hasNext()) {
            WarEvent e = runner.next();
            if (e instanceof WarEvent.DayStart start && start.day() == day) {
                return;
            }
            if (e instanceof WarEvent.DecadeEnd) {
                return;
            }
        }
    }
}
