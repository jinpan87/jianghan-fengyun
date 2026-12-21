package com.jianghan.fengyun.sim.battle;

import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.FormationSlot;
import com.jianghan.fengyun.sim.army.SlotId;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.Skill;
import com.jianghan.fengyun.sim.officer.Skills;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.Dice;
import com.jianghan.fengyun.sim.world.Terrain;

/** 交战当日的带队技能（设计书 16.3）。 */
public final class BattleSkills {

    public record Mods(double atkMul, double defMul, double wallMul) {
        public static final Mods NONE = new Mods(1, 1, 1);
    }

    private BattleSkills() {
    }

    public static Mods attackMods(Campaign campaign, Army army, FormationSlot slot, Terrain targetTerrain, boolean vsCity) {
        double atk = 1;
        double wall = 1;
        Officer captain = captainOf(campaign, army, slot.slot());
        if (captain != null && canAttackSkill(captain.person().skill(), slot.troop(), vsCity)
            && tryTrigger(campaign, captain)) {
            Skill skill = captain.person().skill();
            switch (skill) {
                case ASSAULT -> atk += 0.18;
                case CHARGE -> atk += 0.20;
                case VOLLEY -> atk += 0.20;
                case FIRE -> {
                    atk += 0.12;
                    if (vsCity || targetTerrain == Terrain.FOREST || targetTerrain == Terrain.CITY) {
                        atk += 0.08;
                    }
                }
                case SIEGE -> wall *= 1.40;
                case INSPIRE -> army.setMorale(army.morale() + 5);
                case HEAL -> army.setFatigue(army.fatigue() - 6);
                default -> {
                }
            }
        }
        return new Mods(atk, 1, wall);
    }

    public static double defenseMul(Campaign campaign, Army army, FormationSlot slot) {
        Officer captain = captainOf(campaign, army, slot.slot());
        if (captain != null && captain.person().skill() == Skill.HOLD && tryTrigger(campaign, captain)) {
            return 1.16;
        }
        return 1;
    }

    private static boolean canAttackSkill(Skill skill, TroopType troop, boolean vsCity) {
        return switch (skill) {
            case ASSAULT -> troop != TroopType.ARCHER;
            case CHARGE -> troop == TroopType.CAVALRY;
            case VOLLEY -> troop == TroopType.ARCHER;
            case FIRE, CONFUSE, INSPIRE, HEAL -> true;
            case SIEGE -> vsCity;
            default -> false;
        };
    }

    public static boolean tryTrigger(Campaign campaign, Officer officer) {
        if (officer.isCaptured() || officer.injured() || campaign.skillUsed(officer.id())) {
            return false;
        }
        double rate = Skills.triggerRate(officer);
        if (Dice.roll(campaign, "skill|" + officer.id()) >= rate) {
            return false;
        }
        campaign.markSkillUsed(officer.id());
        campaign.log(officer.name() + "触发技能「" + officer.person().skill().label() + "」。");
        return true;
    }

    public static void afterStrike(Campaign campaign, Army attacker, Army defender, FormationSlot atkSlot) {
        Officer captain = captainOf(campaign, attacker, atkSlot.slot());
        if (captain == null || !campaign.skillUsed(captain.id())) {
            return;
        }
        Skill skill = captain.person().skill();
        if (skill == Skill.CONFUSE) {
            defender.setMorale(defender.morale() - 5);
        }
    }

    private static Officer captainOf(Campaign campaign, Army army, SlotId slot) {
        String id = army.captain(slot);
        if (id == null && slot == SlotId.VANGUARD) {
            id = army.generalId();
        }
        if (id == null) {
            return null;
        }
        try {
            Officer o = campaign.officer(id);
            return army.id().equals(o.armyId()) ? o : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

}
