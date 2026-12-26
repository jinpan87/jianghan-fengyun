package com.jianghan.fengyun.sim.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.Formation;
import com.jianghan.fengyun.sim.army.Mission;
import com.jianghan.fengyun.sim.army.SlotId;
import com.jianghan.fengyun.sim.army.SlotPlan;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import com.jianghan.fengyun.sim.world.Terrain;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

class CombatCompareTest {

    @Test
    void handFormulaStillHolds() {
        assertEquals(483, (int) Math.floor(Combat.rawLoss(8000, 133, 132, 1.0)));
        assertEquals(0.06, Combat.LOSS_RATE, 1e-9);
    }

    @Test
    void balancedPlainFightShowsRoutPressure() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        Army a = army(campaign, campaign.city("xiaopei"), 8000, TroopType.INFANTRY);
        Army b = army(campaign, campaign.city("xiapi"), 6000, TroopType.INFANTRY);
        Hex[] pair = landPair(campaign, Terrain.PLAIN, Terrain.PLAIN);
        place(a, pair[0], pair[1]);
        place(b, pair[1], pair[0]);
        int day = fightUntilRout(campaign, a, b, 12);
        System.out.println("plain rout day=" + day + " aMen=" + a.men() + " bMen=" + b.men()
            + " aMorale=" + a.morale() + " bMorale=" + b.morale());
        assertTrue(day >= 4 && day <= 8, "同量级平原交战应在 4–8 日出现明显退势，实际 " + day);
        assertTrue(a.men() < 8000 || b.men() < 6000);
    }

    @Test
    void hillDefenseOutlastsPlain() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        Army a = army(campaign, campaign.city("xiaopei"), 4000, TroopType.INFANTRY);
        Army b = army(campaign, campaign.city("xiapi"), 4000, TroopType.INFANTRY);
        Hex[] hill = landPair(campaign, Terrain.PLAIN, Terrain.HILL);
        place(a, hill[0], hill[1]);
        place(b, hill[1], hill[0]);
        Strike plainHit;
        {
            Campaign other = JianghanScenario.create(JianghanScenario.LIU);
            Army x = army(other, other.city("xiaopei"), 4000, TroopType.INFANTRY);
            Army y = army(other, other.city("xiapi"), 4000, TroopType.INFANTRY);
            Hex[] plain = landPair(other, Terrain.PLAIN, Terrain.PLAIN);
            place(x, plain[0], plain[1]);
            place(y, plain[1], plain[0]);
            plainHit = Combat.fieldStrike(other, x, y);
        }
        Strike hillHit = Combat.fieldStrike(campaign, a, b);
        assertTrue(hillHit.applied() <= plainHit.applied(), "据丘陵应减少来犯损失");
    }

    @Test
    void cavalryBeatsInfantryOnPlain() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        Army cav = army(campaign, campaign.city("xiaopei"), 400, TroopType.CAVALRY);
        Army inf = army(campaign, campaign.city("xiapi"), 400, TroopType.INFANTRY);
        Hex[] pair = landPair(campaign, Terrain.PLAIN, Terrain.PLAIN);
        place(cav, pair[0], pair[1]);
        place(inf, pair[1], pair[0]);
        Strike hit = Combat.fieldStrike(campaign, cav, inf);
        Campaign other = JianghanScenario.create(JianghanScenario.LIU);
        Army infA = army(other, other.city("xiaopei"), 400, TroopType.INFANTRY);
        Army infB = army(other, other.city("xiapi"), 400, TroopType.INFANTRY);
        Hex[] pair2 = landPair(other, Terrain.PLAIN, Terrain.PLAIN);
        place(infA, pair2[0], pair2[1]);
        place(infB, pair2[1], pair2[0]);
        Strike infHit = Combat.fieldStrike(other, infA, infB);
        assertTrue(hit.atk() > infHit.atk(),
            "骑打步攻击应高于步打步，骑攻=" + hit.atk() + " 步攻=" + infHit.atk());
        assertTrue(hit.applied() >= infHit.applied(), "骑打步减员不应低于步打步");
    }

    @Test
    void fullWallPrefectureLosesWallAndMen() {
        Campaign campaign = JianghanScenario.create(JianghanScenario.LIU);
        City city = campaign.city("xiapi");
        city.setWall(city.wallMax());
        int wall = city.wall();
        int men = Combat.garrisonMen(city);
        Army atk = army(campaign, campaign.city("xiaopei"), 8000, TroopType.INFANTRY);
        Hex gate = HexMath.neighbors(city.hex()).stream()
            .filter(h -> campaign.map().contains(h) && Armies.passable(campaign, h)
                && campaign.cityAt(h).isEmpty() && campaign.armyAt(h).isEmpty())
            .findFirst().orElseThrow();
        place(atk, gate, city.hex());
        atk.setStatus(com.jianghan.fengyun.sim.army.ArmyStatus.CAMP);
        atk.setMission(Mission.attackCity(city.hex(), Mission.CityStance.ASSAULT));
        Strike hit = Combat.siegeStrike(campaign, atk, city);
        assertTrue(hit.wallDamage() > 0, "无器械攻城也应削墙");
        assertTrue(city.wall() < wall);
        assertTrue(Combat.garrisonMen(city) < men);
    }

    private static int fightUntilRout(Campaign campaign, Army a, Army b, int maxDays) {
        for (int day = 1; day <= maxDays; day++) {
            int aBefore = a.men();
            int bBefore = b.men();
            Strike ab = Combat.fieldStrike(campaign, a, b);
            Strike ba = Combat.fieldStrike(campaign, b, a);
            a.setMorale(a.morale() - (int) Math.ceil(60.0 * ba.applied() / Math.max(1, a.men() + ba.applied())));
            b.setMorale(b.morale() - (int) Math.ceil(60.0 * ab.applied() / Math.max(1, b.men() + ab.applied())));
            a.setFatigue(a.fatigue() + 8);
            b.setFatigue(b.fatigue() + 8);
            boolean weak = a.morale() < 40 || b.morale() < 40
                || a.men() < a.initialMen() * 0.5 || b.men() < b.initialMen() * 0.5
                || a.men() <= 0 || b.men() <= 0;
            if (weak) {
                System.out.println("day " + day + " loss " + (aBefore - a.men()) + "/" + (bBefore - b.men()));
                return day;
            }
        }
        return -1;
    }

    private static Army army(Campaign campaign, City from, int men, TroopType troop) {
        from.pool().setReady(troop, Math.max(from.pool().ready(troop), men + 200));
        from.setFood(Math.max(from.food(), 20_000));
        Officer general = campaign.officersIn(from.id()).stream()
            .filter(o -> !o.id().equals(from.governorId()))
            .max(Comparator.comparingInt(o -> o.stats().lead()))
            .or(() -> campaign.officersIn(from.id()).stream().findFirst())
            .orElseThrow();
        Hex target = HexMath.neighbors(from.hex()).stream()
            .filter(h -> campaign.map().contains(h) && campaign.cityAt(h).isEmpty() && Armies.passable(campaign, h))
            .findFirst().orElseThrow();
        return Armies.sortie(campaign, new Armies.Sortie(from.id(), general.id(), null, List.of(), List.of(),
            Formation.BALANCED, List.of(new SlotPlan(SlotId.VANGUARD, troop, men)), 8000, target, Mission.moveTo(target)));
    }

    private static void place(Army army, Hex at, Hex face) {
        army.setHex(at);
        army.setPath(List.of(at, face));
        army.setMission(Mission.moveTo(face));
        army.setStatus(com.jianghan.fengyun.sim.army.ArmyStatus.CAMP);
        army.clearMarch();
    }

    private static Hex[] landPair(Campaign campaign, Terrain ta, Terrain tb) {
        for (int row = 0; row < campaign.map().height(); row++) {
            for (int col = 0; col < campaign.map().width(); col++) {
                Hex a = com.jianghan.fengyun.sim.world.WorldMap.hexAt(col, row);
                if (campaign.map().terrainAt(a) != ta || campaign.cityAt(a).isPresent() || !Armies.passable(campaign, a)) {
                    continue;
                }
                for (Hex b : HexMath.neighbors(a)) {
                    if (!campaign.map().contains(b) || campaign.map().terrainAt(b) != tb
                        || campaign.cityAt(b).isPresent() || !Armies.passable(campaign, b)) {
                        continue;
                    }
                    return new Hex[] {a, b};
                }
            }
        }
        throw new IllegalStateException("找不到对照地形 " + ta + "/" + tb);
    }
}
